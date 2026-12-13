package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
import vip.mystery0.pixel.text.domain.theme.ConversationDetailThemeModule
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditField
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditTarget
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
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

class ThemeStorageFix1Test {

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
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
        fs = TestFileSystem()
        legacy = FakeLegacySource()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    private fun testScope(dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(dispatcher).also { scopes += it }

    @Test
    fun builtinFirstVisualSaveStoresOriginalWithoutOverrides() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository, newThemeId = "created", installedAt = 2000L)

        assertTrue(
            facade.update { it.recolor(custom("#FF00AA00")) }.isSuccess,
        )
        val created = repository.library.value.findTheme("created")!!
        assertEquals("created", repository.library.value.activeThemeId)
        assertFalse(created.hasVisualOverrides)
        assertEquals(custom("#FF00AA00"), created.original.detail.light.sentBubbleColor)
        assertEquals(
            custom("#FF00AA00"),
            created.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(ThemeBackground.none(), created.original.detail.backgrounds.light)

        val restored = repository.library.value.restoreOriginal("created").findTheme("created")!!
        assertEquals(custom("#FF00AA00"), restored.effectiveVisuals().detail.light.sentBubbleColor)
    }

    @Test
    fun clearingAuthorColorFollowsGlobalAndRestoringAuthorClearsOverride() = runBlocking {
        val author = custom("#FF112233")
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 2L,
            lightColor = author,
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)

        assertTrue(facade.update { it.recolor(null) }.isSuccess)
        var updated = repository.library.value.findTheme("theme_a")!!
        assertEquals(
            ThemeColorSelection.inherit(),
            updated.overrides.detail.light.sentBubbleColor,
        )
        assertNull(updated.effectiveVisuals().detail.light.sentBubbleColor)
        assertNull(facade.configuration.value.conversationDetail.light.sentBubbleColor)

