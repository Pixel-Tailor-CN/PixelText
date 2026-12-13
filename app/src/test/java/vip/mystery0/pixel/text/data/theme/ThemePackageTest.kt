package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.assertPackageFailure
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.buildManifestJson
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.buildValidPackageBytes
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createAnimatedWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createDirtyStaticWebpWithMetadata
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.jsonString
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.repeatingInputStream
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.sha256
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeCleanStaticWebpStreaming
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeDuplicateEntryZip
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeEncryptedZip
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeRawZip
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeSpoofedSizeBombZip
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.writeSymlinkZip
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportCommitResult
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

class ThemePackageTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var packageWorkDir: File
    private lateinit var scratchDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private lateinit var codec: ThemePackageCodec
    private lateinit var repository: ThemePackageRepositoryImpl
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val scopes = mutableListOf<CoroutineScope>()
    private val themeSeq = AtomicInteger(0)
    private var clockMillis = 1_700_000_000_000L

    @Before
    fun setUp() {
        indexDir = temporary.newFolder("theme_library")
        assetsDir = temporary.newFolder("theme_assets")
        draftsDir = temporary.newFolder("theme_drafts")
        packageWorkDir = temporary.newFolder("package_work")
        scratchDir = temporary.newFolder("scratch")

        assetStore = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = DefaultThemeFileSystem,
        )
        assetRepository = FakeThemeAssetRepository(assetStore)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        libraryRepository = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(
                rootDir = indexDir,
                moshi = createThemeMoshi(),
                legacySource = null,
            ),
            assets = assetStore,
            scope = scope,
            ioDispatcher = Dispatchers.IO,
        )
        codec = ThemePackageCodec(imageProcessor = imageProcessor)
        repository = newPackageRepository()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    private fun newPackageRepository(
        customCodec: ThemePackageCodec = codec,
    ): ThemePackageRepositoryImpl = ThemePackageRepositoryImpl(
        libraryRepository = libraryRepository,
        assetRepository = assetRepository,
        codec = customCodec,
        imageProcessor = imageProcessor,
        workDir = packageWorkDir,
        ioDispatcher = Dispatchers.IO,
        newThemeId = { "imported_${themeSeq.incrementAndGet()}" },
        nowMillis = { ++clockMillis },
    )

    private fun seedLibrary(library: ThemeLibrary) = runBlocking {
        ThemeLibraryStorage(
            rootDir = indexDir,
            moshi = createThemeMoshi(),
            legacySource = null,
        ).persist(library).getOrThrow()
        assertTrue(libraryRepository.ensureLoaded().isSuccess)
    }

    private fun writeFormalAsset(assetId: String, bytes: ByteArray): ThemeImageReference {
        File(assetsDir, "$assetId.webp").writeBytes(bytes)
        return ThemeImageReference(assetId)
    }

    private fun readZipEntries(file: File): Map<String, ByteArray> {
        ZipFile(file).use { zip ->
            val result = linkedMapOf<String, ByteArray>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                result[entry.name] = zip.getInputStream(entry).readBytes()
            }
            return result
        }
    }

    // 1. 双版本导出：原版与个人版资产精确分离（含仅改日间、双改及仅取色源图不进包）。
    @Test
    fun originalAndPersonalPackagesContainDifferentAssets() = runBlocking {
        val seaBytes = createCleanStaticWebp(320, 480, "sea")
        val catBytes = createCleanStaticWebp(360, 540, "cat")
        val seedOnlyBytes = createCleanStaticWebp(400, 400, "seed_only")
        val seaRef = writeFormalAsset("local_sea", seaBytes)
        val catRef = writeFormalAsset("local_cat", catBytes)
        // 仅取色源图只存在于草稿或未提交空间，永不进入正式包。
        File(draftsDir, "draft_seed_only.webp").writeBytes(seedOnlyBytes)

        val partialOverrideTheme = InstalledTheme(
            id = "theme_partial",
            displayName = "我的本地海边",
            originalDisplayName = "海边假日",
            publicInfo = ThemePublicInfo(
                author = "原作者",
                description = "原版简介",
            ),
            source = ThemeSource.IMPORTED,
            installedAt = 1000L,
            revision = 3L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 1,
                    useSameSeed = true,
                    lightSeedColor = 0xFF1A73E8.toInt(),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(seaRef),
                        dark = ThemeBackground.image(seaRef),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(catRef),
                    ),
                ),
            ),
        )
        val bothChangedTheme = partialOverrideTheme.copy(
            id = "theme_both",
            installedAt = 2000L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(catRef),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(catRef),
                    ),
                ),
            ),
        )
        seedLibrary(
            ThemeLibrary(
                activeThemeId = "theme_partial",
                installedThemes = listOf(InstalledTheme.builtin(), partialOverrideTheme, bothChangedTheme),
            ).normalized(),
        )

        val libraryBeforeExports = libraryRepository.library.value

        // 导出原版：只含 sea，不含 cat 或 seedOnly。
        val originalSession = repository.prepareExport(
            ThemePackageExportRequest.Original("theme_partial"),
        ).getOrThrow()
        assertEquals(ThemePackageExportVariant.ORIGINAL, originalSession.variant)
        assertEquals("海边假日", originalSession.metadata.name)
        assertEquals("原作者", originalSession.metadata.publicInfo.author)
        assertEquals(1, originalSession.assetSummaries.size)
        val originalZipFile = File(scratchDir, "original.pttheme")
        originalSession.writeToFile(originalZipFile).getOrThrow()
        originalSession.release()

        val originalEntries = readZipEntries(originalZipFile)
        assertEquals(
            setOf("manifest.json", "theme.json", "assets/bg_1.webp"),
            originalEntries.keys,
        )
        assertArrayEquals(seaBytes, originalEntries.getValue("assets/bg_1.webp"))
        val origManifest = parseJsonObjectPreservingLongs(
            originalEntries.getValue("manifest.json").toString(StandardCharsets.UTF_8),
        )
        assertEquals("海边假日", origManifest["name"])
        assertEquals("原作者", origManifest["author"])
        assertEquals("原版简介", origManifest["description"])
        assertNull(origManifest["source"])
        val origThemeJson = parseJsonObjectPreservingLongs(
            originalEntries.getValue("theme.json").toString(StandardCharsets.UTF_8),
        )
        val origColor = origThemeJson["colorSource"] as Map<*, *>
        assertEquals("FIXED_SEED", origColor["kind"])
        assertEquals(0xFF1A73E8.toInt().toLong(), origColor["lightSeedColor"])
        val origDetailBg = (origThemeJson["detail"] as Map<*, *>)["backgrounds"] as Map<*, *>
        assertEquals("IMAGE", (origDetailBg["light"] as Map<*, *>)["kind"])
        assertEquals("bg_1", (origDetailBg["light"] as Map<*, *>)["assetId"])
        assertEquals("IMAGE", (origDetailBg["dark"] as Map<*, *>)["kind"])
        assertEquals("bg_1", (origDetailBg["dark"] as Map<*, *>)["assetId"])

        // 导出我的版本（仅改日间）：含 cat 与 sea，保留原作来源，使用新名称与署名。
        val partialSession = repository.prepareExport(
            ThemePackageExportRequest.Personal(
                themeId = "theme_partial",
                name = "猫咪与海",
                author = "我",
                description = "日间换成猫",
            ),
        ).getOrThrow()
        assertEquals(2, partialSession.assetSummaries.size)
        val partialZipFile = File(scratchDir, "partial.pttheme")
        partialSession.writeToFile(partialZipFile).getOrThrow()
        partialSession.release()

        val partialEntries = readZipEntries(partialZipFile)
        assertEquals(
            setOf("manifest.json", "theme.json", "assets/bg_1.webp", "assets/bg_2.webp"),
            partialEntries.keys,
        )
        assertArrayEquals(catBytes, partialEntries.getValue("assets/bg_1.webp"))
        assertArrayEquals(seaBytes, partialEntries.getValue("assets/bg_2.webp"))
        val partialManifest = parseJsonObjectPreservingLongs(
            partialEntries.getValue("manifest.json").toString(StandardCharsets.UTF_8),
        )
        assertEquals("猫咪与海", partialManifest["name"])
        assertEquals("我", partialManifest["author"])
        assertEquals("日间换成猫", partialManifest["description"])
        assertEquals("海边假日 (原作者)", partialManifest["source"])
        val partialThemeJson = parseJsonObjectPreservingLongs(
            partialEntries.getValue("theme.json").toString(StandardCharsets.UTF_8),
        )
        val partialDetailBg = (partialThemeJson["detail"] as Map<*, *>)["backgrounds"] as Map<*, *>
        assertEquals("bg_1", (partialDetailBg["light"] as Map<*, *>)["assetId"])
        assertEquals("bg_2", (partialDetailBg["dark"] as Map<*, *>)["assetId"])

        // 导出我的版本（日夜都换 cat）：只含 cat，绝不含 sea 或 seedOnly。
        val bothSession = repository.prepareExport(
            ThemePackageExportRequest.Personal(
                themeId = "theme_both",
                name = "纯猫主题",
                author = "我",
            ),
        ).getOrThrow()
        assertEquals(1, bothSession.assetSummaries.size)
        val bothZipFile = File(scratchDir, "both.pttheme")
        bothSession.writeToFile(bothZipFile).getOrThrow()
        bothSession.release()

        val bothEntries = readZipEntries(bothZipFile)
        assertEquals(
            setOf("manifest.json", "theme.json", "assets/bg_1.webp"),
            bothEntries.keys,
        )
        assertArrayEquals(catBytes, bothEntries.getValue("assets/bg_1.webp"))
        val bothThemeJson = parseJsonObjectPreservingLongs(
            bothEntries.getValue("theme.json").toString(StandardCharsets.UTF_8),
        )
        val bothDetailBg = (bothThemeJson["detail"] as Map<*, *>)["backgrounds"] as Map<*, *>
        assertEquals("bg_1", (bothDetailBg["light"] as Map<*, *>)["assetId"])
        assertEquals("bg_1", (bothDetailBg["dark"] as Map<*, *>)["assetId"])
        assertEquals(libraryBeforeExports, libraryRepository.library.value)
    }

    // 2. 日夜共图导出收起隐藏私人槽位，保留 INHERIT 与 NONE 语义。
    @Test
    fun sharedModeHidesInactivePrivateImageOnExport() = runBlocking {
        val publicBytes = createCleanStaticWebp(300, 400, "public")
        val privateBytes = createCleanStaticWebp(300, 400, "private_hidden")
        val publicRef = writeFormalAsset("local_public", publicBytes)
        val privateRef = writeFormalAsset("local_private", privateBytes)

        val theme = InstalledTheme(
            id = "theme_shared",
            displayName = "共图主题",
            originalDisplayName = "共图主题",
            installedAt = 1000L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds.none(),
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.none(),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(publicRef),
                        dark = ThemeBackground.image(privateRef),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
            overrides = ThemeOverrides(),
        )
        seedLibrary(
            ThemeLibrary(
                activeThemeId = "theme_shared",
                installedThemes = listOf(InstalledTheme.builtin(), theme),
            ).normalized(),
        )

        val session = repository.prepareExport(ThemePackageExportRequest.Original("theme_shared")).getOrThrow()
        assertEquals(1, session.assetSummaries.size)
        assertEquals(
            setOf(ThemePackageAssetSlot.DETAIL_LIGHT, ThemePackageAssetSlot.DETAIL_DARK),
            session.assetSummaries.single().slots,
        )
        val outFile = File(scratchDir, "shared.pttheme")
        session.writeToFile(outFile).getOrThrow()
        session.release()

        val entries = readZipEntries(outFile)
        assertEquals(setOf("manifest.json", "theme.json", "assets/bg_1.webp"), entries.keys)
        assertArrayEquals(publicBytes, entries.getValue("assets/bg_1.webp"))

        val themeJson = parseJsonObjectPreservingLongs(
            entries.getValue("theme.json").toString(StandardCharsets.UTF_8),
        )
        val listBg = ((themeJson["list"] as Map<*, *>)["backgrounds"] as Map<*, *>)
        assertEquals("INHERIT", (listBg["light"] as Map<*, *>)["kind"])
        assertEquals("NONE", (listBg["dark"] as Map<*, *>)["kind"])

        val detailBg = ((themeJson["detail"] as Map<*, *>)["backgrounds"] as Map<*, *>)
        assertEquals(true, detailBg["useSameBackgroundImage"])
        assertEquals("LIGHT", detailBg["sharedBackgroundImageMode"])
        assertEquals("IMAGE", (detailBg["light"] as Map<*, *>)["kind"])
        assertEquals("bg_1", (detailBg["light"] as Map<*, *>)["assetId"])
        assertEquals("IMAGE", (detailBg["dark"] as Map<*, *>)["kind"])
        assertEquals("bg_1", (detailBg["dark"] as Map<*, *>)["assetId"])
    }

    // 3. 导出包绝不泄露本地 ID、别名、个人改动、阅读偏好或绝对路径，且自写产物可通过自身 inspect 复验。
    @Test
    fun exportedPackageNeverLeaksPrivateFieldsOrMetadata() = runBlocking {
        val bgBytes = createCleanStaticWebp(320, 320, "global_bg")
        val bgRef = writeFormalAsset("local_secret_asset_77", bgBytes)
        val theme = InstalledTheme(
            id = "custom_local_999",
            displayName = "私人本地别名",
            originalDisplayName = "公开主题名",
            publicInfo = ThemePublicInfo(author = "公开作者", description = "公开说明"),
            source = ThemeSource.IMPORTED,
            installedAt = 123456L,
            revision = 9L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 1,
                    useSameSeed = true,
                    lightSeedColor = 0xFF336699.toInt(),
                ),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(bgRef),
                    dark = ThemeBackground.none(),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(
                            ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFABCDEF"),
                        ),
                    ),
                ),
            ),
        )
        seedLibrary(
            ThemeLibrary(
                activeThemeId = "custom_local_999",
                appearanceMode = ThemeModePreference.DARK,
                readingPreferences = ReadingPreferences(
                    showSimInfo = false,
                    inputPlaceholder = "私人输入提示语",
                    textScale = 1.65f,
                ),
                installedThemes = listOf(InstalledTheme.builtin(), theme),
            ).normalized(),
        )

        val previewBytes = createCleanStaticWebp(256, 256, "synth_preview")
        val exportSession = repository.prepareExport(
            request = ThemePackageExportRequest.Original("custom_local_999"),
            previewImageBytes = previewBytes,
        ).getOrThrow()
        val exportedFile = File(scratchDir, "clean_export.pttheme")
        exportSession.writeToFile(exportedFile).getOrThrow()
        exportSession.release()

        val entries = readZipEntries(exportedFile)
        assertEquals(
            setOf("manifest.json", "theme.json", "assets/bg_1.webp", "preview.webp"),
            entries.keys,
        )
        assertArrayEquals(bgBytes, entries.getValue("assets/bg_1.webp"))
        assertArrayEquals(previewBytes, entries.getValue("preview.webp"))
        val manifestText = entries.getValue("manifest.json").toString(StandardCharsets.UTF_8)
        val themeText = entries.getValue("theme.json").toString(StandardCharsets.UTF_8)
        val manifestMap = parseJsonObjectPreservingLongs(manifestText)
        assertEquals(
            setOf("format", "packageVersion", "name", "author", "description", "entries"),
            manifestMap.keys,
        )
        assertEquals("pixeltext-theme", manifestMap["format"])
        assertEquals(1L, manifestMap["packageVersion"])
        assertEquals("公开主题名", manifestMap["name"])
        assertEquals("公开作者", manifestMap["author"])
        assertEquals("公开说明", manifestMap["description"])
        val manifestEntries = manifestMap["entries"] as List<*>
        manifestEntries.forEach { item ->
            val map = item as Map<*, *>
            assertEquals(setOf("path", "size", "sha256"), map.keys)
        }
        val themeMap = parseJsonObjectPreservingLongs(themeText)
        assertEquals(
            setOf("themeVersion", "colorSource", "globalBackground", "list", "detail"),
            themeMap.keys,
        )
        val colorMap = themeMap["colorSource"] as Map<*, *>
        assertEquals(
            setOf("kind", "paletteVersion", "useSameSeed", "lightSeedColor"),
            colorMap.keys,
        )
        val globalBgMap = themeMap["globalBackground"] as Map<*, *>
        assertEquals(
            setOf("light", "dark", "useSameBackgroundImage", "sharedBackgroundImageMode"),
            globalBgMap.keys,
        )
        assertEquals(setOf("kind", "assetId"), (globalBgMap["light"] as Map<*, *>).keys)
        assertEquals(setOf("kind"), (globalBgMap["dark"] as Map<*, *>).keys)
        val combined = "$manifestText\n$themeText"

        listOf(
            "readingPreferences",
            "inputPlaceholder",
            "textScale",
            "showSimInfo",
            "私人输入提示语",
            "custom_local_999",
            "local_secret_asset_77",
            "私人本地别名",
            "overrides",
            "appearanceMode",
            "revision",
            "installedAt",
            "#FFABCDEF",
            indexDir.absolutePath,
            assetsDir.absolutePath,
        ).forEach { forbidden ->
            assertFalse("exported json leaked forbidden token=$forbidden", combined.contains(forbidden))
        }

        // 个人版导出白名单亦不得含私密字段或未启用个人阅读偏好
        val personalExport = repository.prepareExport(
            ThemePackageExportRequest.Personal("custom_local_999", name = "公开个人版", author = "二创作者"),
        ).getOrThrow()
        val personalZip = File(scratchDir, "clean_personal_export.pttheme")
        personalExport.writeToFile(personalZip).getOrThrow()
        personalExport.release()
        val personalEntries = readZipEntries(personalZip)
        assertEquals(setOf("manifest.json", "theme.json", "assets/bg_1.webp"), personalEntries.keys)
        assertArrayEquals(bgBytes, personalEntries.getValue("assets/bg_1.webp"))
        val personalManifestText = personalEntries.getValue("manifest.json").toString(StandardCharsets.UTF_8)
        val personalThemeText = personalEntries.getValue("theme.json").toString(StandardCharsets.UTF_8)
        val personalManifestMap = parseJsonObjectPreservingLongs(personalManifestText)
        assertEquals(
            setOf("format", "packageVersion", "name", "author", "source", "entries"),
            personalManifestMap.keys,
        )
        assertEquals("公开个人版", personalManifestMap["name"])
        assertEquals("二创作者", personalManifestMap["author"])
        assertEquals("公开主题名 (公开作者)", personalManifestMap["source"])
        val personalThemeMap = parseJsonObjectPreservingLongs(personalThemeText)
        assertEquals(1L, personalThemeMap["themeVersion"])
        val personalColor = personalThemeMap["colorSource"] as Map<*, *>
        assertEquals("FIXED_SEED", personalColor["kind"])
        assertEquals(1L, personalColor["paletteVersion"])
        assertEquals(0xFF336699.toInt().toLong(), personalColor["lightSeedColor"])
        val personalDetailLight = (personalThemeMap["detail"] as Map<*, *>)["light"] as Map<*, *>
        val sentBubble = personalDetailLight["sentBubbleColor"] as Map<*, *>
        assertEquals("CUSTOM_ARGB", sentBubble["type"])
        assertEquals("#FFABCDEF", sentBubble["value"])
        val personalCombined = "$personalManifestText\n$personalThemeText"
        listOf(
            "readingPreferences",
            "inputPlaceholder",
            "textScale",
            "showSimInfo",
            "私人输入提示语",
            "custom_local_999",
            "local_secret_asset_77",
            "私人本地别名",
            "overrides",
            "appearanceMode",
            "revision",
            "installedAt",
            indexDir.absolutePath,
            assetsDir.absolutePath,
        ).forEach { forbidden ->
            assertFalse("personal exported json leaked forbidden token=$forbidden", personalCombined.contains(forbidden))
        }

        // 自身导出产物必须能通过自身 inspect 预检。
        val importSession = repository.prepareImport(exportedFile).getOrThrow()
        try {
            assertEquals("公开主题名", importSession.metadata.name)
            assertEquals(1, importSession.assetSummaries.size)
            assertNotNull(importSession.duplicateMatch)
            assertEquals("custom_local_999", importSession.duplicateMatch?.themeId)
        } finally {
            importSession.release()
        }
    }

    // 4. 指纹识别与重复导入：忽略压缩时间、压缩方式、preview.webp、逻辑/本机 ID；切换保留定制，另存不覆盖，同名不同内容并存。
    @Test
    fun repackedSameOriginalDetectedAsInstalledIgnoringZipTimePreviewAndLocalId() = runBlocking {
        seedLibrary(ThemeLibrary())
        val seaBytes = createCleanStaticWebp(480, 640, "sea_orig")
        val customBgBytes = createCleanStaticWebp(480, 640, "user_custom")
        val previewA = createCleanStaticWebp(200, 200, "preview_a")
        val previewB = createCleanStaticWebp(240, 240, "preview_b")
        val themeJsonA = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "FIXED_SEED", "paletteVersion": 1, "useSameSeed": true, "lightSeedColor": -1499549},
              "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_alpha"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": true}
            }
        """.trimIndent()
        val pkgA = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "海风",
            author = "林屿",
            description = "蓝调主题",
            themeJson = themeJsonA,
            assets = mapOf("bg_alpha" to seaBytes),
            previewBytes = previewA,
            zipTimeMillis = 1_600_000_000_000L,
            compressionLevel = Deflater.BEST_COMPRESSION,
        )

        val firstSession = repository.prepareImport(pkgA).getOrThrow()
        assertNull(firstSession.duplicateMatch)
        assertEquals("海风", firstSession.suggestedDisplayName)
        val firstInstall = repository.install(
            session = firstSession,
            mode = ThemePackageInstallMode.INSTALL_AND_ACTIVATE,
        )
        assertTrue(firstInstall is ThemePackageImportCommitResult.Installed)
        val installedId = (firstInstall as ThemePackageImportCommitResult.Installed).themeId
        assertTrue(firstSession.isReleased)
        assertEquals(installedId, libraryRepository.library.value.activeThemeId)
        assertEquals(
            0xFFE91E63.toInt().let { -1499549 },
            libraryRepository.library.value.activeTheme().effectiveVisuals().colorSource.lightSeedColor,
        )
        // 验证仅安装（不激活）保持 builtin 激活并在重开后仍可读取
        val installOnlyPkg = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "只装不激活",
            themeJson = minimalColorOnlyThemeJson(),
            assets = emptyMap(),
        )
        val installOnlySession = repository.prepareImport(installOnlyPkg).getOrThrow()
        val installOnlyResult = repository.install(installOnlySession, mode = ThemePackageInstallMode.INSTALL_ONLY)
        assertTrue(installOnlyResult is ThemePackageImportCommitResult.Installed)
        val installOnlyId = (installOnlyResult as ThemePackageImportCommitResult.Installed).themeId
        assertEquals(installedId, libraryRepository.library.value.activeThemeId)
        val reopenedAfterInstall = ThemeLibraryStorage(indexDir, createThemeMoshi(), null).load()
        assertTrue(reopenedAfterInstall is ThemeStorageLoadResult.Success)
        val reopenedLib = (reopenedAfterInstall as ThemeStorageLoadResult.Success).library
        assertEquals(installedId, reopenedLib.activeThemeId)
        assertNotNull(reopenedLib.findTheme(installOnlyId))

        // 本地重命名并添加个人修改、阅读偏好与暗黑模式。
        val userRef = writeFormalAsset("local_user_custom", customBgBytes)
        libraryRepository.update { lib ->
            lib.copy(
                appearanceMode = ThemeModePreference.DARK,
                readingPreferences = ReadingPreferences(false, "别改", 1.3f),
            ).renameTheme(installedId, "海风-我的修改").updateThemeOverrides(installedId) {
                ThemeOverrides(
                    detail = ConversationDetailOverrides(
                        light = ConversationDetailAppearanceOverrides(
                            background = ThemeBackground.image(userRef),
                            sentBubbleColor = ThemeColorSelection.custom(
                                ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF112233"),
                            ),
                        ),
                    ),
                )
            }
        }.getOrThrow()
        val revisionBeforeReimport = libraryRepository.library.value.findTheme(installedId)!!.revision

        // 重新打包：改时间戳、STORED、改 preview.webp、改逻辑资产名与 JSON 键顺序。
        val themeJsonRepacked = """
            {
              "detail": {"tintFromBackgroundImage": true, "backgrounds": {"sharedBackgroundImageMode": "LIGHT", "useSameBackgroundImage": false, "dark": {"kind": "INHERIT"}, "light": {"assetId": "ocean_99", "kind": "IMAGE"}}, "dark": {}, "light": {}},
              "list": {"backgrounds": {"sharedBackgroundImageMode": "LIGHT", "useSameBackgroundImage": false, "dark": {"kind": "INHERIT"}, "light": {"kind": "INHERIT"}}, "dark": {"rowBackgroundOpacity": 0.86}, "light": {"rowBackgroundOpacity": 0.86}},
              "globalBackground": {"sharedBackgroundImageMode": "LIGHT", "useSameBackgroundImage": false, "dark": {"kind": "NONE"}, "light": {"kind": "NONE"}},
              "colorSource": {"lightSeedColor": -1499549, "useSameSeed": true, "paletteVersion": 1, "kind": "FIXED_SEED"},
              "themeVersion": 1
            }
        """.trimIndent()
        val pkgRepacked = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "海风",
            author = "林屿",
            description = "蓝调主题",
            themeJson = themeJsonRepacked,
            assets = mapOf("ocean_99" to seaBytes),
            previewBytes = previewB,
            zipTimeMillis = 1_750_000_000_000L,
            zipMethod = ZipEntry.STORED,
        )

        // 先切到 builtin，再预检重打包，确认识别为已安装并可切换回去且保留定制。
        libraryRepository.update { it.withActiveTheme(BUILTIN_THEME_ID) }.getOrThrow()
        val duplicateSession = repository.prepareImport(pkgRepacked).getOrThrow()
        assertEquals(firstSession.fingerprint, duplicateSession.fingerprint)
        val match = duplicateSession.duplicateMatch
        assertNotNull(match)
        assertEquals(installedId, match?.themeId)
        assertEquals("海风-我的修改", match?.displayName)
        assertEquals(true, match?.hasVisualOverrides)

        val switched = repository.switchToExisting(duplicateSession)
        assertTrue(switched is ThemePackageImportCommitResult.SwitchedExisting)
        assertTrue(duplicateSession.isReleased)
        val afterSwitch = libraryRepository.library.value
        assertEquals(installedId, afterSwitch.activeThemeId)
        val switchedTheme = afterSwitch.findTheme(installedId)!!
        assertEquals(revisionBeforeReimport, switchedTheme.revision)
        assertEquals(userRef, switchedTheme.effectiveVisuals().detail.backgrounds.light.image)
        assertArrayEquals(customBgBytes, File(assetsDir, "${userRef.assetId}.webp").readBytes())
        assertEquals(
            ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF112233"),
            switchedTheme.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(ThemeModePreference.DARK, afterSwitch.appearanceMode)
        assertEquals(ReadingPreferences(false, "别改", 1.3f), afterSwitch.readingPreferences)
        val reopenedAfterSwitch = ThemeLibraryStorage(indexDir, createThemeMoshi(), null).load()
        assertTrue(reopenedAfterSwitch is ThemeStorageLoadResult.Success)
        assertEquals(installedId, (reopenedAfterSwitch as ThemeStorageLoadResult.Success).library.activeThemeId)

        // 显式另存为副本：分配新 ID 与新资产 ID，不覆盖原项。
        val copySession = repository.prepareImport(pkgRepacked).getOrThrow()
        assertEquals("海风", copySession.suggestedDisplayName) // 因原项改名为 "海风-我的修改"，若无同名则可直接用 "海风"；也测试显式指定名称
        val copyResult = repository.install(
            session = copySession,
            displayName = "海风 (2)",
            mode = ThemePackageInstallMode.INSTALL_ONLY,
            allowDuplicateCopy = true,
        )
        assertTrue(copyResult is ThemePackageImportCommitResult.Installed)
        val copyId = (copyResult as ThemePackageImportCommitResult.Installed).themeId
        assertNotEquals(installedId, copyId)
        assertEquals(installedId, libraryRepository.library.value.activeThemeId)
        assertEquals(ThemeModePreference.DARK, libraryRepository.library.value.appearanceMode)
        assertEquals(ReadingPreferences(false, "别改", 1.3f), libraryRepository.library.value.readingPreferences)
        assertFalse(libraryRepository.library.value.findTheme(copyId)!!.hasVisualOverrides)
        val origAssetId = libraryRepository.library.value.findTheme(installedId)!!.original.detail.backgrounds.light.image!!.assetId
        val copyAssetId = libraryRepository.library.value.findTheme(copyId)!!.original.detail.backgrounds.light.image!!.assetId
        assertNotEquals(origAssetId, copyAssetId)

        // 同名不同内容并存，建议序号。
        val differentThemeJson = themeJsonA.replace("-1499549", "-1234567")
        val sameNameDiffContent = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "海风 (2)",
            author = "林屿",
            description = "蓝调主题",
            themeJson = differentThemeJson,
            assets = mapOf("bg_alpha" to seaBytes),
        )
        val diffSession = repository.prepareImport(sameNameDiffContent).getOrThrow()
        assertNull(diffSession.duplicateMatch)
        assertEquals("海风 (2) (2)", diffSession.suggestedDisplayName)
        val diffInstall = repository.install(diffSession, mode = ThemePackageInstallMode.INSTALL_ONLY)
        assertTrue(diffInstall is ThemePackageImportCommitResult.Installed)
        assertEquals(5, libraryRepository.library.value.installedThemes.size)
    }

    // 5. 容器与路径攻击：路径穿越、绝对路径、反斜杠、目录项、软链、非白名单、嵌套包、重复文件名、加密 ZIP 与截断 ZIP。
    @Test
    fun rejectsPathTraversalSymlinkExtraEntriesDuplicatesAndEncryptedZips() = runBlocking {
        seedLibrary(ThemeLibrary())
        val validThemeJson = minimalColorOnlyThemeJson()
        val validThemeBytes = validThemeJson.toByteArray(StandardCharsets.UTF_8)
        val validManifest = buildManifestJson(
            name = "正常",
            entries = mapOf("theme.json" to validThemeBytes),
        ).toByteArray(StandardCharsets.UTF_8)

        fun assertRejected(
            label: String,
            expected: ThemePackageFailureReason,
            zipFile: File,
        ) {
            val result = runBlocking { repository.prepareImport(zipFile) }
            assertPackageFailure(expected, result)
            assertEquals("failed import $label must not modify library", 1, libraryRepository.library.value.installedThemes.size)
            assertTrue("workDir must be empty after failed $label", packageWorkDir.listFiles().orEmpty().isEmpty())
        }

        // 路径穿越 ../evil.webp
        val traversalZip = File(scratchDir, "traversal.pttheme")
        writeRawZip(
            traversalZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("../evil.webp", createCleanStaticWebp(64, 64)),
            ),
        )
        assertRejected("traversal", ThemePackageFailureReason.DISALLOWED_ENTRY_PATH, traversalZip)

        // 绝对路径 /etc/passwd
        val absZip = File(scratchDir, "abs.pttheme")
        writeRawZip(
            absZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("/etc/passwd", "x".toByteArray()),
            ),
        )
        assertRejected("absolute", ThemePackageFailureReason.DISALLOWED_ENTRY_PATH, absZip)

        // 反斜杠 assets\a.webp
        val backslashZip = File(scratchDir, "backslash.pttheme")
        writeRawZip(
            backslashZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("assets\\a.webp", createCleanStaticWebp(64, 64)),
            ),
        )
        assertRejected("backslash", ThemePackageFailureReason.DISALLOWED_ENTRY_PATH, backslashZip)

        // 目录项 assets/
        val dirZip = File(scratchDir, "dir.pttheme")
        writeRawZip(
            dirZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("assets/", null),
            ),
        )
        assertRejected("directory", ThemePackageFailureReason.DISALLOWED_ENTRY_PATH, dirZip)

        // 符号链接条目
        val symlinkZip = File(scratchDir, "symlink.pttheme")
        writeSymlinkZip(
            symlinkZip,
            listOf(
                "manifest.json" to validManifest,
                "theme.json" to validThemeBytes,
                "assets/a.webp" to createCleanStaticWebp(64, 64),
            ),
            symlinkIndex = 2,
        )
        assertRejected("symlink", ThemePackageFailureReason.DISALLOWED_ENTRY_PATH, symlinkZip)

        // 非白名单文件 extra.txt & 嵌套 nested.pttheme
        val extraZip = File(scratchDir, "extra.pttheme")
        writeRawZip(
            extraZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("extra.txt", "hi".toByteArray()),
            ),
        )
        assertRejected("extra.txt", ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY, extraZip)

        val nestedZip = File(scratchDir, "nested.pttheme")
        writeRawZip(
            nestedZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", validManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ThemePackageTestSupport.RawZipEntry("nested.pttheme", "PK".toByteArray()),
            ),
        )
        assertRejected("nested", ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY, nestedZip)

        // 重复 ZIP 文件名
        val dupZip = File(scratchDir, "dup.pttheme")
        writeDuplicateEntryZip(
            dupZip,
            listOf(
                "manifest.json" to validManifest,
                "theme.json" to validThemeBytes,
                "theme.json" to validThemeBytes,
            ),
        )
        assertRejected("dup entry", ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY, dupZip)

        // 加密 ZIP（Standard 与 AES-256 都必须拒绝）
        val zipCrypto = File(scratchDir, "zipcrypto.pttheme")
        writeEncryptedZip(zipCrypto, listOf("manifest.json" to validManifest, "theme.json" to validThemeBytes), aes = false)
        assertRejected("zipcrypto", ThemePackageFailureReason.ENCRYPTED_ARCHIVE_NOT_SUPPORTED, zipCrypto)

        val aesZip = File(scratchDir, "aes.pttheme")
        writeEncryptedZip(aesZip, listOf("manifest.json" to validManifest, "theme.json" to validThemeBytes), aes = true)
        assertRejected("aes", ThemePackageFailureReason.ENCRYPTED_ARCHIVE_NOT_SUPPORTED, aesZip)

        // 截断 ZIP
        val normalPkg = buildValidPackageBytes(scratchDir, name = "正常", themeJson = validThemeJson, assets = emptyMap())
        val truncatedZip = File(scratchDir, "truncated.pttheme")
        val fullBytes = normalPkg.readBytes()
        truncatedZip.writeBytes(fullBytes.copyOf(fullBytes.size / 2))
        assertRejected("truncated", ThemePackageFailureReason.CORRUPT_ARCHIVE, truncatedZip)
    }

    // 6. JSON 与结构校验：重复键、未知版本、空名、码点上限成对边界、控制字符、孤立代理、名称含 ../ 不用于路径。
    @Test
    fun rejectsDuplicateJsonKeysBadSchemaUnsupportedVersionsAndInvalidPublicText() = runBlocking {
        seedLibrary(ThemeLibrary())
        val validThemeJson = minimalColorOnlyThemeJson()
        val validThemeBytes = validThemeJson.toByteArray(StandardCharsets.UTF_8)

        fun packageWithManifest(rawManifest: String): File {
            val out = File(scratchDir, "m_${System.nanoTime()}.pttheme")
            writeRawZip(
                out,
                listOf(
                    ThemePackageTestSupport.RawZipEntry("manifest.json", rawManifest.toByteArray(StandardCharsets.UTF_8)),
                    ThemePackageTestSupport.RawZipEntry("theme.json", validThemeBytes),
                ),
            )
            return out
        }

        // manifest 重复 JSON 键
        val sha = sha256(validThemeBytes)
        val dupManifest = """
            {"format":"pixeltext-theme","packageVersion":1,"name":"A","name":"B","entries":[{"path":"theme.json","size":${validThemeBytes.size},"sha256":"$sha"}]}
        """.trimIndent()
        assertPackageFailure(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, repository.prepareImport(packageWithManifest(dupManifest)))

        // theme.json 重复 JSON 键
        val dupThemeJson = """
            {"themeVersion":1,"themeVersion":1,"colorSource":{"kind":"SYSTEM_DYNAMIC","paletteVersion":1,"useSameSeed":true},"globalBackground":{"light":{"kind":"NONE"},"dark":{"kind":"NONE"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"},"list":{"light":{"rowBackgroundOpacity":0.86},"dark":{"rowBackgroundOpacity":0.86},"backgrounds":{"light":{"kind":"INHERIT"},"dark":{"kind":"INHERIT"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"}},"detail":{"light":{},"dark":{},"backgrounds":{"light":{"kind":"INHERIT"},"dark":{"kind":"INHERIT"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"},"tintFromBackgroundImage":false}}
        """.trimIndent()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = dupThemeJson, assets = emptyMap())),
        )

        // 未知 format 与不支持版本
        val badFormat = buildManifestJson(name = "A", format = "other", entries = mapOf("theme.json" to validThemeBytes))
        assertPackageFailure(ThemePackageFailureReason.UNSUPPORTED_VERSION, repository.prepareImport(packageWithManifest(badFormat)))

        val badVer2 = buildManifestJson(name = "A", packageVersion = 2, entries = mapOf("theme.json" to validThemeBytes))
        assertPackageFailure(ThemePackageFailureReason.UNSUPPORTED_VERSION, repository.prepareImport(packageWithManifest(badVer2)))

        val badVerFloat = buildManifestJson(name = "A", packageVersion = 1.0, entries = mapOf("theme.json" to validThemeBytes))
        assertPackageFailure(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, repository.prepareImport(packageWithManifest(badVerFloat)))

        val badThemeVer = validThemeJson.replace("\"themeVersion\": 1", "\"themeVersion\": 99")
        assertPackageFailure(
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = badThemeVer, assets = emptyMap())),
        )

        // 配色算法版本严格校验：999 -> UNSUPPORTED_VERSION，0 -> INVALID_SCHEMA_OR_JSON
        val badPalette999 = validThemeJson.replace("\"paletteVersion\": 1", "\"paletteVersion\": 999")
        assertPackageFailure(
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = badPalette999, assets = emptyMap())),
        )
        val badPalette0 = validThemeJson.replace("\"paletteVersion\": 1", "\"paletteVersion\": 0")
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = badPalette0, assets = emptyMap())),
        )

        // manifest 非字符串公开字段与 FIXED_SEED 缺种子均拒收
        val nonStringAuthorManifest = """{"format":"pixeltext-theme","packageVersion":1,"name":"A","author":123,"entries":[{"path":"theme.json","size":${validThemeBytes.size},"sha256":"$sha"}]}"""
        assertPackageFailure(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, repository.prepareImport(packageWithManifest(nonStringAuthorManifest)))
        val fixedSeedWithoutSeeds = validThemeJson
            .replace("\"lightSeedColor\": -1499549", "\"useSameSeed\": true")
            .replace("\"useSameSeed\": true, \"useSameSeed\": true", "\"useSameSeed\": true")
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = fixedSeedWithoutSeeds, assets = emptyMap())),
        )

        // 合法领域兼容性：SYSTEM_DYNAMIC 允许携带保留种子，FIXED_SEED + useSameSeed=true 允许仅设 darkSeedColor
        val systemWithRetainedSeed = validThemeJson.replace("\"kind\": \"FIXED_SEED\"", "\"kind\": \"SYSTEM_DYNAMIC\"")
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = systemWithRetainedSeed, assets = emptyMap())).getOrThrow().release()
        val darkOnlySeed = validThemeJson.replace("\"lightSeedColor\": -1499549", "\"darkSeedColor\": -1234567")
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = darkOnlySeed, assets = emptyMap())).getOrThrow().release()

        // 空名称
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "   ", themeJson = validThemeJson, assets = emptyMap())),
        )

        // Unicode 码点成对边界：64 emoji（128 chars, 64 code points）合法 vs 65 拒绝
        val ok64Emoji = "🎨".repeat(64)
        val bad65Emoji = "🎨".repeat(65)
        repository.prepareImport(buildValidPackageBytes(scratchDir, name = ok64Emoji, themeJson = validThemeJson, assets = emptyMap())).getOrThrow().release()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = bad65Emoji, themeJson = validThemeJson, assets = emptyMap())),
        )
        // author 64 vs 65
        repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", author = ok64Emoji, themeJson = validThemeJson, assets = emptyMap())).getOrThrow().release()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", author = bad65Emoji, themeJson = validThemeJson, assets = emptyMap())),
        )
        // description 500 vs 501
        repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", description = "文".repeat(500), themeJson = validThemeJson, assets = emptyMap())).getOrThrow().release()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", description = "文".repeat(501), themeJson = validThemeJson, assets = emptyMap())),
        )
        // source 256 vs 257
        repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", source = "源".repeat(256), themeJson = validThemeJson, assets = emptyMap())).getOrThrow().release()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "A", source = "源".repeat(257), themeJson = validThemeJson, assets = emptyMap())),
        )

        // 控制字符（\u0000, \u001F）与孤立代理
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "山茶\u0000", themeJson = validThemeJson, assets = emptyMap())),
        )
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            repository.prepareImport(buildValidPackageBytes(scratchDir, name = "山茶", author = "作者\u001F", themeJson = validThemeJson, assets = emptyMap())),
        )
        val loneSurrogateManifest = """{"format":"pixeltext-theme","packageVersion":1,"name":"坏\uD800名","entries":[{"path":"theme.json","size":${validThemeBytes.size},"sha256":"$sha"}]}"""
        assertPackageFailure(ThemePackageFailureReason.INVALID_PUBLIC_TEXT, repository.prepareImport(packageWithManifest(loneSurrogateManifest)))

        // 名称含 ../ 作为展示文本合法且不拼路径
        val dotDotSession = repository.prepareImport(
            buildValidPackageBytes(scratchDir, name = "../camellia", themeJson = validThemeJson, assets = emptyMap()),
        ).getOrThrow()
        assertEquals("../camellia", dotDotSession.metadata.name)
        dotDotSession.release()

        // globalBackground 使用 INHERIT 必须拒绝；opacity 越界拒绝；整数浮点拒绝
        val badGlobalInherit = validThemeJson.replace(
            "\"globalBackground\": {\"light\": {\"kind\": \"NONE\"}",
            "\"globalBackground\": {\"light\": {\"kind\": \"INHERIT\"}",
        )
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = badGlobalInherit, assets = emptyMap())),
        )
        val badOpacity = validThemeJson.replace("\"rowBackgroundOpacity\": 0.86", "\"rowBackgroundOpacity\": 1.2")
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = badOpacity, assets = emptyMap())),
        )
        val floatSeed = validThemeJson.replace("\"lightSeedColor\": -1499549", "\"lightSeedColor\": -1499549.5")
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = floatSeed, assets = emptyMap())),
        )
    }

    // 7. 完整性与引用集合攻击：缺图、多余图、清单漏列/多列/含自身、大小与 SHA-256 篡改。
    @Test
    fun rejectsMissingAssetExtraAssetManifestMismatchSelfEntryAndBadDigest() = runBlocking {
        seedLibrary(ThemeLibrary())
        val imgBytes = createCleanStaticWebp(128, 128, "img")
        val themeWithBg = themeJsonWithSingleDetailImage("bg_1")
        val themeNoBg = minimalColorOnlyThemeJson()

        // 缺图：theme.json 引用 bg_1，ZIP 无文件
        assertPackageFailure(
            ThemePackageFailureReason.MISSING_ASSET,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeWithBg, assets = emptyMap())),
        )

        // 多余未引用资产：ZIP 与 manifest 含 extra，theme.json 未引用
        assertPackageFailure(
            ThemePackageFailureReason.ENTRIES_MISMATCH,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeNoBg, assets = mapOf("extra" to imgBytes))),
        )

        // manifest 漏列文件
        val themeBytes = themeWithBg.toByteArray(StandardCharsets.UTF_8)
        val missingFromManifest = buildManifestJson(name = "缺", entries = mapOf("theme.json" to themeBytes)).toByteArray(StandardCharsets.UTF_8)
        val zipOmit = File(scratchDir, "omit.pttheme")
        writeRawZip(
            zipOmit,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", missingFromManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", themeBytes),
                ThemePackageTestSupport.RawZipEntry("assets/bg_1.webp", imgBytes),
            ),
        )
        assertPackageFailure(ThemePackageFailureReason.ENTRIES_MISMATCH, repository.prepareImport(zipOmit))

        // manifest 包含自身
        val selfEntryManifest = buildManifestJson(
            name = "含自身",
            entries = mapOf("theme.json" to themeBytes),
            extraRawEntries = listOf("""{"path":"manifest.json","size":10,"sha256":"${"0".repeat(64)}"}"""),
        ).toByteArray(StandardCharsets.UTF_8)
        val zipSelf = File(scratchDir, "self.pttheme")
        writeRawZip(
            zipSelf,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", selfEntryManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", themeBytes),
            ),
        )
        assertPackageFailure(ThemePackageFailureReason.ENTRIES_MISMATCH, repository.prepareImport(zipSelf))

        // 长度不匹配
        val sizeMismatchManifest = buildManifestJson(
            name = "大小错",
            entries = mapOf("theme.json" to themeBytes, "assets/bg_1.webp" to imgBytes),
            sizeOverrides = mapOf("assets/bg_1.webp" to imgBytes.size.toLong() + 1L),
        ).toByteArray(StandardCharsets.UTF_8)
        val zipBadSize = File(scratchDir, "bad_size.pttheme")
        writeRawZip(
            zipBadSize,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", sizeMismatchManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", themeBytes),
                ThemePackageTestSupport.RawZipEntry("assets/bg_1.webp", imgBytes),
            ),
        )
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, repository.prepareImport(zipBadSize))

        // SHA-256 篡改 1 字节
        val realSha = sha256(imgBytes)
        val tamperedSha = (if (realSha.startsWith("0")) "1" else "0") + realSha.drop(1)
        val badShaManifest = buildManifestJson(
            name = "摘要错",
            entries = mapOf("theme.json" to themeBytes, "assets/bg_1.webp" to imgBytes),
            shaOverrides = mapOf("assets/bg_1.webp" to tamperedSha),
        ).toByteArray(StandardCharsets.UTF_8)
        val zipBadSha = File(scratchDir, "bad_sha.pttheme")
        writeRawZip(
            zipBadSha,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", badShaManifest),
                ThemePackageTestSupport.RawZipEntry("theme.json", themeBytes),
                ThemePackageTestSupport.RawZipEntry("assets/bg_1.webp", imgBytes),
            ),
        )
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, repository.prepareImport(zipBadSha))
    }

    // 8. 精确限额成对边界（64 MiB 流/解压总量、256 KiB JSON、8/9 张容器层、16 MiB & 2160px 背景图、1 MiB & 1024px 预览图、ZIP 炸弹）。
    @Test
    fun enforcesExactLimitsIncludingZipBombsAndContainerAssetCap() = runBlocking {
        seedLibrary(ThemeLibrary())
        val baseThemeJson = minimalColorOnlyThemeJson()

        // 8 vs 9 背景图在生产容器校验层验证
        val eightAssets = (1..8).map { "assets/bg_$it.webp" }
        val nineAssets = (1..9).map { "assets/bg_$it.webp" }
        codec.validateContainerEntries(listOf("manifest.json", "theme.json") + eightAssets)
        val overCountResult = runCatching {
            codec.validateContainerEntries(listOf("manifest.json", "theme.json") + nineAssets)
        }
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, overCountResult)

        // JSON 256 KiB 精确边界（theme.json 与 manifest.json）
        val maxJson = 256 * 1024
        val paddedThemeOk = baseThemeJson + " ".repeat(maxJson - baseThemeJson.toByteArray(StandardCharsets.UTF_8).size)
        assertEquals(maxJson, paddedThemeOk.toByteArray(StandardCharsets.UTF_8).size)
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = paddedThemeOk, assets = emptyMap())).getOrThrow().release()

        val paddedThemeOver = "$paddedThemeOk "
        assertPackageFailure(
            ThemePackageFailureReason.LIMIT_EXCEEDED,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = paddedThemeOver, assets = emptyMap())),
        )

        // 伪造 header uncompressedSize=64 但实际解压流 256 KiB + 1 的 JSON ZIP 炸弹
        val jsonBombZip = File(scratchDir, "json_bomb.pttheme")
        val jsonBombManifest = buildManifestJson(
            name = "Bomb",
            entries = emptyMap(),
            extraRawEntries = listOf("""{"path":"theme.json","size":${maxJson + 1},"sha256":"${"c".repeat(64)}"}"""),
        ).toByteArray(StandardCharsets.UTF_8)
        writeSpoofedSizeBombZip(
            target = jsonBombZip,
            entriesBeforeBomb = listOf("manifest.json" to jsonBombManifest),
            bombEntryName = "theme.json",
            spoofedDeclaredSize = 64,
            actualZeroBytesCount = maxJson + 1,
        )
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, repository.prepareImport(jsonBombZip))

        // manifest.json 256 KiB 精确合法 vs 256 KiB + 1 拒绝
        val baseManifestStr = buildManifestJson(
            name = "M256",
            entries = mapOf("theme.json" to baseThemeJson.toByteArray(StandardCharsets.UTF_8)),
        )
        val manifestOkBytes = (baseManifestStr + " ".repeat(maxJson - baseManifestStr.toByteArray(StandardCharsets.UTF_8).size))
            .toByteArray(StandardCharsets.UTF_8)
        assertEquals(maxJson, manifestOkBytes.size)
        val manifestOkZip = File(scratchDir, "manifest_256k_ok.pttheme")
        writeRawZip(
            manifestOkZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", manifestOkBytes),
                ThemePackageTestSupport.RawZipEntry("theme.json", baseThemeJson.toByteArray(StandardCharsets.UTF_8)),
            ),
        )
        repository.prepareImport(manifestOkZip).getOrThrow().release()

        val manifestOverZip = File(scratchDir, "manifest_256k_over.pttheme")
        writeRawZip(
            manifestOverZip,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", manifestOkBytes + byteArrayOf(' '.code.toByte())),
                ThemePackageTestSupport.RawZipEntry("theme.json", baseThemeJson.toByteArray(StandardCharsets.UTF_8)),
            ),
        )
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, repository.prepareImport(manifestOverZip))

        // 预览图 1024px 合法 vs 1025px 拒绝；1 MiB 合法 vs 1 MiB + 1 拒绝
        val preview1024 = createCleanStaticWebp(1024, 600, "p1024")
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = baseThemeJson, assets = emptyMap(), previewBytes = preview1024)).getOrThrow().release()

        val preview1025 = createCleanStaticWebp(1025, 600, "p1025")
        assertPackageFailure(
            ThemePackageFailureReason.LIMIT_EXCEEDED,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = baseThemeJson, assets = emptyMap(), previewBytes = preview1025)),
        )

        val preview1M = createCleanStaticWebp(512, 512, "p1m", targetSizeBytes = 1024 * 1024)
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = baseThemeJson, assets = emptyMap(), previewBytes = preview1M)).getOrThrow().release()

        val previewBomb = File(scratchDir, "preview_bomb.pttheme")
        val smallThemeBytes = baseThemeJson.toByteArray(StandardCharsets.UTF_8)
        val previewBombManifest = buildManifestJson(
            name = "PBomb",
            entries = mapOf("theme.json" to smallThemeBytes),
            extraRawEntries = listOf("""{"path":"preview.webp","size":${1024 * 1024 + 1},"sha256":"${"a".repeat(64)}"}"""),
        ).toByteArray(StandardCharsets.UTF_8)
        writeSpoofedSizeBombZip(
            target = previewBomb,
            entriesBeforeBomb = listOf("manifest.json" to previewBombManifest, "theme.json" to smallThemeBytes),
            bombEntryName = "preview.webp",
            spoofedDeclaredSize = 100,
            actualZeroBytesCount = 1024 * 1024 + 1,
        )
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, repository.prepareImport(previewBomb))

        // 背景图 2160px 合法 vs 2161px 拒绝
        val themeBgJson = themeJsonWithSingleDetailImage("bg_1")
        val bg2160 = createCleanStaticWebp(2160, 1080, "bg2160")
        repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeBgJson, assets = mapOf("bg_1" to bg2160))).getOrThrow().release()

        val bg2161 = createCleanStaticWebp(1080, 2161, "bg2161")
        assertPackageFailure(
            ThemePackageFailureReason.LIMIT_EXCEEDED,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeBgJson, assets = mapOf("bg_1" to bg2161))),
        )

        // 背景图 16 MiB 精确合法 vs 16 MiB + 1 ZIP 炸弹拒绝（流式构造，不耗尽内存）
        val bg16MFile = File(scratchDir, "bg_16m.webp")
        writeCleanStaticWebpStreaming(bg16MFile, 1200, 1200, 16 * 1024 * 1024, "16m")
        val themeBgBytes = themeBgJson.toByteArray(StandardCharsets.UTF_8)
        val bg16mSha = sha256(bg16MFile)
        val manifest16m = buildManifestJson(
            name = "16M",
            entries = mapOf("theme.json" to themeBgBytes),
            extraRawEntries = listOf("""{"path":"assets/bg_1.webp","size":${16 * 1024 * 1024},"sha256":"$bg16mSha"}"""),
        ).toByteArray(StandardCharsets.UTF_8)
        val zip16m = File(scratchDir, "zip_16m.pttheme")
        writeRawZip(
            zip16m,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", manifest16m),
                ThemePackageTestSupport.RawZipEntry("theme.json", themeBgBytes),
                ThemePackageTestSupport.RawZipEntry("assets/bg_1.webp", streamWriter = { zos ->
                    bg16MFile.inputStream().use { it.copyTo(zos) }
                }),
            ),
            compressionLevel = Deflater.BEST_SPEED,
        )
        repository.prepareImport(zip16m).getOrThrow().release()

        val bgBomb = File(scratchDir, "bg_bomb.pttheme")
        val bgBombManifest = buildManifestJson(
            name = "BgBomb",
            entries = mapOf("theme.json" to themeBgBytes),
            extraRawEntries = listOf("""{"path":"assets/bg_1.webp","size":${16 * 1024 * 1024 + 1},"sha256":"${"b".repeat(64)}"}"""),
        ).toByteArray(StandardCharsets.UTF_8)
        writeSpoofedSizeBombZip(
            target = bgBomb,
            entriesBeforeBomb = listOf("manifest.json" to bgBombManifest, "theme.json" to themeBgBytes),
            bombEntryName = "assets/bg_1.webp",
            spoofedDeclaredSize = 64,
            actualZeroBytesCount = 16 * 1024 * 1024 + 1,
        )
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, repository.prepareImport(bgBomb))

        // 原始流 64 MiB 精确合法对照（以 STORED 合法包 + EOCD comment 精确凑齐 67,108,864 字节）vs 64 MiB + 1 超限
        // 注：此处大体积合成 WebP 仅用于流式读写与容器上限验证，不代表 Android 真实像素解码。
        val rawStreamAssets = listOf(
            "bg_1" to 16_000_000,
            "bg_2" to 16_000_000,
            "bg_3" to 16_000_000,
            "bg_4" to 16_000_000,
            "bg_5" to 3_106_000,
        )
        val rawStreamFiles = linkedMapOf<String, File>()
        rawStreamAssets.forEach { (id, sz) ->
            val f = File(scratchDir, "raw_stream_$id.webp")
            writeCleanStaticWebpStreaming(f, 1000, 1000, sz, id)
            rawStreamFiles[id] = f
        }
        val rawThemeBytes = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "IMAGE", "assetId": "bg_2"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_3"}, "dark": {"kind": "IMAGE", "assetId": "bg_4"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_5"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val rawManifestBytes = buildManifestJson(
            name = "Raw64M",
            entries = mapOf("theme.json" to rawThemeBytes),
            extraRawEntries = rawStreamAssets.map { (id, sz) ->
                val sha = sha256(rawStreamFiles.getValue(id))
                """{"path":"assets/$id.webp","size":$sz,"sha256":"$sha"}"""
            },
        ).toByteArray(StandardCharsets.UTF_8)

        // 用 STORED 手工计算真实长度后以 ZIP EOCD 注释精确补齐至 67,108,864 字节
        val storedWithoutComment = File(scratchDir, "zip_64m_stored_base.pttheme")
        java.util.zip.ZipOutputStream(storedWithoutComment.outputStream()).use { zos ->
            fun putStoredBytes(name: String, bytes: ByteArray) {
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = java.util.zip.CRC32().apply { update(bytes) }.value
                }
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
            putStoredBytes("manifest.json", rawManifestBytes)
            putStoredBytes("theme.json", rawThemeBytes)
            rawStreamAssets.forEach { (id, sz) ->
                val f = rawStreamFiles.getValue(id)
                val crc32 = java.util.zip.CRC32()
                f.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        crc32.update(buf, 0, n)
                    }
                }
                val entry = ZipEntry("assets/$id.webp").apply {
                    method = ZipEntry.STORED
                    size = sz.toLong()
                    compressedSize = sz.toLong()
                    crc = crc32.value
                }
                zos.putNextEntry(entry)
                f.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        val baseLen = storedWithoutComment.length()
        val commentPadLen = (64L * 1024 * 1024 - baseLen).toInt()
        assertTrue("expected positive padding under 64 KiB, was $commentPadLen", commentPadLen in 1..65535)
        val zip64mRawOk = File(scratchDir, "zip_64m_raw_ok.pttheme")
        storedWithoutComment.copyTo(zip64mRawOk, overwrite = true)
        java.io.RandomAccessFile(zip64mRawOk, "rw").use { raf ->
            // 修改末尾 EOCD 的 2 字节注释长度并附加 commentPadLen 个空格
            val eocdLenOffset = baseLen - 2L
            raf.seek(eocdLenOffset)
            raf.write(commentPadLen and 0xFF)
            raf.write((commentPadLen ushr 8) and 0xFF)
            raf.seek(baseLen)
            raf.write(ByteArray(commentPadLen) { ' '.code.toByte() })
        }
        assertEquals(64L * 1024 * 1024, zip64mRawOk.length())
        repository.prepareImport { zip64mRawOk.inputStream() }.getOrThrow().release()

        val overStream = repository.prepareImport {
            repeatingInputStream("PK\u0003\u0004".toByteArray(), 64L * 1024 * 1024 + 1L)
        }
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, overStream)

        // 解压总量 64 MiB 精确边界（5 张合法流式 WebP 之和恰等于 64 MiB 合法，+1 字节超限拒绝）
        val fiveBgThemeBase = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "IMAGE", "assetId": "bg_2"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_3"}, "dark": {"kind": "IMAGE", "assetId": "bg_4"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_5"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent()
        val fixedAssetSize = 16_000_000
        val fixedAssetFile = File(scratchDir, "fixed_16m.webp")
        writeCleanStaticWebpStreaming(fixedAssetFile, 1000, 1000, fixedAssetSize, "fixed")
        val fixedAssetSha = sha256(fixedAssetFile)
        val tempThemeBytes = fiveBgThemeBase.toByteArray(StandardCharsets.UTF_8)
        val probeManifest = buildManifestJson(
            name = "64M",
            entries = mapOf("theme.json" to tempThemeBytes),
            extraRawEntries = (1..4).map { idx ->
                """{"path":"assets/bg_$idx.webp","size":$fixedAssetSize,"sha256":"$fixedAssetSha"}"""
            } + """{"path":"assets/bg_5.webp","size":3100000,"sha256":"${"0".repeat(64)}"}""",
        ).toByteArray(StandardCharsets.UTF_8)
        val remainingRaw = 64L * 1024 * 1024 - 4L * fixedAssetSize - probeManifest.size - tempThemeBytes.size
        val fiveThemeBytes = if ((remainingRaw and 1L) == 1L) {
            ("$fiveBgThemeBase ").toByteArray(StandardCharsets.UTF_8)
        } else {
            tempThemeBytes
        }
        val bg5ExactSize = (64L * 1024 * 1024 - 4L * fixedAssetSize - probeManifest.size - fiveThemeBytes.size).toInt()
        val bg5File = File(scratchDir, "bg5_exact.webp")
        writeCleanStaticWebpStreaming(bg5File, 1000, 1000, bg5ExactSize, "bg5")
        val bg5Sha = sha256(bg5File)
        val manifest64m = buildManifestJson(
            name = "64M",
            entries = mapOf("theme.json" to fiveThemeBytes),
            extraRawEntries = (1..4).map { idx ->
                """{"path":"assets/bg_$idx.webp","size":$fixedAssetSize,"sha256":"$fixedAssetSha"}"""
            } + """{"path":"assets/bg_5.webp","size":$bg5ExactSize,"sha256":"$bg5Sha"}""",
        ).toByteArray(StandardCharsets.UTF_8)
        assertEquals(64L * 1024 * 1024, manifest64m.size.toLong() + fiveThemeBytes.size + 4L * fixedAssetSize + bg5ExactSize)

        val zip64mOk = File(scratchDir, "zip_64m_ok.pttheme")
        writeRawZip(
            zip64mOk,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", manifest64m),
                ThemePackageTestSupport.RawZipEntry("theme.json", fiveThemeBytes),
            ) + (1..4).map { idx ->
                ThemePackageTestSupport.RawZipEntry("assets/bg_$idx.webp", streamWriter = { zos ->
                    fixedAssetFile.inputStream().use { it.copyTo(zos) }
                })
            } + ThemePackageTestSupport.RawZipEntry("assets/bg_5.webp", streamWriter = { zos ->
                bg5File.inputStream().use { it.copyTo(zos) }
            }),
            compressionLevel = Deflater.BEST_SPEED,
        )
        repository.prepareImport(zip64mOk).getOrThrow().release()

        // 多出 1 字节解压总量（总计 64 MiB + 1）必须被拒绝
        val manifest64mOver = buildManifestJson(
            name = "64M",
            entries = mapOf("theme.json" to ("${fiveThemeBytes.toString(StandardCharsets.UTF_8)} ").toByteArray(StandardCharsets.UTF_8)),
            extraRawEntries = (1..4).map { idx ->
                """{"path":"assets/bg_$idx.webp","size":$fixedAssetSize,"sha256":"$fixedAssetSha"}"""
            } + """{"path":"assets/bg_5.webp","size":$bg5ExactSize,"sha256":"$bg5Sha"}""",
        ).toByteArray(StandardCharsets.UTF_8)
        val overThemeBytes = ("${fiveThemeBytes.toString(StandardCharsets.UTF_8)} ").toByteArray(StandardCharsets.UTF_8)
        val zip64mOver = File(scratchDir, "zip_64m_over.pttheme")
        writeRawZip(
            zip64mOver,
            listOf(
                ThemePackageTestSupport.RawZipEntry("manifest.json", manifest64mOver),
                ThemePackageTestSupport.RawZipEntry("theme.json", overThemeBytes),
            ) + (1..4).map { idx ->
                ThemePackageTestSupport.RawZipEntry("assets/bg_$idx.webp", streamWriter = { zos ->
                    fixedAssetFile.inputStream().use { it.copyTo(zos) }
                })
            } + ThemePackageTestSupport.RawZipEntry("assets/bg_5.webp", streamWriter = { zos ->
                bg5File.inputStream().use { it.copyTo(zos) }
            }),
            compressionLevel = Deflater.BEST_SPEED,
        )
        assertPackageFailure(ThemePackageFailureReason.LIMIT_EXCEEDED, repository.prepareImport(zip64mOver))
        assertTrue(packageWorkDir.listFiles().orEmpty().isEmpty())
    }

    // 9. 无效图/动态图拒绝；含 EXIF/XMP 元数据图清理落盘；纯净静态 WebP 原字节复用。
    @Test
    fun rejectsInvalidOrAnimatedImagesAndStripsMetadataWhileReusingCleanWebp() = runBlocking {
        seedLibrary(ThemeLibrary())
        val themeJson = themeJsonWithSingleDetailImage("bg_1")

        // 文本伪装成 .webp
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeJson, assets = mapOf("bg_1" to "not a webp".toByteArray()))),
        )

        // 截断损坏的 WebP
        val clean = createCleanStaticWebp(200, 200, "good")
        val truncated = clean.copyOf(clean.size - 4)
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeJson, assets = mapOf("bg_1" to truncated))),
        )

        // 动态 WebP 拒绝
        val animated = createAnimatedWebp(200, 200)
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeJson, assets = mapOf("bg_1" to animated))),
        )

        // 含 EXIF/XMP 的静态图安装后必须清理外来元数据
        val exifSecret = "Exif\u0000\u0000GPS_SECRET_COORDINATES"
        val xmpSecret = "<x:xmpmeta>DEVICE_SERIAL</x:xmpmeta>"
        val dirty = createDirtyStaticWebpWithMetadata(240, 320, exifMarker = exifSecret, xmpMarker = xmpSecret, payloadTag = "dirty_pic")
        val dirtyPkg = buildValidPackageBytes(scratchDir, name = "含元数据", themeJson = themeJson, assets = mapOf("bg_1" to dirty))
        val dirtySession = repository.prepareImport(dirtyPkg).getOrThrow()
        val dirtyInstalled = repository.install(dirtySession, mode = ThemePackageInstallMode.INSTALL_ONLY) as ThemePackageImportCommitResult.Installed
        val installedRef = libraryRepository.library.value.findTheme(dirtyInstalled.themeId)!!.original.detail.backgrounds.light.image!!
        val persistedBytes = File(assetsDir, "${installedRef.assetId}.webp").readBytes()
        val persistedText = persistedBytes.toString(StandardCharsets.ISO_8859_1)
        assertFalse(persistedText.contains("EXIF"))
        assertFalse(persistedText.contains("XMP "))
        assertFalse(persistedText.contains("GPS_SECRET_COORDINATES"))
        assertFalse(persistedText.contains("DEVICE_SERIAL"))

        // 纯净静态 WebP（VP8L 与 VP8 有损关键帧）复用原字节，且二次导出字节完全一致
        val cleanPkg = buildValidPackageBytes(scratchDir, name = "纯净主题", themeJson = themeJson, assets = mapOf("bg_1" to clean))
        val cleanSession = repository.prepareImport(cleanPkg).getOrThrow()
        val cleanInstalled = repository.install(cleanSession, mode = ThemePackageInstallMode.INSTALL_ONLY) as ThemePackageImportCommitResult.Installed
        val cleanRef = libraryRepository.library.value.findTheme(cleanInstalled.themeId)!!.original.detail.backgrounds.light.image!!
        assertArrayEquals(clean, File(assetsDir, "${cleanRef.assetId}.webp").readBytes())

        val reExportSession = repository.prepareExport(ThemePackageExportRequest.Original(cleanInstalled.themeId)).getOrThrow()
        val reExportFile = File(scratchDir, "reexport_clean.pttheme")
        reExportSession.writeToFile(reExportFile).getOrThrow()
        reExportSession.release()
        assertArrayEquals(clean, readZipEntries(reExportFile).getValue("assets/bg_1.webp"))

        val cleanVp8 = ThemePackageTestSupport.createCleanStaticVp8LossyWebp(320, 240)
        val vp8Pkg = buildValidPackageBytes(scratchDir, name = "VP8主题", themeJson = themeJson, assets = mapOf("bg_1" to cleanVp8))
        val vp8Session = repository.prepareImport(vp8Pkg).getOrThrow()
        val vp8Installed = repository.install(vp8Session, mode = ThemePackageInstallMode.INSTALL_ONLY) as ThemePackageImportCommitResult.Installed
        val vp8Ref = libraryRepository.library.value.findTheme(vp8Installed.themeId)!!.original.detail.backgrounds.light.image!!
        assertArrayEquals(cleanVp8, File(assetsDir, "${vp8Ref.assetId}.webp").readBytes())

        // 0 宽高损坏 WebP 必须报 INVALID_OR_ANIMATED_IMAGE（不得误归为 LIMIT_EXCEEDED）
        val zeroWidthVp8 = ThemePackageTestSupport.createCleanStaticVp8LossyWebp(0, 240)
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            repository.prepareImport(buildValidPackageBytes(scratchDir, themeJson = themeJson, assets = mapOf("bg_1" to zeroWidthVp8))),
        )
    }

    // 10. 取消、失败、进程中断遗留清理、导出缺图阻断、以及导出/导入期间并发修改与删目标保护。
    @Test
    fun cancellationCleanupMissingAssetBlockingAndConcurrencyGuards() = runBlocking {
        val goodBytes = createCleanStaticWebp(160, 240, "good")
        val userBytes = createCleanStaticWebp(160, 240, "user")
        val goodRef = writeFormalAsset("local_good", goodBytes)
        val missingOrigRef = ThemeImageReference("local_missing_orig")
        val userRef = writeFormalAsset("local_user", userBytes)

        val brokenOrigTheme = InstalledTheme(
            id = "theme_broken_orig",
            displayName = "原版缺图",
            originalDisplayName = "原版缺图",
            installedAt = 1000L,
            revision = 2L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(missingOrigRef),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(userRef),
                    ),
                ),
            ),
        )
        val validTheme = InstalledTheme(
            id = "theme_valid",
            displayName = "正常导出",
            originalDisplayName = "正常导出",
            installedAt = 2000L,
            revision = 5L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(goodRef),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        seedLibrary(
            ThemeLibrary(
                activeThemeId = "theme_valid",
                installedThemes = listOf(InstalledTheme.builtin(), brokenOrigTheme, validTheme),
            ).normalized(),
        )

        // 原版缺图阻断，且精确返回缺失槽位；个人版因替换了该槽位仍可导出
        val brokenOrigResult = repository.prepareExport(ThemePackageExportRequest.Original("theme_broken_orig"))
        assertPackageFailure(ThemePackageFailureReason.MISSING_ASSET, brokenOrigResult)
        val brokenEx = brokenOrigResult.exceptionOrNull() as ThemePackageException
        assertEquals(setOf(ThemePackageAssetSlot.DETAIL_LIGHT), brokenEx.missingSlots)

        val fixedPersonal = repository.prepareExport(
            ThemePackageExportRequest.Personal("theme_broken_orig", name = "我的修复版"),
        ).getOrThrow()
        val fixedFile = File(scratchDir, "fixed_personal.pttheme")
        fixedPersonal.writeToFile(fixedFile).getOrThrow()
        fixedPersonal.release()

        // 导出预览确认期间发生并发修改与删除：写出仍完全对应预览选定内容，且快照释放前旧图不被回收
        val exportSession = repository.prepareExport(
            ThemePackageExportRequest.Original("theme_valid", expectedRevision = 5L),
        ).getOrThrow()
        libraryRepository.update { it.deleteTheme("theme_valid") }.getOrThrow()
        // 删除后快照仍锁定 local_good
        assertTrue(File(assetsDir, "local_good.webp").exists())
        val frozenFile = File(scratchDir, "frozen_export.pttheme")
        exportSession.writeToFile(frozenFile).getOrThrow()
        val frozenEntries = readZipEntries(frozenFile)
        assertArrayEquals(goodBytes, frozenEntries.getValue("assets/bg_1.webp"))
        exportSession.release()
        // 释放快照后，已无引用的 local_good 被回收
        assertFalse(File(assetsDir, "local_good.webp").exists())

        // 过期修订或已删目标禁止静默导出
        assertPackageFailure(
            ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,
            repository.prepareExport(ThemePackageExportRequest.Original("theme_valid")),
        )
        assertPackageFailure(
            ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,
            repository.prepareExport(ThemePackageExportRequest.Original(BUILTIN_THEME_ID)),
        )
        assertPackageFailure(
            ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
            repository.prepareExport(ThemePackageExportRequest.Original("theme_broken_orig", expectedRevision = 99L)),
        )

        // 导入流读取中途取消：直接观察 prepareImport 抛出的 CancellationException（不能依赖 Deferred.await，且超时必须直接失败）
        val streamEntered = CompletableDeferred<Unit>()
        val streamClosed = java.util.concurrent.atomic.AtomicBoolean(false)
        val releaseStream = CompletableDeferred<Unit>()
        var directThrown: Throwable? = null
        val importJob = launch(Dispatchers.IO) {
            try {
                repository.prepareImport {
                    object : InputStream() {
                        private var signaled = false
                        override fun read(): Int {
                            if (!signaled) {
                                signaled = true
                                streamEntered.complete(Unit)
                            }
                            runBlocking { releaseStream.await() }
                            return -1
                        }
                        override fun close() {
                            streamClosed.set(true)
                            releaseStream.complete(Unit)
                        }
                    }
                }
            } catch (error: Throwable) {
                directThrown = error
                throw error
            }
        }
        try {
            withTimeout(5000) { streamEntered.await() }
            importJob.cancel()
            withTimeout(5000) { importJob.join() }
            assertTrue(
                "expected prepareImport itself to throw CancellationException (non-timeout), was=$directThrown",
                directThrown is kotlinx.coroutines.CancellationException &&
                    directThrown !is kotlinx.coroutines.TimeoutCancellationException,
            )
            assertTrue("expected blocking input stream to be closed on cancel", streamClosed.get())
            assertTrue(packageWorkDir.listFiles().orEmpty().isEmpty())
        } finally {
            releaseStream.complete(Unit)
        }

        // 进程中断遗留目录清理（不误删活动会话）
        val staleDir = File(packageWorkDir, "import_crashed_leftover").apply {
            mkdirs()
            File(this, "leftover.tmp").writeText("stale")
        }
        val activeSession = repository.prepareImport(fixedFile).getOrThrow()
        repository.cleanStaleWork()
        assertFalse(staleDir.exists())
        assertTrue(activeSession.resolveAsset(ThemeImageReference("bg_1"))!!.exists())
        // 受控解析不得返回会话外路径或未释放后资产
        assertNull(activeSession.resolveAsset(ThemeImageReference("../local_user")))
        assertNull(activeSession.resolveAsset(ThemeImageReference("local_user")))

        // 并发状态冲突保护：预览时未安装，确认前另一笔并发安装了同指纹主题 -> 拒绝静默重复安装
        val concurrentSession = repository.prepareImport(fixedFile).getOrThrow()
        assertNull(concurrentSession.duplicateMatch)
        val firstWin = repository.install(activeSession, mode = ThemePackageInstallMode.INSTALL_ONLY)
        assertTrue(firstWin is ThemePackageImportCommitResult.Installed)
        val installedDuplicateId = (firstWin as ThemePackageImportCommitResult.Installed).themeId

        val staleInstall = repository.install(concurrentSession, mode = ThemePackageInstallMode.INSTALL_ONLY)
        assertTrue(staleInstall is ThemePackageImportCommitResult.Failed)
        assertEquals(
            ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
            (staleInstall as ThemePackageImportCommitResult.Failed).reason,
        )
        concurrentSession.release()

        // 预览识别为重复项，确认切换前目标被并发删除 -> 拒绝静默切回内置默认
        val dupPreview = repository.prepareImport(fixedFile).getOrThrow()
        assertEquals(installedDuplicateId, dupPreview.duplicateMatch?.themeId)
        libraryRepository.update { it.deleteTheme(installedDuplicateId) }.getOrThrow()
        val switchDeleted = repository.switchToExisting(dupPreview)
        assertTrue(switchDeleted is ThemePackageImportCommitResult.Failed)
        assertEquals(
            ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,
            (switchDeleted as ThemePackageImportCommitResult.Failed).reason,
        )
        dupPreview.release()
        assertTrue(packageWorkDir.listFiles().orEmpty().isEmpty())

        // 导出 writeTo(OutputStream) 失败保留会话可供重试，成功写出后显式 release 清理
        val retryTheme = InstalledTheme(
            id = "theme_retry_stream",
            displayName = "流重试",
            originalDisplayName = "流重试",
            installedAt = 3000L,
            original = ThemeVisuals(),
        )
        libraryRepository.update {
            it.copy(installedThemes = it.installedThemes + retryTheme)
        }.getOrThrow()
        val streamSession = repository.prepareExport(
            ThemePackageExportRequest.Original("theme_retry_stream"),
        ).getOrThrow()
        val failingStream = object : java.io.OutputStream() {
            override fun write(b: Int) {
                throw IOException("simulated SAF write failure")
            }
        }
        val failedWrite = streamSession.writeTo(failingStream)
        assertTrue(failedWrite.isFailure)
        assertFalse(streamSession.isReleased)
        val okOut = java.io.ByteArrayOutputStream()
        assertTrue(streamSession.writeTo(okOut).getOrThrow() > 0L)
        streamSession.release()
        assertTrue(streamSession.isReleased)
        assertTrue(streamSession.writeTo(okOut).isFailure)

        // 安装前复验：若会话暂存净图在预览与安装之间遭外部篡改，安装前复验阻断且不写库不泄资产
        val tamperSession = repository.prepareImport(fixedFile).getOrThrow()
        val stagedAsset = tamperSession.resolveAsset(ThemeImageReference("bg_1"))!!
        stagedAsset.writeBytes(stagedAsset.readBytes().apply { this[size - 1] = (this[size - 1].toInt() xor 1).toByte() })
        val libBeforeTamper = libraryRepository.library.value
        val assetsBeforeTamper = assetsDir.listFiles().orEmpty().map { it.name }.toSet()
        val tamperResult = repository.install(tamperSession, mode = ThemePackageInstallMode.INSTALL_ONLY)
        assertTrue(tamperResult is ThemePackageImportCommitResult.Failed)
        assertEquals(
            ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            (tamperResult as ThemePackageImportCommitResult.Failed).reason,
        )
        assertEquals(libBeforeTamper, libraryRepository.library.value)
        assertEquals(assetsBeforeTamper, assetsDir.listFiles().orEmpty().map { it.name }.toSet())
        tamperSession.release()

        // 存储空间不足返回 INSUFFICIENT_STORAGE，原库与工作目录不受影响
        val lowSpaceCodec = ThemePackageCodec(
            imageProcessor = imageProcessor,
            storageCheck = ThemePackageStorageCheck { _, _ ->
                throw ThemePackageException(ThemePackageFailureReason.INSUFFICIENT_STORAGE, "low disk")
            },
        )
        val lowSpaceRepo = newPackageRepository(customCodec = lowSpaceCodec)
        val lowSpacePkg = buildValidPackageBytes(scratchDir, themeJson = minimalColorOnlyThemeJson(), assets = emptyMap())
        assertPackageFailure(ThemePackageFailureReason.INSUFFICIENT_STORAGE, lowSpaceRepo.prepareImport(lowSpacePkg))
        assertTrue(packageWorkDir.listFiles().orEmpty().isEmpty())
    }

    private fun minimalColorOnlyThemeJson(): String = """
        {
          "themeVersion": 1,
          "colorSource": {"kind": "FIXED_SEED", "paletteVersion": 1, "useSameSeed": true, "lightSeedColor": -1499549},
          "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
          "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
          "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
        }
    """.trimIndent()

    private fun themeJsonWithSingleDetailImage(assetId: String): String = """
        {
          "themeVersion": 1,
          "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
          "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
          "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
          "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": ${jsonString(assetId)}}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
        }
    """.trimIndent()

    private class FakeThemeAssetRepository(
        private val store: ThemeAssetStore,
    ) : ThemeAssetRepository {
        override suspend fun createDraftBackground(mode: ThemeMode, sourceUri: String): Result<ThemeImageDraft> =
            Result.failure(UnsupportedOperationException())

        override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> =
            store.publishDraft(draft)

        override fun discardDraft(draft: ThemeImageDraft) {
            store.discardDraft(draft)
        }

        override fun resolve(reference: ThemeImageReference): File? = store.resolve(reference)

        override fun resolve(draft: ThemeImageDraft): File? = store.resolve(draft)

        override suspend fun cleanStaleDrafts() {
            store.cleanStaleDrafts(ThemeAssetStore.STALE_DRAFT_AGE_MILLIS)
        }
    }
}
