package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ResolvedThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.appearance
import vip.mystery0.pixel.text.domain.theme.backgroundAppearance
import vip.mystery0.pixel.text.domain.theme.normalizeThemeInputPlaceholder
import kotlin.math.max

private const val MIN_LINK_CONTRAST_RATIO = 3f

@Immutable
data class ResolvedOriginalMessageStyle(
    val receivedTextColor: Color,
    val sentTextColor: Color,
    val receivedBubbleColor: Color,
    val sentBubbleColor: Color,
    val receivedBubbleBorderColor: Color? = null,
    val sentBubbleBorderColor: Color? = null,
    val linkColor: Color? = null,
    val metaTextColor: Color? = null,
    val metaStyle: ThemeMetaStyle = ThemeMetaStyle.PLAIN,
    val metaBackdropOpacity: Float = DEFAULT_META_BACKDROP_OPACITY,
    val bubbleStyle: ThemeBubbleStyle = ThemeBubbleStyle.FILLED,
    val bubbleOpacity: Float = DEFAULT_BUBBLE_OPACITY,
    val bubbleDensity: ThemeDensity = ThemeDensity.STANDARD,
    val lineHeightMultiplier: Float = DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
)

@Immutable
data class ResolvedInputAreaStyle(
    val backgroundColor: Color,
    val backgroundOpacity: Float = DEFAULT_INPUT_OPACITY,
    val cornerDp: Dp = DEFAULT_INPUT_CORNER_DP.dp,
    val borderEnabled: Boolean = false,
    val sendButtonColor: Color? = null,
)

@Immutable
data class ResolvedSmartCardStyle(
    val style: ThemeSmartCardStyle = ThemeSmartCardStyle.TINTED,
    val cornerDp: Dp = DEFAULT_CARD_CORNER_DP.dp,
    val opacity: Float = DEFAULT_SMART_CARD_OPACITY,
)

@Immutable
data class ResolvedConversationBackgroundStyle(
    val image: ThemeImageReference? = null,
    val origin: ThemeBackgroundOrigin =
        if (image == null) ThemeBackgroundOrigin.NONE else ThemeBackgroundOrigin.PAGE,
    val kind: ThemeBackgroundKind =
        if (image == null) ThemeBackgroundKind.NONE else ThemeBackgroundKind.IMAGE,
    val gradientStartColor: Color? = null,
    val gradientEndColor: Color? = null,
    val gradientAngle: Int = 135,
    val blurRadiusDp: Dp = 0.dp,
    val scrimOpacity: Float = 0f,
) {
    val hasVisualBackdrop: Boolean
        get() = (kind == ThemeBackgroundKind.IMAGE && image != null) ||
            (kind == ThemeBackgroundKind.GRADIENT && gradientStartColor != null)
}

@Immutable
data class ConversationDetailDefaultColors(
    val textColor: Color,
    val bubbleColor: Color,
    val inputBackgroundColor: Color,
)

@Immutable
data class ResolvedConversationDetailStyle(
    val originalMessage: ResolvedOriginalMessageStyle,
    val inputArea: ResolvedInputAreaStyle,
    val smartCard: ResolvedSmartCardStyle = ResolvedSmartCardStyle(),
    val background: ResolvedConversationBackgroundStyle,
    val showSimInfo: Boolean,
    val inputPlaceholder: String,
    val textScale: Float,
    val customizationSuppressed: Boolean,
)

/**
 * 会话详情渲染与选色器共用的默认颜色契约，保证气泡 (`surfaceContainerHigh`) 与输入区 (`surfaceContainer`) 一致。
 */
fun resolveConversationDetailDefaultColors(
    colorScheme: ColorScheme,
    highTextContrastEnabled: Boolean = false,
): ConversationDetailDefaultColors {
    if (highTextContrastEnabled) {
        return ConversationDetailDefaultColors(
            textColor = colorScheme.onSurface,
            bubbleColor = colorScheme.surface,
            inputBackgroundColor = colorScheme.surface,
        )
    }
    return ConversationDetailDefaultColors(
        textColor = colorScheme.onSurface,
        bubbleColor = colorScheme.surfaceContainerHigh,
        inputBackgroundColor = colorScheme.surfaceContainer,
    )
}

