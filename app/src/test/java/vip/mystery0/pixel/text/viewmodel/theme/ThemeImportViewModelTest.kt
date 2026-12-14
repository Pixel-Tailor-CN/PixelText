package vip.mystery0.pixel.text.viewmodel.theme

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.DefaultThemeFileSystem
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentPreFilterResult
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentRawInput
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentRejectReason
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentResult
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.data.theme.ThemeLibraryStorage
import vip.mystery0.pixel.text.data.theme.ThemePackageCodec
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.buildValidPackageBytes
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageUriGateway
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenException
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenFailureReason
import vip.mystery0.pixel.text.data.theme.createThemeMoshi
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageRepository
import vip.mystery0.pixel.text.viewmodel.ThemeImportEntryMode
import vip.mystery0.pixel.text.viewmodel.ThemeImportErrorReason
import vip.mystery0.pixel.text.viewmodel.ThemeImportEvent
import vip.mystery0.pixel.text.viewmodel.ThemeImportNameError
import vip.mystery0.pixel.text.viewmodel.ThemeImportPhase
import vip.mystery0.pixel.text.viewmodel.ThemeImportViewModel

/**
 * 覆盖 5B 导入会话编排：首次取消、迟到结果释放、只安装不切换、重复状态、错误分类、并发删除与退出清理。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ThemeImportViewModelTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var workDir: File
    private lateinit var scratchDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private lateinit var packageRepository: ThemePackageRepositoryImpl
    private lateinit var highContrast: MutableStateFlow<Boolean>
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var testDispatcher: CoroutineDispatcher
    private val scopes = mutableListOf<CoroutineScope>()
    private val seq = AtomicInteger(0)
    private var clock = 1_700_000_000_000L

    @Before
    fun setUp() {
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
        workDir = temporary.newFolder("work")
        scratchDir = temporary.newFolder("scratch")
        testDispatcher = executor.asCoroutineDispatcher()
        highContrast = MutableStateFlow(false)
        assetStore = ThemeAssetStore(assetsDir, draftsDir, DefaultThemeFileSystem)
        assetRepository = object : ThemeAssetRepository {
            override suspend fun createDraftBackground(mode: ThemeMode, sourceUri: String): Result<ThemeImageDraft> =
                error("unused")
            override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> =
                assetStore.publishDraft(draft)
            override fun discardDraft(draft: ThemeImageDraft) {
                assetStore.discardDraft(draft)
            }
            override fun resolve(reference: ThemeImageReference): File? = assetStore.resolve(reference)
            override fun resolve(draft: ThemeImageDraft): File? = assetStore.resolve(draft)
            override suspend fun cleanStaleDrafts() = Unit
        }
        val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        libraryRepository = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(indexDir, createThemeMoshi(), null),
            assets = assetStore,
            scope = repoScope,
            ioDispatcher = Dispatchers.IO,
        )
        packageRepository = ThemePackageRepositoryImpl(
            libraryRepository = libraryRepository,
            assetRepository = assetRepository,
            codec = ThemePackageCodec(imageProcessor = imageProcessor),
            imageProcessor = imageProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
            newThemeId = { "imported_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )
        runBlocking {
            ThemeLibraryStorage(indexDir, createThemeMoshi(), null).persist(ThemeLibrary()).getOrThrow()
            assertTrue(libraryRepository.ensureLoaded().isSuccess)
        }
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
        executor.shutdownNow()
    }

    private fun newViewModel(
        repoOverride: ThemePackageRepository = packageRepository,
        resolveExternalIntent: suspend (ExternalThemeIntentRawInput) -> ExternalThemeIntentResult = { raw ->
            vip.mystery0.pixel.text.data.theme.ThemePackageExternalIntentParser.completeWithProviderInfo(
                raw = raw,
                resolvedProviderMimeType = "application/vnd.pixeltext.theme+zip",
                resolvedProviderPackage = "com.external.app",
            )
        },
        openStream: suspend (String) -> InputStream,
    ): ThemeImportViewModel {
        val vmScope = CoroutineScope(SupervisorJob() + testDispatcher).also { scopes += it }
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        val gateway = object : ThemePackageUriGateway {
            override suspend fun openImportInputStream(uriString: String): InputStream = openStream(uriString)
            override suspend fun writeExportToSaf(uriString: String, write: suspend (OutputStream) -> Result<Long>): Result<Long> =
                error("unused")
            override suspend fun resolveExternalIntent(raw: ExternalThemeIntentRawInput): ExternalThemeIntentResult =
                resolveExternalIntent(raw)
        }
        return ThemeImportViewModel(
            packageRepository = repoOverride,
            libraryRepository = libraryRepository,
            highTextContrast = highContrast,
            uriGateway = gateway,
            cleanupScope = cleanupScope,
            sessionScopeOverride = vmScope,
            ioDispatcher = Dispatchers.IO,
        )
    }

    private fun samplePackageBytes(
        name: String = "山茶",
        author: String? = "清禾",
        seed: Int = 0xFF9A3F5B.toInt(),
        withAsset: Boolean = true,
    ): ByteArray {
        val assets = if (withAsset) {
            mapOf("bg_1" to createCleanStaticWebp(120, 120, "camellia-$name"))
        } else {
            emptyMap()
        }
        val bgJson = if (withAsset) {
            """{"light":{"kind":"IMAGE","assetId":"bg_1"},"dark":{"kind":"IMAGE","assetId":"bg_1"},"useSameBackgroundImage":true,"sharedBackgroundImageMode":"LIGHT"}"""
        } else {
            """{"light":{"kind":"NONE"},"dark":{"kind":"NONE"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"}"""
        }
        val themeJson = """
            {
              "themeVersion": 1,
              "colorSource": {"kind":"FIXED_SEED","paletteVersion":1,"useSameSeed":true,"lightSeedColor":$seed,"darkSeedColor":$seed},
              "globalBackground": $bgJson,
              "list": {
                "light": {},
                "dark": {},
                "backgrounds": {"light":{"kind":"INHERIT"},"dark":{"kind":"INHERIT"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"}
              },
              "detail": {
                "light": {},
                "dark": {},
                "backgrounds": {"light":{"kind":"INHERIT"},"dark":{"kind":"INHERIT"},"useSameBackgroundImage":false,"sharedBackgroundImageMode":"LIGHT"},
                "tintFromBackgroundImage": false
              }
            }
        """.trimIndent()
        return buildValidPackageBytes(
            tempDir = scratchDir,
            name = name,
            author = author,
            description = "测试主题",
            themeJson = themeJson,
            assets = assets,
        ).readBytes()
    }

    private suspend fun awaitPhase(
        vm: ThemeImportViewModel,
        predicate: (ThemeImportPhase) -> Boolean,
    ): ThemeImportPhase = withTimeout(5_000) {
        while (true) {
            val phase = vm.uiState.value.phase
            if (predicate(phase)) return@withTimeout phase
            kotlinx.coroutines.yield()
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    private suspend fun awaitWorkDirClean() = withTimeout(5_000) {
        while (workDir.listFiles().orEmpty().isNotEmpty()) {
            kotlinx.coroutines.yield()
        }
    }

    @Test
    fun internalInitialCancelNavigatesBackWithoutModifyingLibrary() = runBlocking {
        val vm = newViewModel { error("should not open") }
        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked(uriString = null, isInitialPick = true)
            val event = withTimeout(5_000) { events.receive() }
            assertEquals(ThemeImportEvent.NavigateBack, event)
            assertEquals(1, libraryRepository.library.value.installedThemes.size)
            assertEquals(BUILTIN_THEME_ID, libraryRepository.library.value.activeThemeId)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun reselectCancelOnErrorKeepsErrorStateWithoutNavigatingBack() = runBlocking {
        val vm = newViewModel { ByteArrayInputStream("not a zip".toByteArray()) }
        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked(uriString = "content://doc/bad.pttheme", isInitialPick = true)
            val invalid = awaitPhase(vm) { it is ThemeImportPhase.Invalid } as ThemeImportPhase.Invalid
            assertEquals(ThemeImportErrorReason.CORRUPT_OR_INCOMPLETE, invalid.reason)

            vm.onDocumentPicked(uriString = null, isInitialPick = false)
            assertTrue(events.tryReceive().isFailure)
            assertTrue(vm.uiState.value.phase is ThemeImportPhase.Invalid)
            awaitWorkDirClean()
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun installOnlyAddsThemeWithoutActivatingAndInstallAndActivateSwitchesActive() = runBlocking {
        val pkg1 = samplePackageBytes(name = "山茶", seed = 0xFF9A3F5B.toInt())
        val pkg2 = samplePackageBytes(name = "青苔", seed = 0xFF2E6B2E.toInt())
        val files = mapOf("content://doc/1" to pkg1, "content://doc/2" to pkg2)
        val vm = newViewModel { uri -> ByteArrayInputStream(files.getValue(uri)) }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/1", isInitialPick = true)
            val ready1 = awaitPhase(vm) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
            assertNull(ready1.duplicateMatch)
            assertEquals("山茶", ready1.metadata.name)
            assertNotNull(vm.resolvePreviewAsset(ready1.previewVisuals.globalBackground.light.image!!))
            // 安装前绝不能写库
            assertEquals(1, libraryRepository.library.value.installedThemes.size)

            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val event1 = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed
            assertFalse(event1.activated)
            assertEquals(2, libraryRepository.library.value.installedThemes.size)
            assertEquals(BUILTIN_THEME_ID, libraryRepository.library.value.activeThemeId)
            assertNotNull(libraryRepository.library.value.findTheme(event1.themeId))
            awaitWorkDirClean()

            // 第二次安装并应用
            vm.onDocumentPicked("content://doc/2", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }
            vm.install(ThemePackageInstallMode.INSTALL_AND_ACTIVATE)
            val event2 = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed
            assertTrue(event2.activated)
            assertEquals(event2.themeId, libraryRepository.library.value.activeThemeId)
            assertEquals(3, libraryRepository.library.value.installedThemes.size)
            awaitWorkDirClean()
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun sameNameDifferentContentSuggestsDistinguishedNameAndCoexists() = runBlocking {
        val pkgA = samplePackageBytes(name = "山茶", seed = 0xFF9A3F5B.toInt())
        val pkgB = samplePackageBytes(name = "山茶", seed = 0xFF1A73E8.toInt())
        val files = mapOf("content://doc/a" to pkgA, "content://doc/b" to pkgB)
        val vm = newViewModel { uri -> ByteArrayInputStream(files.getValue(uri)) }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/a", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            withTimeout(5_000) { events.receive() }

            vm.onDocumentPicked("content://doc/b", isInitialPick = true)
            val readyB = awaitPhase(vm) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
            assertNull(readyB.duplicateMatch)
            assertTrue(readyB.hasSameNameConflict)
            assertEquals("山茶 (2)", readyB.suggestedDisplayName)
            assertEquals("山茶 (2)", readyB.inputDisplayName)

            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val completed = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed
            assertEquals("山茶 (2)", completed.displayName)
            assertEquals(3, libraryRepository.library.value.installedThemes.size)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun duplicateOriginalShowsLocalNameOverrideStatusAndSwitchPreservesOverrides() = runBlocking {
        val pkg = samplePackageBytes(name = "山茶", seed = 0xFF9A3F5B.toInt())
        val vm = newViewModel { ByteArrayInputStream(pkg) }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/orig", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val firstInstall = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed

            // 给已安装条目重命名并添加个人修改（保持内置默认仍为当前活动主题）
            libraryRepository.update { lib ->
                lib.renameTheme(firstInstall.themeId, "我的山茶")
                    .updateThemeOverrides(firstInstall.themeId) { overrides ->
                        overrides.copy(
                            colorSource = overrides.colorSource.copy(lightSeedColor = 0xFF00695C.toInt()),
                        )
                    }
            }.getOrThrow()

            // 再次导入相同原版
            vm.onDocumentPicked("content://doc/repack", isInitialPick = true)
            val dupReady = awaitPhase(vm) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
            val match = dupReady.duplicateMatch
            assertNotNull(match)
            assertEquals(firstInstall.themeId, match!!.themeId)
            assertEquals("我的山茶", match.displayName)
            assertTrue(match.hasVisualOverrides)
            assertFalse(match.isActive)
            assertEquals("山茶 (2)", dupReady.inputDisplayName)

            // 切换到已有主题必须保留本地别名和个人修改
            vm.switchToExisting()
            val switched = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed
            assertTrue(switched.switchedExisting)
            assertEquals(firstInstall.themeId, libraryRepository.library.value.activeThemeId)
            val preserved = libraryRepository.library.value.findTheme(firstInstall.themeId)!!
            assertEquals("我的山茶", preserved.displayName)
            assertEquals(0xFF00695C.toInt(), preserved.overrides.colorSource.lightSeedColor)
            awaitWorkDirClean()
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun duplicateSaveAsCopyValidatesNameAndCreatesIndependentEntry() = runBlocking {
        val pkg = samplePackageBytes(name = "山茶", seed = 0xFF9A3F5B.toInt())
        val vm = newViewModel { ByteArrayInputStream(pkg) }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/1", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val firstInstall = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed

            vm.onDocumentPicked("content://doc/2", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }

            // 非法名称阻断提交
            vm.onDisplayNameChange("   ")
            val blankState = vm.uiState.value.phase as ThemeImportPhase.Ready
            assertEquals(ThemeImportNameError.REQUIRED, blankState.nameValidationError)
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            assertTrue(events.tryReceive().isFailure)
            assertEquals(2, libraryRepository.library.value.installedThemes.size)

            vm.onDisplayNameChange("山茶副本")
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val copyCompleted = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed
            assertFalse(copyCompleted.switchedExisting)
            assertTrue(copyCompleted.themeId != firstInstall.themeId)
            assertEquals(3, libraryRepository.library.value.installedThemes.size)
            awaitWorkDirClean()
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun lateInspectionResultIsDiscardedAndReleasedWhenSupersededOrCancelled() = runBlocking {
        val slowPrepared = CompletableDeferred<Pair<Job, ThemePackageImportSession>>()
        val slowReturnGate = CompletableDeferred<Unit>()
        val slowReturned = CompletableDeferred<String>()
        val pkgSlow = samplePackageBytes(name = "慢包", seed = 0xFF112233.toInt())
        val pkgFast = samplePackageBytes(name = "快包", seed = 0xFF334455.toInt())

        val gatedRepo = object : ThemePackageRepository by packageRepository {
            override suspend fun prepareImport(openInputStream: suspend () -> InputStream?): Result<ThemePackageImportSession> {
                val bytes = openInputStream()!!.use { it.readBytes() }
                val isSlow = bytes.contentEquals(pkgSlow)
                return if (isSlow) {
                    val session = packageRepository.prepareImport { ByteArrayInputStream(bytes) }.getOrThrow()
                    slowPrepared.complete(currentCoroutineContext().job to session)
                    withContext(NonCancellable) { withTimeout(10_000) { slowReturnGate.await() } }
                    slowReturned.complete(session.sessionId)
                    Result.success(session)
                } else {
                    packageRepository.prepareImport { ByteArrayInputStream(bytes) }
                }
            }
        }
        val vm = newViewModel(repoOverride = gatedRepo) { uri ->
            if (uri == "content://doc/slow") ByteArrayInputStream(pkgSlow) else ByteArrayInputStream(pkgFast)
        }

        vm.onDocumentPicked("content://doc/slow", isInitialPick = true)
        val (slowJob, lateSession) = withTimeout(5_000) { slowPrepared.await() }
        val fastReady = try {
            assertFalse(lateSession.isReleased)
            assertTrue(vm.uiState.value.phase is ThemeImportPhase.Validating)
            vm.onDocumentPicked("content://doc/fast", isInitialPick = false)
            val ready = awaitPhase(vm) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
            assertEquals("快包", ready.metadata.name)
            assertEquals(setOf(ready.sessionId, lateSession.sessionId), workDir.list()!!.toSet())
            ready
        } finally {
            slowReturnGate.complete(Unit)
        }
        // 慢会话真实返回并结束处理之后，再等独立清理协程释放落盘目录。
        withTimeout(5_000) {
            assertEquals(lateSession.sessionId, slowReturned.await())
            slowJob.join()
            while (!lateSession.isReleased || File(workDir, lateSession.sessionId).exists()) {
                kotlinx.coroutines.yield()
            }
        }
        assertEquals(listOf(fastReady.sessionId), workDir.list()!!.toList())
        val currentReady = vm.uiState.value.phase as ThemeImportPhase.Ready
        assertEquals(fastReady.sessionId, currentReady.sessionId)
        assertEquals("快包", currentReady.metadata.name)
        val fastAsset = vm.resolvePreviewAsset(currentReady.previewVisuals.globalBackground.light.image!!)
        assertNotNull(fastAsset)
        assertArrayEquals(createCleanStaticWebp(120, 120, "camellia-快包"), fastAsset!!.readBytes())

        // 退出后全部暂存清空
        vm.dismissAndRelease()
        awaitWorkDirClean()
    }

    @Test
    fun cancelDuringValidationReleasesStagingAndLeavesLibraryUntouched() = runBlocking {
        val streamGate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        val pkg = samplePackageBytes(name = "待取消")
        val vm = newViewModel {
            entered.complete(Unit)
            streamGate.await()
            ByteArrayInputStream(pkg)
        }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/cancel", isInitialPick = true)
            withTimeout(5_000) { entered.await() }
            assertTrue(vm.uiState.value.phase is ThemeImportPhase.Validating)

            vm.cancelValidation()
            val back = withTimeout(5_000) { events.receive() }
            assertEquals(ThemeImportEvent.NavigateBack, back)

            streamGate.complete(Unit)
            awaitWorkDirClean()
            assertEquals(1, libraryRepository.library.value.installedThemes.size)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun externalPermissionDeniedRejectsAndMapsErrorAndExitReleasesSession() = runBlocking {
        val pkg = samplePackageBytes(name = "外部包")
        val vm = newViewModel { uri ->
            when (uri) {
                "content://ext/denied" -> throw ThemePackageException(
                    ThemePackageFailureReason.IO_ERROR,
                    cause = ThemeUriOpenException(ThemeUriOpenFailureReason.PERMISSION_DENIED),
                )
                "content://ext/ok" -> ByteArrayInputStream(pkg)
                else -> error("unexpected uri")
            }
        }

        vm.startExternalImport(ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER))
        assertEquals(ThemeImportEntryMode.EXTERNAL, vm.uiState.value.entryMode)
        val rejectedPhase = vm.uiState.value.phase as ThemeImportPhase.Invalid
        assertEquals(ThemeImportErrorReason.DISALLOWED_SOURCE, rejectedPhase.reason)

        vm.startExternalImport(ExternalThemeIntentResult.Accepted("content://ext/denied"))
        val deniedPhase = awaitPhase(vm) { it is ThemeImportPhase.Invalid } as ThemeImportPhase.Invalid
        assertEquals(ThemeImportErrorReason.PERMISSION_DENIED, deniedPhase.reason)

        vm.startExternalImport(ExternalThemeIntentResult.Accepted("content://ext/ok"))
        val okPhase = awaitPhase(vm) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
        assertEquals("外部包", okPhase.metadata.name)
        assertTrue(workDir.listFiles().orEmpty().isNotEmpty())

        vm.dismissAndRelease()
        awaitWorkDirClean()
    }

    @Test
    fun concurrentDeleteBeforeSwitchToExistingReportsTargetMissingWithoutSilentFallback() = runBlocking {
        val pkg = samplePackageBytes(name = "山茶")
        val vm = newViewModel { ByteArrayInputStream(pkg) }

        val events = kotlinx.coroutines.channels.Channel<ThemeImportEvent>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.onDocumentPicked("content://doc/1", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }
            vm.install(ThemePackageInstallMode.INSTALL_ONLY)
            val first = withTimeout(5_000) { events.receive() } as ThemeImportEvent.Completed

            vm.onDocumentPicked("content://doc/2", isInitialPick = true)
            awaitPhase(vm) { it is ThemeImportPhase.Ready }

            // 并发删除已安装目标
            libraryRepository.update { it.deleteTheme(first.themeId) }.getOrThrow()

            vm.switchToExisting()
            val failedReady = awaitPhase(vm) {
                it is ThemeImportPhase.Ready && it.commitError != null
            } as ThemeImportPhase.Ready
            assertEquals(ThemeImportErrorReason.TARGET_MISSING, failedReady.commitError)
            assertEquals(BUILTIN_THEME_ID, libraryRepository.library.value.activeThemeId)
            vm.dismissAndRelease()
            awaitWorkDirClean()
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun ensureExternalImportPreservesRotationSessionRevalidatesFreshVmAndPreventsSlowIntentRace() = runBlocking {
        val mintBytes = samplePackageBytes(name = "Mint")
        val inkBytes = samplePackageBytes(name = "Ink")
        val mintRaw = ExternalThemeIntentRawInput(
            action = "android.intent.action.VIEW",
            dataUriString = "content://ext.app/mint.pttheme",
            dataScheme = "content",
            dataAuthority = "ext.app",
            declaredMimeType = null,
            appPackageName = "vip.mystery0.pixel.text",
            hasExtraStream = false,
            clipDataCount = 0,
            clipDataUris = emptyList(),
        )
        val inkRaw = mintRaw.copy(dataUriString = "content://ext.app/ink.pttheme")
        var extractCalls = 0
        val resolveMintStarted = CompletableDeferred<Job>()
        val resolveMintReturned = CompletableDeferred<ExternalThemeIntentResult.Accepted>()
        val opened = mutableListOf<String>()
        val resolveMintGate = CompletableDeferred<Unit>()

        val vm1 = newViewModel(
            resolveExternalIntent = { raw ->
                val result = ExternalThemeIntentResult.Accepted(raw.dataUriString!!)
                if (raw.dataUriString == mintRaw.dataUriString) {
                    resolveMintStarted.complete(currentCoroutineContext().job)
                    withContext(NonCancellable) { withTimeout(10_000) { resolveMintGate.await() } }
                    resolveMintReturned.complete(result)
                }
                result
            },
        ) { uri ->
            opened += uri
            when (uri) {
                mintRaw.dataUriString -> ByteArrayInputStream(mintBytes)
                inkRaw.dataUriString -> ByteArrayInputStream(inkBytes)
                else -> error("unexpected uri=$uri")
            }
        }

        // 1) 同 VM 上再次调用 ensureExternalImport（配置旋转）必须是空操作，不重新发起解析
        vm1.ensureExternalImport {
            extractCalls++
            ExternalThemeIntentPreFilterResult.NeedsProviderCheck(mintRaw)
        }
        val slowJob = withTimeout(5_000) { resolveMintStarted.await() }
        val inkReady = try {
            vm1.ensureExternalImport {
                extractCalls++
                error("rotation must not re-extract intent on surviving VM")
            }
            assertEquals(1, extractCalls)

            // 2) 在旧 URI 仍等待后台查询时投递新 URI，先等新预览可用。
            vm1.startExternalImport(ExternalThemeIntentPreFilterResult.NeedsProviderCheck(inkRaw))
            val ready = awaitPhase(vm1) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
            assertEquals("Ink", ready.metadata.name)
            ready
        } finally {
            resolveMintGate.complete(Unit)
        }
        withTimeout(5_000) {
            assertEquals(mintRaw.dataUriString, resolveMintReturned.await().uriString)
            slowJob.join()
        }
        assertEquals(listOf(inkRaw.dataUriString), opened)
        assertEquals(inkReady.sessionId, (vm1.uiState.value.phase as ThemeImportPhase.Ready).sessionId)
        assertEquals(listOf(inkReady.sessionId), workDir.list()!!.toList())
        val afterRace = vm1.uiState.value.phase as ThemeImportPhase.Ready
        assertEquals("Ink", afterRace.metadata.name)
        assertTrue(libraryRepository.library.value.installedThemes.none { it.originalDisplayName == "Mint" || it.originalDisplayName == "Ink" })
        vm1.dismissAndRelease()
        awaitWorkDirClean()

        // 3) 模拟进程被杀后以 savedInstanceState != null 重建出全新 VM：再次 ensureExternalImport 重新校验仍在授权的 Intent
        val vmAfterDeath = newViewModel(
            resolveExternalIntent = { raw -> ExternalThemeIntentResult.Accepted(raw.dataUriString!!) },
        ) { uri ->
            if (uri == mintRaw.dataUriString) ByteArrayInputStream(mintBytes) else error("unexpected uri=$uri")
        }
        vmAfterDeath.ensureExternalImport {
            ExternalThemeIntentPreFilterResult.NeedsProviderCheck(mintRaw)
        }
        val restored = awaitPhase(vmAfterDeath) { it is ThemeImportPhase.Ready } as ThemeImportPhase.Ready
        assertEquals("Mint", restored.metadata.name)
        assertTrue(libraryRepository.library.value.installedThemes.none { it.originalDisplayName == "Mint" })
        vmAfterDeath.dismissAndRelease()
        awaitWorkDirClean()

        // 4) 若进程重建后原 URI 已失权，则明确报错而不是永久 Idle 转圈
        val vmRevoked = newViewModel(
            resolveExternalIntent = {
                ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.PERMISSION_DENIED)
            },
        ) { error("must not open stream when permission denied") }
        vmRevoked.ensureExternalImport {
            ExternalThemeIntentPreFilterResult.NeedsProviderCheck(mintRaw)
        }
        val revoked = awaitPhase(vmRevoked) { it is ThemeImportPhase.Invalid } as ThemeImportPhase.Invalid
        assertEquals(ThemeImportErrorReason.PERMISSION_DENIED, revoked.reason)
        vmRevoked.dismissAndRelease()
        awaitWorkDirClean()
    }
}
