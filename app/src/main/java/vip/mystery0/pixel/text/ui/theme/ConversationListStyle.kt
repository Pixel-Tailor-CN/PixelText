package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.normalizeConversationListRowOpacity

private const val SWIPE_ACTIVE_THRESHOLD_PX = 1f

/**
 * 会话列表系列（首页、归档、垃圾短信）与预览共用的已解析行样式及背景契约。
 * 无背景图时行底色强制保持不透明；多选态与拖拽前景行也提供实色保障。
 */
@Immutable
data class ResolvedConversationListStyle(
    val rowBackgroundColor: Color,
    val opaqueRowBackgroundColor: Color,
    val rowBackgroundOpacity: Float,
    val selectedRowBackgroundColor: Color,
    val selectedRowContentColor: Color,
    val senderColor: Color,
    val unreadSummaryColor: Color,
    val readSummaryColor: Color,
    val unreadTimestampColor: Color,
    val readTimestampColor: Color,
    val unreadIndicatorColor: Color,
    val background: ResolvedConversationBackgroundStyle,
    val hasBackgroundImage: Boolean,
    val customizationSuppressed: Boolean,
)

/**
 * 列表行滑动操作层与前景行颜色状态。
 * 静止时（偏移 < 1px）底栏完全透明不遮壁纸；滑动中仅在露出宽度内绘制操作容器色，且前景行临时以不透明实色打底防透字。
 */
@Immutable
data class ConversationSwipeLayerSpec(
    val isSwiping: Boolean,
    val drawBackground: Boolean,
    val exposedWidthPx: Float,
    val containerColor: Color,
    val contentColor: Color,
    val foregroundRowColor: Color,
)

fun resolveConversationListStyle(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    colorScheme: ColorScheme,
    highTextContrastEnabled: Boolean,
    isAssetAvailable: (ThemeImageReference) -> Boolean = { true },
): ResolvedConversationListStyle {
    val selectedRowBackgroundColor = colorScheme.secondaryContainer
        .compositeOver(colorScheme.surface)
        .copy(alpha = 1f)
    val selectedRowContentColor = colorScheme.onSecondaryContainer

    if (highTextContrastEnabled) {
        val surface = colorScheme.surface.copy(alpha = 1f)
        return ResolvedConversationListStyle(
            rowBackgroundColor = surface,
            opaqueRowBackgroundColor = surface,
            rowBackgroundOpacity = 1f,
            selectedRowBackgroundColor = selectedRowBackgroundColor,
            selectedRowContentColor = selectedRowContentColor,
            senderColor = colorScheme.onSurface,
            unreadSummaryColor = colorScheme.onSurface,
            readSummaryColor = colorScheme.onSurface,
            unreadTimestampColor = colorScheme.primary,
            readTimestampColor = colorScheme.onSurface,
            unreadIndicatorColor = colorScheme.error,
            background = ResolvedConversationBackgroundStyle(
                image = null,
                origin = ThemeBackgroundOrigin.NONE,
            ),
            hasBackgroundImage = false,
            customizationSuppressed = true,
        )
    }

    val appearance = when (mode) {
        ThemeMode.LIGHT -> visuals.list.light
        ThemeMode.DARK -> visuals.list.dark
    }
    val resolvedBg = resolveAvailableBackground(
        visuals = visuals,
        scope = ThemeBackgroundScope.LIST,
        mode = mode,
        isAssetAvailable = isAssetAvailable,
    )
    val hasBackgroundImage = resolvedBg.image != null
    val baseRowColor = appearance.rowBackgroundColor.resolveOr(colorScheme, colorScheme.surface)
    val opaqueRowColor = baseRowColor.compositeOver(colorScheme.surface).copy(alpha = 1f)
    val effectiveOpacity = if (hasBackgroundImage) {
        normalizeConversationListRowOpacity(appearance.rowBackgroundOpacity)
    } else {
        1f
    }
    val effectiveRowColor = if (hasBackgroundImage) {
        opaqueRowColor.copy(alpha = effectiveOpacity)
    } else {
        opaqueRowColor
    }

    return ResolvedConversationListStyle(
        rowBackgroundColor = effectiveRowColor,
        opaqueRowBackgroundColor = opaqueRowColor,
        rowBackgroundOpacity = effectiveOpacity,
        selectedRowBackgroundColor = selectedRowBackgroundColor,
        selectedRowContentColor = selectedRowContentColor,
        senderColor = appearance.senderColor.resolveOr(colorScheme, colorScheme.onSurface),
        unreadSummaryColor = appearance.summaryColor.resolveOr(colorScheme, colorScheme.onSurface),
        readSummaryColor = appearance.summaryColor.resolveOr(
            colorScheme,
            colorScheme.onSurfaceVariant,
        ),
        unreadTimestampColor = appearance.timestampColor.resolveOr(colorScheme, colorScheme.primary),
        readTimestampColor = appearance.timestampColor.resolveOr(
            colorScheme,
            colorScheme.onSurfaceVariant,
        ),
        unreadIndicatorColor = appearance.unreadIndicatorColor.resolveOr(
            colorScheme,
            colorScheme.error,
        ),
        background = ResolvedConversationBackgroundStyle(
            image = resolvedBg.image,
            origin = resolvedBg.origin,
        ),
        hasBackgroundImage = hasBackgroundImage,
        customizationSuppressed = false,
    )
}

fun resolveConversationSwipeLayerSpec(
    swipeOffsetPx: Float,
    action: ConversationSwipeAction,
    colorScheme: ColorScheme,
    listStyle: ResolvedConversationListStyle,
    rampStartPx: Float,
    rampEndPx: Float,
): ConversationSwipeLayerSpec {
    val distancePx = abs(swipeOffsetPx)
    if (distancePx < SWIPE_ACTIVE_THRESHOLD_PX || action == ConversationSwipeAction.NONE) {
        return ConversationSwipeLayerSpec(
            isSwiping = false,
            drawBackground = false,
            exposedWidthPx = 0f,
            containerColor = Color.Transparent,
            contentColor = Color.Transparent,
            foregroundRowColor = listStyle.rowBackgroundColor,
        )
    }
    val alpha = if (rampEndPx <= rampStartPx) {
        1f
    } else {
        ((distancePx - rampStartPx) / (rampEndPx - rampStartPx)).coerceIn(0f, 1f)
    }
    val baseContainer = when (action) {
        ConversationSwipeAction.ARCHIVE -> colorScheme.primaryContainer
        ConversationSwipeAction.DELETE -> colorScheme.errorContainer
        ConversationSwipeAction.TOGGLE_READ -> colorScheme.secondaryContainer
        ConversationSwipeAction.NONE -> Color.Transparent
    }
    val baseContent = when (action) {
        ConversationSwipeAction.ARCHIVE -> colorScheme.onPrimaryContainer
        ConversationSwipeAction.DELETE -> colorScheme.onErrorContainer
        ConversationSwipeAction.TOGGLE_READ -> colorScheme.onSecondaryContainer
        ConversationSwipeAction.NONE -> Color.Transparent
    }
    return ConversationSwipeLayerSpec(
        isSwiping = true,
        drawBackground = true,
        exposedWidthPx = distancePx,
        containerColor = baseContainer.copy(alpha = alpha),
        contentColor = baseContent.copy(alpha = alpha),
        foregroundRowColor = listStyle.opaqueRowBackgroundColor,
    )
}