fun MaterialColorRole.resolve(scheme: ColorScheme): Color {
    return when (this) {
        MaterialColorRole.PRIMARY -> scheme.primary
        MaterialColorRole.ON_PRIMARY -> scheme.onPrimary
        MaterialColorRole.PRIMARY_CONTAINER -> scheme.primaryContainer
        MaterialColorRole.ON_PRIMARY_CONTAINER -> scheme.onPrimaryContainer
        MaterialColorRole.SECONDARY -> scheme.secondary
        MaterialColorRole.ON_SECONDARY -> scheme.onSecondary
        MaterialColorRole.SECONDARY_CONTAINER -> scheme.secondaryContainer
        MaterialColorRole.ON_SECONDARY_CONTAINER -> scheme.onSecondaryContainer
        MaterialColorRole.TERTIARY -> scheme.tertiary
        MaterialColorRole.ON_TERTIARY -> scheme.onTertiary
        MaterialColorRole.TERTIARY_CONTAINER -> scheme.tertiaryContainer
        MaterialColorRole.ON_TERTIARY_CONTAINER -> scheme.onTertiaryContainer
        MaterialColorRole.SURFACE -> scheme.surface
        MaterialColorRole.ON_SURFACE -> scheme.onSurface
        MaterialColorRole.SURFACE_VARIANT -> scheme.surfaceVariant
        MaterialColorRole.ON_SURFACE_VARIANT -> scheme.onSurfaceVariant
        MaterialColorRole.ERROR -> scheme.error
        MaterialColorRole.ON_ERROR -> scheme.onError
        MaterialColorRole.ERROR_CONTAINER -> scheme.errorContainer
        MaterialColorRole.ON_ERROR_CONTAINER -> scheme.onErrorContainer
        MaterialColorRole.INVERSE_SURFACE -> scheme.inverseSurface
        MaterialColorRole.INVERSE_ON_SURFACE -> scheme.inverseOnSurface
    }
}

fun ThemeColorReference?.resolveOr(
    scheme: ColorScheme,
    fallback: Color,
): Color {
    val reference = this ?: return fallback
    return when (reference.type) {
        ThemeColorType.MATERIAL_ROLE -> {
            val role = MaterialColorRole.fromStorageValue(reference.value) ?: return fallback
            role.resolve(scheme)
        }
        ThemeColorType.CUSTOM_ARGB -> parseCustomArgb(reference.value) ?: fallback
    }
}

fun ThemeColorReference?.resolveOrNull(scheme: ColorScheme): Color? {
    val reference = this ?: return null
    return when (reference.type) {
        ThemeColorType.MATERIAL_ROLE -> MaterialColorRole.fromStorageValue(reference.value)?.resolve(scheme)
        ThemeColorType.CUSTOM_ARGB -> parseCustomArgb(reference.value)
    }
}

internal fun ResolvedThemeBackground.toUiBackgroundStyle(
    colorScheme: ColorScheme,
): ResolvedConversationBackgroundStyle = ResolvedConversationBackgroundStyle(
    image = image,
    origin = origin,
    kind = kind,
    gradientStartColor = gradientStartColor.resolveOrNull(colorScheme),
    gradientEndColor = gradientEndColor.resolveOrNull(colorScheme),
    gradientAngle = gradientAngle,
    blurRadiusDp = blurRadiusDp.dp,
    scrimOpacity = scrimOpacity,
)

