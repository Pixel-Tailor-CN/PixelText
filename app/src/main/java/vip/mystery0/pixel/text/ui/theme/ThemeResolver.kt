@file:Suppress("RestrictedApi")

package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ResolvedThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals

private val materialDynamicColors = MaterialDynamicColors()

/**
 * 一次解析出的完整页面渲染状态，供真实页面及后续编辑器/导入预览共用。
 */
@Immutable
data class ResolvedThemeRenderState(
    val mode: ThemeMode,
    val globalColorScheme: ColorScheme,
    val detailColorScheme: ColorScheme,
    val listStyle: ResolvedConversationListStyle,
    val detailStyle: ResolvedConversationDetailStyle,
    val highTextContrastEnabled: Boolean,
)

/** 按应用外观偏好与系统深浅模式确定实际渲染模式。 */
fun resolveThemeMode(
    preference: ThemeModePreference,
    systemDark: Boolean,
): ThemeMode = when (preference) {
    ThemeModePreference.FOLLOW_SYSTEM -> if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    ThemeModePreference.LIGHT -> ThemeMode.LIGHT
    ThemeModePreference.DARK -> ThemeMode.DARK
}

/**
 * 基于固定种子和目标明暗模式生成完整 Material 3 [ColorScheme]（填充全部 48 个颜色角色）。
 */
fun generateMaterialColorScheme(
    seedColor: Int,
    mode: ThemeMode,
    fallback: ColorScheme,
): ColorScheme {
    val scheme = SchemeTonalSpot(Hct.fromInt(seedColor), mode == ThemeMode.DARK, 0.0)
    fun color(role: DynamicColor): Color = Color(role.getArgb(scheme))
    return fallback.copy(
        primary = color(materialDynamicColors.primary()),
        onPrimary = color(materialDynamicColors.onPrimary()),
        primaryContainer = color(materialDynamicColors.primaryContainer()),
        onPrimaryContainer = color(materialDynamicColors.onPrimaryContainer()),
        inversePrimary = color(materialDynamicColors.inversePrimary()),
        secondary = color(materialDynamicColors.secondary()),
        onSecondary = color(materialDynamicColors.onSecondary()),
        secondaryContainer = color(materialDynamicColors.secondaryContainer()),
        onSecondaryContainer = color(materialDynamicColors.onSecondaryContainer()),
        tertiary = color(materialDynamicColors.tertiary()),
        onTertiary = color(materialDynamicColors.onTertiary()),
        tertiaryContainer = color(materialDynamicColors.tertiaryContainer()),
        onTertiaryContainer = color(materialDynamicColors.onTertiaryContainer()),
        background = color(materialDynamicColors.background()),
        onBackground = color(materialDynamicColors.onBackground()),
        surface = color(materialDynamicColors.surface()),
        onSurface = color(materialDynamicColors.onSurface()),
        surfaceVariant = color(materialDynamicColors.surfaceVariant()),
        onSurfaceVariant = color(materialDynamicColors.onSurfaceVariant()),
        surfaceTint = color(materialDynamicColors.surfaceTint()),
        inverseSurface = color(materialDynamicColors.inverseSurface()),
        inverseOnSurface = color(materialDynamicColors.inverseOnSurface()),
        error = color(materialDynamicColors.error()),
        onError = color(materialDynamicColors.onError()),
        errorContainer = color(materialDynamicColors.errorContainer()),
        onErrorContainer = color(materialDynamicColors.onErrorContainer()),
        outline = color(materialDynamicColors.outline()),
        outlineVariant = color(materialDynamicColors.outlineVariant()),
        scrim = color(materialDynamicColors.scrim()),
        surfaceBright = color(materialDynamicColors.surfaceBright()),
        surfaceDim = color(materialDynamicColors.surfaceDim()),
        surfaceContainer = color(materialDynamicColors.surfaceContainer()),
        surfaceContainerHigh = color(materialDynamicColors.surfaceContainerHigh()),
        surfaceContainerHighest = color(materialDynamicColors.surfaceContainerHighest()),
        surfaceContainerLow = color(materialDynamicColors.surfaceContainerLow()),
        surfaceContainerLowest = color(materialDynamicColors.surfaceContainerLowest()),
        primaryFixed = color(materialDynamicColors.primaryFixed()),
        primaryFixedDim = color(materialDynamicColors.primaryFixedDim()),
        onPrimaryFixed = color(materialDynamicColors.onPrimaryFixed()),
        onPrimaryFixedVariant = color(materialDynamicColors.onPrimaryFixedVariant()),
        secondaryFixed = color(materialDynamicColors.secondaryFixed()),
        secondaryFixedDim = color(materialDynamicColors.secondaryFixedDim()),
        onSecondaryFixed = color(materialDynamicColors.onSecondaryFixed()),
        onSecondaryFixedVariant = color(materialDynamicColors.onSecondaryFixedVariant()),
        tertiaryFixed = color(materialDynamicColors.tertiaryFixed()),
        tertiaryFixedDim = color(materialDynamicColors.tertiaryFixedDim()),
        onTertiaryFixed = color(materialDynamicColors.onTertiaryFixed()),
        onTertiaryFixedVariant = color(materialDynamicColors.onTertiaryFixedVariant()),
    )
}

