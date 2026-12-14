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
import org.junit.After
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
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.viewmodel.ThemeLibraryViewModel

class ThemeLibrarySessionTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var env: ThemeSessionTestEnv

    @Before
    fun setUp() {
        env = ThemeSessionTestEnv(temporary.newFolder("lib_test"))
    }

    @After
    fun tearDown() {
        env.tearDown()
    }

    // Neon 4.3 #10: 加载中、仅内置默认引导、读取失败可重试且不把空库写回
    @Test
    fun loadingEmptyAndReadErrorStates() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("controlled"), dispatcher = dispatcher)
        try {
            envControlled.libraryFile().writeText("{corrupt")
            val repo = envControlled.newRepository(ioDispatcher = dispatcher)
            val vm = ThemeLibraryViewModel(
                libraryRepository = repo,
                assetRepository = envControlled.assetRepository,
                highTextContrastEnabled = MutableStateFlow(false),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vm)

            assertTrue(vm.uiState.value is ThemeLibraryUiState.Loading)

            // 禁止在未加载时操作默认库
            vm.setAppearanceMode(ThemeModePreference.DARK)
            dispatcher.runCurrent()

            val failed = vm.uiState.value as ThemeLibraryUiState.Failed
            assertEquals(ThemeLibraryLoadFailure.CORRUPT, failed.failure)
            assertEquals("{corrupt", envControlled.libraryFile().readText())

            // 修复磁盘为仅内置默认并重试，进入首次使用引导态
            envControlled.persistInitial(ThemeLibrary())
            vm.retryLoad()
            dispatcher.runCurrent()

            val ready = vm.uiState.value as ThemeLibraryUiState.Ready
            assertEquals(BUILTIN_THEME_ID, ready.activeThemeId)
            assertTrue(ready.showFirstUseGuide)
            assertEquals(listOf(BUILTIN_THEME_ID), ready.themes.map { it.id })
            val builtinCard = ready.themes.single()
            assertTrue(builtinCard.availableActions.canOpenReadingPreferences)
            assertTrue(builtinCard.availableActions.canCreateFromBuiltin)
            assertFalse(builtinCard.availableActions.canRename)
            assertFalse(builtinCard.availableActions.canDelete)
            assertFalse(builtinCard.availableActions.canRestoreOriginal)

            // 使用受控作用域启动写入，先推进调度器再有界等待结果
            val installDone = CompletableDeferred<Result<Unit>>()
            envControlled.newScope().launch {
                val res = repo.update { current ->
                    current.copy(
                        installedThemes = current.installedThemes + syntheticTheme(
                            id = "theme_alpha",
                            displayName = "山茶",
                            installedAt = 2_000L,
                        ),
                    )
                }
                installDone.complete(res)
            }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { installDone.await() }.isSuccess)

            val readyAfterInstall = vm.uiState.value as ThemeLibraryUiState.Ready
            assertFalse(readyAfterInstall.showFirstUseGuide)
            assertEquals(listOf(BUILTIN_THEME_ID, "theme_alpha"), readyAfterInstall.themes.map { it.id })
        } finally {
            envControlled.tearDown()
        }
    }

    // Neon 4.3 #7 + 1.A→B→A 连续切换：单调度器 + 挂起门栓串行按请求顺序执行
    @Test
    fun rapidSwitchAppliesLastSelectionIncludingRoundTripAndPreservesPriorOnFailure() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("switch_controlled"), dispatcher = dispatcher)
        try {
            val a = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L)
            val b = syntheticTheme("theme_b", displayName = "主题B", installedAt = 2_000L)
            val c = syntheticTheme("theme_c", displayName = "主题C", installedAt = 3_000L)
            envControlled.persistInitial(
                syntheticLibrary(
                    a, b, c,
                    activeThemeId = "theme_a",
                    appearanceMode = ThemeModePreference.DARK,
                    readingPreferences = ReadingPreferences(showSimInfo = false, textScale = 1.35f),
                ),
            )
            val realRepo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(realRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            var gateB = true
            val bEntered = CompletableDeferred<Unit>()
            val bRelease = CompletableDeferred<Unit>()
            var cGateActive = false
            val cEntered = CompletableDeferred<Unit>()
            val cRelease = CompletableDeferred<Unit>()
            var failNextC = false

            val gatedRepo = object : ThemeLibraryRepository by realRepo {
                override suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit> {
                    if (gateB) {
                        gateB = false
                        bEntered.complete(Unit)
                        bRelease.await()
                    } else if (cGateActive) {
                        cGateActive = false
                        cEntered.complete(Unit)
                        cRelease.await()
                        if (failNextC) {
                            failNextC = false
                            envControlled.fs.failNextMove = true
                        }
                    }
                    return realRepo.update(transform)
                }
            }

            val vm = ThemeLibraryViewModel(
                libraryRepository = gatedRepo,
                assetRepository = envControlled.assetRepository,
                highTextContrastEnabled = MutableStateFlow(false),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vm)
            dispatcher.runCurrent()

            // 1) 快速 A -> B -> A：当 B 仍在挂起中，点回 A 不能因当前库还是 A 而被误丢
            vm.selectTheme("theme_b")
            dispatcher.runCurrent()
            withTimeout(5_000) { bEntered.await() }
            assertEquals("theme_a", (vm.uiState.value as ThemeLibraryUiState.Ready).activeThemeId)

            vm.selectTheme("theme_a")
            bRelease.complete(Unit)
            dispatcher.runCurrent()

            val afterRoundTrip = vm.uiState.value as ThemeLibraryUiState.Ready
            assertNull(afterRoundTrip.pendingSwitchThemeId)
            assertEquals("theme_a", afterRoundTrip.activeThemeId)
            assertEquals("theme_a", realRepo.library.value.activeThemeId)

            // 2) 快速排队 A -> B -> C，B 成功而 C 失败 -> 保留前次成功项 B，并支持重试切换 C
            val secondBEntered = CompletableDeferred<Unit>()
            val secondBRelease = CompletableDeferred<Unit>()
            var gateSecondB = true
            val gatedRepo2 = object : ThemeLibraryRepository by realRepo {
                override suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit> {
                    if (gateSecondB) {
                        gateSecondB = false
                        secondBEntered.complete(Unit)
                        secondBRelease.await()
                        cGateActive = true
                        failNextC = true
                    } else if (cGateActive) {
                        cGateActive = false
                        cEntered.complete(Unit)
                        cRelease.await()
                        if (failNextC) {
                            failNextC = false
                            envControlled.fs.failNextMove = true
                        }
                    }
                    return realRepo.update(transform)
                }
            }
            val vm2 = ThemeLibraryViewModel(
                libraryRepository = gatedRepo2,
                assetRepository = envControlled.assetRepository,
                highTextContrastEnabled = MutableStateFlow(false),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vm2)
            dispatcher.runCurrent()

            vm2.selectTheme("theme_b")
            dispatcher.runCurrent()
            withTimeout(5_000) { secondBEntered.await() }
            vm2.selectTheme("theme_c")
            secondBRelease.complete(Unit)
            dispatcher.runCurrent()
            withTimeout(5_000) { cEntered.await() }
            cRelease.complete(Unit)
            dispatcher.runCurrent()

            val afterFail = vm2.uiState.value as ThemeLibraryUiState.Ready
            assertNull(afterFail.pendingSwitchThemeId)
            assertEquals("theme_b", afterFail.activeThemeId)
            assertEquals("theme_c", afterFail.switchError?.themeId)
            assertEquals("theme_b", realRepo.library.value.activeThemeId)

            // 重试切换 C 成功
            vm2.retrySwitch()
            dispatcher.runCurrent()
            val afterRetry = vm2.uiState.value as ThemeLibraryUiState.Ready
            assertEquals("theme_c", afterRetry.activeThemeId)
            assertNull(afterRetry.switchError)
            assertEquals("theme_c", realRepo.library.value.activeThemeId)
            assertEquals(ThemeModePreference.DARK, realRepo.library.value.appearanceMode)
            assertEquals(ReadingPreferences(showSimInfo = false, textScale = 1.35f), realRepo.library.value.readingPreferences)
        } finally {
            envControlled.tearDown()
        }
    }

    // 整改 #1: 外观模式空闲相同不写盘，队列阻塞时 A -> B 必须按序以最后一次选择为准且落盘
    @Test
    fun appearanceModeRoundTripUnderContentionAppliesLastSelectionAndSkipsRedundantIdleWrite() = runBlocking {
        val dispatcher = ControlledTestDispatcher()
        val envControlled = ThemeSessionTestEnv(temporary.newFolder("appearance_contention"), dispatcher = dispatcher)
        try {
            val themeA = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L)
            val reading = ReadingPreferences(showSimInfo = false, inputPlaceholder = "写信息", textScale = 1.25f)
            envControlled.persistInitial(
                syntheticLibrary(
                    themeA,
                    activeThemeId = "theme_a",
                    appearanceMode = ThemeModePreference.FOLLOW_SYSTEM,
                    readingPreferences = reading,
                ),
            )
            val realRepo = envControlled.newRepository(ioDispatcher = dispatcher)
            val loadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { loadDone.complete(realRepo.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { loadDone.await() }.isSuccess)

            val updateCalls = AtomicInteger(0)
            val gateNextUpdate = java.util.concurrent.atomic.AtomicBoolean(false)
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val gatedRepo = object : ThemeLibraryRepository by realRepo {
                override suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit> {
                    updateCalls.incrementAndGet()
                    if (gateNextUpdate.compareAndSet(true, false)) {
                        entered.complete(Unit)
                        withTimeout(5_000) { release.await() }
                    }
                    return realRepo.update(transform)
                }
            }

            val vm = ThemeLibraryViewModel(
                libraryRepository = gatedRepo,
                assetRepository = envControlled.assetRepository,
                highTextContrastEnabled = MutableStateFlow(false),
                viewModelScope = envControlled.newScope(),
                cleanupScope = envControlled.newScope(),
                ioDispatcher = dispatcher,
            )
            envControlled.attachStore(vm)
            dispatcher.runCurrent()

            // 空闲时点击当前已启用外观模式不得真实写盘
            vm.setAppearanceMode(ThemeModePreference.FOLLOW_SYSTEM)
            dispatcher.runCurrent()
            assertEquals(0, updateCalls.get())

            // 先入队 DARK 并阻塞 update，再点击回 FOLLOW_SYSTEM -> 放行后最终停在 FOLLOW_SYSTEM
            gateNextUpdate.set(true)
            vm.setPreviewPage(ThemePreviewPage.DETAIL)
            vm.setPreviewModeOverride(ThemeMode.DARK)
            vm.setAppearanceMode(ThemeModePreference.DARK)
            dispatcher.runCurrent()
            withTimeout(5_000) { entered.await() }

            vm.setAppearanceMode(ThemeModePreference.FOLLOW_SYSTEM)
            dispatcher.runCurrent()
            release.complete(Unit)
            dispatcher.runCurrent()

            assertEquals(2, updateCalls.get())
            assertEquals(ThemeModePreference.FOLLOW_SYSTEM, realRepo.library.value.appearanceMode)
            val ready = vm.uiState.value as ThemeLibraryUiState.Ready
            assertEquals(ThemeModePreference.FOLLOW_SYSTEM, ready.appearanceMode)
            assertEquals("theme_a", ready.activeThemeId)
            assertEquals(ThemePreviewPage.DETAIL, ready.previewPage)
            assertEquals(ThemeMode.DARK, ready.previewModeOverride)
            assertEquals(reading, realRepo.library.value.readingPreferences)

            // 重新打开磁盘仓库确认 FOLLOW_SYSTEM 已持久化，而不是误停留在 DARK
            val reopened = envControlled.newRepository(ioDispatcher = dispatcher)
            val reloadDone = CompletableDeferred<Result<ThemeLibrary>>()
            envControlled.newScope().launch { reloadDone.complete(reopened.ensureLoaded()) }
            dispatcher.runCurrent()
            assertTrue(withTimeout(5_000) { reloadDone.await() }.isSuccess)
            assertEquals(ThemeModePreference.FOLLOW_SYSTEM, reopened.library.value.appearanceMode)
            assertEquals("theme_a", reopened.library.value.activeThemeId)
            assertEquals(reading, reopened.library.value.readingPreferences)
        } finally {
            envControlled.tearDown()
        }
    }

    @Test
    fun deleteInactiveKeepsActiveRenameValidatesAndCompareProtectsAssets() = runBlocking {
        env.writeFormalAsset("bg_inactive")
        val activeTheme = syntheticTheme("theme_active", displayName = "活动主题", installedAt = 1_000L)
        val inactiveTheme = syntheticTheme(
            id = "theme_inactive",
            displayName = "非活动主题",
            installedAt = 2_000L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_inactive"), dark = ThemeBackground.none()),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(customColor("#FF112233")),
                    ),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(activeTheme, inactiveTheme, activeThemeId = "theme_active"))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val vm = ThemeLibraryViewModel(
            libraryRepository = repo,
            assetRepository = env.assetRepository,
            highTextContrastEnabled = MutableStateFlow(false),
            viewModelScope = env.newScope(),
            cleanupScope = env.newScope(),
        )
        val store = env.attachStore(vm)

        // 非法重命名：空白、控制字符、超长均被拒绝且不改名
        vm.renameTheme("theme_inactive", "   ")
        vm.renameTheme("theme_inactive", "坏\u0000名字")
        vm.renameTheme("theme_inactive", "x".repeat(65))
        assertEquals("非活动主题", repo.library.value.findTheme("theme_inactive")!!.displayName)

        // 打开查看原版持有真实快照；即使外部删除 theme_inactive，对照期间资产仍被保护，关闭对照后才回收
        vm.openCompareOriginal("theme_inactive")
        assertNotNull((vm.uiState.value as ThemeLibraryUiState.Ready).comparingOriginal)
        vm.deleteTheme("theme_inactive")
        assertEquals("theme_active", repo.library.value.activeThemeId)
        assertNull(repo.library.value.findTheme("theme_inactive"))
        assertTrue("查看原版快照期间不得删除图片", env.formalAssetFile("bg_inactive").exists())

        vm.closeCompareOriginal()
        assertFalse(env.formalAssetFile("bg_inactive").exists())
        store.clear()
    }

    // 点当前已启用项且无待切换请求时不重复写入
    @Test
    fun clickingAlreadyActiveThemeDoesNotTriggerRedundantWrite() = runBlocking {
        val a = syntheticTheme("theme_a", displayName = "主题A", installedAt = 1_000L)
        env.persistInitial(syntheticLibrary(a, activeThemeId = "theme_a"))
        val realRepo = env.newRepository()
        assertTrue(realRepo.ensureLoaded().isSuccess)
        var updateCalls = 0
        val countingRepo = object : ThemeLibraryRepository by realRepo {
            override suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit> {
                updateCalls++
                return realRepo.update(transform)
            }
        }
        val vm = ThemeLibraryViewModel(
            libraryRepository = countingRepo,
            assetRepository = env.assetRepository,
            highTextContrastEnabled = MutableStateFlow(false),
            viewModelScope = env.newScope(),
            cleanupScope = env.newScope(),
        )
        env.attachStore(vm)

        vm.selectTheme("theme_a")
        assertEquals(0, updateCalls)
        assertEquals("theme_a", (vm.uiState.value as ThemeLibraryUiState.Ready).activeThemeId)
    }

    // Neon 4.3 #9 + 卡片操作：查看原版、重命名、恢复原版、复制、删除回退、内置保护、外观模式独立保存
    @Test
    fun viewOriginalRenameDuplicateRestoreDeleteAndBuiltinProtection() = runBlocking {
        env.writeFormalAsset("bg_orig")
        env.writeFormalAsset("bg_user")
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "山茶",
            originalDisplayName = "作者山茶",
            publicInfo = ThemePublicInfo(author = "林屿", description = "原版简介"),
            installedAt = 1_000L,
            revision = 2L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = customColor("#FF112233")),
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_orig"), dark = ThemeBackground.none()),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(customColor("#FFAA0000")),
                        background = bgImage("bg_user"),
                    ),
                ),
            ),
        )
        val themeClean = syntheticTheme(
            id = "theme_clean",
            displayName = "纯净主题",
            installedAt = 2_000L,
        )
        val initialReading = ReadingPreferences(showSimInfo = false, inputPlaceholder = "写点什么", textScale = 1.4f)
        env.persistInitial(
            syntheticLibrary(
                themeA,
                themeClean,
                activeThemeId = "theme_clean",
                appearanceMode = ThemeModePreference.FOLLOW_SYSTEM,
                readingPreferences = initialReading,
            ),
        )
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)
        val nextId = AtomicInteger(0)
        val vm = ThemeLibraryViewModel(
            libraryRepository = repo,
            assetRepository = env.assetRepository,
            highTextContrastEnabled = MutableStateFlow(false),
            newThemeId = { "copy_${nextId.incrementAndGet()}" },
            clock = { 9_000L },
            viewModelScope = env.newScope(),
            cleanupScope = env.newScope(),
        )
        env.attachStore(vm)

        val ready0 = vm.uiState.value as ThemeLibraryUiState.Ready
        // 无视觉改动隐藏恢复原版与查看原版
        val cleanCard = ready0.themes.first { it.id == "theme_clean" }
        assertFalse(cleanCard.availableActions.canRestoreOriginal)
        assertFalse(cleanCard.availableActions.canViewOriginal)
        // 有视觉改动展示恢复原版与查看原版
        val customizedCard = ready0.themes.first { it.id == "theme_a" }
        assertTrue(customizedCard.availableActions.canRestoreOriginal)
        assertTrue(customizedCard.availableActions.canViewOriginal)

        // 1) 外观模式独立保存，不改主题与阅读偏好
        vm.setAppearanceMode(ThemeModePreference.DARK)
        assertEquals(ThemeModePreference.DARK, repo.library.value.appearanceMode)
        assertEquals("theme_clean", repo.library.value.activeThemeId)
        assertEquals(initialReading, repo.library.value.readingPreferences)

        // 2) 查看原版（对非活动项 theme_a）：只展示临时对照，不切换当前项，不清空个人定制
        vm.openCompareOriginal("theme_a")
        val comparing = (vm.uiState.value as ThemeLibraryUiState.Ready).comparingOriginal!!
        assertEquals("theme_a", comparing.themeId)
        assertEquals(customColor("#FF112233"), comparing.originalVisuals.detail.light.sentBubbleColor)
        assertEquals(customColor("#FFAA0000"), comparing.effectiveVisuals.detail.light.sentBubbleColor)
        assertEquals("theme_clean", repo.library.value.activeThemeId)
        assertTrue(repo.library.value.findTheme("theme_a")!!.hasVisualOverrides)
        vm.closeCompareOriginal()

        // 3) 重命名只改本地别名，不改公开名与视觉；恢复原版保留别名与阅读偏好
        vm.renameTheme("theme_a", "我的山茶")
        val renamed = repo.library.value.findTheme("theme_a")!!
        assertEquals("我的山茶", renamed.displayName)
        assertEquals("作者山茶", renamed.originalDisplayName)
        assertTrue(renamed.hasVisualOverrides)

        // 4) 复制为独立原版，无个人改动，不自动切换
        vm.duplicateTheme("theme_a", "山茶副本")
        val copy = repo.library.value.findTheme("copy_1")!!
        assertEquals("山茶副本", copy.displayName)
        assertEquals("山茶副本", copy.originalDisplayName)
        assertEquals(ThemeSource.COPIED, copy.source)
        assertFalse(copy.hasVisualOverrides)
        assertEquals(customColor("#FFAA0000"), copy.original.detail.light.sentBubbleColor)
        assertEquals(bgImage("bg_user"), copy.original.detail.backgrounds.light)
        assertEquals("theme_clean", repo.library.value.activeThemeId)

        // 5) 恢复 theme_a 原版：清空视觉改动，保留别名“我的山茶”与阅读偏好
        vm.restoreOriginal("theme_a")
        val restored = repo.library.value.findTheme("theme_a")!!
        assertFalse(restored.hasVisualOverrides)
        assertEquals("我的山茶", restored.displayName)
        assertEquals(customColor("#FF112233"), restored.effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(bgImage("bg_orig"), restored.effectiveVisuals().detail.backgrounds.light)
        assertEquals(initialReading, repo.library.value.readingPreferences)
        // bg_user 仍被 copy_1 引用，不能被回收
        assertTrue(env.formalAssetFile("bg_user").exists())

        // 6) 内置默认保护：不能删除、重命名、恢复原版或复制
        vm.deleteTheme(BUILTIN_THEME_ID)
        vm.renameTheme(BUILTIN_THEME_ID, "被改名")
        assertNotNull(repo.library.value.findTheme(BUILTIN_THEME_ID))
        assertEquals("Pixel Text 默认", repo.library.value.findTheme(BUILTIN_THEME_ID)!!.displayName)

        // 7) 删除活动项 theme_clean -> 同一次提交切回 BUILTIN，保留其他主题与阅读偏好
        vm.deleteTheme("theme_clean")
        assertNull(repo.library.value.findTheme("theme_clean"))
        assertEquals(BUILTIN_THEME_ID, repo.library.value.activeThemeId)
        assertEquals(initialReading, repo.library.value.readingPreferences)

        // 删除 copy_1 -> bg_user 已无任何引用方，被安全回收；bg_orig 仍被 theme_a 持有
        vm.deleteTheme("copy_1")
        assertFalse(env.formalAssetFile("bg_user").exists())
        assertTrue(env.formalAssetFile("bg_orig").exists())
    }

    // 对照取消与迟到后台清理：关闭对照后旧异步打开不弹出，旧清理不误杀新打开对照的快照
    // Neon #6 + 探针回归 #3: 比较快照 acquire 挂起后关闭必须自释放迟到快照；close(A) 延迟清理不得误释放随后打开的 B
    @Test
    fun compareCancelAndReopenIsolateSnapshotsAndSkipStaleOpen() = runBlocking {
        env.writeFormalAsset("bg_a", byteArrayOf(11))
        env.writeFormalAsset("bg_b", byteArrayOf(22))
        env.writeFormalAsset("bg_c", byteArrayOf(33))
        val a = syntheticTheme(
            id = "a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("bg_a")),
                ),
            ),
        )
        val b = syntheticTheme(
            id = "b",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("bg_b")),
                ),
            ),
        )
        val c = syntheticTheme(
            id = "c",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(background = bgImage("bg_c")),
                ),
            ),
        )
        env.persistInitial(syntheticLibrary(a, b, c, activeThemeId = BUILTIN_THEME_ID))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        // 1) open("a") acquire 在途时立即 close -> 放行后不能弹出 "a"，且删掉 "a" 后 "bg_a" 必须已被迟到任务自释放回收
        val acquireEntered = CompletableDeferred<Unit>()
        val acquireGate = CompletableDeferred<Unit>()
        val delayedRepo = object : ThemeLibraryRepository by repo {
            override suspend fun acquireAssetSnapshot(): ThemeAssetSnapshot {
                val snap = repo.acquireAssetSnapshot()
                acquireEntered.complete(Unit)
                withTimeout(5_000) { acquireGate.await() }
                return snap
            }
        }
        val io = ControlledTestDispatcher()
        val cleanup = ControlledTestDispatcher()
        val cleanupScope = CoroutineScope(cleanup + SupervisorJob())
        try {
            val libCancel = ThemeLibraryViewModel(
                libraryRepository = delayedRepo,
                assetRepository = env.assetRepository,
                viewModelScope = env.newScope(),
                cleanupScope = cleanupScope,
                ioDispatcher = io,
            )
            env.attachStore(libCancel)
            io.runCurrent()

            libCancel.openCompareOriginal("a")
            withTimeout(5_000) { acquireEntered.await() }
            libCancel.closeCompareOriginal()
            acquireGate.complete(Unit)
            io.runCurrent()
            cleanup.runCurrent()

            assertNull((libCancel.uiState.value as ThemeLibraryUiState.Ready).comparingOriginal)
            assertTrue(repo.update { it.deleteTheme("a") }.isSuccess)
            io.runCurrent()
            cleanup.runCurrent()
            assertFalse("迟到对照任务必须自行释放其刚获取的快照", env.formalAssetFile("bg_a").exists())

            // 2) open("c") -> close("c") 延迟清理 -> open("b") -> 执行旧清理：不得误释放 "b" 的快照
            val libReopen = ThemeLibraryViewModel(
                libraryRepository = repo,
                assetRepository = env.assetRepository,
                viewModelScope = env.newScope(),
                cleanupScope = cleanupScope,
                ioDispatcher = io,
            )
            env.attachStore(libReopen)
            io.runCurrent()

            libReopen.openCompareOriginal("c")
            io.runCurrent()
            libReopen.closeCompareOriginal()
            libReopen.openCompareOriginal("b")
            io.runCurrent()
            cleanup.runCurrent()

            assertTrue(repo.update { it.deleteTheme("b") }.isSuccess)
            val comparingB = (libReopen.uiState.value as ThemeLibraryUiState.Ready).comparingOriginal
            assertNotNull(comparingB)
            assertEquals("b", comparingB!!.themeId)
            assertTrue("b 的对照快照不能被 c 的延迟清理释放", env.formalAssetFile("bg_b").exists())

            libReopen.closeCompareOriginal()
            cleanup.runCurrent()
            assertFalse(env.formalAssetFile("bg_b").exists())
        } finally {
            cleanupScope.cancel()
        }
    }

    // 合成预览、高对比度开关与主线程零同步磁盘 resolve 隔离
    @Test
    fun libraryUiStateResolvesAssetsOffMainThreadAndPreviewPagesKeepLibraryIntact() = runBlocking {
        env.writeFormalAsset("bg_lib", byteArrayOf(33))
        val themeA = syntheticTheme(
            id = "theme_a",
            displayName = "主题A",
            installedAt = 1_000L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(light = bgImage("bg_lib"), dark = ThemeBackground.none()),
                ),
            ),
        )
        val reading = ReadingPreferences(showSimInfo = false, inputPlaceholder = "合成占位", textScale = 1.3f)
        env.persistInitial(syntheticLibrary(themeA, activeThemeId = "theme_a", readingPreferences = reading))
        val repo = env.newRepository()
        assertTrue(repo.ensureLoaded().isSuccess)

        val resolveCalls = AtomicInteger(0)
        val tracedAssets = object : ThemeAssetRepository by env.assetRepository {
            override fun resolve(reference: ThemeImageReference): File? {
                resolveCalls.incrementAndGet()
                return env.assetRepository.resolve(reference)
            }
        }

        val highContrast = MutableStateFlow(true)
        val ioDispatcher = ControlledTestDispatcher()
        val vm = ThemeLibraryViewModel(
            libraryRepository = repo,
            assetRepository = tracedAssets,
            highTextContrastEnabled = highContrast,
            viewModelScope = env.newScope(),
            cleanupScope = env.newScope(),
            ioDispatcher = ioDispatcher,
        )
        env.attachStore(vm)

        // 高对比度开启时跳过图片预取
        assertEquals(0, resolveCalls.get())
        ioDispatcher.runCurrent()
        assertEquals(0, resolveCalls.get())
        assertTrue((vm.uiState.value as ThemeLibraryUiState.Ready).assetFiles.isEmpty())

        // 切预览页签与预览模式不会触发 resolve，也不改写库状态
        vm.setPreviewPage(ThemePreviewPage.DETAIL)
        vm.setPreviewPage(ThemePreviewPage.VERIFICATION_CODE)
        vm.setPreviewModeOverride(ThemeMode.DARK)
        assertEquals(0, resolveCalls.get())
        assertEquals(reading, repo.library.value.readingPreferences)
        assertEquals("theme_a", repo.library.value.activeThemeId)

        // 关闭高对比度后先不触发主线程同步 resolve，推进 ioDispatcher 后再后台解析且 resolveAssetFile 在后台读取
        highContrast.value = false
        assertEquals(0, resolveCalls.get())
        ioDispatcher.runCurrent()
        assertTrue((vm.uiState.value as ThemeLibraryUiState.Ready).assetFiles.containsKey(ThemeImageReference("bg_lib")))
        assertEquals(1, resolveCalls.get())

        val resolvedDeferred = CompletableDeferred<File?>()
        env.newScope().launch {
            resolvedDeferred.complete(vm.resolveAssetFile(ThemeImageReference("bg_lib")))
        }
        assertEquals(1, resolveCalls.get())
        ioDispatcher.runCurrent()
        assertEquals(2, resolveCalls.get())
        assertNotNull(withTimeout(5_000) { resolvedDeferred.await() })
    }
}
