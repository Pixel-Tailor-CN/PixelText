package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_INPUT_PLACEHOLDER
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.ProvideThemeModeConfiguration
import vip.mystery0.pixel.text.ui.theme.ResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.rememberConversationBackgroundSeedColor
import vip.mystery0.pixel.text.ui.theme.rememberResolvedThemeBackground
import vip.mystery0.pixel.text.ui.theme.resolveThemeRenderState
import java.io.File

/** 主题实时预览可展示的合成页面类型。 */
enum class ThemeShowcasePage {
    CONVERSATION_LIST,
    CONVERSATION_DETAIL,
    VERIFICATION_CODE,
}

/** 主题预览组件族的共享视觉与动效默认配置。 */
object ThemeShowcaseDefaults {
    val PreviewShape: Shape = RoundedCornerShape(20.dp)
    val ThumbnailShape: Shape = RoundedCornerShape(14.dp)
    val ControlsContainerShape: Shape = RoundedCornerShape(20.dp)
    val ControlsItemShape: Shape = RoundedCornerShape(16.dp)
    val CompactPreviewHeight: Dp = 252.dp
    val LargeFontPreviewHeight: Dp = 264.dp
    val ShortViewportPreviewHeight: Dp = 156.dp
    val ThumbnailMinHeight: Dp = 84.dp
}

private const val SHORT_VIEWPORT_HEIGHT_DP = 480
private const val LARGE_FONT_SCALE_THRESHOLD = 1.3f
private val MIN_LABELED_CONTROLS_WIDTH = 320.dp
private const val MAX_SAMPLE_FONT_SCALE = 1.1f
private val MIN_PREVIEW_HEIGHT = 120.dp

/**
 * 统一的无导航主题实时预览组件，供主题库、创建、编辑对照与离线导入页复用。
 *
 * 仅在预览卡片局部应用目标明暗模式与动态/种子色系，不修改外层页面主题、系统栏或持久配置；
 * 全部示例数据均为合成双语资源，不读取真实消息、联系人、头像、SIM、剪贴板或个人提示语。
 */
