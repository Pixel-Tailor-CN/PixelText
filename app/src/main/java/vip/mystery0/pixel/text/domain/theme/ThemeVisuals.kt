package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonClass

const val DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY = 0.86f
const val MIN_THEME_BLUR_RADIUS_DP = 0f
const val MAX_THEME_BLUR_RADIUS_DP = 24f
const val MIN_THEME_SCRIM_OPACITY = 0f
const val MAX_THEME_SCRIM_OPACITY = 0.70f
const val MIN_BUBBLE_CORNER_DP = 4f
const val MAX_BUBBLE_CORNER_DP = 28f
const val DEFAULT_BUBBLE_CORNER_DP = 16f
const val MIN_BUBBLE_TAIL_CORNER_DP = 0f
const val MAX_BUBBLE_TAIL_CORNER_DP = 16f
const val DEFAULT_BUBBLE_TAIL_CORNER_DP = 4f
const val MIN_CARD_CORNER_DP = 4f
const val MAX_CARD_CORNER_DP = 28f
const val DEFAULT_CARD_CORNER_DP = 16f
const val MIN_INPUT_CORNER_DP = 8f
const val MAX_INPUT_CORNER_DP = 28f
const val DEFAULT_INPUT_CORNER_DP = 28f
const val MIN_CONTAINER_CORNER_DP = 4f
const val MAX_CONTAINER_CORNER_DP = 32f
const val DEFAULT_CONTAINER_CORNER_DP = 20f
const val MIN_BUTTON_CORNER_DP = 4f
const val MAX_BUTTON_CORNER_DP = 28f
const val DEFAULT_BUTTON_CORNER_DP = 20f
const val MIN_LIST_CARD_CORNER_DP = 6f
const val MAX_LIST_CARD_CORNER_DP = 28f
const val DEFAULT_LIST_CARD_CORNER_DP = 16f
const val MIN_THEME_FONT_SCALE = 0.85f
const val MAX_THEME_FONT_SCALE = 1.30f
const val DEFAULT_THEME_FONT_SCALE = 1.0f
const val MIN_THEME_LINE_HEIGHT_MULTIPLIER = 0.90f
const val MAX_THEME_LINE_HEIGHT_MULTIPLIER = 1.50f
const val DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER = 1.0f
const val MIN_BUBBLE_OPACITY = 0.50f
const val MAX_BUBBLE_OPACITY = 1.0f
const val DEFAULT_BUBBLE_OPACITY = 1.0f
const val MIN_SMART_CARD_OPACITY = 0.50f
const val MAX_SMART_CARD_OPACITY = 1.0f
const val DEFAULT_SMART_CARD_OPACITY = 1.0f
const val MIN_INPUT_OPACITY = 0.50f
const val MAX_INPUT_OPACITY = 1.0f
const val DEFAULT_INPUT_OPACITY = 1.0f
const val MIN_META_BACKDROP_OPACITY = 0.50f
const val MAX_META_BACKDROP_OPACITY = 1.0f
const val DEFAULT_META_BACKDROP_OPACITY = 0.78f

/** 页面背景的实际来源，供解析器区分页面自有背景、回退全局背景与显式无背景。 */
@JsonClass(generateAdapter = false)
enum class ThemeBackgroundOrigin { PAGE, GLOBAL, NONE }

@JsonClass(generateAdapter = false)
enum class ThemeBackgroundScope { GLOBAL, LIST, DETAIL }

/** Material Dynamic Color 配色算法风格。 */
@JsonClass(generateAdapter = false)
enum class ThemePaletteStyle {
    TONAL_SPOT,
    VIBRANT,
    EXPRESSIVE,
    NEUTRAL,
    MONOCHROME,
    FIDELITY,
}

/** Material Dynamic Color 对比度倾向。 */
@JsonClass(generateAdapter = false)
enum class ThemeContrastLevel {
    STANDARD,
    MEDIUM,
    HIGH,
}

