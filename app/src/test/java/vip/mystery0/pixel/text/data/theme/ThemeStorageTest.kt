package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeConfigurationRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

class ThemeStorageTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var fs: TestFileSystem
    private lateinit var legacy: FakeLegacySource
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        indexDir = temporary.newFolder("theme_library")
        assetsDir = temporary.newFolder("theme_assets")
        draftsDir = temporary.newFolder("theme_drafts")
        fs = TestFileSystem()
        legacy = FakeLegacySource()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    private fun testScope(dispatcher: kotlinx.coroutines.CoroutineDispatcher): CoroutineScope =
        CoroutineScope(dispatcher).also { scopes += it }

    // 1. 原子替换失败后旧库、旧图与磁盘状态保持不变，新资源回滚。
    @Test
    fun failedPublishKeepsPreviousLibrary() = runBlocking {
        val old = detailTheme(
            id = "theme_old",
            installedAt = 1000L,
            revision = 5L,
            lightBg = "bg_old",
        )
        writeAsset("bg_old")
        persistInitial(libraryOf(old, active = "theme_old"))
        val oldBytes = assetFile("bg_old").readBytes()
        val oldIndexBytes = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertEquals("theme_old", repository.library.value.activeThemeId)

        fs.failMoveTarget = THEME_LIBRARY_FILE_NAME
        var staged: ThemeImageReference? = null
        val result = repository.updateWithAssets(
            prepare = { staging ->
                staged = staging.publish(byteArrayOf(1, 2, 3)).getOrThrow()
            },
            transform = { current ->
                val replacement = detailTheme(
                    id = "theme_new",
                    installedAt = 2000L,
                    lightBg = staged!!.assetId,
                )
                current.copy(
                    activeThemeId = "theme_new",
                    installedThemes = current.installedThemes + replacement,
                )
            },
        )

        assertTrue(result.isFailure)
        assertEquals("theme_old", repository.library.value.activeThemeId)
        assertEquals(5L, repository.library.value.findTheme("theme_old")!!.revision)
        assertNotNull(staged)
        assertFalse(assetFile(staged!!.assetId).exists())
        assertTrue(assetFile("bg_old").exists())
        assertArrayEquals(oldBytes, assetFile("bg_old").readBytes())
        assertArrayEquals(oldIndexBytes, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertTrue(indexDir.listFiles { file -> file.name.contains(".tmp-") }!!.isEmpty())

        fs.failMoveTarget = null
        val reopened = newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals("theme_old", reopened.library.value.activeThemeId)
        assertEquals(5L, reopened.library.value.findTheme("theme_old")!!.revision)
        assertArrayEquals(oldBytes, assetFile("bg_old").readBytes())
    }

    // 2. 首启迁移写入失败可重试，成功后重读并清理旧键，第二次启动不重复导入。
    @Test
    fun firstStartMigrationRetriesAfterWriteFailureAndDoesNotDuplicate() = runBlocking {
        legacy.json = LEGACY_VISUAL_JSON
        legacy.scale = 1.5f
        writeAsset("bg_v1_l")
        writeAsset("bg_v1_d")

        fs.failMoveTarget = THEME_LIBRARY_FILE_NAME
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Failed)
        assertNull(repository.library.value.findTheme("migrated_1"))
        assertNotNull(legacy.json)
        assertFalse(indexDir.resolve(THEME_LIBRARY_FILE_NAME).exists())
        assertTrue(repository.update { it.copy(activeThemeId = "builtin") }.isFailure)
        assertTrue(assetFile("bg_v1_l").exists())
        assertTrue(assetFile("bg_v1_d").exists())

        fs.failMoveTarget = null
        assertTrue(repository.retryLoad().isSuccess)
        assertEquals("migrated_1", repository.library.value.activeThemeId)
        assertEquals(
            listOf("builtin", "migrated_1"),
            repository.library.value.installedThemes.map { it.id },
        )
        assertEquals(
            setOf(ref("bg_v1_l"), ref("bg_v1_d")),
            repository.library.value.referencedAssets(),
        )
        assertEquals(1.25f, repository.library.value.readingPreferences.textScale)
        assertNull(legacy.json)
        assertEquals(1, legacy.clearScaleCount)

        val secondStart = newRepository()
        assertTrue(secondStart.ensureLoaded().isSuccess)
        assertEquals(2, secondStart.library.value.installedThemes.size)
        assertEquals("migrated_1", secondStart.library.value.activeThemeId)
    }

    // 3. 仅阅读偏好的旧配置不新增主题；没有旧配置时才沿用更早字号。
    @Test
    fun firstStartReadingOnlyKeepsBuiltinAndUsesEarlierScaleWhenThemeMissing() = runBlocking {
        legacy.json = LEGACY_READING_JSON
        val readingRepository = newRepository()
        assertTrue(readingRepository.ensureLoaded().isSuccess)
        assertEquals(
            listOf(BUILTIN_THEME_ID),
            readingRepository.library.value.installedThemes.map { it.id },
        )
        assertEquals(BUILTIN_THEME_ID, readingRepository.library.value.activeThemeId)
        assertEquals(
            ReadingPreferences(false, "回复短信", 1.4f),
            readingRepository.library.value.readingPreferences,
        )
        assertNull(legacy.json)

        // 新的临时目录：只有更早字号，没有旧主题配置。
        indexDir = temporary.newFolder("scale_library")
        assetsDir = temporary.newFolder("scale_assets")
        draftsDir = temporary.newFolder("scale_drafts")
        fs = TestFileSystem()
        legacy = FakeLegacySource().apply { scale = 1.25f }
        val scaleRepository = newRepository()
        assertTrue(scaleRepository.ensureLoaded().isSuccess)
        assertEquals(
            listOf(BUILTIN_THEME_ID),
            scaleRepository.library.value.installedThemes.map { it.id },
        )
        assertEquals(1.25f, scaleRepository.library.value.readingPreferences.textScale)
        assertEquals(1, legacy.clearScaleCount)

        val secondStart = newRepository()
        assertTrue(secondStart.ensureLoaded().isSuccess)
        assertEquals(1.25f, secondStart.library.value.readingPreferences.textScale)
    }

    // 4. 已有可用新库时优先使用，旧配置损坏不阻塞启动，也不触发重新导入。
    @Test
    fun existingLibraryWinsOverBrokenLegacyConfiguration() = runBlocking {
        val theme = detailTheme("theme_keep", installedAt = 1000L, lightBg = "bg_keep")
        writeAsset("bg_keep")
        persistInitial(libraryOf(theme, active = "theme_keep"))
        legacy.json = "{}"

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertEquals("theme_keep", repository.library.value.activeThemeId)
        assertEquals(2, repository.library.value.installedThemes.size)
        assertEquals(setOf(ref("bg_keep")), repository.library.value.referencedAssets())
    }

    // 5. 损坏、未知版本或缺字段的索引阻止写入与资源回收，修复后可重试并恢复回收。
    @Test
    fun corruptLibraryBlocksWritesAndGarbageCollectionUntilFixed() = runBlocking {
        val theme = detailTheme("theme_a", installedAt = 1000L, lightBg = "bg_a")
        writeAsset("bg_a")
        writeAsset("bg_orphan")
        persistInitial(libraryOf(theme, active = "theme_a"))
        val validBytes = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()

        val corruptBytes = """{"formatVersion":1,"library":{"schemaVersion":1,"installedThemes":["""
            .toByteArray(StandardCharsets.UTF_8)
        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeBytes(corruptBytes)
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.CORRUPT,
            (repository.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        assertArrayEquals(
            corruptBytes,
            indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes(),
        )
        assertTrue(repository.update { it.copy(activeThemeId = "other") }.isFailure)
        assertTrue(assetFile("bg_a").exists())
        assertTrue(assetFile("bg_orphan").exists())

        // 旧 v1 配置放错到新索引位置也不能读成默认库。
        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText(LEGACY_VISUAL_JSON)
        val misplaced = newRepository()
        assertTrue(misplaced.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.CORRUPT,
            (misplaced.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )

        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText(
            """{"formatVersion":99,"library":{}}""",
        )
        val unsupported = newRepository()
        assertTrue(unsupported.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.UNSUPPORTED_VERSION,
            (unsupported.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        assertTrue(assetFile("bg_a").exists())
        assertTrue(assetFile("bg_orphan").exists())

        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText("{}")
        val emptyDocument = newRepository()
        assertTrue(emptyDocument.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.CORRUPT,
            (emptyDocument.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText(
            """{"formatVersion":1,"library":{"schemaVersion":1}}""",
        )
        val missingFields = newRepository()
        assertTrue(missingFields.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.CORRUPT,
            (missingFields.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        assertTrue(assetFile("bg_a").exists())
        assertTrue(assetFile("bg_orphan").exists())

        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText(
            """{"formatVersion":1,"library":{"schemaVersion":99}}""",
        )
        val newSchema = newRepository()
        assertTrue(newSchema.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.UNSUPPORTED_VERSION,
            (newSchema.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )

        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeBytes(validBytes)
        assertTrue(unsupported.retryLoad().isSuccess)
        assertTrue(assetFile("bg_a").exists())
        assertFalse(assetFile("bg_orphan").exists())
    }

    // 6. 共享图在一个引用方删除后保留，隐藏原图被快照保护，最后持有者释放后才回收。
    @Test
    fun removingOneOwnerKeepsSharedFileAndSnapshotProtectsHiddenAsset() = runBlocking {
        val hiddenOverride = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    background = ThemeBackground.none(),
                ),
            ),
        )
        val a = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightBg = "bg_shared",
            darkBg = "bg_hidden",
            useSame = true,
            sharedMode = ThemeMode.LIGHT,
            overrides = hiddenOverride,
        )
        val b = detailTheme(
            id = "theme_b",
            installedAt = 2000L,
            lightBg = "bg_shared",
        )
        writeAsset("bg_shared")
        writeAsset("bg_hidden")
        persistInitial(libraryOf(a, b, active = "theme_a"))

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertEquals(
            setOf(ref("bg_shared"), ref("bg_hidden")),
            repository.library.value.referencedAssets(),
        )
        assertEquals(
            ThemeBackground.none(),
            repository.library.value.findTheme("theme_a")!!.effectiveVisuals().detail.backgrounds.light,
        )
        assertEquals(
            ref("bg_hidden"),
            repository.library.value.findTheme("theme_a")!!
                .effectiveVisuals().detail.backgrounds.dark.image,
        )

        val firstSnapshot = repository.acquireAssetSnapshot()
        val secondSnapshot = repository.acquireAssetSnapshot()
        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertEquals(BUILTIN_THEME_ID, repository.library.value.activeThemeId)
        assertTrue(assetFile("bg_shared").exists())
        assertTrue(assetFile("bg_hidden").exists())

        firstSnapshot.release()
        assertTrue(assetFile("bg_shared").exists())
        assertTrue(assetFile("bg_hidden").exists())

        secondSnapshot.release()
        assertTrue(assetFile("bg_shared").exists())
        assertFalse(assetFile("bg_hidden").exists())

        assertTrue(repository.update { it.deleteTheme("theme_b") }.isSuccess)
        assertFalse(assetFile("bg_shared").exists())
    }

    // 7. 发布中的正式图不被快照释放误删；提交失败时回滚本次新增图。
    @Test
    fun stagedAssetSurvivesSnapshotReleaseAndRollsBackOnFailure() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)

        var staged: ThemeImageReference? = null
        val committed = repository.updateWithAssets(
            prepare = { staging ->
                staged = staging.publish(byteArrayOf(9, 8, 7)).getOrThrow()
                val snapshot = repository.acquireAssetSnapshot()
                snapshot.release()
                assertTrue(assetFile(staged.assetId).exists())
            },
            transform = { current ->
                val theme = detailTheme(
                    id = "theme_staged",
                    installedAt = 2000L,
                    lightBg = staged!!.assetId,
                )
                current.copy(
                    activeThemeId = "theme_staged",
                    installedThemes = current.installedThemes + theme,
                )
            },
        )
        assertTrue(committed.isSuccess)
        assertNotNull(staged)
        assertTrue(assetFile(staged!!.assetId).exists())

        fs.failMoveTarget = THEME_LIBRARY_FILE_NAME
        var rolledBack: ThemeImageReference? = null
        val failed = repository.updateWithAssets(
            prepare = { staging ->
                rolledBack = staging.publish(byteArrayOf(6, 5, 4)).getOrThrow()
            },
            transform = { current ->
                val failedTheme = detailTheme(
                    id = "theme_failed",
                    installedAt = 3000L,
                    lightBg = rolledBack!!.assetId,
                )
                current.copy(
                    activeThemeId = "theme_failed",
                    installedThemes = current.installedThemes + failedTheme,
                )
            },
        )
        assertTrue(failed.isFailure)
        assertNotNull(rolledBack)
        assertFalse(assetFile(rolledBack!!.assetId).exists())
        assertEquals("theme_staged", repository.library.value.activeThemeId)
        assertNull(repository.library.value.findTheme("theme_failed"))
        assertTrue(assetFile(staged.assetId).exists())
    }

    // 8. 回收只删除本仓库拥有且无人引用的文件，合法 ID draft_new 与外部文件不受影响。
    @Test
    fun garbageCollectionOnlyDeletesOwnedUnreferencedAssets() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightBg = "draft_new",
        )
        writeAsset("draft_new")
        writeAsset("orphan")
        writeAsset("bg.tmp-123")
        val ownedTemp = File(
            assetsDir,
            "asset_known.tmp-${java.util.UUID.randomUUID()}.webp",
        ).apply { writeBytes(byteArrayOf(9)) }
        File(assetsDir, "notes.txt").writeText("keep")
        File(assetsDir, "notes.tmp-keep.txt").writeText("keep")
        val liveDraft = File(draftsDir, "draft_live.webp").apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        persistInitial(libraryOf(theme, active = "theme_a"))

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(assetFile("draft_new").exists())
        assertFalse(assetFile("orphan").exists())
        assertFalse(ownedTemp.exists())
        // 名称含 .tmp- 但不是本仓库临时格式的外部文件必须保留。
        assertTrue(assetFile("bg.tmp-123").exists())
        assertTrue(File(assetsDir, "notes.txt").exists())
        assertTrue(File(assetsDir, "notes.tmp-keep.txt").exists())
        assertTrue(liveDraft.exists())

        val facade = newFacade(repository, newThemeId = "custom_1")
        val current = facade.configuration.value
        val saveResult = facade.save(
            current.copy(
                conversationDetail = current.conversationDetail.copy(
                    light = current.conversationDetail.light.copy(
                        backgroundImage = ThemeImageReference("draft:abc"),
                    ),
                ),
            ),
        )
        assertTrue(saveResult.isFailure)
        assertFalse(
            repository.library.value.referencedAssets().any {
                it.assetId.startsWith("draft:")
            },
        )
        val unchanged = repository.library.value.findTheme("theme_a")!!
        assertEquals(
            ref("draft_new"),
            unchanged.effectiveVisuals().detail.backgrounds.light.image,
        )
        assertNull(unchanged.overrides.detail.light.background)
        assertTrue(assetFile("draft_new").exists())
    }

    // 9. 缺图保留引用并提供修复机会，不阻塞加载。
    @Test
    fun missingReferencedImageKeepsReferenceAndStillLoads() = runBlocking {
        val theme = detailTheme(
            id = "theme_missing",
            installedAt = 1000L,
            lightBg = "bg_missing",
        )
        persistInitial(libraryOf(theme, active = "theme_missing"))

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertEquals(setOf(ref("bg_missing")), repository.library.value.referencedAssets())
        assertNull(newAssetStore().resolve(ref("bg_missing")))

        // 补回文件后重新打开仍保留引用且可解析。
        writeAsset("bg_missing")
        val reopened = newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(setOf(ref("bg_missing")), reopened.library.value.referencedAssets())
        assertNotNull(newAssetStore().resolve(ref("bg_missing")))
    }

    // 10. 旧详情入口只改阅读不复制内置主题、不改修订和视觉。
    @Test
    fun legacyReadingOnlyKeepsVisualsAndRevision() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_detail_l",
            darkBg = "bg_detail_d",
            lightColor = custom("#FF112233"),
            globalBg = "bg_global",
            listBg = "bg_list",
            useSame = true,
            sharedMode = ThemeMode.LIGHT,
            tint = true,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(custom("#FF445566")),
                    ),
                ),
            ),
        )
        writeAsset("bg_detail_l")
        writeAsset("bg_detail_d")
        writeAsset("bg_global")
        writeAsset("bg_list")
        persistInitial(
            libraryOf(
                theme,
                active = "theme_a",
                reading = ReadingPreferences(false, "旧提示", 1.2f),
            ),
        )

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val before = repository.library.value.findTheme("theme_a")!!

        val result = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    showSimInfo = true,
                    inputPlaceholder = "新提示",
                    textScale = 1.5f,
                ),
            )
        }
        assertTrue(result.isSuccess)
        val after = repository.library.value.findTheme("theme_a")!!
        assertEquals(before.revision, after.revision)
        assertEquals(before.original, after.original)
        assertEquals(before.overrides, after.overrides)
        assertEquals(
            ReadingPreferences(true, "新提示", 1.5f),
            repository.library.value.readingPreferences,
        )
    }

    // 11. 旧详情入口只改详情不覆盖列表、全局、另一模式、共图与隐藏原图。
    @Test
    fun legacyDetailChangePreservesOtherScopesAndModes() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_detail_l",
            darkBg = "bg_detail_d",
            lightColor = custom("#FF112233"),
            globalBg = "bg_global",
            listBg = "bg_list",
            useSame = true,
            sharedMode = ThemeMode.LIGHT,
            tint = true,
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.none(),
                ),
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        senderColor = ThemeColorSelection.custom(custom("#FF101010")),
                    ),
                    dark = ConversationListAppearanceOverrides(
                        summaryColor = ThemeColorSelection.custom(custom("#FF303030")),
                    ),
                ),
                detail = ConversationDetailOverrides(
                    dark = ConversationDetailAppearanceOverrides(
                        receivedBubbleColor = ThemeColorSelection.custom(custom("#FF202020")),
                    ),
                ),
            ),
        )
        writeAsset("bg_detail_l")
        writeAsset("bg_detail_d")
        writeAsset("bg_global")
        writeAsset("bg_list")
        persistInitial(libraryOf(theme, active = "theme_a"))

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val before = repository.library.value.findTheme("theme_a")!!

        val result = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    light = configuration.conversationDetail.light.copy(
                        sentBubbleColor = custom("#FFAA0000"),
                    ),
                ),
            )
        }
        assertTrue(result.isSuccess)
        val updated = repository.library.value.findTheme("theme_a")!!
        assertEquals(before.original, updated.original)
        assertEquals(before.overrides.globalBackground, updated.overrides.globalBackground)
        assertEquals(before.overrides.list, updated.overrides.list)
        assertEquals(before.overrides.detail.dark, updated.overrides.detail.dark)
        assertEquals(before.revision + 1L, updated.revision)
        assertEquals(
            custom("#FFAA0000"),
            updated.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(
            custom("#FF101010"),
            updated.effectiveVisuals().list.light.senderColor,
        )
        assertEquals(
            custom("#FF303030"),
            updated.effectiveVisuals().list.dark.summaryColor,
        )
        assertEquals(
            custom("#FF202020"),
            updated.effectiveVisuals().detail.dark.receivedBubbleColor,
        )
        assertEquals(
            ThemeBackgroundKind.NONE,
            updated.effectiveVisuals().globalBackground.light.kind,
        )
        assertEquals(
            custom("#FF112233"),
            updated.original.detail.light.sentBubbleColor,
        )
        assertEquals("bg_list", updated.original.list.backgrounds.light.image!!.assetId)
        assertEquals("bg_global", updated.original.globalBackground.light.image!!.assetId)
        assertEquals("bg_detail_d", updated.original.detail.backgrounds.dark.image!!.assetId)
        assertEquals(
            ThemeMode.LIGHT,
            updated.effectiveVisuals().detail.backgrounds.sharedBackgroundImageMode,
        )
        assertTrue(updated.effectiveVisuals().detail.tintFromBackgroundImage)
        assertEquals(
            custom("#FFAA0000"),
            facade.configuration.value.conversationDetail.light.sentBubbleColor,
        )

        // 旧选择器选择“应用内置”时，作者固定色应显式跟随全局，而不是回到作者色。
        val resetResult = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    light = configuration.conversationDetail.light.copy(
                        sentBubbleColor = null,
                    ),
                ),
            )
        }
        assertTrue(resetResult.isSuccess)
        val reset = repository.library.value.findTheme("theme_a")!!
        assertEquals(
            ThemeColorSelection.inherit(),
            reset.overrides.detail.light.sentBubbleColor,
        )
        assertNull(reset.effectiveVisuals().detail.light.sentBubbleColor)
        assertTrue(reset.hasVisualOverrides)
        assertEquals(before.revision + 2L, reset.revision)

        // 恢复作者值才清除该覆盖。
        val restoreAuthor = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    light = configuration.conversationDetail.light.copy(
                        sentBubbleColor = custom("#FF112233"),
                    ),
                ),
            )
        }
        assertTrue(restoreAuthor.isSuccess)
        val restored = repository.library.value.findTheme("theme_a")!!
        assertNull(restored.overrides.detail.light.sentBubbleColor)
        assertEquals(custom("#FF112233"), restored.effectiveVisuals().detail.light.sentBubbleColor)
        assertTrue(restored.hasVisualOverrides)
        assertEquals(before.overrides.globalBackground, restored.overrides.globalBackground)
        assertEquals(before.overrides.list, restored.overrides.list)
        assertEquals(before.overrides.detail.dark, restored.overrides.detail.dark)

        val reopened = newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(restored, reopened.library.value.findTheme("theme_a"))
    }

    // 12. 内置首次视觉改动保存为新主题，仅阅读改动不复制内置主题。
    @Test
    fun builtinVisualEditCreatesNewThemeButReadingOnlyDoesNot() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository, newThemeId = "custom_fixed", installedAt = 2000L)

        val readingResult = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(textScale = 1.3f),
            )
        }
        assertTrue(readingResult.isSuccess)
        assertEquals(
            listOf(BUILTIN_THEME_ID),
            repository.library.value.installedThemes.map { it.id },
        )
        assertEquals(1.3f, repository.library.value.readingPreferences.textScale)
        assertEquals(
            0L,
            repository.library.value.findTheme(BUILTIN_THEME_ID)!!.revision,
        )

        val visualResult = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    light = configuration.conversationDetail.light.copy(
                        sentBubbleColor = custom("#FF00FF00"),
                    ),
                ),
            )
        }
        assertTrue(visualResult.isSuccess)
        assertEquals("custom_fixed", repository.library.value.activeThemeId)
        val created = repository.library.value.findTheme("custom_fixed")!!
        assertEquals(LEGACY_CREATED_THEME_DISPLAY_NAME, created.displayName)
        assertEquals(ThemeSource.CREATED, created.source)
        assertFalse(created.hasVisualOverrides)
        assertEquals(
            custom("#FF00FF00"),
            created.original.detail.light.sentBubbleColor,
        )
        assertEquals(
            custom("#FF00FF00"),
            created.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(InstalledTheme.builtin(), repository.library.value.findTheme(BUILTIN_THEME_ID))
        assertEquals(1.3f, repository.library.value.readingPreferences.textScale)

        // 二次修改写入个人改动；恢复原版仍保留首次保存的视觉效果。
        val second = facade.update { configuration ->
            configuration.copy(
                conversationDetail = configuration.conversationDetail.copy(
                    dark = configuration.conversationDetail.dark.copy(
                        receivedBubbleColor = custom("#FF0000CC"),
                    ),
                ),
            )
        }
        assertTrue(second.isSuccess)
        val edited = repository.library.value.findTheme("custom_fixed")!!
        assertTrue(edited.hasVisualOverrides)
        assertEquals(
            custom("#FF00FF00"),
            edited.original.detail.light.sentBubbleColor,
        )
        val restoredUpdate = repository.update { it.restoreOriginal("custom_fixed") }
        assertTrue(restoredUpdate.isSuccess)
        val restored = repository.library.value.findTheme("custom_fixed")!!
        assertFalse(restored.hasVisualOverrides)
        assertEquals(
            custom("#FF00FF00"),
            restored.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertNull(restored.effectiveVisuals().detail.dark.receivedBubbleColor)

        val reopened = newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        val reopenedCreated = reopened.library.value.findTheme("custom_fixed")!!
        assertFalse(reopenedCreated.hasVisualOverrides)
        assertEquals(
            custom("#FF00FF00"),
            reopenedCreated.original.detail.light.sentBubbleColor,
        )
        assertEquals(
            custom("#FF00FF00"),
            reopenedCreated.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertNull(reopenedCreated.effectiveVisuals().detail.dark.receivedBubbleColor)
        assertEquals(1.3f, reopened.library.value.readingPreferences.textScale)
        assertEquals(
            InstalledTheme.builtin(),
            reopened.library.value.findTheme(BUILTIN_THEME_ID),
        )
    }

    // 13. 由 ThemeStorageFix1Test.legacyFacadeAndLibraryRepositorySerializeOverlappingWrites
    // 使用门栓验证旧入口与新仓库的真实交叠，避免无门栓 async 无法稳定并发。

    // 14. 提交期间取消不阻止已提交索引与资源，重新打开仍为提交结果。
    @Test
    fun cancelledCommitStillPublishesIndexAndKeepsCommittedAsset() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)

        val moveEntered = CompletableDeferred<Unit>()
        val moveRelease = CountDownLatch(1)
        fs.moveGate = { target ->
            if (target.name == THEME_LIBRARY_FILE_NAME) {
                moveEntered.complete(Unit)
                check(moveRelease.await(5, TimeUnit.SECONDS))
            }
        }
        var staged: ThemeImageReference? = null
        val job = launch(Dispatchers.Default) {
            repository.updateWithAssets(
                prepare = { staging ->
                    staged = staging.publish(byteArrayOf(7, 7, 7)).getOrThrow()
                },
                transform = { current ->
                    val theme = detailTheme(
                        id = "theme_cancel",
                        installedAt = 2000L,
                        lightBg = staged!!.assetId,
                    )
                    current.copy(
                        activeThemeId = "theme_cancel",
                        installedThemes = current.installedThemes + theme,
                    )
                },
            )
        }
        try {
            withTimeout(5000) { moveEntered.await() }
            job.cancel()
        } finally {
            moveRelease.countDown()
        }
        job.join()

        assertEquals("theme_cancel", repository.library.value.activeThemeId)
        assertNotNull(staged)
        assertTrue(assetFile(staged!!.assetId).exists())

        fs.moveGate = null
        val reopened = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals("theme_cancel", reopened.library.value.activeThemeId)
        assertTrue(assetFile(staged.assetId).exists())
    }

    // 15. 直接构造未清洗库，单次 normalized 的精确字面值、首次落盘、内存和重开一致。
    @Test
    fun persistedLibraryReopensWithStableNormalizedValues() = runBlocking {
        val longAlias = "a".repeat(63) + " b"
        val longAuthor = "c".repeat(64) + "\uD83C" + " d"
        val longPlaceholder = "p".repeat(39) + "\uD83C" + " q"
        val theme = InstalledTheme(
            id = "theme_long",
            displayName = longAlias,
            originalDisplayName = longAlias,
            publicInfo = ThemePublicInfo(author = longAuthor),
            source = ThemeSource.CREATED,
            installedAt = 1000L,
        )
        // 这是未规范化的输入，不能经过 libraryOf/persistInitial 预清洗。
        val raw = ThemeLibrary(
            activeThemeId = "theme_long",
            readingPreferences = ReadingPreferences(inputPlaceholder = longPlaceholder),
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val once = raw.normalized()
        val normalizedTheme = once.findTheme("theme_long")!!
        assertEquals("a".repeat(63), normalizedTheme.displayName)
        assertEquals("c".repeat(64), normalizedTheme.publicInfo.author)
        assertEquals("p".repeat(39), once.readingPreferences.inputPlaceholder)
        assertEquals(once, once.normalized())

        assertTrue(newStorage().persist(raw).isSuccess)
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertEquals(once, repository.library.value)

        val reopened = newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(once, reopened.library.value)
    }

    // 16. 不支持的旧版本与缺字段旧配置显式失败，不写默认库也不清理旧数据。
    @Test
    fun unsupportedLegacyVersionBlocksMigrationWithoutDefaultWrite() = runBlocking {
        legacy.json = """{"schemaVersion":99,"conversationDetail":{}}"""
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.UNSUPPORTED_VERSION,
            (repository.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        assertNotNull(legacy.json)
        assertFalse(indexDir.resolve(THEME_LIBRARY_FILE_NAME).exists())

        legacy.json = "{}"
        val missing = newRepository()
        assertTrue(missing.ensureLoaded().isFailure)
        assertEquals(
            ThemeLibraryLoadFailure.CORRUPT,
            (missing.loadState.value as ThemeLibraryLoadState.Failed).failure,
        )
        assertNotNull(legacy.json)
        assertFalse(indexDir.resolve(THEME_LIBRARY_FILE_NAME).exists())
    }

    // 17. 迁移写入后的重读故障可重试，不留下半成品索引。
    @Test
    fun migrationVerificationReadFailureIsRetryable() = runBlocking {
        legacy.json = LEGACY_VISUAL_JSON
        writeAsset("bg_v1_l")
        writeAsset("bg_v1_d")

        fs.failNextRead = true
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertNotNull(legacy.json)
        assertFalse(indexDir.resolve(THEME_LIBRARY_FILE_NAME).exists())
        assertTrue(assetFile("bg_v1_l").exists())
        assertTrue(assetFile("bg_v1_d").exists())

        assertTrue(repository.retryLoad().isSuccess)
        assertEquals("migrated_1", repository.library.value.activeThemeId)
        assertEquals(
            setOf(ref("bg_v1_l"), ref("bg_v1_d")),
            repository.library.value.referencedAssets(),
        )
    }

    // 18. 真实草稿文件通过 publishDraft 发布；提交前保活，删最后引用后回收，草稿仍由会话持有。
    @Test
    fun directAssetPublishSurvivesGarbageCollectionUntilIndexCommit() = runBlocking {
        persistInitial(ThemeLibrary())
        val sharedStore = newAssetStore()
        val repository = ThemeLibraryRepositoryImpl(
            storage = newStorage(FakeLegacySource()),
            assets = sharedStore,
            scope = testScope(Dispatchers.Unconfined),
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertTrue(repository.ensureLoaded().isSuccess)

        val draft = ThemeImageDraft(draftId = "real_draft", mode = ThemeMode.LIGHT)
        val draftFile = sharedStore.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(3, 2, 1))
        sharedStore.registerDraft(draft.draftId)
        val reference = sharedStore.publishDraft(draft).getOrThrow()
        assertTrue(draftFile.exists())
        val snapshot = repository.acquireAssetSnapshot()
        snapshot.release()
        assertNotNull(sharedStore.resolve(reference))

        val result = repository.update { current ->
            val theme = detailTheme(
                id = "theme_direct",
                installedAt = 2000L,
                lightBg = reference.assetId,
            )
            current.copy(
                activeThemeId = "theme_direct",
                installedThemes = current.installedThemes + theme,
            )
        }
        assertTrue(result.isSuccess)
        assertNotNull(sharedStore.resolve(reference))
        assertEquals("theme_direct", repository.library.value.activeThemeId)

        assertTrue(repository.update { it.deleteTheme("theme_direct") }.isSuccess)
        assertNull(sharedStore.resolve(reference))
        assertTrue(draftFile.exists())
        sharedStore.discardDraft(draft)
        assertFalse(draftFile.exists())
    }

    // 19. 旧入口提交期间取消同样不阻止已提交索引与内存状态。
    @Test
    fun cancelledLegacyUpdateStillCommits() = runBlocking {
        val theme = detailTheme("theme_a", installedAt = 1000L, revision = 2L)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val repository = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)

        val moveEntered = CompletableDeferred<Unit>()
        val moveRelease = CountDownLatch(1)
        fs.moveGate = { target ->
            if (target.name == THEME_LIBRARY_FILE_NAME) {
                moveEntered.complete(Unit)
                check(moveRelease.await(5, TimeUnit.SECONDS))
            }
        }
        val job = launch(Dispatchers.Default) {
            facade.update { configuration ->
                configuration.copy(
                    conversationDetail = configuration.conversationDetail.copy(
                        textScale = 1.65f,
                    ),
                )
            }
        }
        try {
            withTimeout(5000) { moveEntered.await() }
            job.cancel()
        } finally {
            moveRelease.countDown()
        }
        job.join()

        assertEquals(1.65f, repository.library.value.readingPreferences.textScale)
        assertEquals(2L, repository.library.value.findTheme("theme_a")!!.revision)

        fs.moveGate = null
        val reopened = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(1.65f, reopened.library.value.readingPreferences.textScale)
    }

    private fun newStorage(
        legacySource: ThemeLegacySource = legacy,
        newThemeId: String = "migrated_1",
        installedAt: Long = 1000L,
    ): ThemeLibraryStorage = ThemeLibraryStorage(
        rootDir = indexDir,
        moshi = createThemeMoshi(),
        legacySource = legacySource,
        fs = fs,
        newThemeId = { newThemeId },
        installedAt = { installedAt },
    )

    private fun newAssetStore(): ThemeAssetStore = ThemeAssetStore(
        assetsDir = assetsDir,
        draftsDir = draftsDir,
        fs = fs,
    )

    private fun newRepository(
        legacySource: ThemeLegacySource = legacy,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Unconfined,
    ): ThemeLibraryRepositoryImpl = ThemeLibraryRepositoryImpl(
        storage = newStorage(legacySource),
        assets = newAssetStore(),
        scope = testScope(dispatcher),
        ioDispatcher = dispatcher,
    )

    private fun newFacade(
        repository: ThemeLibraryRepositoryImpl,
        newThemeId: String = "custom_1",
        installedAt: Long = 2000L,
    ): ThemeConfigurationRepositoryImpl = ThemeConfigurationRepositoryImpl(
        libraryRepository = repository,
        scope = testScope(Dispatchers.Unconfined),
        newThemeId = { newThemeId },
        installedAt = { installedAt },
    )

    private fun persistInitial(library: ThemeLibrary) {
        val result = newStorage().persist(library)
        assertTrue(result.isSuccess)
    }

    private fun writeAsset(assetId: String, bytes: ByteArray = "image-$assetId".toByteArray()) {
        File(assetsDir, "$assetId.webp").writeBytes(bytes)
    }

    private fun assetFile(assetId: String): File = File(assetsDir, "$assetId.webp")

    private fun ref(assetId: String): ThemeImageReference = ThemeImageReference(assetId)

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun bg(assetId: String?): ThemeBackground =
        if (assetId == null) {
            ThemeBackground.none()
        } else {
            ThemeBackground.image(ref(assetId))
        }

    private fun detailTheme(
        id: String,
        installedAt: Long = 1000L,
        revision: Long = 0L,
        globalBg: String? = null,
        listBg: String? = null,
        lightBg: String? = null,
        darkBg: String? = null,
        lightColor: ThemeColorReference? = null,
        useSame: Boolean = false,
        sharedMode: ThemeMode = ThemeMode.LIGHT,
        tint: Boolean = false,
        overrides: ThemeOverrides = ThemeOverrides(),
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = id,
        originalDisplayName = id,
        source = ThemeSource.CREATED,
        installedAt = installedAt,
        revision = revision,
        original = ThemeVisuals(
            globalBackground = ThemeBackgrounds(
                light = bg(globalBg),
                dark = bg(globalBg),
            ),
            list = ConversationListVisuals(
                backgrounds = ThemeBackgrounds(
                    light = bg(listBg),
                    dark = bg(listBg),
                ),
            ),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(sentBubbleColor = lightColor),
                backgrounds = ThemeBackgrounds(
                    light = bg(lightBg),
                    dark = bg(darkBg),
                    useSameBackgroundImage = useSame,
                    sharedBackgroundImageMode = sharedMode,
                ),
                tintFromBackgroundImage = tint,
            ),
        ),
        overrides = overrides,
    )

    private fun libraryOf(
        vararg themes: InstalledTheme,
        active: String = BUILTIN_THEME_ID,
        reading: ReadingPreferences = ReadingPreferences(),
        appearance: ThemeModePreference = ThemeModePreference.FOLLOW_SYSTEM,
    ): ThemeLibrary = ThemeLibrary(
        activeThemeId = active,
        appearanceMode = appearance,
        readingPreferences = reading,
        installedThemes = listOf(InstalledTheme.builtin()) + themes,
    ).normalized()

    private class FakeLegacySource : ThemeLegacySource {
        var json: String? = null
        var scale: Float? = null
        var clearScaleCount = 0
        var clearConfigurationCount = 0

        override fun readLegacyConfigurationJson(): String? = json

        override fun readLegacyTextScale(): Float? = scale

        override fun clearLegacyConfiguration() {
            clearConfigurationCount++
            json = null
        }

        override fun clearLegacyTextScale() {
            clearScaleCount++
            scale = null
        }
    }

    private class TestFileSystem : ThemeFileSystem {
        private val delegate = DefaultThemeFileSystem

        @Volatile
        var failMoveTarget: String? = null

        @Volatile
        var failNextRead: Boolean = false

        @Volatile
        var moveGate: ((File) -> Unit)? = null

        override fun ensureDirectory(directory: File): Boolean =
            delegate.ensureDirectory(directory)

        override fun exists(file: File): Boolean = delegate.exists(file)

        override fun readBytes(file: File): ByteArray {
            if (failNextRead) {
                failNextRead = false
                error("injected read failure")
            }
            return delegate.readBytes(file)
        }

        override fun writeBytes(file: File, bytes: ByteArray) {
            delegate.writeBytes(file, bytes)
        }

        override fun copyFile(source: File, target: File) {
            delegate.copyFile(source, target)
        }

        override fun moveAtomically(source: File, target: File) {
            moveGate?.invoke(target)
            if (target.name == failMoveTarget) {
                error("injected atomic move failure")
            }
            delegate.moveAtomically(source, target)
        }

        override fun publishNoReplace(source: File, target: File) {
            delegate.publishNoReplace(source, target)
        }

        override fun delete(file: File): Boolean = delegate.delete(file)

        override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
    }

    private companion object {
        private val LEGACY_READING_JSON = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "showSimInfo": false,
                "inputPlaceholder": "回复短信",
                "textScale": 1.4
              }
            }
        """.trimIndent()

        private val LEGACY_VISUAL_JSON = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {"type": "CUSTOM_ARGB", "value": "#ff123456"},
                  "backgroundImage": {"assetId": "bg_v1_l"}
                },
                "dark": {
                  "backgroundImage": {"assetId": "bg_v1_d"}
                },
                "useSameBackgroundImage": true,
                "sharedBackgroundImageMode": "LIGHT",
                "generateColorsFromBackgroundImage": true,
                "showSimInfo": false,
                "inputPlaceholder": "快捷输入",
                "textScale": 1.25
              }
            }
        """.trimIndent()
    }
}
