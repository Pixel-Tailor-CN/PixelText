package vip.mystery0.pixel.text.viewmodel.theme

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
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
import vip.mystery0.pixel.text.data.theme.DefaultThemeFileSystem
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.data.theme.ThemeLibraryStorage
import vip.mystery0.pixel.text.data.theme.ThemePackageCodec
import vip.mystery0.pixel.text.data.theme.ThemePackageShareStore
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageUriGateway
import vip.mystery0.pixel.text.data.theme.ThemeSafDocumentWriter
import vip.mystery0.pixel.text.data.theme.createThemeMoshi
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.viewmodel.ThemeExportErrorReason
import vip.mystery0.pixel.text.viewmodel.ThemeExportEvent
import vip.mystery0.pixel.text.viewmodel.ThemeExportFeedback
import vip.mystery0.pixel.text.viewmodel.ThemeExportStep
import vip.mystery0.pixel.text.viewmodel.ThemeExportViewModel

/**
 * 覆盖 5B 双版本导出、重新冻结释放、缺图分流、并发冻结隔离、SAF 失败清理及目标切换隔离。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ThemeExportViewModelTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var cacheRoot: File
    private lateinit var shareDir: File
    private lateinit var workDir: File
    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private lateinit var packageRepository: ThemePackageRepositoryImpl
    private lateinit var shareStore: ThemePackageShareStore
    private lateinit var highContrast: MutableStateFlow<Boolean>
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var testDispatcher: CoroutineDispatcher
    private val scopes = mutableListOf<CoroutineScope>()
    private val seq = AtomicInteger(0)
    private var clock = 1_700_000_000_000L

    @Before
    fun setUp() {
        cacheRoot = temporary.newFolder("cache")
        shareDir = File(cacheRoot, ThemePackageShareStore.SHARE_DIR_NAME)
        workDir = File(cacheRoot, "theme_packages")
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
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
            newThemeId = { "theme_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )
        shareStore = ThemePackageShareStore(
            cacheRoot = cacheRoot,
            shareDir = shareDir,
            ioDispatcher = Dispatchers.IO,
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
        vmScope: CoroutineScope = CoroutineScope(SupervisorJob() + testDispatcher),
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        assetExists: (ThemeImageReference) -> Boolean = { assetRepository.resolve(it)?.isFile == true },
        deleteCreatedSaf: suspend (String) -> Unit = {},
        writeSaf: suspend (String, suspend (OutputStream) -> Result<Long>) -> Result<Long> = { _, _ ->
            error("unused")
        },
    ): ThemeExportViewModel {
        scopes += vmScope
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        val gateway = object : ThemePackageUriGateway {
            override suspend fun openImportInputStream(uriString: String): InputStream = error("unused")
            override suspend fun writeExportToSaf(
                uriString: String,
                write: suspend (OutputStream) -> Result<Long>,
            ): Result<Long> = writeSaf(uriString, write)
            override suspend fun deleteCreatedSafDocument(uriString: String) {
                deleteCreatedSaf(uriString)
            }
        }
        return ThemeExportViewModel(
            packageRepository = packageRepository,
            libraryRepository = libraryRepository,
            highTextContrast = highContrast,
            shareStore = shareStore,
            uriGateway = gateway,
            assetExists = assetExists,
            cleanupScope = cleanupScope,
            sessionScopeOverride = vmScope,
            ioDispatcher = ioDispatcher,
        )
    }

    private suspend fun awaitStep(
        vm: ThemeExportViewModel,
        predicate: (ThemeExportStep) -> Boolean,
    ): ThemeExportStep = withTimeout(5_000) {
        while (true) {
            val step = vm.uiState.value.step
            if (predicate(step)) return@withTimeout step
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
    fun noOverridesSkipsVersionSelectionAndPreparesOriginalDirectly() = runBlocking {
        val seaRef = assetStore.stageBytes(createCleanStaticWebp(100, 100, "sea")).getOrThrow()
        val theme = InstalledTheme(
            id = "theme_plain",
            displayName = "海风别名",
            originalDisplayName = "海风",
            publicInfo = ThemePublicInfo(author = "清禾"),
            source = ThemeSource.IMPORTED,
            installedAt = 10L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF0288D1.toInt()),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(seaRef),
                    dark = ThemeBackground.image(seaRef),
                    useSameBackgroundImage = true,
                ),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme) }.getOrThrow()

        val vm = newViewModel()
        vm.bindTarget("theme_plain")
        val confirm = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertEquals(ThemePackageExportVariant.ORIGINAL, confirm.variant)
        assertFalse(confirm.canReturnToSelection)
        assertEquals("海风", confirm.metadata.name)
        assertEquals(1, confirm.assetSummaries.size)
        assertNotNull(vm.resolveConfirmedAsset(confirm.assetSummaries.first().logicalId))

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun withOverridesRequiresVariantChoiceAndReFreezesOnEachModificationRequest() = runBlocking {
        val seaRef = assetStore.stageBytes(createCleanStaticWebp(100, 100, "sea")).getOrThrow()
        val catRef = assetStore.stageBytes(createCleanStaticWebp(120, 120, "cat")).getOrThrow()
        val theme = InstalledTheme(
            id = "theme_mod",
            displayName = "暖阳海风",
            originalDisplayName = "海风",
            publicInfo = ThemePublicInfo(author = "清禾"),
            source = ThemeSource.IMPORTED,
            installedAt = 20L,
            revision = 1L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF0288D1.toInt()),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(seaRef),
                    dark = ThemeBackground.image(seaRef),
                    useSameBackgroundImage = true,
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(catRef),
                    sharing = ThemeBackgroundSharingOverride(
                        useSameBackgroundImage = false,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme) }.getOrThrow()

        val vm = newViewModel()
        vm.bindTarget("theme_mod")
        val sel = awaitStep(vm) { it is ThemeExportStep.VersionSelection } as ThemeExportStep.VersionSelection
        assertEquals("海风 (清禾)", sel.provenance)

        // 先选原版进入确认页
        vm.selectVariant(ThemePackageExportVariant.ORIGINAL)
        vm.proceedFromSelection()
        val confirmOrig = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertEquals(ThemePackageExportVariant.ORIGINAL, confirmOrig.variant)
        assertEquals(1, confirmOrig.assetSummaries.size)
        val firstSessionDir = File(workDir, confirmOrig.sessionId)
        assertTrue(firstSessionDir.isDirectory)

        // 返回重选我的版本并编辑公开信息：旧预览会话目录必须释放，基于最新元数据重新冻结
        vm.backToSelection()
        awaitStep(vm) { it is ThemeExportStep.VersionSelection }
        withTimeout(5_000) {
            while (firstSessionDir.exists()) kotlinx.coroutines.yield()
        }
        vm.selectVariant(ThemePackageExportVariant.PERSONAL)
        vm.onPersonalNameChange("我的海风猫猫")
        vm.onPersonalAuthorChange("林屿")
        vm.onPersonalDescriptionChange("日间换成猫猫壁纸")
        vm.proceedFromSelection()

        val confirmPersonal = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertNotEquals(confirmOrig.sessionId, confirmPersonal.sessionId)
        assertEquals(ThemePackageExportVariant.PERSONAL, confirmPersonal.variant)
        assertEquals("我的海风猫猫", confirmPersonal.metadata.name)
        assertEquals("林屿", confirmPersonal.metadata.publicInfo.author)
        assertEquals("海风 (清禾)", confirmPersonal.metadata.publicInfo.source)
        assertEquals(2, confirmPersonal.assetSummaries.size)

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun confirmSessionIsFrozenEvenIfActiveThemeIsConcurrentlyEditedOrDeleted() = runBlocking {
        val seaBytes = createCleanStaticWebp(90, 90, "sea-frozen")
        val seaRef = assetStore.stageBytes(seaBytes).getOrThrow()
        val theme = InstalledTheme(
            id = "theme_frozen",
            displayName = "PRIVATE_LOCAL_ALIAS",
            originalDisplayName = "冻结海风",
            publicInfo = ThemePublicInfo(author = "清禾", description = "原版描述"),
            source = ThemeSource.IMPORTED,
            installedAt = 30L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF1A73E8.toInt()),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(seaRef),
                    dark = ThemeBackground.image(seaRef),
                    useSameBackgroundImage = true,
                ),
            ),
        )
        libraryRepository.update {
            it.copy(activeThemeId = "theme_frozen", installedThemes = it.installedThemes + theme)
        }.getOrThrow()

        val safBuffer = ByteArrayOutputStream()
        val vm = newViewModel { _, write ->
            write(safBuffer)
        }
        vm.bindTarget("theme_frozen")
        val confirm = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm

        // 确认后在后台删除该主题
        libraryRepository.update { lib ->
            lib.deleteTheme("theme_frozen")
        }.getOrThrow()
        assertNull(libraryRepository.library.value.findTheme("theme_frozen"))

        // SAF 写出和分享依然使用同一冻结会话，逐字节完全一致且可重新导入验证内容
        vm.exportToSaf("content://saf/frozen.pttheme")
        val afterSave = awaitStep(vm) {
            it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile
        } as ThemeExportStep.Confirm
        assertEquals(confirm.sessionId, afterSave.sessionId)
        val safBytes = safBuffer.toByteArray()
        assertTrue(safBytes.isNotEmpty())

        vm.prepareShare()
        val shareEvent = withTimeout(5_000) { vm.events.first() } as ThemeExportEvent.LaunchSystemShare
        assertTrue(shareEvent.shareFile.isFile)
        val shareBytes = shareEvent.shareFile.readBytes()
        assertArrayEquals(safBytes, shareBytes)

        val safTemp = temporary.newFile("saf_reimport.pttheme").apply { writeBytes(safBytes) }
        val reimportedSaf = packageRepository.prepareImport(safTemp).getOrThrow()
        val reimportedShare = packageRepository.prepareImport(shareEvent.shareFile).getOrThrow()
        try {
            assertEquals("冻结海风", reimportedSaf.metadata.name)
            assertEquals("冻结海风", reimportedShare.metadata.name)
            assertEquals(theme.publicInfo, reimportedSaf.metadata.publicInfo)
            assertEquals(reimportedSaf.fingerprint, reimportedShare.fingerprint)
            assertEquals(confirm.sessionId, (vm.uiState.value.step as ThemeExportStep.Confirm).sessionId)
            assertFalse(reimportedSaf.metadata.name.contains("PRIVATE_LOCAL_ALIAS"))
            assertArrayEquals(
                seaBytes,
                reimportedSaf.resolveAsset(reimportedSaf.previewVisuals.globalBackground.light.image!!)!!.readBytes(),
            )
            assertArrayEquals(
                seaBytes,
                reimportedShare.resolveAsset(reimportedShare.previewVisuals.globalBackground.light.image!!)!!.readBytes(),
            )
        } finally {
            reimportedSaf.release()
            reimportedShare.release()
        }

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun personalVersionDefaultDoesNotLeakLocalDisplayAliasAndSupportsReEdit() = runBlocking {
        val seaBytes = createCleanStaticWebp(84, 84, "sea-orig")
        val catBytes = createCleanStaticWebp(96, 96, "cat-personal")
        val seaRef = assetStore.stageBytes(seaBytes).getOrThrow()
        val catRef = assetStore.stageBytes(catBytes).getOrThrow()
        val theme = InstalledTheme(
            id = "theme_alias_guard",
            displayName = "PRIVATE_LOCAL_ALIAS_SECRET",
            originalDisplayName = "公开原版名",
            publicInfo = ThemePublicInfo(author = "原作者"),
            source = ThemeSource.IMPORTED,
            installedAt = 35L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF1A73E8.toInt()),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(seaRef),
                    dark = ThemeBackground.image(seaRef),
                    useSameBackgroundImage = true,
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(catRef),
                    dark = ThemeBackground.image(catRef),
                    sharing = ThemeBackgroundSharingOverride(
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        libraryRepository.update { lib ->
            lib.copy(
                readingPreferences = lib.readingPreferences.copy(
                    inputPlaceholder = "PRIVATE_INPUT_HINT_SECRET",
                    textScale = 1.65f,
                ),
                installedThemes = lib.installedThemes + theme,
            )
        }.getOrThrow()

        val safBuffer = ByteArrayOutputStream()
        val vm = newViewModel { _, write ->
            safBuffer.reset()
            write(safBuffer)
        }
        vm.bindTarget("theme_alias_guard")
        val sel = awaitStep(vm) { it is ThemeExportStep.VersionSelection } as ThemeExportStep.VersionSelection
        assertEquals("公开原版名", sel.personalName)
        assertNotEquals("PRIVATE_LOCAL_ALIAS_SECRET", sel.personalName)

        // 同一条目导出原版，只带作者署名和原版图。
        vm.selectVariant(ThemePackageExportVariant.ORIGINAL)
        vm.proceedFromSelection()
        awaitStep(vm) { it is ThemeExportStep.Confirm }
        vm.exportToSaf("content://saf/original.pttheme")
        awaitStep(vm) { it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile }
        val original = packageRepository.prepareImport { safBuffer.toByteArray().inputStream() }.getOrThrow()
        try {
            assertEquals("公开原版名", original.metadata.name)
            assertEquals("原作者", original.metadata.publicInfo.author)
            assertEquals(1, original.assetSummaries.size)
            val image = original.previewVisuals.globalBackground.light.image!!
            assertArrayEquals(seaBytes, original.resolveAsset(image)!!.readBytes())
        } finally {
            original.release()
        }
        vm.backToSelection()

        // 未主动填入时直接下一步并导出，不得带出本机别名、阅读偏好或原版废弃图
        vm.selectVariant(ThemePackageExportVariant.PERSONAL)
        vm.proceedFromSelection()
        awaitStep(vm) { it is ThemeExportStep.Confirm }
        vm.exportToSaf("content://saf/personal_default.pttheme")
        awaitStep(vm) { it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile }

        val firstFile = temporary.newFile("personal_default.pttheme").apply { writeBytes(safBuffer.toByteArray()) }
        ZipFile(firstFile).use { zip ->
            val manifestText = zip.getInputStream(zip.getEntry("manifest.json")).readBytes().toString(StandardCharsets.UTF_8)
            val themeText = zip.getInputStream(zip.getEntry("theme.json")).readBytes().toString(StandardCharsets.UTF_8)
            assertFalse(manifestText.contains("PRIVATE_LOCAL_ALIAS_SECRET"))
            assertFalse(themeText.contains("PRIVATE_LOCAL_ALIAS_SECRET"))
            assertFalse(manifestText.contains("PRIVATE_INPUT_HINT_SECRET"))
            assertFalse(themeText.contains("PRIVATE_INPUT_HINT_SECRET"))
            assertTrue(manifestText.contains("公开原版名"))
        }
        val reimported1 = packageRepository.prepareImport(firstFile).getOrThrow()
        try {
            assertEquals("公开原版名", reimported1.metadata.name)
            assertEquals("公开原版名 (原作者)", reimported1.metadata.publicInfo.source)
            assertTrue(reimported1.metadata.publicInfo.author.isNullOrBlank())
            assertEquals(1, reimported1.assetSummaries.size)
            assertArrayEquals(
                catBytes,
                reimported1.resolveAsset(reimported1.previewVisuals.globalBackground.light.image!!)!!.readBytes(),
            )
        } finally {
            reimported1.release()
        }

        // 返回确认页再次编辑我的版本并重新冻结
        vm.backToSelection()
        awaitStep(vm) { it is ThemeExportStep.VersionSelection }
        vm.onPersonalNameChange("用户确认的新公开名")
        vm.onPersonalAuthorChange("新署名")
        vm.proceedFromSelection()
        val reconfirmed = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertEquals("用户确认的新公开名", reconfirmed.metadata.name)
        assertEquals("新署名", reconfirmed.metadata.publicInfo.author)
        vm.exportToSaf("content://saf/edited.pttheme")
        awaitStep(vm) { it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile }
        val edited = packageRepository.prepareImport { safBuffer.toByteArray().inputStream() }.getOrThrow()
        try {
            assertEquals("用户确认的新公开名", edited.metadata.name)
            assertEquals("新署名", edited.metadata.publicInfo.author)
            assertEquals("公开原版名 (原作者)", edited.metadata.publicInfo.source)
            assertEquals(1, edited.assetSummaries.size)
            val image = edited.previewVisuals.globalBackground.light.image!!
            assertArrayEquals(catBytes, edited.resolveAsset(image)!!.readBytes())
        } finally {
            edited.release()
        }

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun colorOnlyThemeShowsNoBackgroundImages() = runBlocking {
        val theme = InstalledTheme(
            id = "theme_color_only",
            displayName = "纯色主题",
            originalDisplayName = "纯色主题",
            source = ThemeSource.CREATED,
            installedAt = 40L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF6750A4.toInt()),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme) }.getOrThrow()

        val vm = newViewModel()
        vm.bindTarget("theme_color_only")
        val confirm = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertTrue(confirm.assetSummaries.isEmpty())
        vm.closeSession()
        awaitWorkDirClean()
    }

    private suspend fun installWithMissingOriginal(): ThemeImageReference {
        val seaRef = assetStore.stageBytes(createCleanStaticWebp(80, 80, "sea-miss")).getOrThrow()
        val catRef = assetStore.stageBytes(createCleanStaticWebp(80, 80, "cat-ok")).getOrThrow()
        val theme = InstalledTheme(
            id = "theme_miss",
            displayName = "缺图测试",
            originalDisplayName = "缺图原版",
            source = ThemeSource.IMPORTED,
            installedAt = 50L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(seaRef),
                    dark = ThemeBackground.image(seaRef),
                    useSameBackgroundImage = true,
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(catRef),
                    dark = ThemeBackground.image(catRef),
                    sharing = ThemeBackgroundSharingOverride(
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme) }.getOrThrow()

        // 删除原版资产文件，但个人版两模式均用 catRef（完整）
        assertTrue(assetStore.resolve(seaRef)!!.delete())
        return catRef
    }

    @Test
    fun missingOriginalChecksPersonalOnIoAndDiscardsLateProbeAfterSwitchOrClose() = runBlocking {
        val personal = installWithMissingOriginal()
        val other = InstalledTheme(
            id = "other",
            displayName = "另一主题",
            originalDisplayName = "另一主题",
            source = ThemeSource.CREATED,
            installedAt = 51L,
            original = ThemeVisuals(),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + other) }.getOrThrow()

        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
            val ioThread = withContext(io) { Thread.currentThread() }
            for (switchTarget in listOf(true, false)) {
                val entered = CompletableDeferred<Pair<Thread, ThemeImageReference>>()
                val gate = CountDownLatch(1)
                val vm = newViewModel(
                    ioDispatcher = io,
                    assetExists = { ref ->
                        entered.complete(Thread.currentThread() to ref)
                        check(gate.await(10, TimeUnit.SECONDS))
                        assetRepository.resolve(ref)?.isFile == true
                    },
                )
                try {
                    vm.bindTarget("theme_miss")
                    awaitStep(vm) { it is ThemeExportStep.VersionSelection }
                    vm.selectVariant(ThemePackageExportVariant.ORIGINAL)
                    vm.proceedFromSelection()
                    val (thread, ref) = withTimeout(5_000) { entered.await() }
                    assertEquals(personal, ref)
                    assertEquals("asset probe must run on injected IO dispatcher", ioThread, thread)

                    // 磁盘探测仍阻塞时，界面线程必须能完成换目标或关闭。
                    withTimeout(5_000) {
                        withContext(testDispatcher) {
                            if (switchTarget) vm.bindTarget("other") else vm.closeSession()
                        }
                    }
                    if (switchTarget) awaitStep(vm) { it is ThemeExportStep.Confirm && it.themeId == "other" }
                    val expected = vm.uiState.value
                    if (!switchTarget) assertNull(expected.themeId)
                    gate.countDown()
                    withTimeout(5_000) {
                        withContext(io) { }
                        withContext(testDispatcher) { }
                    }
                    assertEquals(expected, vm.uiState.value)
                } finally {
                    gate.countDown()
                    vm.closeSession()
                }
                awaitWorkDirClean()
            }
        }
    }

    @Test
    fun missingAssetSplitsOriginalAndPersonalRecoveryPaths() = runBlocking {
        val catRef = installWithMissingOriginal()
        val vm = newViewModel()
        vm.bindTarget("theme_miss")
        awaitStep(vm) { it is ThemeExportStep.VersionSelection }
        vm.selectVariant(ThemePackageExportVariant.ORIGINAL)
        vm.proceedFromSelection()

        val missingOrig = awaitStep(vm) { it is ThemeExportStep.MissingAssets } as ThemeExportStep.MissingAssets
        assertEquals(ThemePackageExportVariant.ORIGINAL, missingOrig.variant)
        assertTrue(ThemePackageAssetSlot.GLOBAL_LIGHT in missingOrig.missingSlots)
        assertTrue(missingOrig.canFallbackToPersonal)

        // 点击「改为分享我的版本」可直接切换并进入个人版确认页
        vm.switchToPersonalAfterMissingOriginal()
        val selAfterSwitch = awaitStep(vm) { it is ThemeExportStep.VersionSelection } as ThemeExportStep.VersionSelection
        assertEquals(ThemePackageExportVariant.PERSONAL, selAfterSwitch.selectedVariant)
        vm.proceedFromSelection()
        val confirmPersonal = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertEquals(1, confirmPersonal.assetSummaries.size)

        // 若个人版图也缺失，应进入个人版缺图分流（不能提供改为个人版，走编辑修复）
        vm.backToSelection()
        awaitStep(vm) { it is ThemeExportStep.VersionSelection }
        assertTrue(assetStore.resolve(catRef)!!.delete())
        vm.proceedFromSelection()
        val missingPersonal = awaitStep(vm) { it is ThemeExportStep.MissingAssets } as ThemeExportStep.MissingAssets
        assertEquals(ThemePackageExportVariant.PERSONAL, missingPersonal.variant)
        assertFalse(missingPersonal.canFallbackToPersonal)
        assertTrue(ThemePackageAssetSlot.GLOBAL_LIGHT in missingPersonal.missingSlots)

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun safWriteFailureDeletesOnlyCreatedDocumentAndKeepsSessionForRetry() = runBlocking {
        val theme = InstalledTheme(
            id = "theme_saf",
            displayName = "SAF测试",
            originalDisplayName = "SAF测试",
            source = ThemeSource.CREATED,
            installedAt = 60L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF00695C.toInt()),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme) }.getOrThrow()

        val deletedUris = mutableListOf<String>()
        val existingDoc = temporary.newFile("unrelated.pttheme").apply { writeText("keep") }
        val failedDoc = temporary.newFile("new_doc_1.pttheme")
        val retryDoc = temporary.newFile("new_doc_2.pttheme")
        val documents = mapOf(
            "content://saf/existing" to existingDoc,
            "content://saf/new_doc_1" to failedDoc,
            "content://saf/new_doc_2" to retryDoc,
        )
        val vm = newViewModel { uriString, write ->
            ThemeSafDocumentWriter.writeAndCleanupOnFailure(
                uriString = uriString,
                ioDispatcher = Dispatchers.IO,
                openOutput = { target ->
                    val file = documents.getValue(target)
                    if (file != failedDoc) file.outputStream() else object : FilterOutputStream(file.outputStream()) {
                        override fun write(b: Int) {
                            out.write(b)
                            throw IOException("disk full")
                        }
                    }
                },
                deleteDocument = { target ->
                    deletedUris += target
                    documents.getValue(target).delete()
                },
                write = write,
            )
        }
        vm.bindTarget("theme_saf")
        val confirm = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm

        // 第一次写入失败：仅清理本次新建 URI，不显示成功，会话保留可重试
        vm.exportToSaf("content://saf/new_doc_1")
        val failedConfirm = awaitStep(vm) {
            it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.Error
        } as ThemeExportStep.Confirm
        assertEquals(listOf("content://saf/new_doc_1"), deletedUris)
        assertFalse(failedDoc.exists())
        assertTrue(existingDoc.exists())
        assertEquals("keep", existingDoc.readText())
        assertEquals(confirm.sessionId, failedConfirm.sessionId)
        assertEquals(ThemeExportErrorReason.IO_ERROR, (failedConfirm.feedback as ThemeExportFeedback.Error).reason)

        // 重试第二次写入成功
        vm.exportToSaf("content://saf/new_doc_2")
        val okConfirm = awaitStep(vm) {
            it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile
        } as ThemeExportStep.Confirm
        assertEquals(listOf("content://saf/new_doc_1"), deletedUris)
        assertEquals("keep", existingDoc.readText())
        assertTrue(retryDoc.length() > 0)
        val retry = packageRepository.prepareImport(retryDoc).getOrThrow()
        try {
            assertEquals(confirm.metadata.name, retry.metadata.name)
        } finally {
            retry.release()
        }
        assertEquals(confirm.sessionId, okConfirm.sessionId)

        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun switchingTargetThemeIsolatesAndReleasesPreviousSessionAndBlocksDuplicateSubmit() = runBlocking {
        val t1 = InstalledTheme(
            id = "theme_1",
            displayName = "主题一",
            originalDisplayName = "主题一",
            source = ThemeSource.CREATED,
            installedAt = 70L,
            original = ThemeVisuals(colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF1A73E8.toInt())),
        )
        val t2 = InstalledTheme(
            id = "theme_2",
            displayName = "主题二",
            originalDisplayName = "主题二",
            source = ThemeSource.CREATED,
            installedAt = 71L,
            original = ThemeVisuals(colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFFB3261E.toInt())),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + t1 + t2) }.getOrThrow()

        val writeStarted = CompletableDeferred<Unit>()
        val writeGate = CompletableDeferred<Unit>()
        val writeCalls = AtomicInteger(0)

        val saved = ByteArrayOutputStream()
        val vmScope = CoroutineScope(SupervisorJob() + testDispatcher)
        val vm = newViewModel(vmScope = vmScope) { _, write ->
            writeCalls.incrementAndGet()
            writeStarted.complete(Unit)
            writeGate.await()
            write(saved)
        }

        vm.bindTarget("theme_1")
        val confirm1 = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
        assertEquals("主题一", confirm1.metadata.name)
        val dir1 = File(workDir, confirm1.sessionId)
        assertTrue(dir1.isDirectory)

        // 切换目标至 theme_2：立即隔离并释放 theme_1 会话
        vm.bindTarget("theme_2")
        val confirm2 = awaitStep(vm) {
            it is ThemeExportStep.Confirm && it.themeId == "theme_2"
        } as ThemeExportStep.Confirm
        assertEquals("主题二", confirm2.metadata.name)
        assertNotEquals(confirm1.sessionId, confirm2.sessionId)
        withTimeout(5_000) {
            while (dir1.exists()) kotlinx.coroutines.yield()
        }

        val events = Channel<ThemeExportEvent>(Channel.UNLIMITED)
        val collector = launch(testDispatcher) { vm.events.collect { events.send(it) } }
        try {
            val parent = vmScope.coroutineContext.job
            val observers = parent.children.toSet()
            vm.exportToSaf("content://saf/busy")
            withTimeout(5_000) { writeStarted.await() }
            val inFlight = parent.children.toSet()
            assertTrue((vm.uiState.value.step as ThemeExportStep.Confirm).isExporting)

            vm.exportToSaf("content://saf/duplicate")
            vm.prepareShare()
            // 等重复请求入队执行并收齐派生的异步任务，首笔写入仍被阻塞。
            withTimeout(5_000) {
                withContext(testDispatcher) { }
                assertEquals(1, writeCalls.get())
                (parent.children.toSet() - inFlight).joinAll()
                withContext(testDispatcher) { }
            }
            assertEquals(1, writeCalls.get())
            assertTrue((vm.uiState.value.step as ThemeExportStep.Confirm).isExporting)
            assertTrue(shareDir.listFiles().orEmpty().isEmpty())
            assertTrue(events.tryReceive().isFailure)

            writeGate.complete(Unit)
            withTimeout(5_000) {
                (inFlight - observers).joinAll()
                withContext(testDispatcher) { }
            }
            val afterSave = vm.uiState.value.step as ThemeExportStep.Confirm
            assertEquals(confirm2.sessionId, afterSave.sessionId)
            assertTrue(afterSave.feedback is ThemeExportFeedback.SavedToFile)
            assertFalse(afterSave.isExporting)
            assertEquals(1, writeCalls.get())
            assertTrue(shareDir.listFiles().orEmpty().isEmpty())
            assertTrue(events.tryReceive().isFailure)

            // 同一目标空闲时允许分享，核对 SAF 字节和包内实际主题。
            vm.prepareShare()
            val event = withTimeout(5_000) { events.receive() } as ThemeExportEvent.LaunchSystemShare
            assertEquals("主题二", event.displayLabel)
            assertEquals(event.shareFile, shareDir.listFiles()!!.single().listFiles()!!.single())
            assertArrayEquals(saved.toByteArray(), event.shareFile.readBytes())
            val pkg = packageRepository.prepareImport(event.shareFile).getOrThrow()
            try {
                assertEquals("主题二", pkg.metadata.name)
                assertEquals(t2.original.colorSource.lightSeedColor, pkg.previewVisuals.colorSource.lightSeedColor)
            } finally {
                pkg.release()
            }
            assertEquals(1, writeCalls.get())
            assertTrue(events.tryReceive().isFailure)
        } finally {
            writeGate.complete(Unit)
            collector.cancel()
        }
        vm.closeSession()
        awaitWorkDirClean()
    }

    @Test
    fun safCallbackBoundToSessionAndGenerationRejectsStaleTargetSwitchAndRefreeze() = runBlocking {
        val theme1 = InstalledTheme(
            id = "theme_1",
            displayName = "别名一",
            originalDisplayName = "主题一",
            source = ThemeSource.IMPORTED,
            installedAt = 1L,
            original = ThemeVisuals(colorSource = ThemeColorSource(ThemeColorSourceKind.SYSTEM_DYNAMIC)),
            overrides = ThemeOverrides(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    lightSeedColor = 0xFF1565C0.toInt(),
                ),
            ),
        )
        val theme2 = InstalledTheme(
            id = "theme_2",
            displayName = "别名二",
            originalDisplayName = "主题二",
            source = ThemeSource.IMPORTED,
            installedAt = 2L,
            original = ThemeVisuals(colorSource = ThemeColorSource(ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF2E7D32.toInt())),
        )
        libraryRepository.update { it.copy(installedThemes = listOf(theme1, theme2)) }.getOrThrow()

        val deletedUris = Channel<String>(Channel.UNLIMITED)
        val writtenByUri = linkedMapOf<String, ByteArray>()
        val vm = newViewModel(
            deleteCreatedSaf = { uri -> deletedUris.send(uri) },
        ) { uri, write ->
            val buf = ByteArrayOutputStream()
            write(buf).also { res -> if (res.isSuccess) writtenByUri[uri] = buf.toByteArray() }
        }

        val events = Channel<ThemeExportEvent>(Channel.UNLIMITED)
        val collectJob = launch(testDispatcher) {
            vm.events.collect { events.send(it) }
        }
        try {
            vm.bindTarget("theme_1")
            awaitStep(vm) { it is ThemeExportStep.VersionSelection }
            vm.selectVariant(ThemePackageExportVariant.PERSONAL)
            vm.onPersonalNameChange("一公开v1")
            vm.onPersonalAuthorChange("作者一")
            vm.onPersonalDescriptionChange("")
            vm.proceedFromSelection()
            val confirmGen1 = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm

            // 用户返回修改重新冻结，代次递增
            vm.backToSelection()
            awaitStep(vm) { it is ThemeExportStep.VersionSelection }
            vm.selectVariant(ThemePackageExportVariant.PERSONAL)
            vm.onPersonalNameChange("一公开v2")
            vm.onPersonalAuthorChange("作者一")
            vm.onPersonalDescriptionChange("")
            vm.proceedFromSelection()
            val confirmGen2 = awaitStep(vm) { it is ThemeExportStep.Confirm } as ThemeExportStep.Confirm
            assertTrue(confirmGen2.generation > confirmGen1.generation)

            // 迟到的旧代次 SAF 回调：拒绝写入、清理新建空文档、发出 StaleSaveRejected
            vm.exportToSaf(
                uriString = "content://saf/stale_gen1.pttheme",
                expectedThemeId = confirmGen1.themeId,
                expectedSessionId = confirmGen1.sessionId,
                expectedGeneration = confirmGen1.generation,
            )
            val event1 = withTimeout(5_000) { events.receive() }
            assertEquals(ThemeExportEvent.StaleSaveRejected, event1)
            assertFalse(writtenByUri.containsKey("content://saf/stale_gen1.pttheme"))
            assertEquals("content://saf/stale_gen1.pttheme", withTimeout(5_000) { deletedUris.receive() })

            // 切换目标至 theme_2 后，上一主题 theme_1/confirmGen2 的迟到 SAF 回调同样被拒绝且清理
            vm.bindTarget("theme_2")
            val confirmTheme2 = awaitStep(vm) {
                it is ThemeExportStep.Confirm && it.themeId == "theme_2"
            } as ThemeExportStep.Confirm
            vm.exportToSaf(
                uriString = "content://saf/stale_theme1.pttheme",
                expectedThemeId = confirmGen2.themeId,
                expectedSessionId = confirmGen2.sessionId,
                expectedGeneration = confirmGen2.generation,
            )
            val event2 = withTimeout(5_000) { events.receive() }
            assertEquals(ThemeExportEvent.StaleSaveRejected, event2)
            assertFalse(writtenByUri.containsKey("content://saf/stale_theme1.pttheme"))
            assertEquals("content://saf/stale_theme1.pttheme", withTimeout(5_000) { deletedUris.receive() })
            assertTrue(deletedUris.tryReceive().isFailure)

            // 匹配当前 theme_2 session 与 generation 的 SAF 回调正常写出正确主题
            vm.exportToSaf(
                uriString = "content://saf/current_theme2.pttheme",
                expectedThemeId = confirmTheme2.themeId,
                expectedSessionId = confirmTheme2.sessionId,
                expectedGeneration = confirmTheme2.generation,
            )
            awaitStep(vm) { it is ThemeExportStep.Confirm && it.feedback is ThemeExportFeedback.SavedToFile }
            assertTrue(writtenByUri.containsKey("content://saf/current_theme2.pttheme"))
            val verifyPkg = File(cacheRoot, "verify_current_theme2.pttheme").apply {
                writeBytes(writtenByUri.getValue("content://saf/current_theme2.pttheme"))
            }
            val reimported = packageRepository.prepareImport(verifyPkg).getOrThrow()
            try {
                assertEquals("主题二", reimported.metadata.name)
            } finally {
                reimported.release()
            }

            // 目标条目被移除、面板已关闭时，旧结果只能清理这次新文档。
            libraryRepository.update { it.deleteTheme("theme_2") }.getOrThrow()
            vm.closeSession()
            awaitWorkDirClean()
            vm.exportToSaf(
                uriString = "content://saf/closed.pttheme",
                expectedThemeId = confirmTheme2.themeId,
                expectedSessionId = confirmTheme2.sessionId,
                expectedGeneration = confirmTheme2.generation,
            )
            assertEquals(ThemeExportEvent.StaleSaveRejected, withTimeout(5_000) { events.receive() })
            assertEquals("content://saf/closed.pttheme", withTimeout(5_000) { deletedUris.receive() })
            assertEquals(setOf("content://saf/current_theme2.pttheme"), writtenByUri.keys)
            assertNull(vm.uiState.value.themeId)
        } finally {
            collectJob.cancel()
        }
    }
}