        assertTrue(facade.update { it.recolor(author) }.isSuccess)
        updated = repository.library.value.findTheme("theme_a")!!
        assertNull(updated.overrides.detail.light.sentBubbleColor)
        assertEquals(author, updated.effectiveVisuals().detail.light.sentBubbleColor)
    }

    @Test
    fun saveForTargetKeepsOriginalThemeAfterActiveSwitch() = runBlocking {
        val a = detailTheme("theme_a", installedAt = 1000L, revision = 3L)
        val b = detailTheme("theme_b", installedAt = 2000L, revision = 1L)
        val blue = custom("#FF0000BB")
        persistInitial(libraryOf(a, b, active = "theme_a"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val base = facade.configuration.value
        val target = ThemeConfigurationEditTarget("theme_a", 3L)

        assertTrue(
            repository.update { library ->
                library.copy(
                    activeThemeId = "theme_b",
                    installedThemes = library.installedThemes.map { theme ->
                        if (theme.id == "theme_b") {
                            theme.copy(revision = 1L, original = theme.original.copy(
                                detail = theme.original.detail.copy(
                                    light = ConversationDetailColors(sentBubbleColor = blue),
                                ),
                            ))
                        } else {
                            theme
                        }
                    },
                )
            }.isSuccess,
        )

        val result = facade.saveForTarget(target, base) { base.recolor(custom("#FFCC0000")) }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        val saved = result as ThemeConfigurationSaveResult.Saved
        assertEquals("theme_a", saved.target.themeId)
        assertEquals("theme_b", repository.library.value.activeThemeId)
        assertEquals(
            custom("#FFCC0000"),
            repository.library.value.findTheme("theme_a")!!
                .effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(blue, repository.library.value.findTheme("theme_b")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
    }

    @Test
    fun saveForTargetBuiltinEditDoesNotSwitchExternallySelectedTheme() = runBlocking {
        val b = detailTheme(
            id = "theme_b",
            installedAt = 2000L,
            lightColor = custom("#FF0000BB"),
        )
        persistInitial(libraryOf(b, active = "theme_b"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository, newThemeId = "created_builtin", installedAt = 3000L)
        val builtinBase = repository.library.value.toLegacyConfiguration(BUILTIN_THEME_ID)!!
        val target = ThemeConfigurationEditTarget(BUILTIN_THEME_ID, 0L)

        val result = facade.saveForTarget(target, builtinBase) {
            builtinBase.recolor(custom("#FF123456"))
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        assertEquals("theme_b", repository.library.value.activeThemeId)
        val created = repository.library.value.findTheme("created_builtin")!!
        assertEquals(
            custom("#FF123456"),
            created.original.detail.light.sentBubbleColor,
        )
        assertEquals(
            custom("#FF0000BB"),
            repository.library.value.findTheme("theme_b")!!
                .effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(InstalledTheme.builtin(), repository.library.value.findTheme(BUILTIN_THEME_ID))
    }

    @Test
    fun saveForTargetRejectsDeletedTarget() = runBlocking {
        val a = detailTheme("theme_a", installedAt = 1000L, revision = 3L)
        persistInitial(libraryOf(a, active = "theme_a"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val base = facade.configuration.value
        val target = ThemeConfigurationEditTarget("theme_a", 3L)

        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        val before = repository.library.value
        val result = facade.saveForTarget(target, base) { base.recolor(custom("#FFCC0000")) }
        assertEquals(ThemeConfigurationSaveResult.TargetMissing("theme_a"), result)
        assertEquals(before, repository.library.value)
    }

    @Test
    fun saveForTargetReportsSameFieldConflict() = runBlocking {
        val a = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = custom("#FF111111"),
        )
        persistInitial(libraryOf(a, active = "theme_a"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val base = facade.configuration.value
        val target = ThemeConfigurationEditTarget("theme_a", 3L)

        assertTrue(
            facade.update { it.recolor(custom("#FF0000BB")) }.isSuccess,
        )
        val before = repository.library.value
        val result = facade.saveForTarget(target, base) { base.recolor(custom("#FFCC0000")) }
        assertTrue(result is ThemeConfigurationSaveResult.Conflict)
        assertEquals(
            setOf(ThemeConfigurationEditField.LIGHT_SENT_BUBBLE_COLOR),
            (result as ThemeConfigurationSaveResult.Conflict).conflictingFields,
        )
        assertEquals(before, repository.library.value)
    }

    @Test
    fun saveForTargetMergesDifferentFields() = runBlocking {
        val a = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = custom("#FF111111"),
        )
        persistInitial(libraryOf(a, active = "theme_a"))
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val base = facade.configuration.value
        val target = ThemeConfigurationEditTarget("theme_a", 3L)
        val darkBlue = custom("#FF0000BB")

        assertTrue(
            facade.update { configuration ->
                configuration.copy(
                    conversationDetail = configuration.conversationDetail.copy(
                        dark = configuration.conversationDetail.dark.copy(
                            receivedBubbleColor = darkBlue,
                        ),
                    ),
                )
            }.isSuccess,
        )
        val result = facade.saveForTarget(target, base) {
            base.recolor(custom("#FFCC0000"))
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        val effective = repository.library.value.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(custom("#FFCC0000"), effective.detail.light.sentBubbleColor)
        assertEquals(darkBlue, effective.detail.dark.receivedBubbleColor)
    }

    @Test
    fun saveForTargetWaitsForDelayedLoadAndCapturesRealBaseline() = runBlocking {
        val a = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = custom("#FF112233"),
        )
        persistInitial(libraryOf(a, active = "theme_a"))
        val repository = newRepository()
        val facade = newFacade(repository)

        assertTrue(facade.ensureLoaded().isSuccess)
        val session = facade.captureEditSession().getOrThrow()
        assertEquals("theme_a", session.target.themeId)
        assertEquals(custom("#FF112233"), session.configuration.conversationDetail.light.sentBubbleColor)
    }

    @Test
    fun updateWaitsForInFlightLoad() = runBlocking {
        persistInitial(libraryOf(detailTheme("theme_a", installedAt = 1000L), active = "theme_a"))
        val loadEntered = CompletableDeferred<Unit>()
        val releaseLoad = CountDownLatch(1)
        fs.readGate = {
            loadEntered.complete(Unit)
            releaseLoad.await(5, TimeUnit.SECONDS)
        }
        val repository = newRepository(dispatcher = Dispatchers.Unconfined)
        val loadJob = launch(Dispatchers.Default) { repository.ensureLoaded() }
        loadEntered.await()

        val update = async(Dispatchers.Unconfined) {
            repository.update {
                it.copy(readingPreferences = ReadingPreferences(textScale = 1.4f))
            }
        }
        releaseLoad.countDown()
        assertTrue(update.await().isSuccess)
        loadJob.join()
        assertEquals(1.4f, repository.library.value.readingPreferences.textScale)
    }

    @Test
    fun failedLoadDoesNotAutoRetryAndRejectsSnapshot() = runBlocking {
        indexDir.resolve(THEME_LIBRARY_FILE_NAME).writeText("{}", StandardCharsets.UTF_8)
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Failed)
        val reads = fs.readCount
        assertTrue(repository.ensureLoaded().isFailure)
        assertEquals(reads, fs.readCount)
        assertTrue(
            runCatching { repository.acquireAssetSnapshot() }.isFailure,
        )
    }

    @Test
    fun legacyScaleIoFailureKeepsOldState() = runBlocking {
        legacy.failScaleRead = true
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isFailure)
        assertFalse(indexDir.resolve(THEME_LIBRARY_FILE_NAME).exists())
        assertEquals(0, legacy.clearScaleCount)
        assertEquals(0, legacy.clearConfigurationCount)

        legacy.failScaleRead = false
        legacy.scale = 1.3f
        assertTrue(repository.retryLoad().isSuccess)
        assertEquals(1.3f, repository.library.value.readingPreferences.textScale)
    }

    @Test
    fun prepareCancellationRollsBackWithoutCommit() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var staged: ThemeImageReference? = null
        val action = launch(Dispatchers.Default) {
            repository.updateWithAssets(
                prepare = { staging ->
                    staged = staging.publish(byteArrayOf(4, 2)).getOrThrow()
                    started.complete(Unit)
                    release.await()
                },
                transform = { it.copy(appearanceMode = ThemeModePreference.DARK) },
            )
        }
        started.await()
        action.cancel()
        release.complete(Unit)
        action.join()

        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, repository.library.value.appearanceMode)
        assertNotNull(staged)
        assertFalse(assetFile(staged!!.assetId).exists())
    }

    @Test
    fun stageCollisionKeepsExistingTarget() {
        val store = newAssetStore(newAssetId = { "collision" })
        val existing = File(assetsDir, "collision.webp").apply { writeBytes(byteArrayOf(9, 9)) }
        val result = store.stageBytes(byteArrayOf(1, 2, 3))
        assertTrue(result.isFailure)
        assertTrue(existing.exists())
        assertArrayEquals(byteArrayOf(9, 9), existing.readBytes())
    }

    @Test
    fun stageMoveFailureKeepsUnrelatedTarget() {
        val store = newAssetStore(newAssetId = { "failure_target" })
        fs.createTargetThenFail = true
        val result = store.stageBytes(byteArrayOf(1, 2, 3))
        assertTrue(result.isFailure)
        val target = File(assetsDir, "failure_target.webp")
        assertTrue(target.exists())
        assertArrayEquals(byteArrayOf(7), target.readBytes())
        assertTrue(
            assetsDir.listFiles().orEmpty().none {
                it.name.startsWith("failure_target.tmp-")
            },
        )
    }

    @Test
    fun garbageCollectionKeepsExternalFilesAndStaleDraftRules() {
        val now = 10_000_000L
        val store = newAssetStore(nowMillis = { now })
        val external = File(assetsDir, "notes.tmp-keep.txt").apply { writeText("keep") }
        val externalDraft = File(draftsDir, "draft_notes.txt").apply {
            writeText("keep")
            setLastModified(1000L)
        }
        val staleDraft = File(draftsDir, "draft_stale.webp").apply {
            writeBytes(byteArrayOf(1))
            setLastModified(1000L)
        }
        val activeDraft = File(draftsDir, "draft_live.webp").apply {
            writeBytes(byteArrayOf(2))
            setLastModified(1000L)
        }
        store.registerDraft("live")
        store.cleanStaleDrafts(5_000_000L)
        store.collectGarbage(emptySet())

        assertTrue(external.exists())
        assertTrue(externalDraft.exists())
        assertFalse(staleDraft.exists())
        assertTrue(activeDraft.exists())
    }

    @Test
    fun unsupportedAtomicReplaceKeepsOldIndex() = runBlocking {
        persistInitial(libraryOf(detailTheme("theme_a", installedAt = 1000L), active = "theme_a"))
        val oldBytes = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        fs.failAtomicMoveUnsupported = true
        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val result = repository.update {
            it.copy(readingPreferences = ReadingPreferences(textScale = 1.5f))
        }
        assertTrue(result.isFailure)
        assertArrayEquals(oldBytes, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(1f, repository.library.value.readingPreferences.textScale)
    }

    @Test
    fun truncatedLegacyInputPlaceholderIsStable() {
        val module = ConversationDetailThemeModule(
            inputPlaceholder = "x".repeat(39) + " y",
        ).let { ThemeConfiguration(conversationDetail = it) }.normalized()
        assertEquals("x".repeat(39), module.conversationDetail.inputPlaceholder)
        assertEquals(module, module.normalized())
    }

    @Test
    fun existingLibraryDoesNotReimportValidLegacy() = runBlocking {
        val existing = detailTheme("theme_keep", installedAt = 1000L, lightBg = "bg_keep")
        writeAsset("bg_keep")
        persistInitial(libraryOf(existing, active = "theme_keep"))
        legacy.json = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {"backgroundImage": {"assetId": "bg_legacy"}},
                "dark": {"backgroundImage": {"assetId": "bg_legacy_dark"}}
              }
            }
        """.trimIndent()

        val repository = newRepository()
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Ready)
        assertEquals(listOf("builtin", "theme_keep"), repository.library.value.installedThemes.map { it.id })
        assertEquals("theme_keep", repository.library.value.activeThemeId)
    }

    @Test
    fun directPublishReleasedAfterCommit() = runBlocking {
        persistInitial(ThemeLibrary())
        val sharedStore = newAssetStore()
        val repository = ThemeLibraryRepositoryImpl(
            storage = newStorage(FakeLegacySource()),
            assets = sharedStore,
            scope = testScope(Dispatchers.Unconfined),
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertTrue(repository.ensureLoaded().isSuccess)
        val reference = sharedStore.stageBytes(byteArrayOf(3, 2, 1)).getOrThrow()
        assertTrue(
            repository.update { current ->
                val theme = detailTheme(
                    id = "theme_direct",
                    installedAt = 2000L,
                    lightBg = reference.assetId,
                )
                current.copy(
                    activeThemeId = "theme_direct",
                    installedThemes = current.installedThemes + theme,
                )
            }.isSuccess,
        )
        assertTrue(assetFile(reference.assetId).exists())
        assertTrue(repository.update { it.deleteTheme("theme_direct") }.isSuccess)
        assertFalse(assetFile(reference.assetId).exists())
    }

    @Test
    fun legacyFacadeAndLibraryRepositorySerializeOverlappingWrites() = runBlocking {
        val a = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = custom("#FF111111"),
        )
        persistInitial(libraryOf(a, active = "theme_a"))
        val repository = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)

        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val once = AtomicBoolean(true)
        fs.moveGate = { target ->
            if (target.name == THEME_LIBRARY_FILE_NAME && once.compareAndSet(true, false)) {
                entered.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
            }
        }
        val facadeJob = launch(Dispatchers.Default) {
            facade.update { it.recolor(custom("#FFAA0000")) }
        }
        try {
            entered.await()
        } catch (error: Throwable) {
            release.countDown()
            throw error
        }
        val libraryJob = launch(Dispatchers.Default) {
            repository.update { current ->
                current.updateThemeOverrides("theme_a") { overrides ->
                    overrides.copy(
                        detail = overrides.detail.copy(
                            dark = overrides.detail.dark.copy(
                                receivedBubbleColor = ThemeColorSelection.custom(
                                    custom("#FF00AA00"),
                                ),
                            ),
                        ),
                    )
                }
            }
        }
        release.countDown()
        facadeJob.join()
        libraryJob.join()

        val effective = repository.library.value.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(custom("#FFAA0000"), effective.detail.light.sentBubbleColor)
        assertEquals(custom("#FF00AA00"), effective.detail.dark.receivedBubbleColor)

        val reopened = newRepository(dispatcher = Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        val persisted = reopened.library.value.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(custom("#FFAA0000"), persisted.detail.light.sentBubbleColor)
        assertEquals(custom("#FF00AA00"), persisted.detail.dark.receivedBubbleColor)
    }

    @Test
    fun jvmFileSystemDoesNotFallbackWhenAtomicMoveUnsupported() {
        val source = temporary.newFile("atomic-source")
        val target = temporary.newFile("atomic-target")
        val fileSystem = JvmThemeFileSystem { _, _ ->
            throw AtomicMoveNotSupportedException(
                source.path,
                target.path,
                "injected unsupported atomic move",
            )
        }
        assertThrows(AtomicMoveNotSupportedException::class.java) {
            fileSystem.moveAtomically(source, target)
        }
        assertTrue(source.exists())
        assertTrue(target.exists())
    }

    private fun ThemeConfiguration.recolor(reference: ThemeColorReference?): ThemeConfiguration =
        copy(
            conversationDetail = conversationDetail.copy(
                light = conversationDetail.light.copy(sentBubbleColor = reference),
            ),
        )

    private fun newStorage(
        legacySource: ThemeLegacySource = legacy,
        newThemeId: String = "created",
        installedAt: Long = 2000L,
    ): ThemeLibraryStorage = ThemeLibraryStorage(
        rootDir = indexDir,
        moshi = createThemeMoshi(),
        legacySource = legacySource,
        fs = fs,
        newThemeId = { newThemeId },
        installedAt = { installedAt },
    )

    private fun newAssetStore(
        nowMillis: () -> Long = { System.currentTimeMillis() },
        newAssetId: () -> String = { "theme_${UUID.randomUUID()}" },
    ): ThemeAssetStore = ThemeAssetStore(
        assetsDir = assetsDir,
        draftsDir = draftsDir,
        fs = fs,
        newAssetId = newAssetId,
        nowMillis = nowMillis,
    )

    private fun newRepository(
        dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    ): ThemeLibraryRepositoryImpl = ThemeLibraryRepositoryImpl(
        storage = newStorage(),
        assets = newAssetStore(),
        scope = testScope(dispatcher),
        ioDispatcher = dispatcher,
    )

    private fun newFacade(
        repository: ThemeLibraryRepositoryImpl,
        newThemeId: String = "created",
        installedAt: Long = 2000L,
    ): ThemeConfigurationRepositoryImpl = ThemeConfigurationRepositoryImpl(
        libraryRepository = repository,
        scope = testScope(Dispatchers.Unconfined),
        newThemeId = { newThemeId },
        installedAt = { installedAt },
    )

    private fun persistInitial(library: ThemeLibrary) {
        assertTrue(newStorage().persist(library).isSuccess)
    }

    private fun writeAsset(assetId: String) {
        File(assetsDir, "$assetId.webp").writeBytes("image-$assetId".toByteArray())
    }

    private fun assetFile(assetId: String): File = File(assetsDir, "$assetId.webp")

    private fun ref(assetId: String): ThemeImageReference = ThemeImageReference(assetId)

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun detailTheme(
        id: String,
        installedAt: Long = 1000L,
        revision: Long = 0L,
        lightColor: ThemeColorReference? = null,
        lightBg: String? = null,
        overrides: ThemeOverrides = ThemeOverrides(),
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = id,
        originalDisplayName = id,
        source = ThemeSource.CREATED,
        installedAt = installedAt,
        revision = revision,
        original = ThemeVisuals(
            globalBackground = ThemeBackgrounds.none(),
            list = ConversationListVisuals(backgrounds = ThemeBackgrounds.none()),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(sentBubbleColor = lightColor),
                dark = ConversationDetailColors(),
                backgrounds = ThemeBackgrounds(
                    light = lightBg?.let { ThemeBackground.image(ref(it)) } ?: ThemeBackground.none(),
                    dark = ThemeBackground.none(),
                ),
            ),
        ),
        overrides = overrides,
    )

    private fun libraryOf(
        vararg themes: InstalledTheme,
        active: String = BUILTIN_THEME_ID,
        reading: ReadingPreferences = ReadingPreferences(),
    ): ThemeLibrary = ThemeLibrary(
        activeThemeId = active,
        readingPreferences = reading,
        installedThemes = listOf(InstalledTheme.builtin()) + themes,
    ).normalized()

    private class FakeLegacySource : ThemeLegacySource {
        var json: String? = null
        var scale: Float? = null
        var failScaleRead = false
        var clearScaleCount = 0
        var clearConfigurationCount = 0

        override fun readLegacyConfigurationJson(): String? = json

        override fun readLegacyTextScale(): Float? {
            if (failScaleRead) {
                throw java.io.IOException("injected read failure")
            }
            return scale
        }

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
        var failAtomicMoveUnsupported: Boolean = false

        @Volatile
        var createTargetThenFail: Boolean = false

        @Volatile
        var moveGate: ((File) -> Unit)? = null

        @Volatile
        var readGate: (() -> Unit)? = null

        @Volatile
        var readCount: Int = 0

        override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)

        override fun exists(file: File): Boolean = delegate.exists(file)

        override fun readBytes(file: File): ByteArray {
            readCount++
            readGate?.invoke()
            return delegate.readBytes(file)
        }

        override fun writeBytes(file: File, bytes: ByteArray) = delegate.writeBytes(file, bytes)

        override fun copyFile(source: File, target: File) = delegate.copyFile(source, target)

        override fun moveAtomically(source: File, target: File) {
            moveGate?.invoke(target)
            if (createTargetThenFail) {
                target.writeBytes(byteArrayOf(7))
                error("injected move failure after target creation")
            }
            if (failAtomicMoveUnsupported) {
                throw AtomicMoveNotSupportedException(
                    source.path,
                    target.path,
                    "injected unsupported atomic move",
                )
            }
            delegate.moveAtomically(source, target)
        }

        override fun delete(file: File): Boolean = delegate.delete(file)

        override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
    }

    private companion object {
        private const val THEME_LIBRARY_FILE_NAME = "library.json"
    }
}
