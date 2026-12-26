package vip.mystery0.pixel.text.ui.message.cards

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.domain.theme.MAX_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState

internal val LocalMessageSelectionMode = compositionLocalOf { false }

@Composable
internal fun messageSelectionBorder(isSelected: Boolean): BorderStroke? =
    if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null

@Composable
fun themeSmartCardShape(): Shape {
    val cornerDp = LocalResolvedThemeRenderState.current?.shapes?.cardCornerDp ?: 16.dp
    return RoundedCornerShape(cornerDp)
}

@Composable
fun themeSmartCardBorder(
    isSelected: Boolean,
    defaultBorderColor: Color = MaterialTheme.colorScheme.outlineVariant,
): BorderStroke {
    messageSelectionBorder(isSelected)?.let { return it }
    val style = LocalResolvedThemeRenderState.current?.detailStyle?.smartCard?.style
        ?: ThemeSmartCardStyle.TINTED
    return when (style) {
        ThemeSmartCardStyle.TINTED -> BorderStroke(1.dp, defaultBorderColor)
        ThemeSmartCardStyle.CLEAN_SURFACE -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ThemeSmartCardStyle.OUTLINED -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    }
}

@Composable
fun smartCardContainerColor(
    accentColor: Color,
    accentAlpha: Float = SMART_CARD_CONTAINER_ACCENT_ALPHA,
): Color {
    val smartCard = LocalResolvedThemeRenderState.current?.detailStyle?.smartCard
    val style = smartCard?.style ?: ThemeSmartCardStyle.TINTED
    val opacity = (smartCard?.opacity ?: 1f).coerceIn(MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY)
    val base = when (style) {
        ThemeSmartCardStyle.TINTED -> accentColor
            .copy(alpha = accentAlpha)
            .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
        ThemeSmartCardStyle.CLEAN_SURFACE -> MaterialTheme.colorScheme.surfaceContainerLow
        ThemeSmartCardStyle.OUTLINED -> MaterialTheme.colorScheme.surface
    }
    return base.copy(alpha = opacity)
}

@Composable
fun CardHeader(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    titleColor: Color = LocalContentColor.current,
    dividerColor: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = iconBg,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = titleColor
        )
    }
    HorizontalDivider(color = dividerColor)
}

@Composable
fun DashedDivider(
    color: Color,
    modifier: Modifier = Modifier,
    thickness: Float = 2f,
    dashLength: Float = 10f,
    gapLength: Float = 10f,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = color,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = thickness,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength, gapLength), 0f)
                )
            }
    )
}

@Composable
fun InfoMapList(
    details: Map<String, String>,
    highlightKey: String? = null,
    highlightColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    labelColor: Color = LocalContentColor.current.copy(alpha = 0.72f),
    valueColor: Color = LocalContentColor.current,
) {
    if (details.isEmpty()) return

    val smartCardOpacity = (LocalResolvedThemeRenderState.current?.detailStyle?.smartCard?.opacity ?: 1f)
        .coerceIn(MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY)
    val effectiveContainerColor = if (containerColor.alpha >= 0.99f) {
        containerColor.copy(alpha = (smartCardOpacity * 0.45f).coerceIn(0.20f, 0.45f))
    } else {
        containerColor.copy(alpha = (containerColor.alpha * smartCardOpacity).coerceIn(0.05f, 1f))
    }
    val innerCorner = ((LocalResolvedThemeRenderState.current?.shapes?.cardCornerDp ?: 16.dp) * 0.75f).coerceIn(4.dp, 20.dp)
    Surface(
        shape = RoundedCornerShape(innerCorner),
        color = effectiveContainerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            details.entries.forEachIndexed { index, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = entry.key,
                        modifier = Modifier.weight(0.8f, fill = false),
                        style = MaterialTheme.typography.bodyMedium,
                        color = labelColor
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = entry.value,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMediumEmphasized,
                        color = if (entry.key == highlightKey) highlightColor else valueColor
                    )
                }
                if (index < details.size - 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

private const val SMART_CARD_CONTAINER_ACCENT_ALPHA = 0.08f
