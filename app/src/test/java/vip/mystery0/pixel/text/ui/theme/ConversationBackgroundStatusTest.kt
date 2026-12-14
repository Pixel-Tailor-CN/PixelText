package vip.mystery0.pixel.text.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationBackgroundStatusTest {

    @Test
    fun highContrastSkipsExtractionWithoutReportingFailureMissingLoadingOrApplied() {
        // 复现 t3_04d 场景：高对比度开启、后台取色开关原值为开启、有背景图引用（因高对比度抑制未加载/未取色）
        val hcPaused = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = true,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertFalse(hcPaused.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.HIGH_CONTRAST_PAUSED, hcPaused.dynamicColorStatus)

        // 即使内部状态同时残留历史加载/生效标记，高对比度下依然优先判定为暂停跳过而非加载/已应用/失败/丢失
        val hcOverridesStaleFlags = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = true,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = true,
            backgroundAvailable = true,
            colorsLoading = true,
            colorsApplied = true,
        )
        assertFalse(hcOverridesStaleFlags.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.HIGH_CONTRAST_PAUSED, hcOverridesStaleFlags.dynamicColorStatus)

        // 高对比度下取色开关原本关闭时，仍显示关闭状态而非失败/丢失
        val hcDisabled = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = true,
            generateColorsFromBackgroundImage = false,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertFalse(hcDisabled.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.DISABLED, hcDisabled.dynamicColorStatus)

        // 关闭高对比度后，无可用图时正常暴露缺失/损坏，而不是停留在高对比度暂停
        val restoredUnavailable = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertTrue(restoredUnavailable.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.BACKGROUND_UNAVAILABLE, restoredUnavailable.dynamicColorStatus)
    }

    @Test
    fun normalModeDistinguishesNoImageMissingOrCorruptLoadingAppliedAndExtractionFailure() {
        // 1. 未设置背景图：既不报缺失也不报取色失败
        val noBackground = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = false,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertFalse(noBackground.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.NO_BACKGROUND, noBackground.dynamicColorStatus)

        // 2. 背景仍在 IO 加载中：不得误报丢失或失败，显示加载等待
        val bgLoading = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = true,
            backgroundAvailable = false,
            colorsLoading = true,
            colorsApplied = false,
        )
        assertFalse(bgLoading.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.LOADING, bgLoading.dynamicColorStatus)

        // 3. 文件缺失或损坏导致解码失败：同时标记缺失损坏与背景不可用
        val bgUnavailable = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertTrue(bgUnavailable.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.BACKGROUND_UNAVAILABLE, bgUnavailable.dynamicColorStatus)

        // 4. 背景有效但仍在取色提取中
        val colorExtracting = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = true,
            colorsLoading = true,
            colorsApplied = false,
        )
        assertFalse(colorExtracting.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.LOADING, colorExtracting.dynamicColorStatus)

        // 5. 背景有效且取色已应用
        val applied = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = true,
            colorsLoading = false,
            colorsApplied = true,
        )
        assertFalse(applied.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.APPLIED, applied.dynamicColorStatus)

        // 6. 背景文件有效可解码，但取色结果为 null（如全透明图）：图不报缺失，仅取色状态为失败
        val extractionFailed = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = true,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = true,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertFalse(extractionFailed.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.EXTRACTION_FAILED, extractionFailed.dynamicColorStatus)

        // 7. 用户主动关闭取色且图损坏：取色显示关闭，同时依然提示底图文件缺失/损坏以便重选
        val disabledWithBrokenBg = resolveBackgroundCustomizationUiStatus(
            highTextContrastEnabled = false,
            generateColorsFromBackgroundImage = false,
            hasBackgroundReference = true,
            backgroundLoading = false,
            backgroundAvailable = false,
            colorsLoading = false,
            colorsApplied = false,
        )
        assertTrue(disabledWithBrokenBg.isBackgroundMissingOrInvalid)
        assertEquals(BackgroundDynamicColorStatus.DISABLED, disabledWithBrokenBg.dynamicColorStatus)
    }

    @Test
    fun seedColorKeyedStatePreventsStaleLoadingFrameOnNullStampTransitions() {
        val waitingKey = SeedColorRequestKey(
            enabled = true,
            waitingForBackground = true,
            contentStamp = null,
        )
        val disabledKey = SeedColorRequestKey(
            enabled = false,
            waitingForBackground = false,
            contentStamp = null,
        )
        val unavailableKey = SeedColorRequestKey(
            enabled = true,
            waitingForBackground = false,
            contentStamp = null,
        )
        val readyKey = SeedColorRequestKey(
            enabled = true,
            waitingForBackground = false,
            contentStamp = "stamp_valid",
        )

        // 1. 等待态已提交 Loading；当瞬间切到禁用（两者 contentStamp 均为 null），不得残留一帧 isLoading = true
        val committedLoadingState = KeyedSeedColorState(
            requestKey = waitingKey,
            state = SeedColorState.Loading,
        )
        val waitToDisabled = resolveEffectiveSeedColorResult(
            requestKey = disabledKey,
            keyedState = committedLoadingState,
            cachedSeed = null,
        )
        assertFalse(waitToDisabled.isLoading)
        assertNull(waitToDisabled.seedColor)

        // 2. 等待态切到加载失败/无图（contentStamp 均为 null），不得残留一帧 isLoading = true
        val waitToUnavailable = resolveEffectiveSeedColorResult(
            requestKey = unavailableKey,
            keyedState = committedLoadingState,
            cachedSeed = null,
        )
        assertFalse(waitToUnavailable.isLoading)
        assertNull(waitToUnavailable.seedColor)

        // 3. 反向快速切换：从禁用（已提交 Disabled, stamp=null）切到等待态，必须立刻反映 isLoading = true
        val committedDisabledState = KeyedSeedColorState(
            requestKey = disabledKey,
            state = SeedColorState.Disabled,
        )
        val disabledToWaiting = resolveEffectiveSeedColorResult(
            requestKey = waitingKey,
            keyedState = committedDisabledState,
            cachedSeed = null,
        )
        assertTrue(disabledToWaiting.isLoading)
        assertNull(disabledToWaiting.seedColor)

        // 4. 从等待态进入已缓存内容戳时，无需异步往返即可立即命中种子色且停止 loading
        val waitToCachedReady = resolveEffectiveSeedColorResult(
            requestKey = readyKey,
            keyedState = committedLoadingState,
            cachedSeed = 0xFF1A73E8.toInt(),
        )
        assertFalse(waitToCachedReady.isLoading)
        assertEquals(0xFF1A73E8.toInt(), waitToCachedReady.seedColor)

        // 5. 同键采纳（Ready 且无缓存）：异步提取完成后，即使未命中内存缓存也必须直接采用 keyedState.state
        val committedReadyState = KeyedSeedColorState(
            requestKey = readyKey,
            state = SeedColorState.Ready(0xFF2E7D32.toInt()),
        )
        val sameKeyReady = resolveEffectiveSeedColorResult(
            requestKey = readyKey,
            keyedState = committedReadyState,
            cachedSeed = null,
        )
        assertFalse(sameKeyReady.isLoading)
        assertEquals(0xFF2E7D32.toInt(), sameKeyReady.seedColor)

        // 6. 同键采纳（Unavailable 且无缓存，如全透明图取色失败）：不得退回 computeInitialSeedColorState -> Loading
        val committedUnavailableState = KeyedSeedColorState(
            requestKey = readyKey,
            state = SeedColorState.Unavailable,
        )
        val sameKeyUnavailable = resolveEffectiveSeedColorResult(
            requestKey = readyKey,
            keyedState = committedUnavailableState,
            cachedSeed = null,
        )
        assertFalse(sameKeyUnavailable.isLoading)
        assertNull(sameKeyUnavailable.seedColor)

        // 7. 同一内容戳但新构造的等值键（不同键对象与不同 String 实例）且无缓存时，仍保留实际完成结果
        val rebuiltSameStampKey = SeedColorRequestKey(
            enabled = true,
            waitingForBackground = false,
            contentStamp = buildString { append("stamp_valid") },
        )
        val sameStampNewInstanceReady = resolveEffectiveSeedColorResult(
            requestKey = rebuiltSameStampKey,
            keyedState = committedReadyState,
            cachedSeed = null,
        )
        assertFalse(sameStampNewInstanceReady.isLoading)
        assertEquals(0xFF2E7D32.toInt(), sameStampNewInstanceReady.seedColor)

        // 8. 失配反对照：原图 A 的 Ready 状态配新图 B（不同内容戳）且无缓存时，回到 isLoading = true、seedColor = null
        val differentStampKey = SeedColorRequestKey(
            enabled = true,
            waitingForBackground = false,
            contentStamp = "stamp_other",
        )
        val differentStampFallback = resolveEffectiveSeedColorResult(
            requestKey = differentStampKey,
            keyedState = committedReadyState,
            cachedSeed = null,
        )
        assertTrue(differentStampFallback.isLoading)
        assertNull(differentStampFallback.seedColor)
    }
}
