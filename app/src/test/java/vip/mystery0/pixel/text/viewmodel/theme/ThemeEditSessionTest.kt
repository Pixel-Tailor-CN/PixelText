package vip.mystery0.pixel.text.viewmodel.theme

import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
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
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ReadingPreferencesField
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrideField
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSaveConflictField
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.viewmodel.ThemeEditorViewModel

class ThemeEditSessionTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var env: ThemeSessionTestEnv

    @Before
    fun setUp() {
        env = ThemeSessionTestEnv(temporary.newFolder("edit_test"))
    }

    @After
    fun tearDown() {
        env.tearDown()
    }

    // Neon 4.3 #1: 编辑未启用主题，仅保存写回目标项，不切换当前活动项
    @Test
    fun editInactiveDoesNotActivate() = runBlocking {
        val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L, revision = 1L)
        val themeB = syntheticTheme("theme_b", displayName = "主题B", installedAt = 2_000L, revision = 2L)
        env.persistInitial(syntheticLibrary(themeA, themeB, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_b"))
        val ready = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals("theme_b", ready.targetThemeId)
        assertFalse(ready.isTargetActive)

        vm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.CustomArgb("#FF112233"))
        vm.saveOnly()

        val savedB = repo.library.value.findTheme("theme_b")!!
        assertEquals(customColor("#FF112233"), savedB.effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(3L, savedB.revision)
        assertEquals("theme_a", repo.library.value.activeThemeId)
        assertFalse(repo.library.value.findTheme("theme_a")!!.hasVisualOverrides)
    }

    // Neon 4.3 #2: 从图片/颜色/已有主题创建中途取消选图或退出，不新增条目且临时草稿图被清理
    @Test
    fun cancelPickDoesNotInstallAndCleansTempDraft() = runBlocking {
        env.persistInitial(ThemeLibrary())
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)
        val uri = "content://picker/temp_photo_1"
        env.colorExtractor.setResult(
            uri,
            ThemeImageColorExtractionResult.Success(
                ThemeImageColorExtraction(seedColor = 0xFF336699.toInt(), thumbnailBytes = byteArrayOf(1, 2)),
            ),
        )
        env.assetRepository.putReadableUri(uri, "photo-bytes".toByteArray())

        val vm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromImage(uri))
        vm.setUseCreationPhotoAsBackground(true)
        assertEquals(1, env.assetRepository.createdDrafts.size)
        val createdDraft = env.assetRepository.createdDrafts.single()
        assertNotNull(env.assetRepository.resolve(createdDraft))

        // 中途放弃并退出
        vm.requestExit()
        assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).showUnsavedExitPrompt)
        vm.confirmDiscardAndExit()

        assertEquals(listOf(BUILTIN_THEME_ID), repo.library.value.installedThemes.map { it.id })
        assertEquals(BUILTIN_THEME_ID, repo.library.value.activeThemeId)
        assertNull(env.assetRepository.resolve(createdDraft))
        assertTrue(env.assetsDir.listFiles().orEmpty().isEmpty())
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())
    }

    // Neon 4.3 #3: 从图片创建默认仅取色，绝不写入草稿或持久化图片；勾选背景再关回立即回收草稿；读取失效保留色并引导重选
    @Test
    fun pickImageColorOnlyDoesNotPersistBackgroundImageAndToggleLifecycle() = runBlocking {
        env.persistInitial(ThemeLibrary())
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val uri = "content://picker/color_only"
        val seed = 0xFF1A73E8.toInt()
        env.colorExtractor.setResult(
            uri,
            ThemeImageColorExtractionResult.Success(
                ThemeImageColorExtraction(seedColor = seed, thumbnailBytes = byteArrayOf(5, 6)),
            ),
        )
        env.assetRepository.putReadableUri(uri, "secret-photo".toByteArray())

        val vm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromImage(uri))
        val initial = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(0, env.assetRepository.createDraftCalls)
        assertFalse(initial.creationPhoto!!.useAsBackground)
        assertEquals(seed, initial.previewVisuals.colorSource.seedFor(ThemeMode.LIGHT))
        assertEquals(seed, initial.previewVisuals.colorSource.seedFor(ThemeMode.DARK))
        assertEquals(ThemeColorSourceKind.FIXED_SEED, initial.previewVisuals.colorSource.kind)
        assertEquals(ThemeBackgroundOrigin.NONE, initial.previewVisuals.resolveBackground(ThemeBackgroundScope.GLOBAL, ThemeMode.LIGHT).origin)

        // 开启同时用作背景 -> 创建草稿；再关闭 -> 立即回收草稿
        vm.setUseCreationPhotoAsBackground(true)
        assertEquals(1, env.assetRepository.createDraftCalls)
        val toggledDraft = env.assetRepository.createdDrafts.single()
        assertNotNull(env.assetRepository.resolve(toggledDraft))
        assertEquals(
            ThemeBackgroundOrigin.GLOBAL,
            (vm.uiState.value as ThemeEditorUiState.Ready).previewVisuals
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK).origin,
        )

        vm.setUseCreationPhotoAsBackground(false)
        assertNull(env.assetRepository.resolve(toggledDraft))
        assertFalse((vm.uiState.value as ThemeEditorUiState.Ready).creationPhoto!!.useAsBackground)

        // 若临时 URI 已失效，再开背景开关 -> 保留已提取种子色且给出明确读取失效提示
        env.assetRepository.expireUri(uri)
        vm.setUseCreationPhotoAsBackground(true)
        val afterExpired = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(afterExpired.creationPhoto!!.useAsBackground)
        assertEquals(seed, afterExpired.creationPhoto.extractedSeedColor)
        assertEquals(ThemeEditorErrorReason.IMAGE_UNREADABLE, afterExpired.creationPhoto.photoError)

        // 名称校验 + 保存并应用（未勾选背景 -> 绝不落盘任何正式图）
        vm.saveAndApply()
        val missingNameState = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(ThemeTextValidationError.REQUIRED, missingNameState.metadata.nameError)

        vm.setName("海边配色")
        vm.saveAndApply()
        val created = repo.library.value.findTheme("created_1")!!
        assertEquals("海边配色", created.displayName)
        assertFalse(created.hasVisualOverrides)
        assertEquals(seed, created.original.colorSource.lightSeedColor)
        assertEquals(ThemeColorSourceKind.FIXED_SEED, created.original.colorSource.kind)
        assertTrue(repo.library.value.referencedAssets().isEmpty())
        assertTrue(env.assetsDir.listFiles().orEmpty().isEmpty())
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())
        assertEquals("created_1", repo.library.value.activeThemeId)
    }

    // Neon 4.3 #4: 单调度器 + 挂起门栓：选图异步与系统 picker 迟到结果在切换模式、改选、退出、保存后均不得污染新目标或复活草稿
    @Test
    fun lateImageDoesNotRetargetAfterModeSwitchOrDiscardOrSave() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("late_controlled"), dispatcher = dispatcher)
        try {
            val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L, revision = 1L)
            envControlled.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
            val repo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(repo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            val uriLightSlow = "content://picker/light_slow"
            val uriDarkFast = "content://picker/dark_fast"
            val uriDiscard = "content://picker/discard_slow"
            val uriSave = "content://picker/save_slow"
            val uriReplace = "content://picker/replace_fast"
            envControlled.assetRepository.putReadableUri(uriLightSlow, "light-slow".toByteArray())
            envControlled.assetRepository.putReadableUri(uriDarkFast, "dark-fast".toByteArray())
            envControlled.assetRepository.putReadableUri(uriDiscard, "discard-slow".toByteArray())
            envControlled.assetRepository.putReadableUri(uriSave, "save-slow".toByteArray())
            envControlled.assetRepository.putReadableUri(uriReplace, "replace-fast".toByteArray())

            fun newControlledEditor(): ThemeEditorViewModel {
                val idSeq = AtomicInteger(0)
                val vm = ThemeEditorViewModel(
                    libraryRepository = repo,
                    assetRepository = envControlled.assetRepository,
                    colorExtractor = envControlled.colorExtractor,
                    highTextContrastEnabled = MutableStateFlow(false),
                    initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                    newThemeId = { "created_${idSeq.incrementAndGet()}" },
                    clock = { 5_000L },
                    viewModelScope = envControlled.newScope(),
                    cleanupScope = envControlled.newScope(),
                    ioDispatcher = dispatcher,
                )
                envControlled.attachStore(vm)
                dispatcher.runCurrent()
                return vm
            }

            // 1) 在日间触发选图并确认进入门栓，随后切到暗黑，再让日间旧结果完成 -> 不得写入暗黑或日间槽位，过时草稿被丢弃
            val lightGate = envControlled.assetRepository.gateUri(uriLightSlow, nonCancellable = true)
            val vm = newControlledEditor()
            vm.setPreviewMode(ThemeMode.LIGHT)
            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uriLightSlow)
            dispatcher.runCurrent()
            withTimeout(5_000) { lightGate.entered.await() }

            vm.setPreviewMode(ThemeMode.DARK)
            lightGate.release.complete(Unit)
            dispatcher.runCurrent()

            assertEquals(1, envControlled.assetRepository.discardedDrafts.size)
            val stateAfterSwitch = vm.uiState.value as ThemeEditorUiState.Ready
            assertEquals(ThemeBackgroundKind.INHERIT, stateAfterSwitch.previewVisuals.detail.backgrounds.light.kind)
            assertEquals(ThemeBackgroundKind.INHERIT, stateAfterSwitch.previewVisuals.detail.backgrounds.dark.kind)
            assertTrue(envControlled.draftsDir.listFiles().orEmpty().isEmpty())

            // 2) 快速重选同一槽位：uriLightSlow 挂起后改选 uriReplace -> uriLightSlow 迟到完成不得覆盖 uriReplace 或移除其 job
            vm.setPreviewMode(ThemeMode.LIGHT)
            val firstPickGate = envControlled.assetRepository.gateUri(uriLightSlow, nonCancellable = true)
            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uriLightSlow)
            dispatcher.runCurrent()
            withTimeout(5_000) { firstPickGate.entered.await() }

            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uriReplace)
            dispatcher.runCurrent()
            val afterReplace = vm.uiState.value as ThemeEditorUiState.Ready
            val replacedRef = afterReplace.previewVisuals.detail.backgrounds.light.image!!
            assertArrayEquals("replace-fast".toByteArray(), afterReplace.previewAssets[replacedRef]!!.readBytes())

            firstPickGate.release.complete(Unit)
            dispatcher.runCurrent()
            val afterLateFirst = vm.uiState.value as ThemeEditorUiState.Ready
            assertEquals(replacedRef, afterLateFirst.previewVisuals.detail.backgrounds.light.image)
            assertArrayEquals("replace-fast".toByteArray(), afterLateFirst.previewAssets[replacedRef]!!.readBytes())
            assertEquals(1, envControlled.draftsDir.listFiles().orEmpty().size)

            // 3) 挂起选图后执行放弃修改 -> 迟到完成不能复活脏草稿
            val discardGate = envControlled.assetRepository.gateUri(uriDiscard, nonCancellable = true)
            vm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.CustomArgb("#FF010203"))
            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uriDiscard)
            dispatcher.runCurrent()
            withTimeout(5_000) { discardGate.entered.await() }

            vm.confirmDiscardAndExit()
            dispatcher.runCurrent()
            discardGate.release.complete(Unit)
            dispatcher.runCurrent()
            assertTrue(envControlled.draftsDir.listFiles().orEmpty().isEmpty())

            // 4) 挂起选图后开始保存 -> 迟到选图不能污染保存后的新基线
            val vm2 = newControlledEditor()
            val saveGate = envControlled.assetRepository.gateUri(uriSave, nonCancellable = true)
            vm2.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.CustomArgb("#FF445566"))
            vm2.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uriSave)
            dispatcher.runCurrent()
            withTimeout(5_000) { saveGate.entered.await() }

            vm2.saveOnly()
            dispatcher.runCurrent()
            saveGate.release.complete(Unit)
            dispatcher.runCurrent()

            val finalState = vm2.uiState.value as ThemeEditorUiState.Ready
            assertFalse(finalState.hasUnsavedChanges)
            assertEquals(ThemeBackgroundKind.INHERIT, finalState.previewVisuals.detail.backgrounds.light.kind)
            assertTrue(envControlled.draftsDir.listFiles().orEmpty().isEmpty())
            assertEquals(customColor("#FF445566"), repo.library.value.findTheme("theme_a")!!.effectiveVisuals().detail.light.sentTextColor)
        } finally {
            envControlled.tearDown()
        }
    }

    // 探针回归 #1: beginImagePick 在未提交前切日夜切回、切分区切回、跨分区提交均失效，且保留有效选图与创建页跨日夜预览
    @Test
    fun staleTokensInvalidatedAcrossModeAndSectionRoundTrips() = runBlocking {
        env.writeFormalAsset("base_bg", byteArrayOf(11))
        val themeA = syntheticTheme(
            "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("base_bg")),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val uri = "content://picker/token_probe"
        env.assetRepository.putReadableUri(uri, byteArrayOf(42, 43))

        // 1) 正向对照：未切换直接提交有效选图
        val vmValid = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        val validToken = vmValid.beginImagePick(ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT))
        vmValid.submitPickedImage(validToken, uri)
        val validState = vmValid.uiState.value as ThemeEditorUiState.Ready
        assertTrue(validState.hasUnsavedChanges)
        val newRef = validState.previewVisuals.detail.backgrounds.light.image!!
        assertEquals(1, env.draftsDir.listFiles().orEmpty().size)
        assertArrayEquals(byteArrayOf(42, 43), validState.previewAssets[newRef]!!.readBytes())
        vmValid.confirmDiscardAndExit()
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

        // 2) mode_return: LIGHT -> DARK -> LIGHT 后提交旧 token 必须被拒
        val vmMode = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        val modeToken = vmMode.beginImagePick(ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT))
        vmMode.setPreviewMode(ThemeMode.DARK)
        vmMode.setPreviewMode(ThemeMode.LIGHT)
        vmMode.submitPickedImage(modeToken, uri)
        val modeState = vmMode.uiState.value as ThemeEditorUiState.Ready
        assertFalse(modeState.hasUnsavedChanges)
        assertEquals("base_bg", modeState.previewVisuals.detail.backgrounds.light.image?.assetId)
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

        // 3) section_return: DETAIL -> LIST -> DETAIL 后提交旧 token 必须被拒
        val vmSec = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        val secToken = vmSec.beginImagePick(ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT))
        vmSec.setSection(ThemeEditorSection.LIST)
        vmSec.setSection(ThemeEditorSection.DETAIL)
        vmSec.submitPickedImage(secToken, uri)
        val secState = vmSec.uiState.value as ThemeEditorUiState.Ready
        assertFalse(secState.hasUnsavedChanges)
        assertEquals("base_bg", secState.previewVisuals.detail.backgrounds.light.image?.assetId)
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

        // 4) pending_section: DETAIL -> LIST 停留在 LIST 时提交旧 DETAIL token 必须被拒
        val vmPending = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        val pendingToken = vmPending.beginImagePick(ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT))
        vmPending.setSection(ThemeEditorSection.LIST)
        vmPending.submitPickedImage(pendingToken, uri)
        val pendingState = vmPending.uiState.value as ThemeEditorUiState.Ready
        assertFalse(pendingState.hasUnsavedChanges)
        assertEquals("base_bg", pendingState.previewVisuals.detail.backgrounds.light.image?.assetId)
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

        // 5) 创建页例外（Neon #12）：CreateFromImage 门栓保证取色任务仍在途时切换日夜，放行后仍正常命中并可开启背景
        val dispatcher = ControlledTestDispatcher()
        val envCreate = ThemeSessionTestEnv(temporary.newFolder("create_photo_mode_gate"), dispatcher = dispatcher)
        try {
            val photoUri = "content://picker/create_photo_ok"
            val extractEntered = CompletableDeferred<Unit>()
            val extractRelease = CompletableDeferred<Unit>()
            val gatedExtractor = object : vip.mystery0.pixel.text.viewmodel.theme.ThemeImageColorExtractor {
                override suspend fun extract(sourceUri: String): ThemeImageColorExtractionResult {
                    extractEntered.complete(Unit)
                    withTimeout(5_000) { extractRelease.await() }
                    return ThemeImageColorExtractionResult.Success(
                        ThemeImageColorExtraction(seedColor = 0xFF117733.toInt()),
                    )
                }
            }
            envCreate.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
            val controlledRepo = envCreate.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envCreate.newScope().launch { loadDone.complete(controlledRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)
            envCreate.assetRepository.putReadableUri(photoUri, byteArrayOf(77, 88))

            val vmCreate = ThemeEditorViewModel(
                libraryRepository = controlledRepo,
                assetRepository = envCreate.assetRepository,
                colorExtractor = gatedExtractor,
                highTextContrastEnabled = MutableStateFlow(false),
                initialLaunchSpec = ThemeEditorLaunchSpec.CreateFromImage(photoUri),
                viewModelScope = envCreate.newScope(),
                cleanupScope = envCreate.newScope(),
                ioDispatcher = dispatcher,
            )
            envCreate.attachStore(vmCreate)
            dispatcher.runCurrent()
            withTimeout(5_000) { extractEntered.await() }
            assertTrue((vmCreate.uiState.value as ThemeEditorUiState.Ready).creationPhoto!!.isExtractingColor)

            // 取色进行中连续切暗黑/日间，放行后仍写入主种子色且可转为背景草稿
            vmCreate.setPreviewMode(ThemeMode.DARK)
            vmCreate.setPreviewMode(ThemeMode.LIGHT)
            extractRelease.complete(Unit)
            dispatcher.runCurrent()

            val afterExtract = vmCreate.uiState.value as ThemeEditorUiState.Ready
            assertEquals(0xFF117733.toInt(), afterExtract.creationPhoto!!.extractedSeedColor)
            vmCreate.setUseCreationPhotoAsBackground(true)
            dispatcher.runCurrent()
            val afterBg = vmCreate.uiState.value as ThemeEditorUiState.Ready
            assertTrue(afterBg.creationPhoto!!.useAsBackground)
            assertEquals(1, envCreate.draftsDir.listFiles().orEmpty().size)
        } finally {
            envCreate.tearDown()
        }
    }

    // 探针回归 #2: 手动撤回视觉改动与手动把字号改回原基线时，必须立即重绑到最新库并释放旧快照
    @Test
    fun manualUndoAndReadingRevertRebaseToLatestExternalState() = runBlocking {
        env.writeFormalAsset("base_bg", byteArrayOf(11))
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            revision = 1L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("base_bg")),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        // 1) manual_undo: 有脏视觉改动手期间外部把背景改为 NONE，本地手工撤回后必须立即看到 NONE 并释放旧快照删除 base_bg
        val vmUndo = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        vmUndo.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.CustomArgb("#FF009966"))
        assertTrue(
            repo.update { lib ->
                lib.updateThemeOverrides("theme_a") { old ->
                    old.copy(detail = old.detail.copy(light = old.detail.light.copy(background = ThemeBackground.none())))
                }
            }.isSuccess,
        )
        assertEquals("base_bg", (vmUndo.uiState.value as ThemeEditorUiState.Ready).previewVisuals.detail.backgrounds.light.image?.assetId)
        assertTrue(env.formalAssetFile("base_bg").exists())

        vmUndo.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.UseAuthorOriginal)
        val afterUndo = vmUndo.uiState.value as ThemeEditorUiState.Ready
        assertFalse(afterUndo.hasUnsavedChanges)
        assertEquals(ThemeBackgroundKind.NONE, afterUndo.previewVisuals.detail.backgrounds.light.kind)
        assertFalse(env.formalAssetFile("base_bg").exists())

        // 2) reading_revert: 先改字号为 1.3f，外部捏合改到 1.6f，本地再手工改回 1.0f -> 立即同步为 1.6f 且不再脏
        val vmReading = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        vmReading.setTextScale(1.3f)
        assertTrue(repo.update { it.copy(readingPreferences = it.readingPreferences.copy(textScale = 1.6f)) }.isSuccess)
        assertEquals(1.3f, (vmReading.uiState.value as ThemeEditorUiState.Ready).readingPreferences.textScale)

        vmReading.setTextScale(1.0f)
        val afterRevert = vmReading.uiState.value as ThemeEditorUiState.Ready
        assertFalse(afterRevert.hasUnsavedChanges)
        assertEquals(1.6f, afterRevert.readingPreferences.textScale)
    }

    // 探针回归 #4: 编辑器初始化、改字号、切模式及丢弃草稿均不得在主线程执行磁盘 resolve 或 discardDraft
    @Test
    fun editorUiUpdatesResolveAssetsAndDiscardDraftsOffMainThread() = runBlocking {
        env.writeFormalAsset("bg_editor", byteArrayOf(55))
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("bg_editor")),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val totalResolveCalls = AtomicInteger(0)
        val totalDiscardCalls = AtomicInteger(0)
        val tracedAssets = object : ThemeAssetRepository by env.assetRepository {
            override fun resolve(reference: ThemeImageReference): File? {
                totalResolveCalls.incrementAndGet()
                return env.assetRepository.resolve(reference)
            }

            override fun resolve(draft: ThemeImageDraft): File? {
                totalResolveCalls.incrementAndGet()
                return env.assetRepository.resolve(draft)
            }

            override fun discardDraft(draft: ThemeImageDraft) {
                totalDiscardCalls.incrementAndGet()
                env.assetRepository.discardDraft(draft)
            }
        }

        val ioDispatcher = ControlledTestDispatcher()
        val ioCleanupScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        try {
            val highContrast = MutableStateFlow(false)
            val vm = ThemeEditorViewModel(
                libraryRepository = repo,
                assetRepository = tracedAssets,
                colorExtractor = env.colorExtractor,
                highTextContrastEnabled = highContrast,
                initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                viewModelScope = env.newScope(),
                cleanupScope = ioCleanupScope,
                ioDispatcher = ioDispatcher,
            )
            env.attachStore(vm)
            val observedStates = mutableListOf<ThemeEditorUiState>()
            val collectorJob = env.newScope().launch { vm.uiState.collect { observedStates += it } }

            // 初始化阶段（cleanStaleDrafts 在 ioDispatcher 前）0 resolve；推进 ioDispatcher 时先发空资产 Ready，再后台完成 resolve
            assertEquals(0, totalResolveCalls.get())
            ioDispatcher.runCurrent()
            assertTrue(observedStates.any { it is ThemeEditorUiState.Ready && it.previewAssets.isEmpty() })
            assertEquals(1, totalResolveCalls.get())
            assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).previewAssets.containsKey(ThemeImageReference("bg_editor")))
            collectorJob.cancel()

            // 连续调整字号与预览模式不得触发任何新的 resolve
            val resolvesBeforeEdits = totalResolveCalls.get()
            vm.setTextScale(1.3f)
            vm.setTextScale(1.4f)
            vm.setPreviewMode(ThemeMode.DARK)
            vm.setPreviewMode(ThemeMode.LIGHT)
            assertEquals(resolvesBeforeEdits, totalResolveCalls.get())
            ioDispatcher.runCurrent()
            assertEquals(resolvesBeforeEdits, totalResolveCalls.get())

            // 选入草稿图后改为无图：discardDraft 同样不在主线程同步删盘，仅在 ioDispatcher 清理
            val draftUri = "content://picker/off_main_draft"
            env.assetRepository.putReadableUri(draftUri, byteArrayOf(66))
            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, draftUri)
            ioDispatcher.runCurrent()
            assertEquals(1, env.draftsDir.listFiles().orEmpty().size)

            vm.setBackgroundNone(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT)
            assertEquals(0, totalDiscardCalls.get())
            assertEquals(1, env.draftsDir.listFiles().orEmpty().size)
            ioDispatcher.runCurrent()
            assertEquals(1, totalDiscardCalls.get())
            assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

            // 高对比度开启时跳过正式图预取
            highContrast.value = true
            val resolvesBeforeHc = totalResolveCalls.get()
            val vmHc = ThemeEditorViewModel(
                libraryRepository = repo,
                assetRepository = tracedAssets,
                colorExtractor = env.colorExtractor,
                highTextContrastEnabled = highContrast,
                initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                viewModelScope = env.newScope(),
                cleanupScope = ioCleanupScope,
                ioDispatcher = ioDispatcher,
            )
            env.attachStore(vmHc)
            ioDispatcher.runCurrent()
            assertEquals(resolvesBeforeHc, totalResolveCalls.get())
            assertTrue((vmHc.uiState.value as ThemeEditorUiState.Ready).previewAssets.isEmpty())
        } finally {
            ioCleanupScope.cancel()
        }
    }

    // Neon 4.3 #5: 保存失败保留原草稿、hasUnsavedChanges==true、isSaving==false、回滚新正式图，再次保存成功
    @Test
    fun failedSaveKeepsDraftRollsBackAssetsAndAllowsRetry() = runBlocking {
        val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L, revision = 1L)
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val uri = "content://picker/retry_bg"
        val bgBytes = "webp-retry-bytes".toByteArray()
        env.assetRepository.putReadableUri(uri, bgBytes)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a"))
        vm.selectBackgroundImage(ThemeBackgroundScope.LIST, ThemeMode.LIGHT, uri)
        val draftRefBeforeSave = (vm.uiState.value as ThemeEditorUiState.Ready)
            .previewVisuals.list.backgrounds.light.image!!

        env.fs.failMoveTarget = "library.json"
        vm.saveOnly()

        val afterFail = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(afterFail.isSaving)
        assertTrue(afterFail.hasUnsavedChanges)
        assertEquals(ThemeEditorErrorReason.SAVE_FAILED, afterFail.lastError)
        assertEquals(draftRefBeforeSave, afterFail.previewVisuals.list.backgrounds.light.image)
        assertNotNull(afterFail.previewAssets[draftRefBeforeSave])
        // 本次预发布的正式图必须已被回滚清理，草稿图仍在
        assertTrue(env.assetsDir.listFiles().orEmpty().isEmpty())
        assertEquals(1, env.draftsDir.listFiles().orEmpty().size)

        // 修复故障并重试保存成功
        env.fs.failMoveTarget = null
        vm.saveOnly()

        val afterRetry = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(afterRetry.isSaving)
        assertFalse(afterRetry.hasUnsavedChanges)
        assertNull(afterRetry.lastError)

        val saved = repo.library.value.findTheme("theme_a")!!
        val formalRef = saved.effectiveVisuals().list.backgrounds.light.image!!
        assertFalse(formalRef.assetId.startsWith("draft"))
        assertArrayEquals(bgBytes, env.formalAssetFile(formalRef.assetId).readBytes())
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())
    }

    // Neon 4.3 #6: 内置默认仅改阅读偏好不克隆 builtin，首次视觉更改走命名创建
    @Test
    fun readingOnlyDoesNotCloneBuiltinAndFirstVisualChangeRequiresName() = runBlocking {
        env.persistInitial(ThemeLibrary())
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled(BUILTIN_THEME_ID, ThemeEditorSection.DETAIL))
        val initial = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(initial.requiresCreationNaming)

        // 仅修改阅读偏好并保存 -> 直接写库级 readingPreferences，不创建副本
        vm.setShowSimInfo(false)
        vm.setInputPlaceholder("快捷回复")
        vm.setTextScale(1.45f)
        vm.saveOnly()

        assertEquals(listOf(BUILTIN_THEME_ID), repo.library.value.installedThemes.map { it.id })
        assertEquals(BUILTIN_THEME_ID, repo.library.value.activeThemeId)
        assertEquals(ReadingPreferences(false, "快捷回复", 1.45f), repo.library.value.readingPreferences)

        // 恢复阅读默认值仅影响阅读偏好
        vm.restoreReadingDefaults()
        vm.saveOnly()
        assertEquals(ReadingPreferences(), repo.library.value.readingPreferences)
        assertEquals(listOf(BUILTIN_THEME_ID), repo.library.value.installedThemes.map { it.id })

        // 在内置上首次更改视觉 -> 进入命名创建，未填名禁止保存；填名保存为新原版且 builtin 零改动
        vm.setListColor(ThemeMode.LIGHT, ThemeListColorField.SENDER, ThemeColorInput.MaterialRole(MaterialColorRole.PRIMARY))
        assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).requiresCreationNaming)

        vm.saveAndApply()
        assertEquals(ThemeTextValidationError.REQUIRED, (vm.uiState.value as ThemeEditorUiState.Ready).metadata.nameError)
        assertEquals(listOf(BUILTIN_THEME_ID), repo.library.value.installedThemes.map { it.id })

        vm.setName("基于默认的新主题")
        vm.saveAndApply()
        val created = repo.library.value.findTheme("created_1")!!
        assertEquals("基于默认的新主题", created.displayName)
        assertFalse(created.hasVisualOverrides)
        assertEquals(ThemeSource.CREATED, created.source)
        assertEquals(MaterialColorRole.PRIMARY.storageValue, created.original.list.light.senderColor?.value)
        assertEquals("created_1", repo.library.value.activeThemeId)
        assertEquals(0L, repo.library.value.findTheme(BUILTIN_THEME_ID)!!.revision)
    }

    // Neon 4.3 #8 + 并发捏合缩放保留：同字段冲突保留草稿并支持重载/另存副本；目标删除仅另存或放弃
    @Test
    fun concurrentSaveConflictPinchMergeAndDeletedTargetRecovery() = runBlocking {
        env.writeFormalAsset("bg_author")
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            revision = 2L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = customColor("#FF111111")),
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_author"), dark = ThemeBackground.none()),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a"))
        // 1) 编辑期并发捏合缩放 + 非冲突列表改动 -> 合并共存，不盖掉最新捏合字号
        vm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.CustomArgb("#FFAA0000"))
        vm.setShowSimInfo(false)
        assertTrue(
            repo.update { current ->
                current.copy(readingPreferences = current.readingPreferences.copy(textScale = 1.6f))
                    .updateThemeOverrides("theme_a") {
                        it.copy(
                            list = ConversationListOverrides(
                                light = ConversationListAppearanceOverrides(
                                    senderColor = ThemeColorSelection.custom(customColor("#FF00AA00")),
                                ),
                            ),
                        )
                    }
            }.isSuccess,
        )
        vm.saveOnly()
        val merged = repo.library.value.findTheme("theme_a")!!
        assertEquals(customColor("#FFAA0000"), merged.effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(customColor("#FF00AA00"), merged.effectiveVisuals().list.light.senderColor)
        assertEquals(ReadingPreferences(showSimInfo = false, textScale = 1.6f), repo.library.value.readingPreferences)

        // 2) 同字段冲突 -> 保留草稿、暴露冲突字段，支持另存副本或重新载入
        val vmConflict = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a"))
        vmConflict.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.FollowGlobal)
        assertTrue(
            repo.update { current ->
                current.updateThemeOverrides("theme_a") {
                    it.copy(
                        detail = it.detail.copy(
                            light = ConversationDetailAppearanceOverrides(
                                sentBubbleColor = ThemeColorSelection.custom(customColor("#FF0000BB")),
                            ),
                        ),
                    )
                }
            }.isSuccess,
        )
        vmConflict.saveOnly()
        val conflictState = vmConflict.uiState.value as ThemeEditorUiState.Ready
        assertNotNull(conflictState.conflict)
        assertTrue(
            conflictState.conflict!!.conflictingFields.contains(
                ThemeSaveConflictField.Visual(ThemeOverrideField.DETAIL_LIGHT_SENT_BUBBLE_COLOR),
            ),
        )
        // 最新库未被覆盖
        assertEquals(customColor("#FF0000BB"), repo.library.value.findTheme("theme_a")!!.effectiveVisuals().detail.light.sentBubbleColor)
        // 草稿保留：另存为新主题
        vmConflict.saveAsNewTheme(name = "主题A-我的分支", applyTheme = false)
        val branched = repo.library.value.findTheme("created_1")!!
        assertEquals("主题A-我的分支", branched.displayName)
        assertNull(branched.effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals("theme_a", repo.library.value.activeThemeId)

        // 3) 目标被外部删除 -> 原地保存被阻止，只能另存或放弃，绝不复活 theme_c，且快照在关闭前一直保活 bg_only_c
        env.writeFormalAsset("bg_only_c")
        val themeC = syntheticTheme(
            id = "theme_c",
            displayName = "主题C",
            installedAt = 3_000L,
            revision = 1L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_only_c"), dark = ThemeBackground.none()),
                ),
            ),
        )
        assertTrue(repo.update { it.copy(installedThemes = it.installedThemes + themeC) }.isSuccess)
        val vmDeleted = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_c"))
        assertTrue(repo.update { it.deleteTheme("theme_c") }.isSuccess)
        assertTrue((vmDeleted.uiState.value as ThemeEditorUiState.Ready).isTargetMissing)
        assertTrue("编辑器快照应继续保护被删主题的原版图", env.formalAssetFile("bg_only_c").exists())

        vmDeleted.saveOnly()
        assertNull(repo.library.value.findTheme("theme_c"))
        assertEquals(ThemeEditorErrorReason.TARGET_MISSING, (vmDeleted.uiState.value as ThemeEditorUiState.Ready).lastError)

        // 放弃退出释放快照后，已无引用方的 bg_only_c 被垃圾回收
        vmDeleted.confirmDiscardAndExit()
        assertFalse(env.formalAssetFile("bg_only_c").exists())
    }

    // 重名建议、64 码点校验、预览模式与阅读偏好/分区恢复隔离、三态颜色和背景恢复
    @Test
    fun validationSuggestionsScopedRestoreAndPreviewIsolation() = runBlocking {
        env.writeFormalAsset("bg_global")
        env.writeFormalAsset("bg_detail_author")
        val existing = syntheticTheme(
            id = "theme_a",
            displayName = "晚霞",
            installedAt = 1_000L,
            revision = 1L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(light = bgImage("bg_global"), dark = ThemeBackground.none()),
                list = ConversationListVisuals(
                    light = vip.mystery0.pixel.text.domain.theme.ConversationListAppearance(
                        rowBackgroundOpacity = 0.72f,
                    ),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = customColor("#FF223344")),
                    backgrounds = ThemeBackgrounds(
                        light = bgImage("bg_detail_author"),
                        dark = ThemeBackground.none(),
                        useSameBackgroundImage = false,
                    ),
                    tintFromBackgroundImage = true,
                ),
            ),
        )
        env.persistInitial(
            syntheticLibrary(
                existing,
                activeThemeId = "theme_a",
                appearanceMode = ThemeModePreference.LIGHT,
            ),
        )
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        // 创建重名建议
        val createVm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromColor(0xFF00AA55.toInt()))
        createVm.setName("晚霞")
        val suggested = (createVm.uiState.value as ThemeEditorUiState.Ready).metadata.suggestedDuplicateName
        assertEquals("晚霞 (2)", suggested)
        createVm.applySuggestedName()
        assertEquals("晚霞 (2)", (createVm.uiState.value as ThemeEditorUiState.Ready).metadata.name)
        // 超过 64 码点拒绝
        createVm.setName("a".repeat(65))
        createVm.saveOnly()
        assertEquals(ThemeTextValidationError.TOO_LONG, (createVm.uiState.value as ThemeEditorUiState.Ready).metadata.nameError)

        // 编辑器内切预览模式不改应用模式；列表无图禁用行透明度提示；三态背景与颜色恢复隔离
        val editVm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a"))
        editVm.setPreviewMode(ThemeMode.DARK)
        assertEquals(ThemeModePreference.LIGHT, repo.library.value.appearanceMode)

        editVm.setPreviewMode(ThemeMode.LIGHT)
        assertTrue((editVm.uiState.value as ThemeEditorUiState.Ready).isListBackgroundActiveForPreviewMode)
        editVm.setBackgroundNone(ThemeBackgroundScope.LIST, ThemeMode.LIGHT)
        assertFalse((editVm.uiState.value as ThemeEditorUiState.Ready).isListBackgroundActiveForPreviewMode)

        // 详情显式跟随全局色与显式继承全局背景
        editVm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.FollowGlobal)
        editVm.setBackgroundInheritGlobal(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT)
        val afterOverride = editVm.uiState.value as ThemeEditorUiState.Ready
        assertNull(afterOverride.previewVisuals.detail.light.sentBubbleColor)
        assertEquals(ThemeBackgroundOrigin.GLOBAL, afterOverride.previewVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT).origin)
        assertEquals("bg_global", afterOverride.previewVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT).image!!.assetId)

        // 仅恢复详情日间 -> 列表无图保留，详情日间恢复作者原版
        editVm.restoreDetailForMode(ThemeMode.LIGHT)
        val afterRestoreDetailLight = editVm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(customColor("#FF223344"), afterRestoreDetailLight.previewVisuals.detail.light.sentBubbleColor)
        assertEquals("bg_detail_author", afterRestoreDetailLight.previewVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT).image!!.assetId)
        assertFalse(afterRestoreDetailLight.isListBackgroundActiveForPreviewMode)
    }

    // 整改 #3a: 提交后到外部删除在 commitMutex 锁未释放前即已排队等待，接管保护至关闭且校验真实字节
    @Test
    fun saveThenImmediateDeleteProtectsCommittedAssetUntilEditorCloses() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("handover_lock"), dispatcher = dispatcher)
        try {
            val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L, revision = 1L)
            envControlled.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
            val realRepo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(realRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            val onCommittedEntered = CompletableDeferred<Unit>()
            val onCommittedRelease = CompletableDeferred<Unit>()
            val gatedRepo = object : ThemeLibraryRepository by realRepo {
                override suspend fun updateWithAssets(
                    prepare: suspend (vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging) -> Unit,
                    transform: (ThemeLibrary) -> ThemeLibrary,
                    onCommitted: suspend (ThemeLibrary) -> Unit,
                ): Result<Unit> {
                    return realRepo.updateWithAssets(
                        prepare = prepare,
                        transform = transform,
                        onCommitted = { lib ->
                            onCommitted(lib)
                            onCommittedEntered.complete(Unit)
                            withTimeout(5_000) { onCommittedRelease.await() }
                        },
                    )
                }
            }

            val uri = "content://picker/handover_bg"
            val bytes = "handover-bytes".toByteArray()
            envControlled.assetRepository.putReadableUri(uri, bytes)

            val vm = ThemeEditorViewModel(
                libraryRepository = gatedRepo,
                assetRepository = envControlled.assetRepository,
                colorExtractor = envControlled.colorExtractor,
                highTextContrastEnabled = MutableStateFlow(false),
                initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            val store = envControlled.attachStore(vm)
            dispatcher.runCurrent()
            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uri)
            dispatcher.runCurrent()

            // exitAfterSave = false：保存进入 onCommitted 完成快照接管，但提交锁尚未释放
            vm.saveOnly()
            dispatcher.runCurrent()
            withTimeout(5_000) { onCommittedEntered.await() }

            // 提交锁未释放期间外部删除即排队等候，放行锁后立即删除并执行 GC
            val deleteResult = CompletableDeferred<Result<Unit>>()
            envControlled.newScope().launch {
                deleteResult.complete(realRepo.update { it.deleteTheme("theme_a") })
            }
            dispatcher.runCurrent()
            assertFalse(deleteResult.isCompleted)

            onCommittedRelease.complete(Unit)
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { deleteResult.await() }.isSuccess)

            val ready = vm.uiState.value as ThemeEditorUiState.Ready
            val savedRef = ready.previewVisuals.detail.backgrounds.light.image!!
            assertTrue(ready.isTargetMissing)
            assertNull(realRepo.library.value.findTheme("theme_a"))
            val formalFile = envControlled.formalAssetFile(savedRef.assetId)
            assertTrue(formalFile.exists())
            assertArrayEquals(bytes, formalFile.readBytes())

            // 销毁编辑器释放快照 -> 回收才删除 savedRef
            store.clear()
            dispatcher.runCurrent()
            assertFalse(formalFile.exists())
        } finally {
            envControlled.tearDown()
        }
    }

    @Test
    fun createFromExistingFlattensAndProtectsAssetsAndValidationCoversCodePoints() = runBlocking {
        env.writeFormalAsset("bg_src_l")
        env.writeFormalAsset("bg_src_hidden_d")
        val source = syntheticTheme(
            id = "theme_src",
            displayName = "原主题",
            installedAt = 1_000L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = bgImage("bg_src_l"),
                        dark = bgImage("bg_src_hidden_d"),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(source, activeThemeId = BUILTIN_THEME_ID))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        // 从已有主题创建：持有快照，即使源主题被删除仍可安全保存，且只带出共图可见图
        val vm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromExisting("theme_src"))
        assertTrue(repo.update { it.deleteTheme("theme_src") }.isSuccess)
        assertTrue("创建会话快照应保活源图", env.formalAssetFile("bg_src_l").exists())

        // 64 个 emoji 码点（每个占 2 UTF-16 char）应合法，65 个应失败；作者 65、简介 501 应失败
        val emoji64 = "🎨".repeat(64)
        vm.setName(emoji64)
        vm.setAuthor("a".repeat(65))
        vm.setDescription("d".repeat(501))
        vm.saveOnly()
        val invalidMeta = (vm.uiState.value as ThemeEditorUiState.Ready).metadata
        assertNull(invalidMeta.nameError)
        assertEquals(ThemeTextValidationError.TOO_LONG, invalidMeta.authorError)
        assertEquals(ThemeTextValidationError.TOO_LONG, invalidMeta.descriptionError)

        vm.setAuthor("作者64".padEnd(64, 'a'))
        vm.setDescription("简介".padEnd(500, 'b'))
        vm.saveOnly()

        val created = repo.library.value.findTheme("created_1")!!
        assertEquals(emoji64, created.displayName)
        assertEquals(setOf(vip.mystery0.pixel.text.domain.theme.ThemeImageReference("bg_src_l")), created.original.referencedAssets())
        assertTrue(env.formalAssetFile("bg_src_l").exists())
        // 隐藏槽位 bg_src_hidden_d 未被新主题引用，且创建会话保存已切到新主题后应被回收
        assertFalse(env.formalAssetFile("bg_src_hidden_d").exists())
        assertEquals(BUILTIN_THEME_ID, repo.library.value.activeThemeId)
    }

    @Test
    fun colorExtractionFailuresGlobalSeedExtractAndUnsavedExitPromptFlow() = runBlocking {
        env.persistInitial(ThemeLibrary())
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val transparentUri = "content://picker/transparent"
        val validUri = "content://picker/valid_photo"
        env.colorExtractor.setResult(transparentUri, ThemeImageColorExtractionResult.NoExtractableColor)
        env.colorExtractor.setResult(
            validUri,
            ThemeImageColorExtractionResult.Success(
                ThemeImageColorExtraction(seedColor = 0xFF228844.toInt(), thumbnailBytes = byteArrayOf(9, 8)),
            ),
        )
        env.assetRepository.putReadableUri(validUri, "valid-bytes".toByteArray())

        // 1) 透明图降级提示，允许手动选色或重选，不创建草稿
        val vm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromImage(transparentUri))
        val failedState = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR, failedState.creationPhoto!!.photoError)
        assertEquals(0, env.assetRepository.createDraftCalls)

        // 切到正常图后开启背景再取消 -> 正常提取且不落盘
        vm.pickCreationPhoto(validUri)
        assertEquals(0xFF228844.toInt(), (vm.uiState.value as ThemeEditorUiState.Ready).creationPhoto!!.extractedSeedColor)

        // 2) 未保存退出保护：继续编辑 -> 保留草稿；保存并退出 -> 成功落盘
        vm.setName("森林")
        vm.setAuthor("测试")
        vm.requestExit()
        assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).showUnsavedExitPrompt)
        vm.dismissExitPrompt()
        assertFalse((vm.uiState.value as ThemeEditorUiState.Ready).showUnsavedExitPrompt)

        vm.saveAndExit(applyTheme = true)
        assertEquals("created_1", repo.library.value.activeThemeId)
        assertEquals("森林", repo.library.value.findTheme("created_1")!!.displayName)
        assertEquals(0, env.assetRepository.createDraftCalls)

        // 3) 全局分区从图片仅取色与日夜独立种子切换
        val editVm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("created_1"))
        val secondSeedUri = "content://picker/seed_dark"
        env.colorExtractor.setResult(
            secondSeedUri,
            ThemeImageColorExtractionResult.Success(ThemeImageColorExtraction(seedColor = 0xFF991122.toInt())),
        )
        editVm.setUseSameSeed(false)
        editVm.setPreviewMode(ThemeMode.DARK)
        editVm.extractSeedFromImage(secondSeedUri)
        assertEquals(0, env.assetRepository.createDraftCalls)
        val afterSeed = editVm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(0xFF228844.toInt(), afterSeed.previewVisuals.colorSource.seedFor(ThemeMode.LIGHT))
        assertEquals(0xFF991122.toInt(), afterSeed.previewVisuals.colorSource.seedFor(ThemeMode.DARK))

        // 编辑器内查看原版 & 恢复整体原版保留阅读偏好且需显式保存
        editVm.setTextScale(1.5f)
        editVm.openCompareOriginal()
        assertNotNull((editVm.uiState.value as ThemeEditorUiState.Ready).comparingOriginal)
        editVm.closeCompareOriginal()
        editVm.restoreAllVisualsToOriginal()
        val afterRestore = editVm.uiState.value as ThemeEditorUiState.Ready
        assertTrue(afterRestore.draftOverrides.isEmpty())
        assertEquals(1.5f, afterRestore.readingPreferences.textScale)
        assertTrue(afterRestore.hasUnsavedChanges)
    }

    @Test
    fun doubleSaveIsIgnoredWhileInFlightAndCancelPrepareRollsBack() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("double_save"), dispatcher = dispatcher)
        try {
            val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L, revision = 1L)
            envControlled.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
            val realRepo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(realRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            val prepareEntered = CompletableDeferred<Unit>()
            val prepareRelease = CompletableDeferred<Unit>()
            val updateWithAssetsCalls = AtomicInteger(0)
            val gatedRepo = object : ThemeLibraryRepository by realRepo {
                override suspend fun updateWithAssets(
                    prepare: suspend (vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging) -> Unit,
                    transform: (ThemeLibrary) -> ThemeLibrary,
                    onCommitted: suspend (ThemeLibrary) -> Unit,
                ): Result<Unit> {
                    updateWithAssetsCalls.incrementAndGet()
                    return realRepo.updateWithAssets(
                        prepare = { staging ->
                            prepare(staging)
                            if (!prepareEntered.isCompleted) {
                                prepareEntered.complete(Unit)
                                withTimeout(5_000) { prepareRelease.await() }
                            }
                        },
                        transform = transform,
                        onCommitted = onCommitted,
                    )
                }
            }

            val uri = "content://picker/double_save"
            val doubleSaveBytes = "double-save-bytes".toByteArray()
            envControlled.assetRepository.putReadableUri(uri, doubleSaveBytes)

            val vm = ThemeEditorViewModel(
                libraryRepository = gatedRepo,
                assetRepository = envControlled.assetRepository,
                colorExtractor = envControlled.colorExtractor,
                highTextContrastEnabled = MutableStateFlow(false),
                initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vm)
            val events = mutableListOf<ThemeEditorEvent>()
            val eventsJob = envControlled.newScope().launch { vm.events.collect { events += it } }
            dispatcher.runCurrent()

            vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, uri)
            dispatcher.runCurrent()
            assertNotNull((vm.uiState.value as ThemeEditorUiState.Ready).previewVisuals.detail.backgrounds.light.image)

            vm.saveOnly()
            dispatcher.runCurrent()
            withTimeout(5_000) { prepareEntered.await() }
            assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).isSaving)

            // 保存期间重复点击 saveOnly 必须被防重忽略（只允许 1 次提交调用与 1 条 Saved 事件）
            vm.saveOnly()
            prepareRelease.complete(Unit)
            dispatcher.runCurrent()

            val afterSave = vm.uiState.value as ThemeEditorUiState.Ready
            assertFalse(afterSave.isSaving)
            assertFalse(afterSave.hasUnsavedChanges)
            assertEquals(1, updateWithAssetsCalls.get())
            assertEquals(listOf(ThemeEditorEvent.Saved("theme_a", applied = false)), events)
            val committedTheme = realRepo.library.value.findTheme("theme_a")!!
            assertEquals(2L, committedTheme.revision)
            val committedAssetRef = committedTheme.effectiveVisuals().detail.backgrounds.light.image!!
            val committedFile = envControlled.formalAssetFile(committedAssetRef.assetId)
            assertEquals(1, envControlled.assetsDir.listFiles().orEmpty().size)
            assertArrayEquals(doubleSaveBytes, committedFile.readBytes())
            eventsJob.cancel()

            // prepare 挂起时销毁编辑器 -> 回滚本次已发布的正式图且清理草稿
            val cancelEntered = CompletableDeferred<Unit>()
            val cancelRelease = CompletableDeferred<Unit>()
            val cancelRepoCalls = AtomicInteger(0)
            val cancelRepo = object : ThemeLibraryRepository by realRepo {
                override suspend fun updateWithAssets(
                    prepare: suspend (vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging) -> Unit,
                    transform: (ThemeLibrary) -> ThemeLibrary,
                    onCommitted: suspend (ThemeLibrary) -> Unit,
                ): Result<Unit> {
                    cancelRepoCalls.incrementAndGet()
                    return realRepo.updateWithAssets(
                        prepare = { staging ->
                            prepare(staging)
                            cancelEntered.complete(Unit)
                            withTimeout(5_000) { cancelRelease.await() }
                        },
                        transform = transform,
                        onCommitted = onCommitted,
                    )
                }
            }
            val uriCancel = "content://picker/cancel_prepare"
            envControlled.assetRepository.putReadableUri(uriCancel, "cancel-prepare-bytes".toByteArray())
            val vmCancel = ThemeEditorViewModel(
                libraryRepository = cancelRepo,
                assetRepository = envControlled.assetRepository,
                colorExtractor = envControlled.colorExtractor,
                highTextContrastEnabled = MutableStateFlow(false),
                initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            val storeCancel = envControlled.attachStore(vmCancel)
            val cancelEvents = mutableListOf<ThemeEditorEvent>()
            val cancelEventsJob = envControlled.newScope().launch { vmCancel.events.collect { cancelEvents += it } }
            dispatcher.runCurrent()
            vmCancel.selectBackgroundImage(ThemeBackgroundScope.LIST, ThemeMode.LIGHT, uriCancel)
            dispatcher.runCurrent()

            vmCancel.saveOnly()
            dispatcher.runCurrent()
            withTimeout(5_000) { cancelEntered.await() }
            // 在 prepare 阶段销毁 VM 触发取消 -> 回滚新发布正式图
            storeCancel.clear()
            cancelRelease.complete(Unit)
            dispatcher.runCurrent()
            cancelEventsJob.cancel()

            assertEquals(1, cancelRepoCalls.get())
            assertTrue(cancelEvents.isEmpty())
            assertEquals(2L, realRepo.library.value.findTheme("theme_a")!!.revision)
            assertEquals(1, envControlled.assetsDir.listFiles().orEmpty().size)
            assertArrayEquals(doubleSaveBytes, committedFile.readBytes())
            assertTrue(envControlled.draftsDir.listFiles().orEmpty().isEmpty())
        } finally {
            envControlled.tearDown()
        }
    }

    @Test
    fun cleanDraftRebasesOnExternalUpdateAndConflictReloadDiscardsDraft() = runBlocking {
        env.writeFormalAsset("bg_orig")
        env.writeFormalAsset("bg_ext")
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "旧名",
            installedAt = 1_000L,
            revision = 1L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = customColor("#FF112233")),
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_orig"), dark = ThemeBackground.none()),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a"))
        // 1) 清洁草稿遇外部改名与外部更新 -> 自动同步最新名与基线
        assertTrue(
            repo.update { current ->
                current.renameTheme("theme_a", "新名")
                    .updateThemeOverrides("theme_a") {
                        it.copy(
                            detail = ConversationDetailOverrides(
                                light = ConversationDetailAppearanceOverrides(
                                    sentBubbleColor = ThemeColorSelection.custom(customColor("#FF445566")),
                                ),
                            ),
                        )
                    }
            }.isSuccess,
        )
        val rebased = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals("新名", rebased.targetDisplayName)
        assertFalse(rebased.hasUnsavedChanges)
        assertEquals(customColor("#FF445566"), rebased.previewVisuals.detail.light.sentBubbleColor)
        val status = rebased.detailColorStatus(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE)
        assertTrue(status.canUseAuthorOriginal)
        assertEquals(customColor("#FF112233"), status.author)

        // 2) 同字段冲突时选择「重新载入」-> 抛弃本地草稿图并载入最新远程状态
        val localUri = "content://picker/conflict_local"
        env.assetRepository.putReadableUri(localUri, "local".toByteArray())
        vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, localUri)
        assertTrue(env.draftsDir.listFiles().orEmpty().isNotEmpty())
        assertTrue(
            repo.update { current ->
                current.updateThemeOverrides("theme_a") {
                    it.copy(
                        detail = it.detail.copy(
                            light = it.detail.light.copy(background = bgImage("bg_ext")),
                        ),
                    )
                }
            }.isSuccess,
        )
        vm.saveOnly()
        assertNotNull((vm.uiState.value as ThemeEditorUiState.Ready).conflict)

        vm.reloadFromLatest()
        val reloaded = vm.uiState.value as ThemeEditorUiState.Ready
        assertNull(reloaded.conflict)
        assertFalse(reloaded.hasUnsavedChanges)
        assertEquals("bg_ext", reloaded.previewVisuals.detail.backgrounds.light.image?.assetId)
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())
    }

    // 整改 #2: 普通保存遇阅读偏好冲突仍须严格报错；另存为新主题时仅冲突阅读字段取最新值、合入不冲突字段并保留视觉草稿与图
    @Test
    fun readingConflictBlocksNormalSaveButSaveAsNewThemeMergesUnconflictedAndKeepsLatestConflict() = runBlocking {
        env.writeFormalAsset("bg_author", byteArrayOf(7, 8))
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            revision = 1L,
            original = ThemeVisuals(
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_author"), dark = ThemeBackground.none()),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentTextColor = customColor("#FF111111")),
                ),
            ),
        )
        env.persistInitial(
            syntheticLibrary(
                themeA,
                activeThemeId = "theme_a",
                readingPreferences = ReadingPreferences(showSimInfo = true, textScale = 1.0f),
            ),
        )
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val draftBgUri = "content://picker/copy_reading_bg"
        val draftBgBytes = "copy-reading-bg".toByteArray()
        env.assetRepository.putReadableUri(draftBgUri, draftBgBytes)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        vm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.CustomArgb("#FF009966"))
        vm.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, draftBgUri)
        vm.setShowSimInfo(false)
        vm.setTextScale(1.3f)

        // 外部仅改全局字号为 1.6f
        assertTrue(
            repo.update { it.copy(readingPreferences = it.readingPreferences.copy(textScale = 1.6f)) }.isSuccess,
        )

        // 1) 普通保存必须冲突且不中途覆盖 A 或阅读偏好
        vm.saveOnly()
        val afterNormalConflict = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(
            setOf(ThemeSaveConflictField.Reading(ReadingPreferencesField.TEXT_SCALE)),
            afterNormalConflict.conflict?.conflictingFields,
        )
        assertEquals(ThemeEditorErrorReason.SAVE_CONFLICT, afterNormalConflict.lastError)
        assertEquals(1L, repo.library.value.findTheme("theme_a")!!.revision)
        assertEquals(ReadingPreferences(showSimInfo = true, textScale = 1.6f), repo.library.value.readingPreferences)
        assertEquals(1, env.draftsDir.listFiles().orEmpty().size)

        // 空名称另存校验失败 -> 保留原冲突与草稿
        vm.saveAsNewTheme(name = "   ", applyTheme = false)
        val afterInvalidCopy = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(ThemeTextValidationError.REQUIRED, afterInvalidCopy.metadata.nameError)
        assertEquals(1, env.draftsDir.listFiles().orEmpty().size)

        // 2) 另存为新主题（不应用）：成功建立 Copy 原版并合入 showSimInfo=false、保持冲突字号 1.6f，A 与活动项不变
        vm.saveAsNewTheme(name = "ReadingCopy", applyTheme = false, exitAfterSave = false)
        val afterCopy = vm.uiState.value as ThemeEditorUiState.Ready
        assertNull(afterCopy.conflict)
        assertNull(afterCopy.lastError)
        assertFalse(afterCopy.hasUnsavedChanges)
        val copy = repo.library.value.installedThemes.single { it.displayName == "ReadingCopy" }
        assertEquals("theme_a", repo.library.value.activeThemeId)
        assertEquals(customColor("#FF111111"), repo.library.value.findTheme("theme_a")!!.effectiveVisuals().detail.light.sentTextColor)
        assertFalse(copy.hasVisualOverrides)
        assertEquals(customColor("#FF009966"), copy.original.detail.light.sentTextColor)
        assertEquals("bg_author", copy.original.list.backgrounds.light.image?.assetId)
        val copyBgRef = copy.original.detail.backgrounds.light.image!!
        assertArrayEquals(draftBgBytes, env.formalAssetFile(copyBgRef.assetId).readBytes())
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())

        val expectedReading = ReadingPreferences(showSimInfo = false, textScale = 1.6f)
        assertEquals(expectedReading, repo.library.value.readingPreferences)
        assertEquals(expectedReading, afterCopy.readingPreferences)
        val reopened = env.newRepository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(expectedReading, reopened.library.value.readingPreferences)

        // 3) 复合冲突（外部删除目标主题 + 阅读字号再次冲突）-> 普通保存报 TARGET_MISSING，另存副本仍保留原版图与新图
        val copy2DraftUri = "content://picker/deleted_copy_bg"
        val copy2DraftBytes = "deleted-copy-bytes".toByteArray()
        env.assetRepository.putReadableUri(copy2DraftUri, copy2DraftBytes)
        val vmCombined = newEditor(
            repo,
            ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL),
            newThemeId = { "created_deleted_copy" },
        )
        vmCombined.selectBackgroundImage(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT, copy2DraftUri)
        vmCombined.setInputPlaceholder("自定义占位")
        vmCombined.setTextScale(1.2f)
        assertTrue(
            repo.update { current ->
                current.deleteTheme("theme_a").copy(
                    readingPreferences = current.readingPreferences.copy(textScale = 1.5f),
                )
            }.isSuccess,
        )
        vmCombined.saveOnly()
        assertEquals(ThemeEditorErrorReason.TARGET_MISSING, (vmCombined.uiState.value as ThemeEditorUiState.Ready).lastError)

        vmCombined.saveAsNewTheme(name = "DeletedReadingCopy", applyTheme = false, exitAfterSave = true)
        val deletedCopy = repo.library.value.installedThemes.single { it.displayName == "DeletedReadingCopy" }
        assertEquals("bg_author", deletedCopy.original.list.backgrounds.light.image?.assetId)
        assertArrayEquals(
            copy2DraftBytes,
            env.formalAssetFile(deletedCopy.original.detail.backgrounds.light.image!!.assetId).readBytes(),
        )
        assertEquals(
            ReadingPreferences(showSimInfo = false, inputPlaceholder = "自定义占位", textScale = 1.5f),
            repo.library.value.readingPreferences,
        )
    }

    // 整改 #3b: 从图片创建未成功取色、提取中或重选失败时，不得错用失败 URI 建草稿或静默保存无效空主题
    @Test
    fun creationPhotoFailedExtractOrRepickNeverSavesInvalidData() = runBlocking {
        val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L)
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val brokenFirstUri = "content://picker/broken_first"
        val validUri = "content://picker/valid_first"
        val brokenRepickUri = "content://picker/broken_repick"
        env.colorExtractor.setResult(brokenFirstUri, ThemeImageColorExtractionResult.NoExtractableColor)
        env.assetRepository.putReadableUri(brokenFirstUri, "transparent-bytes".toByteArray())
        env.colorExtractor.setResult(
            validUri,
            ThemeImageColorExtractionResult.Success(
                ThemeImageColorExtraction(seedColor = 0xFF336699.toInt(), thumbnailBytes = byteArrayOf(1, 2, 3)),
            ),
        )
        env.assetRepository.putReadableUri(validUri, "valid-photo-bytes".toByteArray())
        env.colorExtractor.setResult(brokenRepickUri, ThemeImageColorExtractionResult.Unreadable)

        // 1) 首图提取失败 -> 不得开启背景、不得静默保存空主题
        val vm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromImage(brokenFirstUri))
        val initFailed = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(initFailed.creationPhoto!!.hasSelectedPhoto)
        assertEquals(ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR, initFailed.creationPhoto.photoError)

        vm.setUseCreationPhotoAsBackground(true)
        assertEquals(0, env.assetRepository.createDraftCalls)
        assertFalse((vm.uiState.value as ThemeEditorUiState.Ready).creationPhoto!!.useAsBackground)

        vm.setName("无效空主题")
        vm.saveOnly()
        val blockedSave = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals(ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR, blockedSave.lastError)
        assertNull(repo.library.value.installedThemes.find { it.displayName == "无效空主题" })

        // 失败后若改为手动选色，则允许正常创建保存
        val manualVm = newEditor(repo, ThemeEditorLaunchSpec.CreateFromImage(brokenFirstUri), newThemeId = { "manual_after_fail" })
        manualVm.setFixedSeedColor(ThemeMode.LIGHT, 0xFF117755.toInt())
        manualVm.setName("手动兜底主题")
        manualVm.saveOnly()
        assertEquals(0xFF117755.toInt(), repo.library.value.findTheme("manual_after_fail")!!.original.colorSource.lightSeedColor)

        // 即使 brokenRepickUri 在底层文件可读，重选 B 提色失败后不得把 A 的缩略图/种子和 B 的 URI 混用
        env.assetRepository.putReadableUri(brokenRepickUri, "broken-repick-bytes".toByteArray())

        // 提取成功后再换图失败 -> 清掉旧背景草稿，保留上一次有效 A 预览，再次开启背景必须使用 A 字节而非 B
        vm.pickCreationPhoto(validUri)
        vm.setUseCreationPhotoAsBackground(true)
        assertEquals(1, env.draftsDir.listFiles().orEmpty().size)

        vm.pickCreationPhoto(brokenRepickUri)
        val afterRepickFail = vm.uiState.value as ThemeEditorUiState.Ready
        val photoAfterRepickFail = afterRepickFail.creationPhoto!!
        assertEquals(ThemeEditorErrorReason.IMAGE_UNREADABLE, photoAfterRepickFail.photoError)
        assertFalse(photoAfterRepickFail.useAsBackground)
        assertTrue(env.draftsDir.listFiles().orEmpty().isEmpty())
        assertTrue(photoAfterRepickFail.hasSelectedPhoto)
        assertEquals(0xFF336699.toInt(), photoAfterRepickFail.extractedSeedColor)

        vm.setUseCreationPhotoAsBackground(true)
        val rebuiltFromA = vm.uiState.value as ThemeEditorUiState.Ready
        assertTrue(rebuiltFromA.creationPhoto!!.useAsBackground)
        val rebuiltRef = rebuiltFromA.previewVisuals.globalBackground.light.image!!
        assertArrayEquals("valid-photo-bytes".toByteArray(), rebuiltFromA.previewAssets[rebuiltRef]!!.readBytes())
        vm.setUseCreationPhotoAsBackground(false)

        // 若已成功的 A 后续 URI 权限失效，开启背景失败仍保留 A 原配色可纯配色保存
        env.assetRepository.expireUri(validUri)
        vm.setUseCreationPhotoAsBackground(true)
        val expiredA = vm.uiState.value as ThemeEditorUiState.Ready
        assertFalse(expiredA.creationPhoto!!.useAsBackground)
        assertEquals(ThemeEditorErrorReason.IMAGE_UNREADABLE, expiredA.creationPhoto.photoError)
        assertEquals(0xFF336699.toInt(), expiredA.creationPhoto.extractedSeedColor)
        vm.setName("失效URI保留配色")
        vm.saveOnly()
        assertEquals(0xFF336699.toInt(), repo.library.value.installedThemes.single { it.displayName == "失效URI保留配色" }.original.colorSource.lightSeedColor)

        // 2) 首图仍在异步取色中时直接保存 -> 阻断保存而非取消后落盘空视觉
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("inflight_extract"), dispatcher = dispatcher)
        try {
            envControlled.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a"))
            val controlledRepo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(controlledRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            val slowUri = "content://picker/slow_extract"
            val extractEntered = CompletableDeferred<Unit>()
            val extractRelease = CompletableDeferred<Unit>()
            val gatedExtractor = object : vip.mystery0.pixel.text.viewmodel.theme.ThemeImageColorExtractor {
                override suspend fun extract(sourceUri: String): ThemeImageColorExtractionResult {
                    extractEntered.complete(Unit)
                    withTimeout(5_000) { extractRelease.await() }
                    return ThemeImageColorExtractionResult.Success(ThemeImageColorExtraction(seedColor = 0xFF4488CC.toInt()))
                }
            }
            val vmExtracting = ThemeEditorViewModel(
                libraryRepository = controlledRepo,
                assetRepository = envControlled.assetRepository,
                colorExtractor = gatedExtractor,
                highTextContrastEnabled = MutableStateFlow(false),
                initialLaunchSpec = ThemeEditorLaunchSpec.CreateFromImage(slowUri),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vmExtracting)
            dispatcher.runCurrent()
            withTimeout(5_000) { extractEntered.await() }
            assertTrue((vmExtracting.uiState.value as ThemeEditorUiState.Ready).creationPhoto!!.isExtractingColor)

            vmExtracting.setName("取色中保存")
            vmExtracting.saveOnly()
            dispatcher.runCurrent()
            assertNull(controlledRepo.library.value.installedThemes.find { it.displayName == "取色中保存" })

            extractRelease.complete(Unit)
            dispatcher.runCurrent()
            vmExtracting.saveOnly()
            dispatcher.runCurrent()
            val savedValid = controlledRepo.library.value.installedThemes.single { it.displayName == "取色中保存" }
            assertEquals(0xFF4488CC.toInt(), savedValid.original.colorSource.lightSeedColor)
        } finally {
            envControlled.tearDown()
        }
    }

    // Neon B1: reloadFromLatest 重载后必须重启库观测器，继续响应外部改名、清洁视觉更新、捏合字号与删除
    @Test
    fun reloadFromLatestReconnectsObserverForExternalRenameCleanUpdateReadingAndDelete() = runBlocking {
        env.writeFormalAsset("bg_reload", byteArrayOf(21, 22))
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "初版主题",
            installedAt = 1_000L,
            revision = 1L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = customColor("#FF112233")),
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_reload"), dark = ThemeBackground.none()),
                ),
            ),
        )
        val themeB = syntheticTheme(id = "theme_b", displayName = "主题B", installedAt = 2_000L, revision = 1L)
        env.persistInitial(
            syntheticLibrary(
                themeA,
                themeB,
                activeThemeId = "theme_a",
                readingPreferences = ReadingPreferences(textScale = 1.0f),
            ),
        )
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = newEditor(repo, ThemeEditorLaunchSpec.EditInstalled("theme_a", ThemeEditorSection.DETAIL))
        vm.setDetailColor(ThemeMode.LIGHT, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.CustomArgb("#FFAA0000"))
        assertTrue(
            repo.update { current ->
                current.updateThemeOverrides("theme_a") {
                    it.copy(
                        detail = ConversationDetailOverrides(
                            light = ConversationDetailAppearanceOverrides(
                                sentBubbleColor = ThemeColorSelection.custom(customColor("#FF00AA55")),
                            ),
                        ),
                    )
                }
            }.isSuccess,
        )
        vm.saveOnly()
        assertNotNull((vm.uiState.value as ThemeEditorUiState.Ready).conflict)

        vm.reloadFromLatest()
        val afterReload = vm.uiState.value as ThemeEditorUiState.Ready
        assertNull(afterReload.conflict)
        assertFalse(afterReload.hasUnsavedChanges)
        assertEquals(customColor("#FF00AA55"), afterReload.previewVisuals.detail.light.sentBubbleColor)

        // 重载后外部改名、切换活动项、更新字号与更新其他视觉字段必须继续实时反映
        assertTrue(
            repo.update { current ->
                current.withActiveTheme("theme_b")
                    .renameTheme("theme_a", "重载后新名")
                    .copy(readingPreferences = current.readingPreferences.copy(textScale = 1.75f))
                    .updateThemeOverrides("theme_a") {
                        it.copy(
                            detail = it.detail.copy(
                                light = it.detail.light.copy(
                                    sentTextColor = ThemeColorSelection.custom(customColor("#FF334455")),
                                ),
                            ),
                        )
                    }
            }.isSuccess,
        )
        val afterExternal = vm.uiState.value as ThemeEditorUiState.Ready
        assertEquals("重载后新名", afterExternal.targetDisplayName)
        assertFalse(afterExternal.isTargetActive)
        assertEquals(1.75f, afterExternal.readingPreferences.textScale)
        assertEquals(customColor("#FF334455"), afterExternal.previewVisuals.detail.light.sentTextColor)

        // 重载后外部删除 theme_a 必须立即进入 isTargetMissing 且保护资产直到放弃退出
        assertTrue(repo.update { it.deleteTheme("theme_a") }.isSuccess)
        assertTrue((vm.uiState.value as ThemeEditorUiState.Ready).isTargetMissing)
        assertTrue(env.formalAssetFile("bg_reload").exists())

        vm.confirmDiscardAndExit()
        assertFalse(env.formalAssetFile("bg_reload").exists())
    }

    // Neon B2: 高对比度抑制与异步后台解析尚未完成前不得误报缺图；解析完成确认真实缺失后再在两入口返回 true
    @Test
    fun missingAssetStatusSkipsHighContrastAndPendingResolutionAndReportsTrueMissing() {
        val main = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("b2_missing_gate"), dispatcher = main)
        try {
            envControlled.writeFormalAsset("bg_exists", byteArrayOf(9, 9))
            val themeValid = syntheticTheme(
                id = "theme_valid",
                displayName = "正常图",
                installedAt = 1_000L,
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(light = bgImage("bg_exists"), dark = ThemeBackground.none()),
                    ),
                ),
            )
            val themeMissing = syntheticTheme(
                id = "theme_missing",
                displayName = "真实缺图",
                installedAt = 2_000L,
                original = ThemeVisuals(
                    globalBackground = ThemeBackgrounds(light = bgImage("bg_missing_global"), dark = ThemeBackground.none()),
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(light = bgImage("bg_missing_detail"), dark = ThemeBackground.none()),
                    ),
                ),
            )
            envControlled.persistInitial(syntheticLibrary(themeValid, themeMissing, activeThemeId = "theme_valid"))
            val repo = envControlled.newRepository()
            val detail = ThemeBackgroundScope.DETAIL
            val light = ThemeMode.LIGHT
            val validRef = ThemeImageReference("bg_exists")
            val missingRef = ThemeImageReference("bg_missing_detail")
            val globalRef = ThemeImageReference("bg_missing_global")

            fun openEditor(
                themeId: String,
                highContrast: MutableStateFlow<Boolean>,
                io: ControlledTestDispatcher,
            ): ThemeEditorViewModel {
                val vm = ThemeEditorViewModel(
                    libraryRepository = repo,
                    assetRepository = envControlled.assetRepository,
                    colorExtractor = envControlled.colorExtractor,
                    highTextContrastEnabled = highContrast,
                    initialLaunchSpec = ThemeEditorLaunchSpec.EditInstalled(themeId, ThemeEditorSection.DETAIL),
                    viewModelScope = envControlled.newScope(),
                    cleanupScope = envControlled.newScope(),
                    ioDispatcher = io,
                )
                envControlled.attachStore(vm)
                // 只放行启动时的草稿清理，主队列发布首帧后，图片解析仍留在独立的 IO 队列。
                main.runCurrent()
                io.runCurrent()
                main.runCurrent()
                return vm
            }

            fun assertNoPreview(
                vm: ThemeEditorViewModel,
                themeId: String,
                ref: ThemeImageReference,
                highContrast: Boolean,
            ) {
                val state = vm.uiState.value as ThemeEditorUiState.Ready
                assertEquals(highContrast, state.highTextContrastEnabled)
                assertEquals(themeId, state.targetThemeId)
                assertEquals(ThemeEditorSection.DETAIL, state.section)
                val status = state.backgroundStatus(detail, light)
                assertEquals(ref, status.resolved.image)
                assertTrue(state.previewAssets.isEmpty())
                assertFalse(state.isImageMissing(detail, light))
                assertFalse(status.isMissingAsset)
            }

            fun assertResolvedFile(vm: ThemeEditorViewModel, ref: ThemeImageReference) {
                val state = vm.uiState.value as ThemeEditorUiState.Ready
                assertFalse(state.highTextContrastEnabled)
                val status = state.backgroundStatus(detail, light)
                assertEquals(ref, status.resolved.image)
                assertEquals(envControlled.formalAssetFile(ref.assetId).canonicalFile, state.previewAssets[ref])
                assertFalse(state.isImageMissing(detail, light))
                assertFalse(status.isMissingAsset)
            }

            // 有效图：关闭高对比度后先只推进主队列，区分解析中与仍受高对比度抑制的状态。
            val highContrastValid = MutableStateFlow(true)
            val validIo = ControlledTestDispatcher()
            val vmValid = openEditor("theme_valid", highContrastValid, validIo)
            assertNoPreview(vmValid, "theme_valid", validRef, highContrast = true)

            highContrastValid.value = false
            main.runCurrent()
            assertNoPreview(vmValid, "theme_valid", validRef, highContrast = false)
            validIo.runCurrent()
            main.runCurrent()
            assertResolvedFile(vmValid, validRef)

            highContrastValid.value = true
            main.runCurrent()
            assertNoPreview(vmValid, "theme_valid", validRef, highContrast = true)
            highContrastValid.value = false
            main.runCurrent()
            assertNoPreview(vmValid, "theme_valid", validRef, highContrast = false)
            validIo.runCurrent()
            main.runCurrent()
            assertResolvedFile(vmValid, validRef)

            // 正常模式首次进入编辑器，首帧尚未解析图片，两入口都不能提前报缺图。
            val pendingIo = ControlledTestDispatcher()
            val vmPending = openEditor("theme_valid", MutableStateFlow(false), pendingIo)
            assertNoPreview(vmPending, "theme_valid", validRef, highContrast = false)
            pendingIo.runCurrent()
            main.runCurrent()
            assertResolvedFile(vmPending, validRef)

            // 真实缺图：只有 IO 完成后，详情直接引用和继承全局图才都应报缺失。
            val hcMissing = MutableStateFlow(true)
            val missingIo = ControlledTestDispatcher()
            val vmMissing = openEditor("theme_missing", hcMissing, missingIo)
            assertNoPreview(vmMissing, "theme_missing", missingRef, highContrast = true)
            hcMissing.value = false
            main.runCurrent()
            assertNoPreview(vmMissing, "theme_missing", missingRef, highContrast = false)
            missingIo.runCurrent()
            main.runCurrent()
            val confirmedMissing = vmMissing.uiState.value as ThemeEditorUiState.Ready
            val direct = confirmedMissing.backgroundStatus(detail, light)
            assertEquals(ThemeBackgroundOrigin.PAGE, direct.resolved.origin)
            assertEquals(missingRef, direct.resolved.image)
            assertTrue(confirmedMissing.isImageMissing(detail, light))
            assertTrue(direct.isMissingAsset)

            vmMissing.setBackgroundInheritGlobal(detail, light)
            main.runCurrent()
            val confirmedInheritedMissing = vmMissing.uiState.value as ThemeEditorUiState.Ready
            val inherited = confirmedInheritedMissing.backgroundStatus(detail, light)
            assertEquals(ThemeBackgroundOrigin.GLOBAL, inherited.resolved.origin)
            assertEquals(globalRef, inherited.resolved.image)
            assertTrue(confirmedInheritedMissing.isImageMissing(detail, light))
            assertTrue(inherited.isMissingAsset)

            // 保持继承引用不变，抑制期间补回文件，再关闭高对比度必须重新解析。
            hcMissing.value = true
            main.runCurrent()
            assertNoPreview(vmMissing, "theme_missing", globalRef, highContrast = true)
            envControlled.writeFormalAsset(globalRef.assetId)
            hcMissing.value = false
            main.runCurrent()
            assertNoPreview(vmMissing, "theme_missing", globalRef, highContrast = false)
            missingIo.runCurrent()
            main.runCurrent()
            assertResolvedFile(vmMissing, globalRef)
        } finally {
            envControlled.tearDown()
        }
    }

    private fun newEditor(
        repo: vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository,
        spec: ThemeEditorLaunchSpec,
        newThemeId: (() -> String)? = null,
    ): ThemeEditorViewModel {
        val idSeq = AtomicInteger(0)
        val vm = ThemeEditorViewModel(
            libraryRepository = repo,
            assetRepository = env.assetRepository,
            colorExtractor = env.colorExtractor,
            highTextContrastEnabled = MutableStateFlow(false),
            initialLaunchSpec = spec,
            newThemeId = newThemeId ?: { "created_${idSeq.incrementAndGet()}" },
            clock = { 5_000L },
            viewModelScope = env.newScope(),
            cleanupScope = env.newScope(),
            ioDispatcher = env.dispatcher,
        )
        env.attachStore(vm)
        return vm
    }
}
