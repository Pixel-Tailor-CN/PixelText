package vip.mystery0.pixel.text.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals

val LocalThemeMode = staticCompositionLocalOf { ThemeMode.LIGHT }
val LocalThemeLibrary = staticCompositionLocalOf { ThemeLibrary() }
val LocalSystemColorScheme = staticCompositionLocalOf<ColorScheme?> { null }
val LocalResolvedThemeRenderState = staticCompositionLocalOf<ResolvedThemeRenderState?> { null }

/**
 * 独立基础主题（不依赖 Koin 或主题库），保留给 :crash 进程与错误报告页面使用。
 */
@Composable
fun PixelTextTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> dynamicDarkColorScheme(context)
        else -> dynamicLightColorScheme(context)
    }
    val mode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT

    CompositionLocalProvider(LocalThemeMode provides mode) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}

/**
 * 仅在子树作用域内同步应用内夜间资源（如 values-night 插画配色）和 [LocalThemeMode]，
 * 不修改全局进程配置或外层系统栏，确保预览区切换日夜时与宿主页面完全隔离。
 */
@Composable
fun ProvideThemeModeConfiguration(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val nightFlag = if (mode == ThemeMode.DARK) {
        Configuration.UI_MODE_NIGHT_YES
    } else {
        Configuration.UI_MODE_NIGHT_NO
    }
    val themedConfiguration = remember(baseConfiguration, nightFlag) {
        Configuration(baseConfiguration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightFlag
        }
    }
    val themedResources = remember(baseContext, themedConfiguration) {
        baseContext.createConfigurationContext(themedConfiguration).resources
    }
    val themedContext = remember(baseContext, themedResources) {
        ThemeConfigurationContextWrapper(baseContext, themedResources)
    }
    CompositionLocalProvider(
        LocalThemeMode provides mode,
        LocalConfiguration provides themedConfiguration,
        LocalResources provides themedResources,
        LocalContext provides themedContext,
    ) {
        content()
    }
}

/**
 * 主进程应用级主题入口：响应外观模式（跟随系统/强制日夜）、全局动态色或固定种子色，
 * 以及系统高对比度文字覆盖，并同步更新应用内夜间资源与系统栏图标亮度。
 */
