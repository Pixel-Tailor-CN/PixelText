package vip.mystery0.pixel.text.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.ui.component.AppErrorState
import vip.mystery0.pixel.text.ui.component.ExpressivePullToRefreshBox
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemedBackdropOverlay
import vip.mystery0.pixel.text.ui.theme.rememberResolvedListRenderState
import vip.mystery0.pixel.text.viewmodel.ConversationListUiState
import vip.mystery0.pixel.text.viewmodel.MarkAllReadResultEvent
import vip.mystery0.pixel.text.viewmodel.ServiceDeleteState
import vip.mystery0.pixel.text.viewmodel.ServiceMessageEnableViewModel
import vip.mystery0.pixel.text.viewmodel.ServiceMessageListViewModel

@Composable
fun ServiceMessageListScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (Long, String) -> Unit,
    model: ServiceMessageListViewModel = koinViewModel(),
    coordinator: ServiceMessageEnableViewModel = koinViewModel(),
) {
    val settings by model.settings.collectAsState()
    val state by model.uiState.collectAsState()
    val partition = (state as? ConversationListUiState.Success)?.partition
    val rows = partition?.serviceConversations.orEmpty()
    val refreshing by model.isRefreshing.collectAsState()
    val installed by coordinator.installed.collectAsState()
    val deletion by model.serviceDeletion.deleteState.collectAsState()
    val progress by model.markAllReadProgress.collectAsState()
    val host = remember { SnackbarHostState() }
    val undoHost = remember { SnackbarHostState() }
    val move = rememberServiceMove(host)
    val resources = LocalResources.current
    val list = rememberLazyListState()
    val (style, background) = rememberResolvedListRenderState()
    var menu by remember { mutableStateOf(false) }
    var selected by rememberSaveable(stateSaver = ThreadSelectionSaver) { mutableStateOf(emptySet<Long>()) }
    val selecting = selected.isNotEmpty()
    val idle = deletion == ServiceDeleteState.Idle
    BackHandler(selecting) { selected = emptySet() }
    LaunchedEffect(settings.serviceMessagesFoldEnabled) {
        if (!settings.serviceMessagesFoldEnabled) onNavigateBack() else model.loadConversations()
    }
    LaunchedEffect(rows) {
        if (selecting && state is ConversationListUiState.Success) {
            selected = selected.intersect(partition?.serviceSummary?.threadIds.orEmpty())
        }
    }
    ServiceDeleteFeedback(model.serviceDeletion, host, undoHost)
    LaunchedEffect(model) {
        model.markAllReadResultEvents.collect { result ->
            host.showSnackbar(when (result) {
                is MarkAllReadResultEvent.Success -> resources.getString(R.string.conv_mark_all_read_success, result.conversationCount)
                is MarkAllReadResultEvent.Failure -> result.reason
                MarkAllReadResultEvent.NoUnread -> resources.getString(R.string.conv_no_unread_conversations)
            })
        }
    }

    Scaffold(
        snackbarHost = {
            // 两个宿主始终在组合中，普通提示与撤销各自独立计时。
            Column {
                SnackbarHost(host)
                SnackbarHost(undoHost)
            }
        },
        topBar = {
            TopAppBar(
                colors = conversationTopBarColors(selecting),
                navigationIcon = {
                    if (selecting) IconButton(onClick = { selected = emptySet() }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.conv_cd_cancel_selection))
                    } else IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.conv_cd_back))
                    }
                },
                title = {
                    Text(if (selecting) stringResource(R.string.conv_selected_count, selected.size)
                        else stringResource(R.string.service_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                actions = {
                    if (selecting) {
                        IconButton(onClick = {
                            model.markServiceRead(selected)
                            selected = emptySet()
                        }) { Icon(Icons.Rounded.DoneAll, stringResource(R.string.service_selected_read)) }
                        IconButton(onClick = {
                            move(rows.filter { it.threadId in selected }, ServiceMessageOverride.PERSONAL)
                            selected = emptySet()
                        }) { Icon(Icons.Rounded.Inbox, stringResource(R.string.service_move_out)) }
                        IconButton(onClick = {
                            model.archiveSelected(rows.filter { it.threadId in selected })
                            selected = emptySet()
                        }) { Icon(Icons.Rounded.Archive, stringResource(R.string.conv_cd_archive)) }
                        IconButton(onClick = { model.prepareDelete(selected) }, enabled = idle) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.conv_cd_delete))
                        }
                    } else Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.conv_cd_more_options))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.conv_menu_mark_all_read)) },
                                enabled = (partition?.serviceUnreadCount ?: 0) > 0,
                                onClick = { menu = false; model.markServiceRead() },
                            )
                            val collapsed = settings.serviceMessagesCollapsedToMenu
                            DropdownMenuItem(
                                text = { Text(stringResource(if (collapsed) R.string.service_pin else R.string.service_collapse)) },
                                onClick = { menu = false; coordinator.pin(collapsed) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.service_clear)) },
                                enabled = rows.isNotEmpty() && idle,
                                onClick = { menu = false; model.prepareDelete() },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (installed == false) Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.service_missing), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { coordinator.enable(true) }) { Text(stringResource(R.string.service_download)) }
                }
            }
            ExpressivePullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = model::refreshConversations,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (style.hasBackgroundImage) ThemeBackgroundLayer(
                    backgroundStyle = style.background, loadedImage = background, modifier = Modifier.fillMaxSize(),
                )
                when (val current = state) {
                    ConversationListUiState.Loading -> ThemedBackdropOverlay(style.hasBackgroundImage) { LoadingIndicator() }
                    is ConversationListUiState.Error -> ThemedBackdropOverlay(style.hasBackgroundImage) {
                        AppErrorState(
                            message = stringResource(R.string.conv_load_failed, current.message),
                            modifier = Modifier.fillMaxSize(), onRetry = model::refreshOrLoadConversations,
                        )
                    }
                    is ConversationListUiState.Success -> if (rows.isEmpty()) {
                        ThemedBackdropOverlay(style.hasBackgroundImage) { AppEmptyState(stringResource(R.string.service_empty)) }
                    } else LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                        items(rows, key = { it.threadId }) { row ->
                            val id = row.threadId
                            SwipeableConversationItem(
                                modifier = Modifier.animateItem(), conversation = row, selected = id in selected,
                                listStyle = style, rightSwipeAction = settings.rightSwipeAction,
                                leftSwipeAction = settings.leftSwipeAction,
                                gesturesEnabled = !selecting && !list.isScrollInProgress && idle,
                                onSwipeAction = { action, conversation ->
                                    when (action) {
                                        ConversationSwipeAction.TOGGLE_READ -> model.toggleRead(conversation)
                                        ConversationSwipeAction.ARCHIVE -> model.archiveConversation(conversation)
                                        ConversationSwipeAction.DELETE -> model.prepareDelete(setOf(id), swipe = true)
                                        ConversationSwipeAction.NONE -> Unit
                                    }
                                },
                                onClick = {
                                    if (selecting) selected = if (id in selected) selected - id else selected + id
                                    else onNavigateToDetail(id, row.address)
                                },
                                onLongClick = { selected = selected + id },
                            )
                        }
                    }
                }
            }
        }
    }

    ServiceEnableDialog(coordinator, downloadOnly = true)
    val progressTitle = when {
        deletion == ServiceDeleteState.Deleting -> R.string.service_deleting
        (deletion as? ServiceDeleteState.Counting)?.swipe == false -> R.string.service_counting
        progress != null -> R.string.conv_mark_all_read_title
        else -> null
    }
    if (progressTitle != null) AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(progressTitle)) },
        text = {
            val reading = progress
            if (reading != null && progressTitle == R.string.conv_mark_all_read_title) {
                LinearProgressIndicator(
                    progress = { (reading.completed.toFloat() / reading.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
        },
        confirmButton = {},
    )
    when (val request = deletion) {
        is ServiceDeleteState.Confirm -> {
            val count = request.snapshot.threadIds.size
            AlertDialog(
                onDismissRequest = model::cancelDelete,
                title = { Text(stringResource(if (request.clear) R.string.service_clear_title else R.string.conv_delete_dialog_title)) },
                text = {
                    Text(if (request.clear) stringResource(R.string.service_clear_body, count, request.snapshot.messageCount)
                        else stringResource(R.string.conv_delete_dialog_message, count))
                },
                confirmButton = {
                    TextButton(onClick = { selected = emptySet(); model.confirmDelete() }) {
                        Text(stringResource(R.string.conv_action_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = model::cancelDelete) { Text(stringResource(R.string.conv_action_cancel)) }
                },
            )
        }
        else -> Unit
    }
}
