package vip.mystery0.pixel.text.ui.theme

import androidx.compose.runtime.Immutable

enum class BackgroundDynamicColorStatus {
    HIGH_CONTRAST_PAUSED,
    DISABLED,
    NO_BACKGROUND,
    LOADING,
    BACKGROUND_UNAVAILABLE,
    APPLIED,
    EXTRACTION_FAILED,
}

@Immutable
data class BackgroundCustomizationUiStatus(
    val isBackgroundMissingOrInvalid: Boolean,
    val dynamicColorStatus: BackgroundDynamicColorStatus,
)

/**
 * 统一判定背景图片可用性与背景取色文案状态，供旧定制页及后续 4B 编辑器复用：
 * 高对比度下始终屏蔽缺图与失败判定；正常模式下清晰区分未设图、加载中、缺图/损坏、取色失败与已生效。
 */
fun resolveBackgroundCustomizationUiStatus(
    highTextContrastEnabled: Boolean,
    generateColorsFromBackgroundImage: Boolean,
    hasBackgroundReference: Boolean,
    backgroundLoading: Boolean,
    backgroundAvailable: Boolean,
    colorsLoading: Boolean,
    colorsApplied: Boolean,
): BackgroundCustomizationUiStatus {
    if (highTextContrastEnabled) {
        val status = if (generateColorsFromBackgroundImage) {
            BackgroundDynamicColorStatus.HIGH_CONTRAST_PAUSED
        } else {
            BackgroundDynamicColorStatus.DISABLED
        }
        return BackgroundCustomizationUiStatus(
            isBackgroundMissingOrInvalid = false,
            dynamicColorStatus = status,
        )
    }

    val isBackgroundMissingOrInvalid = hasBackgroundReference &&
        !backgroundLoading &&
        !backgroundAvailable

    val dynamicColorStatus = when {
        !generateColorsFromBackgroundImage -> BackgroundDynamicColorStatus.DISABLED
        !hasBackgroundReference -> BackgroundDynamicColorStatus.NO_BACKGROUND
        backgroundLoading -> BackgroundDynamicColorStatus.LOADING
        !backgroundAvailable -> BackgroundDynamicColorStatus.BACKGROUND_UNAVAILABLE
        colorsLoading -> BackgroundDynamicColorStatus.LOADING
        colorsApplied -> BackgroundDynamicColorStatus.APPLIED
        else -> BackgroundDynamicColorStatus.EXTRACTION_FAILED
    }
    return BackgroundCustomizationUiStatus(
        isBackgroundMissingOrInvalid = isBackgroundMissingOrInvalid,
        dynamicColorStatus = dynamicColorStatus,
    )
}
