package vip.mystery0.pixel.text.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.settings.MAX_VISIBLE_NOTIFICATION_ACTIONS
import vip.mystery0.pixel.text.domain.settings.NOTIFICATION_CODE_PLACEHOLDER
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionConfig
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionType
import vip.mystery0.pixel.text.domain.settings.defaultLabelTemplate
import vip.mystery0.pixel.text.domain.settings.renderLabel
import vip.mystery0.pixel.text.domain.settings.validationError
import vip.mystery0.pixel.text.viewmodel.SettingsViewModel

@Composable
fun NotificationActionSettingsScreen(
    viewModel: SettingsViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val savedConfigs = settings.notificationQuickActionConfigs
    var draftActions by remember {
        mutableStateOf(savedConfigs.toDrafts())
    }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val currentConfigs = remember(draftActions) { draftActions.toConfigs() }
    val validationErrors = remember(draftActions) {
        draftActions.associate { draft ->
            val config = NotificationQuickActionConfig(
                type = draft.type,
                labelTemplate = draft.labelTemplate.trim(),
                order = draftActions.indexOfFirst { it.type == draft.type }.coerceAtLeast(0),
                enabled = draft.enabled,
            )
            draft.type to config.validationError()
        }
    }
    val hasChanges = currentConfigs != savedConfigs
    val canSave = hasChanges && validationErrors.values.all { it == null }

    fun saveAndExit() {
        if (!canSave) return
        viewModel.setNotificationQuickActionConfigs(currentConfigs)
        onNavigateBack()
    }

    fun requestNavigateBack() {
        if (hasChanges) {
            showDiscardDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(enabled = hasChanges, onBack = ::requestNavigateBack)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = ::requestNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.settings_action_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.settings_notification_actions_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    TextButton(
                        onClick = ::saveAndExit,
                        enabled = canSave
                    ) {
                        Text(stringResource(R.string.settings_action_save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "preview_card") {
                NotificationPreviewCard(actions = currentConfigs)
            }
            item(key = "editor_title") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.settings_notif_action_order_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            item(key = "editor_list") {
                ReorderableNotificationActionList(
                    validationErrors = validationErrors,
                    currentActions = { draftActions },
                    onActionsChange = { draftActions = it },
                    onEnabledChange = { type, enabled ->
                        draftActions = draftActions.map { action ->
                            if (action.type == type) {
                                action.copy(enabled = enabled)
                            } else {
                                action
                            }
                        }
                    },
                    onLabelChange = { type, label ->
                        draftActions = draftActions.map { action ->
                            if (action.type == type) {
                                action.copy(labelTemplate = label)
                            } else {
                                action
                            }
                        }
                    }
                )
            }
            item(key = "navigation_bar_spacer") {
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.settings_notif_action_discard_title)) },
            text = {
                Text(
                    stringResource(
                        if (validationErrors.values.all { it == null }) {
                            R.string.settings_notif_action_discard_unsaved
                        } else {
                            R.string.settings_notif_action_discard_errors
                        },
                    ),
                )
            },
            confirmButton = {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onNavigateBack()
                        }
                    ) {
                        Text(stringResource(R.string.settings_notif_action_discard_btn))
                    }
                    TextButton(onClick = { showDiscardDialog = false }) {
                        Text(stringResource(R.string.settings_customization_keep_editing))
                    }
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            saveAndExit()
                        },
                        enabled = canSave
                    ) {
                        Text(stringResource(R.string.settings_action_save))
                    }
                }
            }
        )
    }
}

