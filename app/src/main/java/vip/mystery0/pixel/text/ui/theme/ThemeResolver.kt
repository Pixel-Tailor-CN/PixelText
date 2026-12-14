@file:Suppress("RestrictedApi")

package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeExpressive
import com.google.android.material.color.utilities.SchemeFidelity
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeNeutral
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.SchemeVibrant
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ResolvedThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeContrastLevel
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemePaletteStyle
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals

private val materialDynamicColors = MaterialDynamicColors()

/**
 * 一次解析出的完整页面渲染状态，供真实页面及编辑器/导入预览共用。
 */
@Immutable
data class ResolvedThemeRenderState(
    val mode: ThemeMode,
    val globalColorScheme: ColorScheme,
    val detailColorScheme: ColorScheme,
    val listStyle: ResolvedConversationListStyle,
    val detailStyle: ResolvedConversationDetailStyle,
    val globalBackground: ResolvedConversationBackgroundStyle = ResolvedConversationBackgroundStyle(),
    val shapes: ResolvedThemeShapes = ResolvedThemeShapes(),
    val typography: ResolvedThemeTypography = ResolvedThemeTypography(),
    val chrome: ResolvedThemeChrome = ResolvedThemeChrome(),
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
 * 基于固定种子、配色算法风格、对比度、纯黑基底和目标明暗模式生成完整 Material 3 [ColorScheme]。
 */
fun generateMaterialColorScheme(
    seedColor: Int,
    mode: ThemeMode,
    fallback: ColorScheme,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    amoledDark: Boolean = false,
): ColorScheme {
    val isDark = mode == ThemeMode.DARK
    val contrast = when (contrastLevel) {
        ThemeContrastLevel.STANDARD -> 0.0
        ThemeContrastLevel.MEDIUM -> 0.5
        ThemeContrastLevel.HIGH -> 1.0
    }
    val hct = Hct.fromInt(seedColor)
    val scheme: DynamicScheme = when (paletteStyle) {
        ThemePaletteStyle.TONAL_SPOT -> SchemeTonalSpot(hct, isDark, contrast)
        ThemePaletteStyle.VIBRANT -> SchemeVibrant(hct, isDark, contrast)
        ThemePaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, isDark, contrast)
        ThemePaletteStyle.NEUTRAL -> SchemeNeutral(hct, isDark, contrast)
        ThemePaletteStyle.MONOCHROME -> SchemeMonochrome(hct, isDark, contrast)
        ThemePaletteStyle.FIDELITY -> SchemeFidelity(hct, isDark, contrast)
    }
    fun color(role: DynamicColor): Color = Color(role.getArgb(scheme))
    val base = fallback.copy(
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
    return if (isDark && amoledDark) base.applyAmoledDarkSurface() else base
}

private fun ColorScheme.applyAmoledDarkSurface(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF111216),
    surfaceContainerHigh = Color(0xFF1A1B20),
    surfaceContainerHighest = Color(0xFF23252C),
)

/** 解析全局色系：高对比度优先使用系统色；否则按主题配色来源、风格与纯黑基底解析。 */
fun resolveGlobalColorScheme(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    systemColorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
): ColorScheme {
    if (highTextContrastEnabled) {
        return systemColorScheme
    }
    val cs = visuals.colorSource
    if (cs.kind != ThemeColorSourceKind.FIXED_SEED) {
        val base = if (cs.paletteStyle != ThemePaletteStyle.TONAL_SPOT ||
            cs.contrastLevel != ThemeContrastLevel.STANDARD
        ) {
            generateMaterialColorScheme(
                seedColor = systemColorScheme.primary.toArgbInt(),
                mode = mode,
                fallback = systemColorScheme,
                paletteStyle = cs.paletteStyle,
                contrastLevel = cs.contrastLevel,
                amoledDark = cs.amoledDark,
            )
        } else {
            if (mode == ThemeMode.DARK && cs.amoledDark) {
                systemColorScheme.applyAmoledDarkSurface()
            } else {
                systemColorScheme
            }
        }
        return base
    }
    val seedColor = cs.seedFor(mode) ?: return if (mode == ThemeMode.DARK && cs.amoledDark) {
        systemColorScheme.applyAmoledDarkSurface()
    } else {
        systemColorScheme
    }
    return generateMaterialColorScheme(
        seedColor = seedColor,
        mode = mode,
        fallback = systemColorScheme,
        paletteStyle = cs.paletteStyle,
        contrastLevel = cs.contrastLevel,
        amoledDark = cs.amoledDark,
    )
}

private fun Color.toArgbInt(): Int {
    val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * 解析指定作用域实际可用的背景；当图片文件缺失时局部回退为无背景，渐变直接返回。
 */
fun resolveAvailableBackground(
    visuals: ThemeVisuals,
    scope: ThemeBackgroundScope,
    mode: ThemeMode,
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedThemeBackground {
    val resolved = visuals.resolveBackground(scope, mode)
    return when (resolved.kind) {
        ThemeBackgroundKind.IMAGE -> {
            val image = resolved.image ?: return ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
            if (isAssetAvailable(image)) {
                resolved
            } else {
                ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
            }
        }
        ThemeBackgroundKind.GRADIENT -> {
            if (resolved.gradientStartColor != null) {
                resolved
            } else {
                ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
            }
        }
        ThemeBackgroundKind.INHERIT,
        ThemeBackgroundKind.NONE,
        -> ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
    }
}

/** 解析会话详情局部色系：仅在非高对比度、开启背景取色且有效背景图片和种子均可用时覆盖全局色系。 */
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
    return generateMaterialColorScheme(
        seedColor = detailBackgroundSeedColor,
        mode = mode,
        fallback = globalColorScheme,
        paletteStyle = visuals.colorSource.paletteStyle,
        contrastLevel = visuals.colorSource.contrastLevel,
        amoledDark = visuals.colorSource.amoledDark,
    )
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
    val resolvedShapes = resolveThemeShapes(visuals.shapes)
    val resolvedTypography = resolveThemeTypography(visuals.typography)
    val resolvedChrome = resolveThemeChrome(visuals.chrome)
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
    val resolvedGlobalBackground = if (highTextContrastEnabled) {
        ResolvedConversationBackgroundStyle()
    } else {
        resolveAvailableBackground(
            visuals = visuals,
            scope = ThemeBackgroundScope.GLOBAL,
            mode = mode,
            isAssetAvailable = isAssetAvailable,
        ).toUiBackgroundStyle(globalColorScheme)
    }
    return ResolvedThemeRenderState(
        mode = mode,
        globalColorScheme = globalColorScheme,
        detailColorScheme = detailColorScheme,
        listStyle = listStyle,
        detailStyle = detailStyle,
        globalBackground = resolvedGlobalBackground,
        shapes = resolvedShapes,
        typography = resolvedTypography,
        chrome = resolvedChrome,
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
