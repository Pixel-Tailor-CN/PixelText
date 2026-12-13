package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import vip.mystery0.pixel.text.ui.theme.ProvideThemeModeConfiguration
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
    val CompactPreviewHeight: Dp = 220.dp
    val LargeFontPreviewHeight: Dp = 196.dp
    val ShortViewportPreviewHeight: Dp = 156.dp
    val ThumbnailMinHeight: Dp = 84.dp

    internal const val PAGE_FADE_IN_MILLIS = 180
    internal const val PAGE_FADE_OUT_MILLIS = 120
    internal const val COLOR_ANIMATION_MILLIS = 200
    internal const val CONTROL_ANIMATION_MILLIS = 180
}

private const val SHORT_VIEWPORT_HEIGHT_DP = 480
private const val LARGE_FONT_SCALE_THRESHOLD = 1.3f
private const val SIDE_BY_SIDE_CONTROLS_MIN_WIDTH_DP = 460
private const val FLOW_CONTROLS_MAX_WIDTH_DP = 300
private val MIN_PREVIEW_HEIGHT = 120.dp
private val ESTIMATED_CONTROLS_HEIGHT = 60.dp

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
        ThemeShowcasePage.CONVERSATION_DETAIL -> ThemeBackgroundScope.DETAIL
        ThemeShowcasePage.VERIFICATION_CODE -> null
    }
    val rawBackgroundRef = remember(visuals, mode, highTextContrastEnabled, backgroundScope) {
        if (highTextContrastEnabled || backgroundScope == null) {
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
        enabled = activePage == ThemeShowcasePage.CONVERSATION_DETAIL &&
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
        ThemeShowcasePage.CONVERSATION_DETAIL -> renderState.detailColorScheme
        ThemeShowcasePage.CONVERSATION_LIST,
        ThemeShowcasePage.VERIFICATION_CODE -> renderState.globalColorScheme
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
    val isLargeFont = fontScale >= LARGE_FONT_SCALE_THRESHOLD
    val windowHeightDp = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val isShortViewport = windowHeightDp < SHORT_VIEWPORT_HEIGHT_DP.dp
    val hasControls = showPageSelector || onModeChange != null

    BoxWithConstraints(modifier = modifier) {
        val availableWidth = maxWidth
        val fillAllocatedHeight = constraints.hasFixedHeight
        val defaultPreviewHeight = when {
            isShortViewport -> ThemeShowcaseDefaults.ShortViewportPreviewHeight
            isLargeFont -> ThemeShowcaseDefaults.LargeFontPreviewHeight
            else -> ThemeShowcaseDefaults.CompactPreviewHeight
        }
        val boundedMaxPreviewHeight = if (constraints.hasBoundedHeight) {
            val reserve = if (hasControls) ESTIMATED_CONTROLS_HEIGHT else 0.dp
            (maxHeight - reserve).coerceAtLeast(MIN_PREVIEW_HEIGHT)
        } else {
            defaultPreviewHeight
        }
        val resolvedPreviewHeight = defaultPreviewHeight.coerceAtMost(boundedMaxPreviewHeight)

        Column(
            modifier = if (fillAllocatedHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val previewModifier = if (fillAllocatedHeight) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = MIN_PREVIEW_HEIGHT)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(resolvedPreviewHeight)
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
                    MaterialExpressiveTheme(colorScheme = animatedPreviewColorScheme) {
                        AnimatedContent(
                            targetState = activePage,
                            transitionSpec = {
                                fadeIn(tween(ThemeShowcaseDefaults.PAGE_FADE_IN_MILLIS)) togetherWith
                                    fadeOut(tween(ThemeShowcaseDefaults.PAGE_FADE_OUT_MILLIS))
                            },
                            label = "themeShowcasePage",
                        ) { pageToRender ->
                            when (pageToRender) {
                                ThemeShowcasePage.CONVERSATION_LIST -> {
                                    ShowcaseConversationListPage(
                                        listStyle = renderState.listStyle,
                                        background = loadedBackground,
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                                ThemeShowcasePage.CONVERSATION_DETAIL -> {
                                    ShowcaseConversationDetailPage(
                                        detailStyle = renderState.detailStyle,
                                        background = loadedBackground,
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                                ThemeShowcasePage.VERIFICATION_CODE -> {
                                    ShowcaseVerificationCodePage(
                                        highTextContrastEnabled = highTextContrastEnabled,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasControls) {
                ShowcaseControlsBar(
                    availableWidth = availableWidth,
                    isLargeFont = isLargeFont,
                    activePage = activePage,
                    onPageSelect = handlePageSelected,
                    showPageSelector = showPageSelector,
                    mode = mode,
                    onModeChange = onModeChange,
                )
            }
        }
    }
}

@Composable
private fun ShowcaseControlsBar(
    availableWidth: Dp,
    isLargeFont: Boolean,
    activePage: ThemeShowcasePage,
    onPageSelect: (ThemeShowcasePage) -> Unit,
    showPageSelector: Boolean,
    mode: ThemeMode,
    onModeChange: ((ThemeMode) -> Unit)?,
) {
    val useFlow = isLargeFont || availableWidth < FLOW_CONTROLS_MAX_WIDTH_DP.dp
    val sideBySide = showPageSelector &&
        onModeChange != null &&
        !isLargeFont &&
        availableWidth >= SIDE_BY_SIDE_CONTROLS_MIN_WIDTH_DP.dp

    if (sideBySide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShowcasePageSegmentedBar(
                activePage = activePage,
                onPageSelect = onPageSelect,
                useFlow = false,
                modifier = Modifier.weight(1.75f),
            )
            ShowcaseModeSegmentedBar(
                mode = mode,
                onModeChange = onModeChange,
                useFlow = false,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showPageSelector) {
                ShowcasePageSegmentedBar(
                    activePage = activePage,
                    onPageSelect = onPageSelect,
                    useFlow = useFlow,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (onModeChange != null) {
                ShowcaseModeSegmentedBar(
                    mode = mode,
                    onModeChange = onModeChange,
                    useFlow = useFlow,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ShowcasePageSegmentedBar(
    activePage: ThemeShowcasePage,
    onPageSelect: (ThemeShowcasePage) -> Unit,
    useFlow: Boolean,
    modifier: Modifier = Modifier,
) {
    val groupDescription = stringResource(R.string.theme_showcase_cd_page_group)
    val options = ThemeShowcasePage.entries.map { page ->
        page to stringResource(page.labelRes())
    }
    ShowcaseSegmentedBar(
        options = options,
        selected = activePage,
        onSelect = onPageSelect,
        useFlow = useFlow,
        groupContentDescription = groupDescription,
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier,
    )
}

@Composable
private fun ShowcaseModeSegmentedBar(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    useFlow: Boolean,
    modifier: Modifier = Modifier,
) {
    val groupDescription = stringResource(R.string.theme_showcase_cd_mode_group)
    val options = listOf(
        ThemeMode.LIGHT to stringResource(R.string.theme_showcase_mode_light),
        ThemeMode.DARK to stringResource(R.string.theme_showcase_mode_dark),
    )
    ShowcaseSegmentedBar(
        options = options,
        selected = mode,
        onSelect = onModeChange,
        useFlow = useFlow,
        groupContentDescription = groupDescription,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedContentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ShowcaseSegmentedBar(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    useFlow: Boolean,
    groupContentDescription: String,
    selectedContainerColor: Color,
    selectedContentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.semantics {
            contentDescription = groupContentDescription
        },
        shape = ThemeShowcaseDefaults.ControlsContainerShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        if (useFlow) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEach { (option, label) ->
                    ShowcaseSegmentedItem(
                        label = label,
                        isSelected = option == selected,
                        selectedContainerColor = selectedContainerColor,
                        selectedContentColor = selectedContentColor,
                        onClick = { onSelect(option) },
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = true),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEach { (option, label) ->
                    ShowcaseSegmentedItem(
                        label = label,
                        isSelected = option == selected,
                        selectedContainerColor = selectedContainerColor,
                        selectedContentColor = selectedContentColor,
                        onClick = { onSelect(option) },
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowcaseSegmentedItem(
    label: String,
    isSelected: Boolean,
    selectedContainerColor: Color,
    selectedContentColor: Color,
    onClick: () -> Unit,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    val pillColor by animateColorAsState(
        targetValue = if (isSelected) selectedContainerColor else Color.Transparent,
        animationSpec = tween(ThemeShowcaseDefaults.CONTROL_ANIMATION_MILLIS),
        label = "segmentContainer",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) {
            selectedContentColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(ThemeShowcaseDefaults.CONTROL_ANIMATION_MILLIS),
        label = "segmentContent",
    )

    // 外层保留 ≥48dp 触摸热区，内层绘制 40dp 圆角胶囊以匹配 M3 Expressive 视觉尺寸。
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
            shape = ThemeShowcaseDefaults.ControlsItemShape,
            color = pillColor,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = labelColor,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun rememberAnimatedPreviewColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS)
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