fun resolveConversationDetailStyle(
    visuals: ThemeVisuals,
    readingPreferences: ReadingPreferences,
    mode: ThemeMode,
    colorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    defaultInputPlaceholder: String = "",
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedConversationDetailStyle {
    val normalizedPrefs = readingPreferences.normalized()
    val themePlaceholder = normalizeThemeInputPlaceholder(visuals.detail.inputPlaceholder)
    val placeholder = themePlaceholder ?: normalizedPrefs.inputPlaceholder.ifBlank { defaultInputPlaceholder }
    val defaults = resolveConversationDetailDefaultColors(
        colorScheme = colorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
    )
    val resolvedShapes = resolveThemeShapes(visuals.shapes)
    val resolvedTypography = resolveThemeTypography(visuals.typography)
    val effectiveTextScale = (normalizedPrefs.textScale * resolvedTypography.fontScale).coerceIn(0.75f, 2.2f)

    if (highTextContrastEnabled) {
        return ResolvedConversationDetailStyle(
            originalMessage = ResolvedOriginalMessageStyle(
                receivedTextColor = defaults.textColor,
                sentTextColor = defaults.textColor,
                receivedBubbleColor = defaults.bubbleColor,
                sentBubbleColor = defaults.bubbleColor,
                lineHeightMultiplier = resolvedTypography.lineHeightMultiplier,
            ),
            inputArea = ResolvedInputAreaStyle(
                backgroundColor = defaults.inputBackgroundColor,
                cornerDp = resolvedShapes.inputCornerDp,
            ),
            smartCard = ResolvedSmartCardStyle(
                cornerDp = resolvedShapes.cardCornerDp,
            ),
            background = ResolvedConversationBackgroundStyle(
                image = null,
                origin = ThemeBackgroundOrigin.NONE,
            ),
            showSimInfo = normalizedPrefs.showSimInfo,
            inputPlaceholder = placeholder,
            textScale = effectiveTextScale,
            customizationSuppressed = true,
        )
    }

    val colors: ConversationDetailColors = when (mode) {
        ThemeMode.LIGHT -> visuals.detail.light
        ThemeMode.DARK -> visuals.detail.dark
    }
    val background = resolveAvailableBackground(
        visuals = visuals,
        scope = ThemeBackgroundScope.DETAIL,
        mode = mode,
        isAssetAvailable = isAssetAvailable,
    ).toUiBackgroundStyle(colorScheme)

    val effectiveInputOpacity = visuals.detail.inputBackgroundOpacity.coerceIn(MIN_INPUT_OPACITY, MAX_INPUT_OPACITY)
    val resolvedInputColor = colors.inputBackgroundColor
        .resolveOr(colorScheme, defaults.inputBackgroundColor)
        .compositeOver(defaults.inputBackgroundColor)
        .copy(alpha = effectiveInputOpacity)

    val baseReceivedBubble = colors.receivedBubbleColor.resolveOr(colorScheme, defaults.bubbleColor)
    val baseSentBubble = colors.sentBubbleColor.resolveOr(colorScheme, defaults.bubbleColor)
    val effectiveBubbleOpacity = visuals.detail.bubbleOpacity.coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY)
    val effectiveCardOpacity = visuals.detail.smartCardOpacity.coerceIn(MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY)
    val effectiveMetaOpacity = visuals.detail.metaBackdropOpacity.coerceIn(MIN_META_BACKDROP_OPACITY, MAX_META_BACKDROP_OPACITY)

    return ResolvedConversationDetailStyle(
        originalMessage = ResolvedOriginalMessageStyle(
            receivedTextColor = colors.receivedTextColor.resolveOr(colorScheme, defaults.textColor),
            sentTextColor = colors.sentTextColor.resolveOr(colorScheme, defaults.textColor),
            receivedBubbleColor = baseReceivedBubble,
            sentBubbleColor = baseSentBubble,
            receivedBubbleBorderColor = colors.receivedBubbleBorderColor.resolveOrNull(colorScheme),
            sentBubbleBorderColor = colors.sentBubbleBorderColor.resolveOrNull(colorScheme),
            linkColor = colors.linkColor.resolveOrNull(colorScheme),
            metaTextColor = colors.metaTextColor.resolveOrNull(colorScheme),
            metaStyle = visuals.detail.metaStyle,
            metaBackdropOpacity = effectiveMetaOpacity,
            bubbleStyle = visuals.detail.bubbleStyle,
            bubbleOpacity = effectiveBubbleOpacity,
            bubbleDensity = visuals.detail.bubbleDensity,
            lineHeightMultiplier = resolvedTypography.lineHeightMultiplier,
        ),
        inputArea = ResolvedInputAreaStyle(
            backgroundColor = resolvedInputColor,
            backgroundOpacity = effectiveInputOpacity,
            cornerDp = resolvedShapes.inputCornerDp,
            borderEnabled = visuals.detail.inputBorderEnabled,
            sendButtonColor = colors.sendButtonColor.resolveOrNull(colorScheme),
        ),
        smartCard = ResolvedSmartCardStyle(
            style = visuals.detail.smartCardStyle,
            cornerDp = resolvedShapes.cardCornerDp,
            opacity = effectiveCardOpacity,
        ),
        background = background,
        showSimInfo = normalizedPrefs.showSimInfo,
        inputPlaceholder = placeholder,
        textScale = effectiveTextScale,
        customizationSuppressed = false,
    )
}