@Composable
fun PixelTextAppTheme(
    themeLibraryRepository: ThemeLibraryRepository = koinInject(),
    highTextContrastMonitor: HighTextContrastMonitor = koinInject(),
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val library by themeLibraryRepository.library.collectAsState()
    val highTextContrast by highTextContrastMonitor.enabled.collectAsState()

    val effectiveMode = resolveThemeMode(library.appearanceMode, systemDark)
    val currentConfiguration = LocalConfiguration.current
    val systemColorScheme = remember(baseContext, effectiveMode, currentConfiguration) {
        when (effectiveMode) {
            ThemeMode.LIGHT -> dynamicLightColorScheme(baseContext)
            ThemeMode.DARK -> dynamicDarkColorScheme(baseContext)
        }
    }
    val defaultInputPlaceholder = stringResource(R.string.domain_default_input_placeholder)
    val renderState = remember(
        library,
        effectiveMode,
        systemColorScheme,
        highTextContrast,
        defaultInputPlaceholder,
    ) {
        resolveThemeRenderState(
            visuals = library.activeTheme().effectiveVisuals(),
            readingPreferences = library.readingPreferences,
            mode = effectiveMode,
            systemColorScheme = systemColorScheme,
            highTextContrastEnabled = highTextContrast,
            defaultInputPlaceholder = defaultInputPlaceholder,
        )
    }

    val activity = LocalActivity.current as? ComponentActivity
    if (activity != null && !LocalView.current.isInEditMode) {
        // 配置变化时 Activity 可能重新套用系统默认样式，需按应用实际模式重新同步。
        val style = remember(
            renderState.globalColorScheme.background,
            renderState.mode,
            renderState.globalBackground,
            renderState.listStyle.background,
            renderState.detailStyle.background,
        ) { renderState.systemBarStyle() }
        LaunchedEffect(activity, currentConfiguration, style) {
            activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }

    val baseTypography = MaterialTheme.typography
    val resolvedTypography = remember(renderState.typography, baseTypography) {
        renderState.typography.applyTo(baseTypography)
    }
    val resolvedShapes = remember(renderState.shapes) {
        renderState.shapes.toMaterialShapes()
    }

    ProvideThemeModeConfiguration(mode = effectiveMode) {
        CompositionLocalProvider(
            LocalThemeLibrary provides library,
            LocalSystemColorScheme provides systemColorScheme,
            LocalResolvedThemeRenderState provides renderState,
        ) {
            MaterialExpressiveTheme(
                colorScheme = renderState.globalColorScheme,
                shapes = resolvedShapes,
                typography = resolvedTypography,
                content = content,
            )
        }
    }
}

/**
 * 供首页、归档与垃圾短信三套会话列表共用的背景图与行样式解析入口。
 */
@Composable
fun rememberResolvedListRenderState(
    themeAssetRepository: ThemeAssetRepository = koinInject(),
): Pair<ResolvedConversationListStyle, LoadedThemeBackground> {
    val library = LocalThemeLibrary.current
    val mode = LocalThemeMode.current
    val globalScheme = MaterialTheme.colorScheme
    val highTextContrast = LocalResolvedThemeRenderState.current?.highTextContrastEnabled ?: false
    val activeTheme = library.activeTheme()
    val visuals = remember(activeTheme) { activeTheme.effectiveVisuals() }
    val rawBackgroundRef = remember(visuals, mode, highTextContrast) {
        if (highTextContrast) {
            null
        } else {
            visuals.resolveBackground(ThemeBackgroundScope.LIST, mode).image
        }
    }
    val loadedBackground = rememberResolvedThemeBackground(
        reference = rawBackgroundRef,
        themeAssetRepository = themeAssetRepository,
        revisionKey = activeTheme.revision,
    )
    val listStyle = remember(
        visuals,
        mode,
        globalScheme,
        highTextContrast,
        loadedBackground,
    ) {
        resolveConversationListStyle(
            visuals = visuals,
            mode = mode,
            colorScheme = globalScheme,
            highTextContrastEnabled = highTextContrast,
            isAssetAvailable = { ref -> loadedBackground.isAssetAvailableFor(ref) },
        )
    }
    return listStyle to loadedBackground
}

/**
 * 为验证码页、Mock 数据屏等常规页面解析并异步加载当前生效主题的全局背景（图片/渐变/模糊/遮罩）。
 */
@Composable
fun rememberResolvedGlobalBackgroundState(
    themeAssetRepository: ThemeAssetRepository = koinInject(),
): Pair<ResolvedConversationBackgroundStyle, LoadedThemeBackground> {
    val library = LocalThemeLibrary.current
    val mode = LocalThemeMode.current
    val globalScheme = MaterialTheme.colorScheme
    val highTextContrast = LocalResolvedThemeRenderState.current?.highTextContrastEnabled ?: false
    val activeTheme = library.activeTheme()
    val visuals = remember(activeTheme) { activeTheme.effectiveVisuals() }
    val rawBackgroundRef = remember(visuals, mode, highTextContrast) {
        if (highTextContrast) {
            null
        } else {
            visuals.resolveBackground(ThemeBackgroundScope.GLOBAL, mode).image
        }
    }
    val loadedBackground = rememberResolvedThemeBackground(
        reference = rawBackgroundRef,
        themeAssetRepository = themeAssetRepository,
        revisionKey = activeTheme.revision,
    )
    val backgroundStyle = remember(visuals, mode, globalScheme, highTextContrast, loadedBackground) {
        if (highTextContrast) {
            ResolvedConversationBackgroundStyle()
        } else {
            resolveAvailableBackground(
                visuals = visuals,
                scope = ThemeBackgroundScope.GLOBAL,
                mode = mode,
                isAssetAvailable = { ref -> loadedBackground.isAssetAvailableFor(ref) },
            ).toUiBackgroundStyle(globalScheme)
        }
    }
    return backgroundStyle to loadedBackground
}

private class ThemeConfigurationContextWrapper(
    base: Context,
    private val themedResources: Resources,
) : ContextWrapper(base) {
    override fun getResources(): Resources = themedResources

    override fun getAssets(): AssetManager = themedResources.assets
}

/**
 * 系统栏可能跨越纯色顶栏、渐变和照片。按页面遮罩合成后的亮度判断是否需要额外衬底。
 * 照片裁切随窗口变化，取对图标最不利的亮度边界，避免读取图片或让全图均值误判边缘。
 */
private fun ResolvedThemeRenderState.systemBarStyle(): SystemBarStyle {
    val surface = globalColorScheme.background
    val icons = if (surface.luminance() > 0.179f) Color.Black else Color.White
    val veil = if (mode == ThemeMode.DARK) Color.Black else Color.White
    val needsProtection = listOf(globalBackground, listStyle.background, detailStyle.background).any { background ->
        if (!background.hasVisualBackdrop) return@any false
        val scrim = veil.copy(alpha = background.scrimOpacity.coerceIn(0f, 0.70f))
        val start = background.gradientStartColor ?: icons
        val end = background.gradientEndColor ?: start
        listOf(start, end).any { color ->
            contrastRatio(icons, scrim.compositeOver(color.compositeOver(surface))) < 4.5f
        }
    }
    val barColor = if (needsProtection) surface.copy(alpha = 0.68f).toArgb() else android.graphics.Color.TRANSPARENT
    return if (icons == Color.Black) {
        SystemBarStyle.light(barColor, android.graphics.Color.BLACK)
    } else {
        SystemBarStyle.dark(barColor)
    }
}
