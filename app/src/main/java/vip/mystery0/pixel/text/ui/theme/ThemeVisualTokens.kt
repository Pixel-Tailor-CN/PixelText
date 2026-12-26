package vip.mystery0.pixel.text.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.ThemeAvatarShape
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeChrome
import vip.mystery0.pixel.text.domain.theme.ThemeFabColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeFabShape
import vip.mystery0.pixel.text.domain.theme.ThemeShapes
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.ThemeTypography
import vip.mystery0.pixel.text.domain.theme.normalized

@Immutable
data class ResolvedThemeShapes(
    val bubbleCornerDp: Dp = DEFAULT_BUBBLE_CORNER_DP.dp,
    val bubbleTailStyle: ThemeBubbleTailStyle = ThemeBubbleTailStyle.CORNER_TAIL,
    val bubbleTailCornerDp: Dp = DEFAULT_BUBBLE_TAIL_CORNER_DP.dp,
    val cardCornerDp: Dp = DEFAULT_CARD_CORNER_DP.dp,
    val inputCornerDp: Dp = DEFAULT_INPUT_CORNER_DP.dp,
    val containerCornerDp: Dp = DEFAULT_CONTAINER_CORNER_DP.dp,
    val buttonCornerDp: Dp = DEFAULT_BUTTON_CORNER_DP.dp,
    val avatarShape: ThemeAvatarShape = ThemeAvatarShape.CIRCLE,
) {
    fun bubbleShape(isReceived: Boolean): Shape = when (bubbleTailStyle) {
        ThemeBubbleTailStyle.SYMMETRIC -> RoundedCornerShape(bubbleCornerDp)
        ThemeBubbleTailStyle.SHARP -> RoundedCornerShape(
            topStart = 6.dp,
            topEnd = 6.dp,
            bottomEnd = if (isReceived) 6.dp else 2.dp,
            bottomStart = if (isReceived) 2.dp else 6.dp,
        )
        ThemeBubbleTailStyle.CORNER_TAIL -> {
            val tail = bubbleTailCornerDp.coerceAtMost(bubbleCornerDp)
            if (isReceived) {
                RoundedCornerShape(
                    topStart = bubbleCornerDp,
                    topEnd = bubbleCornerDp,
                    bottomEnd = bubbleCornerDp,
                    bottomStart = tail,
                )
            } else {
                RoundedCornerShape(
                    topStart = bubbleCornerDp,
                    topEnd = bubbleCornerDp,
                    bottomEnd = tail,
                    bottomStart = bubbleCornerDp,
                )
            }
        }
        ThemeBubbleTailStyle.SPEECH_TAIL -> speechTailBubbleShape(
            cornerRadiusDp = bubbleCornerDp,
            isReceived = isReceived,
        )
    }

    fun avatarComposeShape(): Shape = when (avatarShape) {
        ThemeAvatarShape.CIRCLE -> CircleShape
        ThemeAvatarShape.ROUNDED_SQUARE -> RoundedCornerShape(percent = 28)
        ThemeAvatarShape.SOFT_SQUARE -> RoundedCornerShape(percent = 38)
    }

    fun cardShape(): Shape = RoundedCornerShape(cardCornerDp)

    fun inputShape(): Shape = RoundedCornerShape(inputCornerDp)

    fun toMaterialShapes(): Shapes {
        val btn = buttonCornerDp
        val container = containerCornerDp
        val small = (btn * 0.55f).coerceIn(4.dp, 20.dp)
        val medium = (container * 0.75f).coerceIn(6.dp, 24.dp)
        val large = container.coerceIn(8.dp, 28.dp)
        val extraLarge = (container * 1.25f).coerceIn(12.dp, 32.dp)
        return Shapes(
            extraSmall = RoundedCornerShape((small * 0.5f).coerceAtLeast(2.dp)),
            small = RoundedCornerShape(small),
            medium = RoundedCornerShape(medium),
            large = RoundedCornerShape(large),
            extraLarge = RoundedCornerShape(extraLarge),
        )
    }
}

@Immutable
data class ResolvedThemeTypography(
    val fontScale: Float = DEFAULT_THEME_FONT_SCALE,
    val lineHeightMultiplier: Float = DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
) {
    fun isDefault(): Boolean = fontScale == 1f && lineHeightMultiplier == 1f

    fun applyTo(base: Typography): Typography {
        if (isDefault()) return base
        fun TextStyle.scaled(): TextStyle = copy(
            fontSize = fontSize.scaledSafe(fontScale),
            lineHeight = lineHeight.scaledSafe(fontScale * lineHeightMultiplier),
        )
        return base.copy(
            displayLarge = base.displayLarge.scaled(),
            displayMedium = base.displayMedium.scaled(),
            displaySmall = base.displaySmall.scaled(),
            headlineLarge = base.headlineLarge.scaled(),
            headlineMedium = base.headlineMedium.scaled(),
            headlineSmall = base.headlineSmall.scaled(),
            titleLarge = base.titleLarge.scaled(),
            titleMedium = base.titleMedium.scaled(),
            titleSmall = base.titleSmall.scaled(),
            bodyLarge = base.bodyLarge.scaled(),
            bodyMedium = base.bodyMedium.scaled(),
            bodySmall = base.bodySmall.scaled(),
            labelLarge = base.labelLarge.scaled(),
            labelMedium = base.labelMedium.scaled(),
            labelSmall = base.labelSmall.scaled(),
        )
    }
}