/** 气泡尾角造型。 */
@JsonClass(generateAdapter = false)
enum class ThemeBubbleTailStyle {
    CORNER_TAIL,
    SYMMETRIC,
    SPEECH_TAIL,
    SHARP,
}

/** 气泡填充与描边风格。 */
@JsonClass(generateAdapter = false)
enum class ThemeBubbleStyle {
    FILLED,
    FILLED_OUTLINED,
    OUTLINED_TRANSLUCENT,
    FLAT_MINIMAL,
}

/** 消息时间、SIM 信息与原文切换标签的视觉样式。 */
@JsonClass(generateAdapter = false)
enum class ThemeMetaStyle {
    PLAIN,
    FROSTED_PILL,
    OUTLINED_PILL,
}

/** 联系人头像形状。 */
@JsonClass(generateAdapter = false)
enum class ThemeAvatarShape {
    CIRCLE,
    ROUNDED_SQUARE,
    SOFT_SQUARE,
}

/** 会话列表项排版风格。 */
@JsonClass(generateAdapter = false)
enum class ThemeListLayoutStyle {
    EDGE_TO_EDGE,
    FLOATING_CARDS,
    GROUPED_CARDS,
}

/** 会话列表分割与描边风格。 */
@JsonClass(generateAdapter = false)
enum class ThemeListDividerStyle {
    NONE,
    HAIRLINE,
    CARD_BORDER,
}

/** 通用密度档位（列表行距 / 气泡内边距）。 */
@JsonClass(generateAdapter = false)
enum class ThemeDensity {
    COMPACT,
    STANDARD,
    COMFORTABLE,
}

/** 智能卡片外观风格。 */
@JsonClass(generateAdapter = false)
enum class ThemeSmartCardStyle {
    TINTED,
    CLEAN_SURFACE,
    OUTLINED,
}

/** 首页悬浮新建按钮形状。 */
@JsonClass(generateAdapter = false)
enum class ThemeFabShape {
    ROUNDED,
    PILL,
    CIRCLE,
}

/** 首页悬浮新建按钮配色角色。 */
@JsonClass(generateAdapter = false)
enum class ThemeFabColorRole {
    TERTIARY_CONTAINER,
    PRIMARY_CONTAINER,
    PRIMARY,
    SECONDARY_CONTAINER,
}

/** 顶栏与底栏背景融合策略。 */
@JsonClass(generateAdapter = false)
enum class ThemeSurfaceBlend {
    STANDARD,
    SEAMLESS,
}

data class ResolvedThemeBackground(
    val image: ThemeImageReference?,
    val origin: ThemeBackgroundOrigin,
    val kind: ThemeBackgroundKind = if (image != null) ThemeBackgroundKind.IMAGE else ThemeBackgroundKind.NONE,
    val gradientStartColor: ThemeColorReference? = null,
    val gradientEndColor: ThemeColorReference? = null,
    val gradientAngle: Int = 135,
    val blurRadiusDp: Float = 0f,
    val scrimOpacity: Float = 0f,
) {
    val hasVisualBackdrop: Boolean
        get() = kind == ThemeBackgroundKind.IMAGE && image != null ||
            kind == ThemeBackgroundKind.GRADIENT && gradientStartColor != null
}

/** 全局元素圆角与形状系统。 */
@JsonClass(generateAdapter = true)
data class ThemeShapes(
    val bubbleCornerDp: Float = DEFAULT_BUBBLE_CORNER_DP,
    val bubbleTailStyle: ThemeBubbleTailStyle = ThemeBubbleTailStyle.CORNER_TAIL,
    val bubbleTailCornerDp: Float = DEFAULT_BUBBLE_TAIL_CORNER_DP,
    val cardCornerDp: Float = DEFAULT_CARD_CORNER_DP,
    val inputCornerDp: Float = DEFAULT_INPUT_CORNER_DP,
    val containerCornerDp: Float = DEFAULT_CONTAINER_CORNER_DP,
    val buttonCornerDp: Float = DEFAULT_BUTTON_CORNER_DP,
    val avatarShape: ThemeAvatarShape = ThemeAvatarShape.CIRCLE,
)