@Composable
private fun NotificationPreviewCard(actions: List<NotificationQuickActionConfig>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_notif_action_preview_title),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_notif_action_preview_sender),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_notif_action_preview_time),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_notif_action_preview_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val enabledActions = actions.filter { it.enabled }
            val visibleActions = enabledActions.take(MAX_VISIBLE_NOTIFICATION_ACTIONS)
            if (visibleActions.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_notif_action_preview_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleActions.forEach { action ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Text(
                                text = action.renderLabel("123456"),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
            if (enabledActions.size > MAX_VISIBLE_NOTIFICATION_ACTIONS) {
                Text(
                    text = stringResource(
                        R.string.settings_notif_action_limit_hint,
                        MAX_VISIBLE_NOTIFICATION_ACTIONS,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReorderableNotificationActionList(
    validationErrors: Map<NotificationQuickActionType, String?>,
    currentActions: () -> List<NotificationActionDraft>,
    onActionsChange: (List<NotificationActionDraft>) -> Unit,
    onEnabledChange: (NotificationQuickActionType, Boolean) -> Unit,
    onLabelChange: (NotificationQuickActionType, String) -> Unit,
) {
    val actions = currentActions()
    val latestActions by rememberUpdatedState(currentActions)
    val latestOnActionsChange by rememberUpdatedState(onActionsChange)
    var dragState by remember { mutableStateOf<DragState?>(null) }
    val itemBounds = remember { mutableStateMapOf<NotificationQuickActionType, ItemBounds>() }

    val moveUp = stringResource(R.string.settings_notif_action_move_up)
    val moveDown = stringResource(R.string.settings_notif_action_move_down)
    val spacing = 12.dp
    val spacingPx = with(LocalDensity.current) { spacing.roundToPx().toFloat() }

    fun moveAction(from: Int, to: Int): Boolean {
        val current = latestActions()
        if (from !in current.indices || to !in current.indices || from == to) return false
        val reordered = current.toMutableList().apply { move(from, to) }
        // 布局回调要到下一帧才到达，先按各卡片实际高度推算受影响区间的新位置。
        val first = minOf(from, to)
        val last = maxOf(from, to)
        itemBounds[current[first].type]?.top?.let { initialTop ->
            var top = initialTop
            for (index in first..last) {
                val type = reordered[index].type
                val bounds = itemBounds[type] ?: break
                itemBounds[type] = bounds.copy(top = top)
                top += bounds.height + spacingPx
            }
        }
        latestOnActionsChange(reordered)
        return true
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        actions.forEachIndexed { index, action ->
            key(action.type) {
                val currentDragState = dragState
                val isDragging = currentDragState?.type == action.type
                val currentBounds = itemBounds[action.type]
                val translationY = if (isDragging && currentBounds != null) {
                    currentDragState.draggedCenterY - currentBounds.centerY
                } else {
                    0f
                }
                NotificationActionEditorCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            itemBounds[action.type] = ItemBounds(
                                top = coordinates.positionInParent().y,
                                height = coordinates.size.height.toFloat()
                            )
                        }
                        .graphicsLayer {
                            this.translationY = translationY
                        }
                        .zIndex(if (isDragging) 1f else 0f),
                    type = action.type,
                    enabled = action.enabled,
                    labelTemplate = action.labelTemplate,
                    error = validationErrors[action.type],
                    onEnabledChange = { onEnabledChange(action.type, it) },
                    onLabelChange = { onLabelChange(action.type, it) },
                    dragHandleModifier = Modifier.semantics(mergeDescendants = true) {
                        customActions = buildList {
                            if (index > 0) {
                                add(CustomAccessibilityAction(moveUp) { moveAction(index, index - 1) })
                            }
                            if (index < actions.lastIndex) {
                                add(CustomAccessibilityAction(moveDown) { moveAction(index, index + 1) })
                            }
                        }
                    }.pointerInput(action.type, spacingPx) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                val bounds = itemBounds[action.type]
                                if (bounds != null) {
                                    dragState = DragState(
                                        type = action.type,
                                        draggedCenterY = bounds.centerY
                                    )
                                }
                            },
                            onDragCancel = {
                                dragState = null
                            },
                            onDragEnd = {
                                dragState = null
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val state = dragState ?: return@detectDragGesturesAfterLongPress
                                val actionsNow = latestActions()
                                val currentIndex =
                                    actionsNow.indexOfFirst { item -> item.type == state.type }
                                if (currentIndex < 0) return@detectDragGesturesAfterLongPress
                                val newDraggedCenter = state.draggedCenterY + dragAmount.y
                                var targetIndex = currentIndex

                                while (targetIndex > 0) {
                                    val previousType = actionsNow[targetIndex - 1].type
                                    val previousBounds = itemBounds[previousType] ?: break
                                    if (newDraggedCenter < previousBounds.centerY) {
                                        targetIndex -= 1
                                    } else {
                                        break
                                    }
                                }
                                while (targetIndex < actionsNow.lastIndex) {
                                    val nextType = actionsNow[targetIndex + 1].type
                                    val nextBounds = itemBounds[nextType] ?: break
                                    if (newDraggedCenter > nextBounds.centerY) {
                                        targetIndex += 1
                                    } else {
                                        break
                                    }
                                }

                                if (targetIndex != currentIndex) moveAction(currentIndex, targetIndex)
                                dragState = state.copy(draggedCenterY = newDraggedCenter)
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun NotificationActionEditorCard(
    modifier: Modifier,
    type: NotificationQuickActionType,
    enabled: Boolean,
    labelTemplate: String,
    error: String?,
    onEnabledChange: (Boolean) -> Unit,
    onLabelChange: (String) -> Unit,
    dragHandleModifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = type.settingTitle(),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (type == NotificationQuickActionType.DELETE && enabled) {
                        Text(
                            text = stringResource(R.string.settings_notif_action_delete_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                )
                Box(
                    modifier = dragHandleModifier
                        .size(48.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.settings_notif_action_drag_cd, type.settingTitle()),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = labelTemplate,
                onValueChange = onLabelChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                singleLine = true,
                isError = error != null,
                label = { Text(stringResource(R.string.settings_notif_action_label)) },
                supportingText = {
                    Text(
                        text = error
                            ?: if (type == NotificationQuickActionType.COPY_CODE) {
                                stringResource(R.string.settings_notif_action_copy_hint, NOTIFICATION_CODE_PLACEHOLDER)
                            } else {
                                stringResource(R.string.settings_notif_action_length_hint)
                            }
                    )
                }
            )
        }
    }
}

private fun List<NotificationActionDraft>.toConfigs(): List<NotificationQuickActionConfig> {
    return mapIndexed { index, draft ->
        NotificationQuickActionConfig(
            type = draft.type,
            labelTemplate = draft.labelTemplate.trim(),
            order = index,
            enabled = draft.enabled,
        )
    }
}

private fun List<NotificationQuickActionConfig>.toDrafts(): List<NotificationActionDraft> {
    return map { config ->
        NotificationActionDraft(
            type = config.type,
            labelTemplate = config.labelTemplate.ifBlank { config.type.defaultLabelTemplate() },
            enabled = config.enabled,
        )
    }
}

private fun MutableList<NotificationActionDraft>.move(fromIndex: Int, toIndex: Int) {
    if (fromIndex == toIndex) return
    val item = removeAt(fromIndex)
    add(toIndex, item)
}

private data class NotificationActionDraft(
    val type: NotificationQuickActionType,
    val labelTemplate: String,
    val enabled: Boolean,
)

private data class DragState(
    val type: NotificationQuickActionType,
    val draggedCenterY: Float,
)

private data class ItemBounds(
    val top: Float,
    val height: Float,
) {
    val centerY: Float
        get() = top + height / 2f
}
