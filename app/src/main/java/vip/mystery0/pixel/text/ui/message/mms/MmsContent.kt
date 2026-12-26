package vip.mystery0.pixel.text.ui.message.mms

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.mms.*
import vip.mystery0.pixel.text.ui.message.SelectableMessageContent
import vip.mystery0.pixel.text.ui.message.cards.MmsDownloadCard
import vip.mystery0.pixel.text.ui.message.cards.messageSelectionBorder

/** 会话和独立详情共用正文选择；控制文件和 alternative 未选项仅进入原件区。 */
@Composable
fun MmsContent(
    model: MmsContentModel,
    isSelected: Boolean,
    interactionEnabled: Boolean,
    onOpenPart: (MmsPartKey) -> Unit,
    selectionMode: Boolean = false,
    onMessageClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    detailMode: Boolean = false,
    allowTextSelection: Boolean = false,
) {
    val linkGesture = remember { MmsLinkGestureState() }
    val displayContent = remember(model) { model.toDisplayContent() }
    val controller: MmsPlaybackController = koinInject()
    val click by rememberUpdatedState(onMessageClick)
    val longClick by rememberUpdatedState(onLongClick)
    val color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val textColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val selectMmsLabel = stringResource(R.string.msg_mms_select_cd)
    val toggleSelectLabel = stringResource(R.string.msg_mms_toggle_select_cd)
    Surface(color = if (detailMode) MaterialTheme.colorScheme.surface else color,
        contentColor = if (detailMode) MaterialTheme.colorScheme.onSurface else textColor,
        border = messageSelectionBorder(isSelected && !detailMode),
        shape = if (detailMode) androidx.compose.ui.graphics.RectangleShape else MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().semantics {
            selected = isSelected
            if (interactionEnabled && !allowTextSelection && longClick != null) onLongClick(selectMmsLabel) { longClick?.invoke(); true }
            if (interactionEnabled && selectionMode && click != null) onClick(toggleSelectLabel) { click?.invoke(); true }
        }.pointerInput(selectionMode, allowTextSelection, interactionEnabled) {
            // 初始阶段观察长按，达到阈值才消费；单选自由划选时放行手势给 SelectionContainer。
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var moved = false
                var consumedByChildOnUp = false
                val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var released = false
                    while (!released) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if ((selectionMode && !allowTextSelection) || !interactionEnabled) {
                            event.changes.forEach { it.consume() }
                        }
                        released = !change.pressed
                        if (released && allowTextSelection && interactionEnabled && !moved) {
                            consumedByChildOnUp = awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }
                        }
                    }
                    true
                }
                if (up == null && !moved && !linkGesture.active && interactionEnabled && !allowTextSelection && longClick != null) {
                    longClick?.invoke()
                    do { val event = awaitPointerEvent(PointerEventPass.Initial); event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } else if (up == true && !moved && selectionMode && interactionEnabled) {
                    if (!allowTextSelection || !consumedByChildOnUp) click?.invoke()
                }
            }
        }) {
        CompositionLocalProvider(LocalMmsLinkGesture provides linkGesture) {
            SelectableMessageContent(enabled = allowTextSelection, isSelected = isSelected, selectionMode = selectionMode) {
                Column(Modifier.padding(if (detailMode) 0.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (model.pendingDownload) DisableSelection {
                        MmsDownloadCard(model.key.sourceId, interactionEnabled = interactionEnabled && !selectionMode, isSelected = isSelected)
                    }
                    if (model.issues.isNotEmpty()) DisableSelection {
                        Text(stringResource(R.string.msg_mms_partial_unavailable), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!model.preparing && displayContent.attachmentPages.isNotEmpty()) {
                        DisableSelection {
                            MmsPresentation(model, interactionEnabled && !selectionMode, onOpenPart, controller,
                                isSelected = isSelected, pages = displayContent.attachmentPages)
                        }
                    }
                    model.subject?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    if (model.preparing) DisableSelection { Text(model.summary) }
                    else {
                        displayContent.bodyParts.forEach {
                            MmsContentPart(it, model.parts, isSelected, interactionEnabled && !selectionMode, onOpenPart)
                        }
                        if (model.parts.isEmpty() && model.subject.isNullOrBlank() && !model.pendingDownload) {
                            DisableSelection { Text(stringResource(R.string.msg_mms_no_readable_content)) }
                        }
                    }
                    if (detailMode && model.parts.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text(stringResource(R.string.msg_mms_attachments_count, model.parts.size), style = MaterialTheme.typography.titleSmall)
                        model.parts.forEach { part ->
                            MmsFileCard(part, isSelected = isSelected, interactionEnabled = interactionEnabled && !selectionMode, onOpenPart = onOpenPart)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MmsContentPart(part: MmsPartContent, parts: List<MmsPartContent>, selected: Boolean,
    enabled: Boolean, onOpen: (MmsPartKey) -> Unit) {
    when (part.kind) {
        MmsContentKind.TEXT -> {
            if (part.text != null) Text(part.text) else DisableSelection {
                MmsFileCard(part, isSelected = selected, interactionEnabled = enabled, onOpenPart = onOpen)
            }
        }
        MmsContentKind.IMAGE -> DisableSelection { MmsImageContent(part, onOpen = { onOpen(part.key) }, interactionEnabled = enabled) }
        MmsContentKind.AUDIO, MmsContentKind.VIDEO -> DisableSelection { MmsMediaCard(part, onOpen, isSelected = selected, interactionEnabled = enabled) }
        MmsContentKind.HTML -> DisableSelection { MmsHtmlCard(part, isSelected = selected, interactionEnabled = enabled, onOpenPart = onOpen) }
        MmsContentKind.CONTACT -> MmsContactCard(part, parts = parts, isSelected = selected, interactionEnabled = enabled)
        MmsContentKind.CALENDAR -> DisableSelection { MmsCalendarCard(part, isSelected = selected, interactionEnabled = enabled) }
        else -> DisableSelection { MmsFileCard(part, isSelected = selected, interactionEnabled = enabled, onOpenPart = onOpen) }
    }
}