@Composable
fun ThemeShowcase(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    highTextContrastEnabled: Boolean,
    assetScope: Any,
    resolveFile: (ThemeImageReference) -> File?,
    modifier: Modifier = Modifier,
    revisionKey: Any? = Unit,
    page: ThemeShowcasePage? = null,
    onPageChange: ((ThemeShowcasePage) -> Unit)? = null,
    onModeChange: ((ThemeMode) -> Unit)? = null,
    showPageSelector: Boolean = true,
    showSimInfo: Boolean = ReadingPreferences().showSimInfo,
    textScale: Float = DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE,
    previewShape: Shape = ThemeShowcaseDefaults.PreviewShape,
) {
    var internalPage by rememberSaveable {
        mutableStateOf(page ?: ThemeShowcasePage.CONVERSATION_LIST)
    }
    LaunchedEffect(page) {
        if (page != null) {
            internalPage = page
        }
    }
    val activePage = if (page != null && onPageChange != null) page else internalPage
    val handlePageSelected: (ThemeShowcasePage) -> Unit = { next ->
        if (next != activePage) {
            internalPage = next
            onPageChange?.invoke(next)
        }
    }

    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val systemColorScheme = remember(baseContext, baseConfiguration, mode) {
        when (mode) {
            ThemeMode.LIGHT -> dynamicLightColorScheme(baseContext)
            ThemeMode.DARK -> dynamicDarkColorScheme(baseContext)
        }
    }
    val backgroundScope = when (activePage) {
        ThemeShowcasePage.CONVERSATION_LIST -> ThemeBackgroundScope.LIST
        ThemeShowcasePage.CONVERSATION_DETAIL,
        ThemeShowcasePage.VERIFICATION_CODE,
        -> ThemeBackgroundScope.DETAIL
    }
    val rawBackgroundRef = remember(visuals, mode, highTextContrastEnabled, backgroundScope) {
        if (highTextContrastEnabled) {
            null
        } else {
            visuals.resolveBackground(backgroundScope, mode).image
        }
    }
    // 将解析回调绑定到当前请求键，防止快速切换草稿或导入包时 IO 阶段读取错配目录。
    val requestResolveFile = remember(assetScope, revisionKey, rawBackgroundRef) { resolveFile }
    val loadedBackground = rememberResolvedThemeBackground(
        reference = rawBackgroundRef,
        repoScope = assetScope,
        revisionKey = revisionKey,
        resolveFile = requestResolveFile,
    )
    val detailSeedResult = rememberConversationBackgroundSeedColor(
        background = loadedBackground,
        enabled = (activePage == ThemeShowcasePage.CONVERSATION_DETAIL ||
            activePage == ThemeShowcasePage.VERIFICATION_CODE) &&
            visuals.detail.tintFromBackgroundImage &&
            !highTextContrastEnabled,
    )
    // 预览区固定使用内置默认输入提示，避免把私人输入提示带入预览或导入对照画面。
    val previewReadingPreferences = remember(showSimInfo, textScale) {
        ReadingPreferences(
            showSimInfo = showSimInfo,
            inputPlaceholder = DEFAULT_CONVERSATION_INPUT_PLACEHOLDER,
            textScale = textScale,
        ).normalized()
    }
    val defaultInputPlaceholder = stringResource(R.string.settings_input_placeholder_default_hint)
    val renderState = remember(
        visuals,
        previewReadingPreferences,
        mode,
        systemColorScheme,
        highTextContrastEnabled,
        detailSeedResult.seedColor,
        defaultInputPlaceholder,
        loadedBackground,
    ) {
        resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = previewReadingPreferences,
            mode = mode,
            systemColorScheme = systemColorScheme,
            highTextContrastEnabled = highTextContrastEnabled,
            detailBackgroundSeedColor = detailSeedResult.seedColor,
            defaultInputPlaceholder = defaultInputPlaceholder,
            isAssetAvailable = { ref -> loadedBackground.isAssetAvailableFor(ref) },
        )
    }

    val targetPreviewColorScheme = when (activePage) {
        ThemeShowcasePage.CONVERSATION_DETAIL,
        ThemeShowcasePage.VERIFICATION_CODE -> renderState.detailColorScheme
        ThemeShowcasePage.CONVERSATION_LIST -> renderState.globalColorScheme
    }
    val animatedPreviewColorScheme = rememberAnimatedPreviewColorScheme(targetPreviewColorScheme)

    val pageLabel = stringResource(activePage.labelRes())
    val modeLabel = stringResource(mode.labelRes())
    val previewSemantics = if (highTextContrastEnabled) {
        stringResource(R.string.theme_showcase_cd_preview_high_contrast, pageLabel, modeLabel)
    } else {
        stringResource(R.string.theme_showcase_cd_preview, pageLabel, modeLabel)
    }

    val density = LocalDensity.current
    val fontScale = density.fontScale
    // 仅限制不可交互的微缩样张，页签和明暗切换沿用宿主字号。
    val sampleDensity = remember(density.density, fontScale) {
        Density(density.density, fontScale.coerceAtMost(MAX_SAMPLE_FONT_SCALE))
    }
    val isLargeFont = fontScale >= LARGE_FONT_SCALE_THRESHOLD
    val windowHeightDp = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val isShortViewport = windowHeightDp < SHORT_VIEWPORT_HEIGHT_DP.dp
    val hasControls = showPageSelector || onModeChange != null

    BoxWithConstraints(modifier = modifier) {
        val availableWidth = maxWidth
        val boundedHeight = constraints.hasBoundedHeight
        val fillAllocatedHeight = constraints.hasFixedHeight
        val defaultPreviewHeight = when {
            isShortViewport -> ThemeShowcaseDefaults.ShortViewportPreviewHeight
            isLargeFont -> ThemeShowcaseDefaults.LargeFontPreviewHeight
            else -> ThemeShowcaseDefaults.CompactPreviewHeight
        }

        Column(
            modifier = if (fillAllocatedHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 限高时先测量可能换行的操作区，滚动页按样张的默认高度布局。
            val previewModifier = when {
                fillAllocatedHeight -> Modifier.fillMaxWidth().weight(1f).heightIn(min = MIN_PREVIEW_HEIGHT)
                boundedHeight && hasControls -> Modifier.fillMaxWidth()
                    .weight(1f, fill = false)
                    .height(defaultPreviewHeight)
                else -> Modifier.fillMaxWidth().height(defaultPreviewHeight)
            }

            // 预览框作为单一合成语义单元暴露给无障碍服务，内部装饰禁止抢占焦点。
            Surface(
                modifier = previewModifier
                    .focusProperties { canFocus = false }
                    .clearAndSetSemantics {
                        contentDescription = previewSemantics
                    },
                shape = previewShape,
                color = animatedPreviewColorScheme.background,
                border = BorderStroke(
                    width = if (highTextContrastEnabled) 1.5.dp else 1.dp,
                    color = if (highTextContrastEnabled) {
                        animatedPreviewColorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                ProvideThemeModeConfiguration(mode = mode) {
                    val baseTypography = MaterialTheme.typography
                    val previewTypography = remember(renderState.typography, baseTypography) {
                        renderState.typography.applyTo(baseTypography)
                    }
                    val previewShapes = remember(renderState.shapes) {
                        renderState.shapes.toMaterialShapes()
                    }
                    ShowcaseSampleTheme(
                        colorScheme = animatedPreviewColorScheme,
                        shapes = previewShapes,
                        typography = previewTypography,
                        renderState = renderState,
                        density = sampleDensity,
                    ) {
                        val motion = MaterialTheme.motionScheme
                        AnimatedContent(
                            targetState = activePage,
                            transitionSpec = {
                                (fadeIn(motion.fastEffectsSpec()) togetherWith
                                    fadeOut(motion.fastEffectsSpec())).using(
                                    SizeTransform { _, _ -> motion.fastSpatialSpec() },
                                )
                            },
                            label = "themeShowcasePage",
                        ) { pageToRender ->
                            when (pageToRender) {
                                ThemeShowcasePage.CONVERSATION_LIST -> {
                                    ShowcaseConversationListPage(
                                        listStyle = renderState.listStyle,
                                        background = loadedBackground,
                                        mode = mode,
                                        shapes = renderState.shapes,
                                        chrome = renderState.chrome,
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                                ThemeShowcasePage.CONVERSATION_DETAIL -> {
                                    ShowcaseConversationDetailPage(
                                        detailStyle = renderState.detailStyle,
                                        background = loadedBackground,
                                        mode = mode,
                                        shapes = renderState.shapes,
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                                ThemeShowcasePage.VERIFICATION_CODE -> {
                                    ShowcaseVerificationCodePage(
                                        detailStyle = renderState.detailStyle,
                                        background = loadedBackground,
                                        mode = mode,
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasControls) {
                ShowcaseCompactControlsRow(
                    activePage = activePage,
                    onPageSelect = handlePageSelected,
                    showPageSelector = showPageSelector,
                    mode = mode,
                    onModeChange = onModeChange,
                    compactModeButton = showPageSelector &&
                        (fontScale >= 1.15f || availableWidth < MIN_LABELED_CONTROLS_WIDTH),
                )
            }
        }
    }
}

@Composable
private fun ShowcaseSampleTheme(
    colorScheme: ColorScheme,
    shapes: Shapes,
    typography: Typography,
    renderState: ResolvedThemeRenderState,
    density: Density,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalResolvedThemeRenderState provides renderState,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = typography,
            content = content,
        )
    }
}

/**
 * 紧凑单行预览控制条：左侧轻量页签切换，右侧精致日/夜图标切换芯片，避免上下堆叠多条全宽药丸。
 */
@Composable
private fun ShowcaseCompactControlsRow(
    activePage: ThemeShowcasePage,
    onPageSelect: (ThemeShowcasePage) -> Unit,
    showPageSelector: Boolean,
    mode: ThemeMode,
    onModeChange: ((ThemeMode) -> Unit)?,
    compactModeButton: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPageSelector) {
            val groupDescription = stringResource(R.string.theme_showcase_cd_page_group)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = groupDescription },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeShowcasePage.entries.forEach { page ->
                        val isSelected = page == activePage
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "showcaseTabBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "showcaseTabFg",
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = { onPageSelect(page) },
                                ),
                            shape = RoundedCornerShape(11.dp),
                            color = bg,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(page.labelRes()),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    color = fg,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (onModeChange != null) {
            val isDark = mode == ThemeMode.DARK
            val nextMode = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
            val modeLabel = stringResource(mode.labelRes())
            Surface(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clickable(
                        role = Role.Button,
                        onClick = { onModeChange(nextMode) },
                    ),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = if (compactModeButton) modeLabel else null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    if (!compactModeButton) {
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberAnimatedPreviewColorScheme(target: ColorScheme): ColorScheme {
    val spec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val primary by animateColorAsState(target.primary, spec, label = "pvPrimary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "pvOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "pvPrimaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "pvOnPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "pvSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "pvSecondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "pvOnSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "pvTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "pvTertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "pvOnTertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "pvBackground")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "pvOnBackground")
    val surface by animateColorAsState(target.surface, spec, label = "pvSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "pvOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "pvSurfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "pvOnSurfaceVariant")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "pvSurfaceContainer")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "pvSurfaceContainerLow")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "pvSurfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "pvSurfaceContainerHighest")
    val error by animateColorAsState(target.error, spec, label = "pvError")
    val outline by animateColorAsState(target.outline, spec, label = "pvOutline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "pvOutlineVariant")

    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainer = surfaceContainer,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        error = error,
        outline = outline,
        outlineVariant = outlineVariant,
    )
}

private fun ThemeShowcasePage.labelRes(): Int = when (this) {
    ThemeShowcasePage.CONVERSATION_LIST -> R.string.theme_showcase_tab_list
    ThemeShowcasePage.CONVERSATION_DETAIL -> R.string.theme_showcase_tab_detail
    ThemeShowcasePage.VERIFICATION_CODE -> R.string.theme_showcase_tab_otp
}

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.LIGHT -> R.string.theme_showcase_mode_light
    ThemeMode.DARK -> R.string.theme_showcase_mode_dark
}