/** 主题级字体字号与行距配置。 */
@JsonClass(generateAdapter = true)
data class ThemeTypography(
    val fontScale: Float = DEFAULT_THEME_FONT_SCALE,
    val lineHeightMultiplier: Float = DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
)

/** 应用导航壳层与 FAB 外观配置。 */
@JsonClass(generateAdapter = true)
data class ThemeChrome(
    val fabShape: ThemeFabShape = ThemeFabShape.ROUNDED,
    val fabColorRole: ThemeFabColorRole = ThemeFabColorRole.TERTIARY_CONTAINER,
    val surfaceBlend: ThemeSurfaceBlend = ThemeSurfaceBlend.STANDARD,
)

/** 原版视觉配置；列表与详情各自持有背景，只有继承时才回退全局背景。 */
@JsonClass(generateAdapter = true)
data class ThemeVisuals(
    val colorSource: ThemeColorSource = ThemeColorSource(),
    val shapes: ThemeShapes = ThemeShapes(),
    val typography: ThemeTypography = ThemeTypography(),
    val chrome: ThemeChrome = ThemeChrome(),
    val globalBackground: ThemeBackgrounds = ThemeBackgrounds.none(),
    val list: ConversationListVisuals = ConversationListVisuals(),
    val detail: ConversationDetailVisuals = ConversationDetailVisuals(),
) {
    fun referencedAssets(): Set<ThemeImageReference> =
        globalBackground.referencedAssets() +
            list.referencedAssets() +
            detail.referencedAssets()

    /**
     * 解析实际展示的背景。列表与详情先取自身选择，
     * 显式无图直接返回空，显式继承才回退全局背景。
     */
    fun resolveBackground(scope: ThemeBackgroundScope, mode: ThemeMode): ResolvedThemeBackground {
        return when (scope) {
            ThemeBackgroundScope.GLOBAL -> resolveGlobal(globalBackground.effectiveBackground(mode))
            ThemeBackgroundScope.LIST -> resolvePage(
                selected = list.backgrounds.effectiveBackground(mode),
                global = globalBackground,
                mode = mode,
            )
            ThemeBackgroundScope.DETAIL -> resolvePage(
                selected = detail.backgrounds.effectiveBackground(mode),
                global = globalBackground,
                mode = mode,
            )
        }
    }

    /**
     * 生成独立副本原版：共图时两栏都收敛到共享槽位的选择，
     * 保留 INHERIT 的按模式继承并避免把被隐藏的个人图片带进公开副本。
     * 非共图模式的两栏本身都可见。
     */
    fun toIndependentOriginal(): ThemeVisuals = copy(
        globalBackground = globalBackground.toIndependentOriginal(),
        list = list.copy(backgrounds = list.backgrounds.toIndependentOriginal()),
        detail = detail.copy(backgrounds = detail.backgrounds.toIndependentOriginal()),
    )
}

/**
 * 配色来源：系统动态色或固定种子。
 * [paletteVersion] 固定颜色生成算法版本；[useSameSeed] 控制日夜共用一个种子。
 * 即使当前选择系统色或共用种子，已保存的日夜种子也会保留，便于切回时不丢用户值。
 */