/** 解析全局色系：高对比度优先使用系统色；否则按主题配色来源使用系统动态色或固定种子色。 */
fun resolveGlobalColorScheme(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    systemColorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
): ColorScheme {
    if (highTextContrastEnabled) {
        return systemColorScheme
    }
    if (visuals.colorSource.kind != ThemeColorSourceKind.FIXED_SEED) {
        return systemColorScheme
    }
    val seedColor = visuals.colorSource.seedFor(mode) ?: return systemColorScheme
    return generateMaterialColorScheme(seedColor, mode, systemColorScheme)
}

/**
 * 解析指定作用域实际可用的背景图；当文件缺失或不可用时局部回退为无图，避免列表透底或详情取色误命中。
 */
fun resolveAvailableBackground(
    visuals: ThemeVisuals,
    scope: ThemeBackgroundScope,
    mode: ThemeMode,
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedThemeBackground {
    val resolved = visuals.resolveBackground(scope, mode)
    val image = resolved.image ?: return ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
    return if (isAssetAvailable(image)) {
        resolved
    } else {
        ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
    }
}

/** 解析会话详情局部色系：仅在非高对比度、开启背景取色且有效背景和种子均可用时覆盖全局色系。 */
fun resolveDetailColorScheme(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    globalColorScheme: ColorScheme,
    systemColorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    detailBackgroundSeedColor: Int? = null,
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ColorScheme {
    if (highTextContrastEnabled) {
        return systemColorScheme
    }
    if (!visuals.detail.tintFromBackgroundImage || detailBackgroundSeedColor == null) {
        return globalColorScheme
    }
    val detailBackground = resolveAvailableBackground(
        visuals = visuals,
        scope = ThemeBackgroundScope.DETAIL,
        mode = mode,
        isAssetAvailable = isAssetAvailable,
    )
    if (detailBackground.image == null) {
        return globalColorScheme
    }
    return generateMaterialColorScheme(detailBackgroundSeedColor, mode, globalColorScheme)
}

/**
 * 由有效视觉配置（已保存库投影、编辑器隔离草稿或导入预览）解析全套样式。
 */
fun resolveThemeRenderState(
    visuals: ThemeVisuals,
    readingPreferences: ReadingPreferences,
    mode: ThemeMode,
    systemColorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    detailBackgroundSeedColor: Int? = null,
    defaultInputPlaceholder: String = "",
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedThemeRenderState {
    val globalColorScheme = resolveGlobalColorScheme(
        visuals = visuals,
        mode = mode,
        systemColorScheme = systemColorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
    )
    val detailColorScheme = resolveDetailColorScheme(
        visuals = visuals,
        mode = mode,
        globalColorScheme = globalColorScheme,
        systemColorScheme = systemColorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
        detailBackgroundSeedColor = detailBackgroundSeedColor,
        isAssetAvailable = isAssetAvailable,
    )
    val listStyle = resolveConversationListStyle(
        visuals = visuals,
        mode = mode,
        colorScheme = globalColorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
        isAssetAvailable = isAssetAvailable,
    )
    val detailStyle = resolveConversationDetailStyle(
        visuals = visuals,
        readingPreferences = readingPreferences,
        mode = mode,
        colorScheme = detailColorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
        defaultInputPlaceholder = defaultInputPlaceholder,
        isAssetAvailable = isAssetAvailable,
    )
    return ResolvedThemeRenderState(
        mode = mode,
        globalColorScheme = globalColorScheme,
        detailColorScheme = detailColorScheme,
        listStyle = listStyle,
        detailStyle = detailStyle,
        highTextContrastEnabled = highTextContrastEnabled,
    )
}

/** 从已持久化的 [ThemeLibrary] 解析当前激活主题与个人阅读偏好的渲染状态。 */
fun resolveThemeRenderState(
    library: ThemeLibrary,
    systemDark: Boolean,
    systemColorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    detailBackgroundSeedColor: Int? = null,
    defaultInputPlaceholder: String = "",
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedThemeRenderState {
    val effectiveMode = resolveThemeMode(library.appearanceMode, systemDark)
    return resolveThemeRenderState(
        visuals = library.activeTheme().effectiveVisuals(),
        readingPreferences = library.readingPreferences,
        mode = effectiveMode,
        systemColorScheme = systemColorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
        detailBackgroundSeedColor = detailBackgroundSeedColor,
        defaultInputPlaceholder = defaultInputPlaceholder,
        isAssetAvailable = isAssetAvailable,
    )
}