@Immutable
data class ResolvedThemeChrome(
    val fabShape: ThemeFabShape = ThemeFabShape.ROUNDED,
    val fabColorRole: ThemeFabColorRole = ThemeFabColorRole.TERTIARY_CONTAINER,
    val surfaceBlend: ThemeSurfaceBlend = ThemeSurfaceBlend.STANDARD,
) {
    fun fabComposeShape(defaultCorner: Dp = 16.dp): Shape = when (fabShape) {
        ThemeFabShape.ROUNDED -> RoundedCornerShape(defaultCorner.coerceIn(8.dp, 20.dp))
        ThemeFabShape.PILL -> RoundedCornerShape(percent = 50)
        ThemeFabShape.CIRCLE -> CircleShape
    }

    fun fabColors(scheme: ColorScheme): Pair<Color, Color> = when (fabColorRole) {
        ThemeFabColorRole.TERTIARY_CONTAINER -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        ThemeFabColorRole.PRIMARY_CONTAINER -> scheme.primaryContainer to scheme.onPrimaryContainer
        ThemeFabColorRole.PRIMARY -> scheme.primary to scheme.onPrimary
        ThemeFabColorRole.SECONDARY_CONTAINER -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
}

fun resolveThemeShapes(shapes: ThemeShapes): ResolvedThemeShapes {
    val clean = shapes.normalized()
    return ResolvedThemeShapes(
        bubbleCornerDp = clean.bubbleCornerDp.dp,
        bubbleTailStyle = clean.bubbleTailStyle,
        bubbleTailCornerDp = clean.bubbleTailCornerDp.dp,
        cardCornerDp = clean.cardCornerDp.dp,
        inputCornerDp = clean.inputCornerDp.dp,
        containerCornerDp = clean.containerCornerDp.dp,
        buttonCornerDp = clean.buttonCornerDp.dp,
        avatarShape = clean.avatarShape,
    )
}

fun resolveThemeTypography(typography: ThemeTypography): ResolvedThemeTypography {
    val clean = typography.normalized()
    return ResolvedThemeTypography(
        fontScale = clean.fontScale,
        lineHeightMultiplier = clean.lineHeightMultiplier,
    )
}

fun resolveThemeChrome(chrome: ThemeChrome): ResolvedThemeChrome = ResolvedThemeChrome(
    fabShape = chrome.fabShape,
    fabColorRole = chrome.fabColorRole,
    surfaceBlend = chrome.surfaceBlend,
)

private fun TextUnit.scaledSafe(factor: Float): TextUnit {
    if (!isSpecified || factor == 1f) return this
    return (value * factor).coerceAtLeast(1f).sp
}

/**
 * 带小尖尾的气泡形状：主体圆角由 [cornerRadiusDp] 控制，底部靠外侧延展出柔和气泡尖尾。
 */
fun speechTailBubbleShape(
    cornerRadiusDp: Dp,
    isReceived: Boolean,
): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.isEmpty()) return Outline.Rectangle(Rect.Zero)
        val w = size.width
        val h = size.height
        val tailWidth = with(density) { 7.dp.toPx() }.coerceAtMost(w * 0.16f)
        val tailHeight = with(density) { 9.dp.toPx() }.coerceAtMost(h * 0.35f)
        val radius = with(density) { cornerRadiusDp.toPx() }
            .coerceIn(0f, minOf(w - tailWidth, h) / 2f)
        val tailOnLeft = isReceived == (layoutDirection == LayoutDirection.Ltr)
        val left = if (tailOnLeft) tailWidth else 0f
        val right = if (tailOnLeft) w else w - tailWidth

        // 主体和尖尾共用一条闭合轮廓，避免重叠路径在小圆角处留下缝隙。
        val path = Path().apply {
            moveTo(left + radius, 0f)
            lineTo(right - radius, 0f)
            quadraticTo(right, 0f, right, radius)
            if (tailOnLeft) {
                lineTo(right, h - radius)
                quadraticTo(right, h, right - radius, h)
                lineTo(0f, h)
                quadraticTo(left, h, left, h - tailHeight)
            } else {
                lineTo(right, h - tailHeight)
                quadraticTo(right, h, w, h)
                lineTo(left + radius, h)
                quadraticTo(left, h, left, h - radius)
            }
            lineTo(left, radius)
            quadraticTo(left, 0f, left + radius, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}