fun resolveConversationDetailStyle(
    configuration: ThemeConfiguration,
    mode: ThemeMode,
    colorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    defaultInputPlaceholder: String = "",
): ResolvedConversationDetailStyle {
    val module = configuration.conversationDetail
    val defaults = resolveConversationDetailDefaultColors(
        colorScheme = colorScheme,
        highTextContrastEnabled = highTextContrastEnabled,
    )
    val placeholder = module.inputPlaceholder.ifBlank { defaultInputPlaceholder }
    if (highTextContrastEnabled) {
        return ResolvedConversationDetailStyle(
            originalMessage = ResolvedOriginalMessageStyle(
                receivedTextColor = defaults.textColor,
                sentTextColor = defaults.textColor,
                receivedBubbleColor = defaults.bubbleColor,
                sentBubbleColor = defaults.bubbleColor,
            ),
            inputArea = ResolvedInputAreaStyle(backgroundColor = defaults.inputBackgroundColor),
            background = ResolvedConversationBackgroundStyle(
                image = null,
                origin = ThemeBackgroundOrigin.NONE,
            ),
            showSimInfo = module.showSimInfo,
            inputPlaceholder = placeholder,
            textScale = module.textScale,
            customizationSuppressed = true,
        )
    }

    val appearance: ConversationDetailAppearance = module.appearance(mode)
    val bgImage = module.backgroundAppearance(mode).backgroundImage
    val resolvedInputColor = appearance.inputBackgroundColor
        .resolveOr(colorScheme, defaults.inputBackgroundColor)
        .compositeOver(defaults.inputBackgroundColor)
        .copy(alpha = 1f)

    return ResolvedConversationDetailStyle(
        originalMessage = ResolvedOriginalMessageStyle(
            receivedTextColor = appearance.receivedTextColor.resolveOr(
                colorScheme,
                defaults.textColor,
            ),
            sentTextColor = appearance.sentTextColor.resolveOr(colorScheme, defaults.textColor),
            receivedBubbleColor = appearance.receivedBubbleColor.resolveOr(
                colorScheme,
                defaults.bubbleColor,
            ),
            sentBubbleColor = appearance.sentBubbleColor.resolveOr(
                colorScheme,
                defaults.bubbleColor,
            ),
        ),
        inputArea = ResolvedInputAreaStyle(backgroundColor = resolvedInputColor),
        background = ResolvedConversationBackgroundStyle(
            image = bgImage,
            origin = if (bgImage == null) ThemeBackgroundOrigin.NONE else ThemeBackgroundOrigin.PAGE,
        ),
        showSimInfo = module.showSimInfo,
        inputPlaceholder = placeholder,
        textScale = module.textScale,
        customizationSuppressed = false,
    )
}

fun contrastRatio(foreground: Color, background: Color): Float {
    val foregroundLuminance = foreground.compositeOver(background).luminance()
    val backgroundLuminance = background.luminance()
    val lighter = max(foregroundLuminance, backgroundLuminance)
    val darker = minOf(foregroundLuminance, backgroundLuminance)
    return ((lighter + 0.05f) / (darker + 0.05f))
}

fun readableLinkColor(
    preferred: Color,
    textColor: Color,
    backgroundColor: Color,
): Color {
    return if (contrastRatio(preferred, backgroundColor) < MIN_LINK_CONTRAST_RATIO) {
        textColor
    } else {
        preferred
    }
}

private fun parseCustomArgb(value: String): Color? {
    val trimmed = value.trim()
    if (!trimmed.startsWith("#") || trimmed.length != 9) {
        return null
    }
    val hex = trimmed.substring(1)
    if (hex.any { !it.isHexDigit() }) {
        return null
    }
    val argb = hex.toLongOrNull(16) ?: return null
    return Color(argb.toInt())
}

private fun Char.isHexDigit(): Boolean {
    return this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}

internal fun Color.compositeOver(background: Color): Color {
    val alpha = this.alpha
    if (alpha >= 1f) {
        return this
    }
    if (alpha <= 0f) {
        return background
    }
    val inverseAlpha = 1f - alpha
    val outAlpha = alpha + background.alpha * inverseAlpha
    if (outAlpha <= 0f) {
        return Color.Transparent
    }
    val outRed = (red * alpha + background.red * background.alpha * inverseAlpha) / outAlpha
    val outGreen = (green * alpha + background.green * background.alpha * inverseAlpha) / outAlpha
    val outBlue = (blue * alpha + background.blue * background.alpha * inverseAlpha) / outAlpha
    return Color(red = outRed, green = outGreen, blue = outBlue, alpha = outAlpha)
}