@JsonClass(generateAdapter = true)
data class ThemeColorSource(
    val kind: ThemeColorSourceKind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
    val paletteVersion: Int = 1,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val amoledDark: Boolean = false,
    val useSameSeed: Boolean = true,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
) {
    fun seedFor(mode: ThemeMode): Int? {
        if (useSameSeed) {
            return lightSeedColor ?: darkSeedColor
        }
        return when (mode) {
            ThemeMode.LIGHT -> lightSeedColor
            ThemeMode.DARK -> darkSeedColor
        }
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeColorSourceKind { SYSTEM_DYNAMIC, FIXED_SEED }

/**
 * 页面背景的四种选择：继承上级、无背景、独立图片、纯色/双色渐变。
 * 显式无图与显式继承都不会写成 null，便于解析和恢复时区分意图。
 */
@JsonClass(generateAdapter = true)
data class ThemeBackground(
    val kind: ThemeBackgroundKind = ThemeBackgroundKind.INHERIT,
    val image: ThemeImageReference? = null,
    val gradientStartColor: ThemeColorReference? = null,
    val gradientEndColor: ThemeColorReference? = null,
    val gradientAngle: Int = 135,
    val blurRadiusDp: Float = 0f,
    val scrimOpacity: Float = 0f,
) {
    companion object {
        fun inherit(): ThemeBackground = ThemeBackground()

        fun none(): ThemeBackground = ThemeBackground(kind = ThemeBackgroundKind.NONE)

        fun image(
            reference: ThemeImageReference,
            blurRadiusDp: Float = 0f,
            scrimOpacity: Float = 0f,
        ): ThemeBackground = ThemeBackground(
            kind = ThemeBackgroundKind.IMAGE,
            image = reference,
            blurRadiusDp = normalizeBlurRadiusDp(blurRadiusDp),
            scrimOpacity = normalizeScrimOpacity(scrimOpacity),
        )

        fun gradient(
            startColor: ThemeColorReference,
            endColor: ThemeColorReference? = null,
            angle: Int = 135,
            scrimOpacity: Float = 0f,
        ): ThemeBackground = ThemeBackground(
            kind = ThemeBackgroundKind.GRADIENT,
            gradientStartColor = startColor,
            gradientEndColor = endColor,
            gradientAngle = normalizeGradientAngle(angle),
            scrimOpacity = normalizeScrimOpacity(scrimOpacity),
        )
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeBackgroundKind { INHERIT, NONE, IMAGE, GRADIENT }

/**
 * 日夜背景。共图时两套模式都显示 [sharedBackgroundImageMode] 的配置，
 * 另一套模式的图片仍保存在模型中，供恢复、回收和本地备份使用。
 */
@JsonClass(generateAdapter = true)
data class ThemeBackgrounds(
    val light: ThemeBackground = ThemeBackground(),
    val dark: ThemeBackground = ThemeBackground(),
    val useSameBackgroundImage: Boolean = false,
    val sharedBackgroundImageMode: ThemeMode = ThemeMode.LIGHT,
) {
    fun effectiveBackground(mode: ThemeMode): ThemeBackground {
        if (!useSameBackgroundImage) {
            return when (mode) {
                ThemeMode.LIGHT -> light
                ThemeMode.DARK -> dark
            }
        }
        return when (sharedBackgroundImageMode) {
            ThemeMode.LIGHT -> light
            ThemeMode.DARK -> dark
        }
    }

    fun referencedAssets(): Set<ThemeImageReference> =
        setOfNotNull(light.referencedAsset(), dark.referencedAsset())

    companion object {
        fun none(): ThemeBackgrounds = ThemeBackgrounds(
            light = ThemeBackground.none(),
            dark = ThemeBackground.none(),
        )
    }
}

/** 会话列表独立日夜样式及布局配置；背景可与详情、全局不同。 */
@JsonClass(generateAdapter = true)
data class ConversationListVisuals(
    val light: ConversationListAppearance = ConversationListAppearance(),
    val dark: ConversationListAppearance = ConversationListAppearance(),
    val backgrounds: ThemeBackgrounds = ThemeBackgrounds(),
    val layoutStyle: ThemeListLayoutStyle = ThemeListLayoutStyle.EDGE_TO_EDGE,
    val cardCornerDp: Float = DEFAULT_LIST_CARD_CORNER_DP,
    val density: ThemeDensity = ThemeDensity.STANDARD,
    val dividerStyle: ThemeListDividerStyle = ThemeListDividerStyle.NONE,
) {
    fun referencedAssets(): Set<ThemeImageReference> = backgrounds.referencedAssets()
}

@JsonClass(generateAdapter = true)
data class ConversationListAppearance(
    val rowBackgroundColor: ThemeColorReference? = null,
    val rowBackgroundOpacity: Float = DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
    val senderColor: ThemeColorReference? = null,
    val summaryColor: ThemeColorReference? = null,
    val timestampColor: ThemeColorReference? = null,
    val unreadIndicatorColor: ThemeColorReference? = null,
    val selectedRowBackgroundColor: ThemeColorReference? = null,
)

@JsonClass(generateAdapter = true)
data class ConversationDetailVisuals(
    val light: ConversationDetailColors = ConversationDetailColors(),
    val dark: ConversationDetailColors = ConversationDetailColors(),
    val backgrounds: ThemeBackgrounds = ThemeBackgrounds(),
    val tintFromBackgroundImage: Boolean = false,
    val bubbleStyle: ThemeBubbleStyle = ThemeBubbleStyle.FILLED,
    val bubbleOpacity: Float = DEFAULT_BUBBLE_OPACITY,
    val bubbleDensity: ThemeDensity = ThemeDensity.STANDARD,
    val inputBorderEnabled: Boolean = false,
    val inputBackgroundOpacity: Float = DEFAULT_INPUT_OPACITY,
    val metaStyle: ThemeMetaStyle = ThemeMetaStyle.PLAIN,
    val metaBackdropOpacity: Float = DEFAULT_META_BACKDROP_OPACITY,
    val smartCardStyle: ThemeSmartCardStyle = ThemeSmartCardStyle.TINTED,
    val smartCardOpacity: Float = DEFAULT_SMART_CARD_OPACITY,
    val inputPlaceholder: String? = null,
) {
    fun referencedAssets(): Set<ThemeImageReference> = backgrounds.referencedAssets()
}

@JsonClass(generateAdapter = true)
data class ConversationDetailColors(
    val receivedTextColor: ThemeColorReference? = null,
    val sentTextColor: ThemeColorReference? = null,
    val receivedBubbleColor: ThemeColorReference? = null,
    val sentBubbleColor: ThemeColorReference? = null,
    val receivedBubbleBorderColor: ThemeColorReference? = null,
    val sentBubbleBorderColor: ThemeColorReference? = null,
    val linkColor: ThemeColorReference? = null,
    val metaTextColor: ThemeColorReference? = null,
    val inputBackgroundColor: ThemeColorReference? = null,
    val sendButtonColor: ThemeColorReference? = null,
)

internal fun ThemeVisuals.normalized(): ThemeVisuals = copy(
    colorSource = colorSource.normalized(),
    shapes = shapes.normalized(),
    typography = typography.normalized(),
    chrome = chrome,
    globalBackground = globalBackground.normalizedGlobal(),
    list = list.normalized(),
    detail = detail.normalized(),
)

internal fun ThemeColorSource.normalized(): ThemeColorSource {
    val normalizedKind = if (kind == ThemeColorSourceKind.FIXED_SEED &&
        lightSeedColor == null &&
        darkSeedColor == null
    ) {
        ThemeColorSourceKind.SYSTEM_DYNAMIC
    } else {
        kind
    }
    return copy(
        kind = normalizedKind,
        paletteVersion = paletteVersion.coerceAtLeast(1),
    )
}

internal fun ThemeShapes.normalized(): ThemeShapes = copy(
    bubbleCornerDp = normalizeClampedFloat(bubbleCornerDp, MIN_BUBBLE_CORNER_DP, MAX_BUBBLE_CORNER_DP, DEFAULT_BUBBLE_CORNER_DP),
    bubbleTailCornerDp = normalizeClampedFloat(bubbleTailCornerDp, MIN_BUBBLE_TAIL_CORNER_DP, MAX_BUBBLE_TAIL_CORNER_DP, DEFAULT_BUBBLE_TAIL_CORNER_DP),
    cardCornerDp = normalizeClampedFloat(cardCornerDp, MIN_CARD_CORNER_DP, MAX_CARD_CORNER_DP, DEFAULT_CARD_CORNER_DP),
    inputCornerDp = normalizeClampedFloat(inputCornerDp, MIN_INPUT_CORNER_DP, MAX_INPUT_CORNER_DP, DEFAULT_INPUT_CORNER_DP),
    containerCornerDp = normalizeClampedFloat(containerCornerDp, MIN_CONTAINER_CORNER_DP, MAX_CONTAINER_CORNER_DP, DEFAULT_CONTAINER_CORNER_DP),
    buttonCornerDp = normalizeClampedFloat(buttonCornerDp, MIN_BUTTON_CORNER_DP, MAX_BUTTON_CORNER_DP, DEFAULT_BUTTON_CORNER_DP),
)

internal fun ThemeTypography.normalized(): ThemeTypography = copy(
    fontScale = normalizeClampedFloat(fontScale, MIN_THEME_FONT_SCALE, MAX_THEME_FONT_SCALE, DEFAULT_THEME_FONT_SCALE),
    lineHeightMultiplier = normalizeClampedFloat(
        lineHeightMultiplier,
        MIN_THEME_LINE_HEIGHT_MULTIPLIER,
        MAX_THEME_LINE_HEIGHT_MULTIPLIER,
        DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
    ),
)

internal fun normalizeClampedFloat(value: Float, min: Float, max: Float, fallback: Float): Float =
    if (value.isFinite()) value.coerceIn(min, max) else fallback

internal fun normalizeBlurRadiusDp(value: Float): Float =
    normalizeClampedFloat(value, MIN_THEME_BLUR_RADIUS_DP, MAX_THEME_BLUR_RADIUS_DP, 0f)

internal fun normalizeScrimOpacity(value: Float): Float =
    normalizeClampedFloat(value, MIN_THEME_SCRIM_OPACITY, MAX_THEME_SCRIM_OPACITY, 0f)

internal fun normalizeGradientAngle(angle: Int): Int = ((angle % 360) + 360) % 360

internal fun normalizeConversationListRowOpacity(value: Float): Float =
    if (value.isFinite()) {
        value.coerceIn(0f, 1f)
    } else {
        DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
    }

internal fun normalizeThemeInputPlaceholder(raw: String?): String? {
    val cleaned = raw
        ?.filterNot { it.isISOControl() }
        ?.trim()
        ?.takeUnicodeCodePoints(MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH)
        ?.trim()
    return cleaned?.ifEmpty { null }
}

private fun ThemeBackgrounds.normalized(): ThemeBackgrounds = copy(
    light = light.normalizedOriginal(),
    dark = dark.normalizedOriginal(),
    sharedBackgroundImageMode = if (useSameBackgroundImage) {
        sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    },
)

// 顶层全局背景没有上级，INHERIT 不是合法持久化状态，统一降级为无图。
internal fun ThemeBackgrounds.normalizedGlobal(): ThemeBackgrounds = copy(
    light = light.normalizedGlobalSlot(),
    dark = dark.normalizedGlobalSlot(),
    sharedBackgroundImageMode = if (useSameBackgroundImage) {
        sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    },
)

private fun ThemeBackground.normalizedGlobalSlot(): ThemeBackground =
    if (kind == ThemeBackgroundKind.INHERIT) {
        ThemeBackground.none()
    } else {
        normalizedOriginal()
    }

// 原版中的非法图片或非法渐变降级为无图，避免回退到全局后意外显示其他背景。
private fun ThemeBackground.normalizedOriginal(): ThemeBackground = when (kind) {
    ThemeBackgroundKind.IMAGE -> {
        val normalized = image.normalizedOrNull() ?: return ThemeBackground.none()
        ThemeBackground.image(
            reference = normalized,
            blurRadiusDp = blurRadiusDp,
            scrimOpacity = scrimOpacity,
        )
    }
    ThemeBackgroundKind.GRADIENT -> {
        val start = gradientStartColor.normalizedOrNull() ?: return ThemeBackground.none()
        ThemeBackground.gradient(
            startColor = start,
            endColor = gradientEndColor.normalizedOrNull(),
            angle = gradientAngle,
            scrimOpacity = scrimOpacity,
        )
    }
    ThemeBackgroundKind.INHERIT -> ThemeBackground.inherit()
    ThemeBackgroundKind.NONE -> ThemeBackground.none()
}

private fun ConversationListVisuals.normalized(): ConversationListVisuals = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgrounds = backgrounds.normalized(),
    cardCornerDp = normalizeClampedFloat(cardCornerDp, MIN_LIST_CARD_CORNER_DP, MAX_LIST_CARD_CORNER_DP, DEFAULT_LIST_CARD_CORNER_DP),
)

private fun ConversationListAppearance.normalized(): ConversationListAppearance = copy(
    rowBackgroundColor = rowBackgroundColor.normalizedOrNull(),
    rowBackgroundOpacity = normalizeConversationListRowOpacity(rowBackgroundOpacity),
    senderColor = senderColor.normalizedOrNull(),
    summaryColor = summaryColor.normalizedOrNull(),
    timestampColor = timestampColor.normalizedOrNull(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOrNull(),
    selectedRowBackgroundColor = selectedRowBackgroundColor.normalizedOrNull(),
)

private fun ConversationDetailVisuals.normalized(): ConversationDetailVisuals = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgrounds = backgrounds.normalized(),
    bubbleOpacity = normalizeClampedFloat(bubbleOpacity, MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY, DEFAULT_BUBBLE_OPACITY),
    inputBackgroundOpacity = normalizeClampedFloat(inputBackgroundOpacity, MIN_INPUT_OPACITY, MAX_INPUT_OPACITY, DEFAULT_INPUT_OPACITY),
    metaBackdropOpacity = normalizeClampedFloat(metaBackdropOpacity, MIN_META_BACKDROP_OPACITY, MAX_META_BACKDROP_OPACITY, DEFAULT_META_BACKDROP_OPACITY),
    smartCardOpacity = normalizeClampedFloat(smartCardOpacity, MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY, DEFAULT_SMART_CARD_OPACITY),
    inputPlaceholder = normalizeThemeInputPlaceholder(inputPlaceholder),
)

private fun ConversationDetailColors.normalized(): ConversationDetailColors = copy(
    receivedTextColor = receivedTextColor.normalizedOrNull(),
    sentTextColor = sentTextColor.normalizedOrNull(),
    receivedBubbleColor = receivedBubbleColor.normalizedOrNull(),
    sentBubbleColor = sentBubbleColor.normalizedOrNull(),
    receivedBubbleBorderColor = receivedBubbleBorderColor.normalizedOrNull(),
    sentBubbleBorderColor = sentBubbleBorderColor.normalizedOrNull(),
    linkColor = linkColor.normalizedOrNull(),
    metaTextColor = metaTextColor.normalizedOrNull(),
    inputBackgroundColor = inputBackgroundColor.normalizedOrNull(),
    sendButtonColor = sendButtonColor.normalizedOrNull(),
)

private fun ThemeVisuals.resolveGlobal(selected: ThemeBackground): ResolvedThemeBackground {
    return when (selected.kind) {
        ThemeBackgroundKind.IMAGE -> ResolvedThemeBackground(
            image = selected.image,
            origin = ThemeBackgroundOrigin.PAGE,
            kind = ThemeBackgroundKind.IMAGE,
            blurRadiusDp = normalizeBlurRadiusDp(selected.blurRadiusDp),
            scrimOpacity = normalizeScrimOpacity(selected.scrimOpacity),
        )
        ThemeBackgroundKind.GRADIENT -> ResolvedThemeBackground(
            image = null,
            origin = ThemeBackgroundOrigin.PAGE,
            kind = ThemeBackgroundKind.GRADIENT,
            gradientStartColor = selected.gradientStartColor,
            gradientEndColor = selected.gradientEndColor,
            gradientAngle = normalizeGradientAngle(selected.gradientAngle),
            scrimOpacity = normalizeScrimOpacity(selected.scrimOpacity),
        )
        ThemeBackgroundKind.INHERIT,
        ThemeBackgroundKind.NONE,
        -> ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
    }
}

private fun ThemeVisuals.resolvePage(
    selected: ThemeBackground,
    global: ThemeBackgrounds,
    mode: ThemeMode,
): ResolvedThemeBackground {
    return when (selected.kind) {
        ThemeBackgroundKind.IMAGE -> ResolvedThemeBackground(
            image = selected.image,
            origin = ThemeBackgroundOrigin.PAGE,
            kind = ThemeBackgroundKind.IMAGE,
            blurRadiusDp = normalizeBlurRadiusDp(selected.blurRadiusDp),
            scrimOpacity = normalizeScrimOpacity(selected.scrimOpacity),
        )
        ThemeBackgroundKind.GRADIENT -> ResolvedThemeBackground(
            image = null,
            origin = ThemeBackgroundOrigin.PAGE,
            kind = ThemeBackgroundKind.GRADIENT,
            gradientStartColor = selected.gradientStartColor,
            gradientEndColor = selected.gradientEndColor,
            gradientAngle = normalizeGradientAngle(selected.gradientAngle),
            scrimOpacity = normalizeScrimOpacity(selected.scrimOpacity),
        )
        ThemeBackgroundKind.NONE -> ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
        ThemeBackgroundKind.INHERIT -> {
            val inherited = global.effectiveBackground(mode)
            when (inherited.kind) {
                ThemeBackgroundKind.IMAGE -> ResolvedThemeBackground(
                    image = inherited.image,
                    origin = ThemeBackgroundOrigin.GLOBAL,
                    kind = ThemeBackgroundKind.IMAGE,
                    blurRadiusDp = normalizeBlurRadiusDp(inherited.blurRadiusDp),
                    scrimOpacity = normalizeScrimOpacity(inherited.scrimOpacity),
                )
                ThemeBackgroundKind.GRADIENT -> ResolvedThemeBackground(
                    image = null,
                    origin = ThemeBackgroundOrigin.GLOBAL,
                    kind = ThemeBackgroundKind.GRADIENT,
                    gradientStartColor = inherited.gradientStartColor,
                    gradientEndColor = inherited.gradientEndColor,
                    gradientAngle = normalizeGradientAngle(inherited.gradientAngle),
                    scrimOpacity = normalizeScrimOpacity(inherited.scrimOpacity),
                )
                else -> ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
            }
        }
    }
}

private fun ThemeBackgrounds.toIndependentOriginal(): ThemeBackgrounds {
    if (!useSameBackgroundImage) {
        return this
    }
    val visible = effectiveBackground(sharedBackgroundImageMode)
    return ThemeBackgrounds(
        light = visible,
        dark = visible,
        useSameBackgroundImage = true,
        sharedBackgroundImageMode = sharedBackgroundImageMode,
    )
}

private fun ThemeBackground.referencedAsset(): ThemeImageReference? =
    if (kind == ThemeBackgroundKind.IMAGE) {
        image?.takeIf { isValidPersistedThemeAssetId(it.assetId) }
    } else {
        null
    }
