package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditSession
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

class ThemeStorageFix2Test {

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

    @Test
    fun saveForTargetThenScaleKeepsColorBackgroundAndFiles() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val gate = oneShotIndexGate()
        val transformEntered = CompletableDeferred<Unit>()
        val save = async(Dispatchers.Default) {
            facade.saveForTarget(session.target, session.configuration) { staging ->
                val image = staging.publish(byteArrayOf(3)).getOrThrow()
                session.configuration.recolor(RED).withLightBackground(image)
            }
        }
        val scale = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.update { old ->
                    transformEntered.complete(Unit)
                    old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
                }
            }
            assertFalse(
                "旧 update 不应在保存提交完成前读取和变换",
                transformEntered.isCompleted,
            )
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { save.await() } is ThemeConfigurationSaveResult.Saved)
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        facade.releaseEditSession(session)

        assertSavedColorBackgroundAndScale(repository)
        val reopened = newRepository(Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertSavedColorBackgroundAndScale(reopened)
    }

    @Test
    fun scaleThenSaveForTargetKeepsBothWrites() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val gate = oneShotIndexGate()
        val scale = async(Dispatchers.Default) {
            facade.update { old ->
                old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
            }
        }
        val save = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.saveForTarget(session.target, session.configuration) { staging ->
                    val image = staging.publish(byteArrayOf(3)).getOrThrow()
                    session.configuration.recolor(RED).withLightBackground(image)
                }
            }
            assertFalse("后发保存不应在缩放提交前完成", action.isCompleted)
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        assertTrue(withTimeout(5000) { save.await() } is ThemeConfigurationSaveResult.Saved)
        facade.releaseEditSession(session)

        assertSavedColorBackgroundAndScale(repository)
    }

    @Test
    fun updateWithAssetsCancelledWhileQueuedDoesNotCommit() = runBlocking {
        persistInitial(ThemeLibrary())
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val gate = oneShotIndexGate()
        val hold = async(Dispatchers.Default) {
            repository.update { current ->
                current.copy(
                    readingPreferences = current.readingPreferences.copy(textScale = 1.25f),
                )
            }
        }
        val prepared = CompletableDeferred<Unit>()
        val queued = try {
            withTimeout(5000) { gate.entered.await() }
            val action = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                repository.updateWithAssets(
                    prepare = { staging ->
                        staging.publish(byteArrayOf(7, 8)).getOrThrow()
                        prepared.complete(Unit)
                    },
                    transform = { current ->
                        current.copy(appearanceMode = ThemeModePreference.DARK)
                    },
                )
            }
            withTimeout(5000) { prepared.await() }
            assertFalse(action.isCompleted)
            action.cancel()
            action
        } finally {
            gate.release.countDown()
        }
        withTimeout(5000) { hold.await().getOrThrow() }
        withTimeout(5000) { queued.join() }
        val loaded = (newStorage().load() as ThemeStorageLoadResult.Success).library
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, loaded.appearanceMode)
        assertEquals(1.25f, loaded.readingPreferences.textScale)
        assertTrue(assetsDir.listFiles().orEmpty().none { it.name.contains(".tmp-") })
    }

    @Test
    fun crossDispatcherPublishCancellationRemovesPublishedAsset() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore(newAssetId = { "cross" })
        val repository = newRepository(store, Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        fs.publishGate = {
            entered.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
        }
        val action = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            repository.updateWithAssets(
                prepare = { staging -> staging.publish(byteArrayOf(4, 5)).getOrThrow() },
                transform = { current -> current.copy(appearanceMode = ThemeModePreference.DARK) },
            )
        }
        try {
            withTimeout(5000) { entered.await() }
            action.cancel()
        } finally {
            release.countDown()
        }
        withTimeout(5000) { action.join() }
        repository.withAssetSnapshot { }
        repository.update { current ->
            current.copy(readingPreferences = current.readingPreferences.copy(textScale = 1.1f))
        }.getOrThrow()
        assertFalse(assetFile("cross").exists())
    }

    @Test
    fun badLibraryDiscardKeepsUnknownFormalAsset() = runBlocking {
        indexDir.resolve("library.json").writeText("{}", StandardCharsets.UTF_8)
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isFailure)
        val owned = assetFile("owned").apply { writeBytes(byteArrayOf(8)) }
        val result = repository.discardUnpublishedAssets(setOf(ref("owned")))
        assertTrue(result.isSuccess)
        assertTrue(owned.exists())
    }

    @Test
    fun editSessionKeepsImageAfterTargetDeletedUntilRelease() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val selected = session.configuration.conversationDetail.light.backgroundImage!!
        assertNotNull(newAssetStore().resolve(selected))
        assertTrue(repository.update { it.deleteTheme(session.target.themeId) }.isSuccess)
        assertNotNull(newAssetStore().resolve(selected))
        facade.releaseEditSession(session)
        assertNull(newAssetStore().resolve(selected))
    }

    @Test
    fun lateTargetCollisionIsRejectedWithoutOverwrite() {
        val store = newAssetStore(newAssetId = { "late" })
        fs.lateCollision = true
        val result = store.stageBytes(byteArrayOf(22))
        assertTrue(result.isFailure)
        val target = assetFile("late")
        assertTrue(target.exists())
        assertArrayEquals(byteArrayOf(19), target.readBytes())
    }

    @Test
    fun capturedSameProjectionTargetIsUsedAfterActiveSwitch() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = BLUE,
        )
        val other = detailTheme(
            id = "theme_b",
            installedAt = 2000L,
            revision = 1L,
            lightColor = BLUE,
        )
        persistInitial(libraryOf(theme, other, active = "theme_a"))
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        assertEquals("theme_a", session.target.themeId)
        assertTrue(repository.update { it.copy(activeThemeId = "theme_b") }.isSuccess)
        val result = facade.saveForTarget(session.target, session.configuration) {
            session.configuration.recolor(RED)
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        facade.releaseEditSession(session)
        assertEquals("theme_b", repository.library.value.activeThemeId)
        assertEquals(1L, repository.library.value.findTheme("theme_b")!!.revision)
        assertEquals(BLUE, repository.library.value.findTheme("theme_b")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(RED, repository.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(BLUE, reopened.library.value.findTheme("theme_b")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(RED, reopened.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
    }

    @Test
    fun deletedTargetRollsBackReadingAndPublishedDraft() = runBlocking<Unit> {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_original",
        )
        writeAsset("bg_original", 11)
        persistInitial(libraryOf(theme, active = "theme_a", reading = ReadingPreferences(textScale = 1.2f)))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val draft = ThemeImageDraft("draft_deleted", ThemeMode.LIGHT)
        val draftFile = store.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(31))
        store.registerDraft(draft.draftId)
        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        val beforeDelete = repository.library.value
        val oldIndex = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        val result = facade.saveForTarget(session.target, session.configuration) { staging ->
            val image = staging.publish(draftFile).getOrThrow()
            session.configuration
                .recolor(RED)
                .withLightBackground(image)
                .copy(
                    conversationDetail = session.configuration.conversationDetail.copy(
                        textScale = 1.6f,
                    ),
                )
        }
        assertEquals(ThemeConfigurationSaveResult.TargetMissing("theme_a"), result)
        assertEquals(beforeDelete, repository.library.value)
        assertArrayEquals(oldIndex, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(1.2f, repository.library.value.readingPreferences.textScale)
        assertTrue(draftFile.exists())
        assertTrue(
            assetsDir.listFiles().orEmpty().none { it.name.startsWith("theme_") },
        )
        assertTrue(assetFile("bg_original").exists())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(beforeDelete, reopened.library.value)
        assertEquals(1.2f, reopened.library.value.readingPreferences.textScale)
        facade.releaseEditSession(session)
        store.discardDraft(draft)
    }

    @Test
    fun conflictRollsBackReadingUnrelatedVisualAndDraftImage() = runBlocking<Unit> {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = custom("#FF111111"),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        assertTrue(facade.update { it.recolor(BLUE) }.isSuccess)
        val before = repository.library.value
        val oldIndex = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        val draft = ThemeImageDraft("draft_conflict", ThemeMode.LIGHT)
        val draftFile = store.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(32))
        store.registerDraft(draft.draftId)
        val result = facade.saveForTarget(session.target, session.configuration) { staging ->
            val image = staging.publish(draftFile).getOrThrow()
            val changed = session.configuration.recolor(RED).withLightBackground(image)
            changed.copy(
                conversationDetail = changed.conversationDetail.copy(
                    dark = changed.conversationDetail.dark.copy(
                        receivedBubbleColor = custom("#FF00AA00"),
                    ),
                    textScale = 1.6f,
                ),
            )
        }
        assertTrue(result is ThemeConfigurationSaveResult.Conflict)
        assertEquals(before, repository.library.value)
        assertArrayEquals(oldIndex, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(1f, repository.library.value.readingPreferences.textScale)
        assertTrue(draftFile.exists())
        assertTrue(
            assetsDir.listFiles().orEmpty().none { it.name.startsWith("theme_") },
        )
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(before, reopened.library.value)
        facade.releaseEditSession(session)
        store.discardDraft(draft)
    }

    @Test
    fun delayedLoadSessionAndSnapshotWaitThenSaveReopen() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = custom("#FF112233"),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        fs.readGate = {
            entered.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
        }
        val repository = newRepository(Dispatchers.Unconfined)
        val facade = newFacade(repository)
        val loadJob = testScope(Dispatchers.Default).launch { repository.ensureLoaded() }
        try {
            withTimeout(5000) { entered.await() }
            val session = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.captureEditSession()
            }
            val snapshot = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                repository.acquireAssetSnapshot()
            }
            assertFalse(session.isCompleted)
            assertFalse(snapshot.isCompleted)
            release.countDown()
            val edit = withTimeout(5000) { session.await() }.getOrThrow()
            val pin = withTimeout(5000) { snapshot.await() }
            try {
                assertEquals("theme_a", edit.target.themeId)
                assertEquals(custom("#FF112233"), edit.configuration.conversationDetail.light.sentBubbleColor)
                assertEquals("theme_a", pin.library.activeThemeId)
                val result = facade.saveForTarget(edit.target, edit.configuration) {
                    edit.configuration.recolor(RED)
                }
                assertTrue(result is ThemeConfigurationSaveResult.Saved)
            } finally {
                pin.release()
                facade.releaseEditSession(edit)
            }
        } finally {
            release.countDown()
            withTimeout(5000) { loadJob.join() }
        }
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(RED, reopened.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(1L, reopened.library.value.findTheme("theme_a")!!.revision)
    }

    @Test
    fun existingLibraryKeepsItsVisualsAndReadingAgainstValidLegacy() = runBlocking {
        val theme = detailTheme(
            id = "theme_keep",
            installedAt = 1000L,
            lightBg = "bg_keep",
            lightColor = custom("#FF112233"),
        )
        writeAsset("bg_keep", 33)
        persistInitial(
            libraryOf(
                theme,
                active = "theme_keep",
                reading = ReadingPreferences(showSimInfo = true, inputPlaceholder = "新库", textScale = 1.2f),
            ),
        )
        legacy.json = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {"type": "CUSTOM_ARGB", "value": "#FFAA0000"},
                  "backgroundImage": {"assetId": "bg_legacy"}
                },
                "showSimInfo": false,
                "inputPlaceholder": "旧库",
                "textScale": 1.6
              }
            }
        """.trimIndent()
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Ready)
        assertEquals(listOf("builtin", "theme_keep"), repository.library.value.installedThemes.map { it.id })
        assertEquals("theme_keep", repository.library.value.activeThemeId)
        assertEquals(setOf(ref("bg_keep")), repository.library.value.referencedAssets())
        assertEquals(custom("#FF112233"), repository.library.value.findTheme("theme_keep")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(ref("bg_keep"), repository.library.value.findTheme("theme_keep")!!
            .effectiveVisuals().detail.backgrounds.light.image)
        assertEquals(ReadingPreferences(true, "新库", 1.2f), repository.library.value.readingPreferences)
        assertArrayEquals(byteArrayOf(33), assetFile("bg_keep").readBytes())
        assertFalse(assetFile("bg_legacy").exists())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(repository.library.value, reopened.library.value)
    }

    @Test
    fun unsupportedAtomicMoveExceptionsKeepNonEmptyIndexAndImages() = runBlocking {
        listOf("atomic", "exists").forEach { kind ->
            val root = temporary.newFolder("index_$kind")
            val assets = temporary.newFolder("assets_$kind")
            val normalStorage = ThemeLibraryStorage(
                rootDir = root,
                moshi = createThemeMoshi(),
                legacySource = FakeLegacySource(),
                fs = DefaultThemeFileSystem,
            )
            val theme = detailTheme("theme_a", installedAt = 1000L, lightBg = "bg_atomic")
            File(assets, "bg_atomic.webp").writeBytes(byteArrayOf(44))
            assertTrue(
                normalStorage.persist(libraryOf(theme, active = "theme_a")).isSuccess,
            )
            val oldBytes = root.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
            val throwingFs = JvmThemeFileSystem { source, target ->
                if (kind == "atomic") {
                    throw AtomicMoveNotSupportedException(source.path, target.path, "injected")
                }
                throw FileAlreadyExistsException(target.path)
            }
            val throwingStorage = ThemeLibraryStorage(
                rootDir = root,
                moshi = createThemeMoshi(),
                legacySource = FakeLegacySource(),
                fs = throwingFs,
            )
            val repository = ThemeLibraryRepositoryImpl(
                storage = throwingStorage,
                assets = ThemeAssetStore(assets, temporary.newFolder("drafts_$kind"), throwingFs),
                scope = testScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
            )
            assertTrue(repository.ensureLoaded().isSuccess)
            val before = repository.library.value
            val result = repository.update {
                it.copy(readingPreferences = ReadingPreferences(textScale = 1.5f))
            }
            assertTrue("$kind 异常应向上传递", result.isFailure)
            assertArrayEquals(oldBytes, root.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
            assertArrayEquals(byteArrayOf(44), File(assets, "bg_atomic.webp").readBytes())
            assertEquals(before, repository.library.value)
            assertTrue(root.listFiles().orEmpty().none { it.name.contains(".tmp-") })
            val reopened = ThemeLibraryRepositoryImpl(
                storage = ThemeLibraryStorage(
                    rootDir = root,
                    moshi = createThemeMoshi(),
                    legacySource = FakeLegacySource(),
                    fs = DefaultThemeFileSystem,
                ),
                assets = ThemeAssetStore(assets, temporary.newFolder("drafts_reopen_$kind")),
                scope = testScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
            )
            assertTrue(reopened.ensureLoaded().isSuccess)
            assertEquals("theme_a", reopened.library.value.activeThemeId)
            assertArrayEquals(byteArrayOf(44), File(assets, "bg_atomic.webp").readBytes())
        }
    }

    @Test
    fun queuedGenericUpdateAfterActiveDeleteOnlyChangesReading() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = GREEN,
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val gate = oneShotIndexGate()
        val remove = async(Dispatchers.Default) {
            repository.update { it.deleteTheme("theme_a") }
        }
        val scale = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.update { old ->
                    old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
                }
            }
            assertFalse("活动项删除提交前排队 update 不应完成", action.isCompleted)
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { remove.await() }.isSuccess)
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        assertEquals(BUILTIN_THEME_ID, repository.library.value.activeThemeId)
        assertNull(repository.library.value.findTheme("theme_a"))
        assertEquals(1.4f, repository.library.value.readingPreferences.textScale)
        assertEquals(InstalledTheme.builtin(), repository.library.value.activeTheme())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(BUILTIN_THEME_ID, reopened.library.value.activeThemeId)
        assertNull(reopened.library.value.findTheme("theme_a"))
        assertEquals(1.4f, reopened.library.value.readingPreferences.textScale)
    }

    @Test
    fun unadoptedAndEquivalentStagedAssetsRollBack() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val before = repository.library.value
        val unadoptedDraft = ThemeImageDraft("draft_unadopted", ThemeMode.LIGHT)
        val unadoptedFile = store.draftFileForWrite(unadoptedDraft.draftId)!!
        unadoptedFile.writeBytes(byteArrayOf(1))
        store.registerDraft(unadoptedDraft.draftId)
        var unadopted: ThemeImageReference? = null
        val unchanged = repository.updateWithAssets(
            prepare = { staging ->
                unadopted = staging.publish(unadoptedFile).getOrThrow()
            },
            transform = { current -> current },
        )
        assertTrue(unchanged.isSuccess)
        assertNotNull(unadopted)
        assertNull(store.resolve(unadopted!!))
        assertTrue(unadoptedFile.exists())
        store.discardDraft(unadoptedDraft)
        assertFalse(unadoptedFile.exists())
        assertEquals(before, repository.library.value)
        val throwingDraft = ThemeImageDraft("draft_throwing", ThemeMode.LIGHT)
        val throwingFile = store.draftFileForWrite(throwingDraft.draftId)!!
        throwingFile.writeBytes(byteArrayOf(2))
        store.registerDraft(throwingDraft.draftId)
        var published: ThemeImageReference? = null
        val throwing = repository.updateWithAssets(
            prepare = { staging -> published = staging.publish(throwingFile).getOrThrow() },
            transform = { error("injected transform failure") },
        )
        assertTrue(throwing.isFailure)
        assertNotNull(published)
        assertNull(store.resolve(published!!))
        assertTrue(throwingFile.exists())
        store.discardDraft(throwingDraft)
        assertEquals(before, repository.library.value)
        assertTrue(assetsDir.listFiles().orEmpty().none { it.name.contains(".tmp-") })
    }

    private fun seedOriginalAndOverrideTheme() {
        writeAsset("bg_original", 11)
        writeAsset("bg_old_override", 12)
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_original",
            lightColor = GREEN,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("bg_old_override")),
                    ),
                ),
            ),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
    }

    private fun assertSavedColorBackgroundAndScale(repository: ThemeLibraryRepositoryImpl) {
        val library = repository.library.value
        val active = library.activeTheme()
        assertEquals(RED, active.effectiveVisuals().detail.light.sentBubbleColor)
        val image = active.effectiveVisuals().detail.backgrounds.light.image
        assertNotNull(image)
        assertNotNull(newAssetStore().resolve(image!!))
        assertEquals(1.4f, library.readingPreferences.textScale)
        assertArrayEquals(byteArrayOf(11), assetFile("bg_original").readBytes())
        assertFalse(assetFile("bg_old_override").exists())
        assertTrue(image.assetId != "bg_old_override")
    }

    private fun oneShotIndexGate(): Gate {
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val armed = AtomicBoolean(true)
        fs.moveGate = { target ->
            if (target.name == THEME_LIBRARY_FILE_NAME && armed.compareAndSet(true, false)) {
                entered.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
            }
        }
        return Gate(entered, release)
    }

    private fun newStorage(): ThemeLibraryStorage = ThemeLibraryStorage(
        rootDir = indexDir,
        moshi = createThemeMoshi(),
        legacySource = legacy,
        fs = fs,
        newThemeId = { "created" },
        installedAt = { 2000L },
    )

    private fun newAssetStore(
        newAssetId: () -> String = { "theme_${UUID.randomUUID()}" },
    ): ThemeAssetStore = ThemeAssetStore(
        assetsDir = assetsDir,
        draftsDir = draftsDir,
        fs = fs,
        newAssetId = newAssetId,
    )

    private fun newRepository(
        dispatcher: CoroutineDispatcher,
    ): ThemeLibraryRepositoryImpl = newRepository(newAssetStore(), dispatcher)

    private fun newRepository(
        store: ThemeAssetStore,
        dispatcher: CoroutineDispatcher,
    ): ThemeLibraryRepositoryImpl = ThemeLibraryRepositoryImpl(
        storage = newStorage(),
        assets = store,
        scope = testScope(dispatcher),
        ioDispatcher = dispatcher,
    )

    private fun newFacade(repository: ThemeLibraryRepositoryImpl): ThemeConfigurationRepositoryImpl =
        ThemeConfigurationRepositoryImpl(
            libraryRepository = repository,
            scope = testScope(Dispatchers.Unconfined),
            newThemeId = { "created" },
            installedAt = { 2000L },
        )

    private fun testScope(dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(dispatcher).also { scopes += it }

    private fun persistInitial(library: ThemeLibrary) {
        assertTrue(newStorage().persist(library).isSuccess)
    }

    private fun writeAsset(id: String, value: Int) {
        File(assetsDir, "$id.webp").writeBytes(byteArrayOf(value.toByte()))
    }

    private fun assetFile(id: String): File = File(assetsDir, "$id.webp")

    private fun ref(id: String): ThemeImageReference = ThemeImageReference(id)

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun ThemeConfiguration.recolor(color: ThemeColorReference): ThemeConfiguration =
        copy(
            conversationDetail = conversationDetail.copy(
                light = conversationDetail.light.copy(sentBubbleColor = color),
            ),
        )

    private fun ThemeConfiguration.withLightBackground(
        image: ThemeImageReference,
    ): ThemeConfiguration = copy(
        conversationDetail = conversationDetail.copy(
            light = conversationDetail.light.copy(backgroundImage = image),
        ),
    )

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
        override fun readLegacyConfigurationJson(): String? = json
        override fun readLegacyTextScale(): Float? = null
        override fun clearLegacyConfiguration() { json = null }
        override fun clearLegacyTextScale() = Unit
    }

    private class Gate(
        val entered: CompletableDeferred<Unit>,
        val release: CountDownLatch,
    )

    private class TestFileSystem : ThemeFileSystem {
        private val delegate = DefaultThemeFileSystem
        @Volatile var moveGate: ((File) -> Unit)? = null
        @Volatile var publishGate: ((File) -> Unit)? = null
        @Volatile var readGate: (() -> Unit)? = null
        @Volatile var lateCollision: Boolean = false

        override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)
        override fun exists(file: File): Boolean = delegate.exists(file)
        override fun readBytes(file: File): ByteArray {
            readGate?.invoke()
            return delegate.readBytes(file)
        }
        override fun writeBytes(file: File, bytes: ByteArray) = delegate.writeBytes(file, bytes)
        override fun copyFile(source: File, target: File) = delegate.copyFile(source, target)
        override fun moveAtomically(source: File, target: File) {
            moveGate?.invoke(target)
            delegate.moveAtomically(source, target)
        }
        override fun publishNoReplace(source: File, target: File) {
            publishGate?.invoke(target)
            if (lateCollision) {
                target.writeBytes(byteArrayOf(19))
            }
            delegate.publishNoReplace(source, target)
        }
        override fun delete(file: File): Boolean = delegate.delete(file)
        override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
    }

    private companion object {
        private const val THEME_LIBRARY_FILE_NAME = "library.json"
        private val GREEN = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF00AA00")
        private val BLUE = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF0000BB")
        private val RED = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFCC0000")
    }
}
