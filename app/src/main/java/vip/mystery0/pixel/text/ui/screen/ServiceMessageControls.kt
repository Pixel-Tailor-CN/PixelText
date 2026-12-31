package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.viewmodel.ServiceDeleteState
import vip.mystery0.pixel.text.viewmodel.ServiceMessageListDeletionStateMachine
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ConversationModel
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride
import vip.mystery0.pixel.text.viewmodel.ServiceMoveEvent
import vip.mystery0.pixel.text.viewmodel.EnableState
import vip.mystery0.pixel.text.viewmodel.ServiceMessageEnableViewModel
import vip.mystery0.pixel.text.viewmodel.ServiceMessageMoveViewModel

/** 仅当前可交互页面展示撤销。离开页面只撤下提示，截止时间和提交由应用级协调器管理。 */
@Composable
internal fun ServiceDeleteFeedback(
    deletion: ServiceMessageListDeletionStateMachine,
    host: SnackbarHostState,
    undoHost: SnackbarHostState,
) {
    val owner = LocalLifecycleOwner.current
    val resources = LocalResources.current
    LaunchedEffect(owner, deletion, host, undoHost, resources) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                deletion.errors.collect { host.showSnackbar(resources.getString(R.string.service_failed)) }
            }
            deletion.deleteState.collectLatest { request ->
                if (request !is ServiceDeleteState.Undo || deletion.remainingMillis(request) == 0L) {
                    return@collectLatest
                }
                // 状态离开 Undo 时 collectLatest 自动移除提示，页面不负责计时或提交。
                val result = undoHost.showSnackbar(
                    resources.getString(R.string.conv_deleted_conversations_count, request.snapshot.threadIds.size),
                    resources.getString(R.string.conv_undo), duration = SnackbarDuration.Indefinite,
                )
                if (result == SnackbarResult.ActionPerformed) deletion.undo(request.requestId)
            }
        }
    }
}

@Composable
internal fun ServiceEnableDialog(coordinator: ServiceMessageEnableViewModel, downloadOnly: Boolean = false) {
    val current by coordinator.state.collectAsState()
    val state = current
    if (state == EnableState.Idle) return
    AlertDialog(
        onDismissRequest = coordinator::cancel,
        title = { Text(stringResource(if (downloadOnly) R.string.service_download_title else R.string.service_enable)) },
        text = {
            when (state) {
                EnableState.Idle -> Unit
                EnableState.Confirm -> Text(stringResource(R.string.service_explain))
                is EnableState.Error -> Text(state.reason, color = MaterialTheme.colorScheme.error)
                is EnableState.Busy -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.label)
                    if (state.progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (state !is EnableState.Busy) TextButton(onClick = { coordinator.enable(true) }) {
                Text(stringResource(if (state is EnableState.Error) R.string.settings_action_retry
                    else R.string.service_download_enable))
            }
        },
        dismissButton = {
            if (state !is EnableState.Busy) TextButton(onClick = coordinator::cancel) {
                Text(stringResource(R.string.settings_action_cancel))
            }
        },
    )
}

@Composable
internal fun rememberServiceMove(
    host: SnackbarHostState,
    model: ServiceMessageMoveViewModel = koinViewModel(),
): (List<ConversationModel>, ServiceMessageOverride?) -> Unit {
    val resources = LocalResources.current
    LaunchedEffect(model, host) {
        model.events.collect { event ->
            when (event) {
                ServiceMoveEvent.Failed -> host.showSnackbar(resources.getString(R.string.service_failed))
                is ServiceMoveEvent.Moved -> {
                    val text = when (event.target) {
                        ServiceMessageOverride.SERVICE -> R.string.service_moved_in
                        ServiceMessageOverride.PERSONAL -> R.string.service_moved_out
                        null -> R.string.service_reset_done
                    }
                    val result = host.showSnackbar(
                        resources.getString(text), resources.getString(R.string.conv_undo),
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) model.undo(event)
                }
            }
        }
    }
    return model::move
}

@Composable
internal fun ConversationServiceMenu(
    threadId: Long,
    host: SnackbarHostState,
    model: ServiceMessageMoveViewModel = koinViewModel(),
) {
    var open by remember(threadId) { mutableStateOf(false) }
    val current by remember(threadId) { model.observe(threadId) }.collectAsState(null)
    val row = current ?: return
    if (row.overrideAddress == null) return
    val move = rememberServiceMove(host, model)
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.conv_cd_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (row.isService) R.string.service_move_out else R.string.service_move_in)) },
                onClick = {
                    open = false
                    move(listOf(row), if (row.isService) ServiceMessageOverride.PERSONAL else ServiceMessageOverride.SERVICE)
                },
            )
            if (row.serviceOverride != null) DropdownMenuItem(
                text = { Text(stringResource(R.string.service_reset)) },
                onClick = { open = false; move(listOf(row), null) },
            )
        }
    }
}

@Composable
internal fun ServiceBadge(unread: Int) {
    if (unread <= 0) return
    val description = pluralStringResource(R.plurals.service_unread_count, unread, unread)
    Badge(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(if (unread > 99) stringResource(R.string.service_badge_limit) else unread.toString())
    }
}
