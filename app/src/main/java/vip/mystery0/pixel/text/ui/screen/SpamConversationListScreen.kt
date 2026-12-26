package vip.mystery0.pixel.text.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.ui.component.AppErrorState
import vip.mystery0.pixel.text.ui.component.ExpressivePullToRefreshBox
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemedBackdropOverlay
import vip.mystery0.pixel.text.ui.theme.rememberResolvedListRenderState
import vip.mystery0.pixel.text.viewmodel.HistorySpamScanPhase
import vip.mystery0.pixel.text.viewmodel.HistorySpamScanProgress
import vip.mystery0.pixel.text.viewmodel.HistorySpamStatsUiState
import vip.mystery0.pixel.text.viewmodel.SpamConversationListUiState
import vip.mystery0.pixel.text.viewmodel.SpamConversationListViewModel

@Composable
fun SpamConversationListScreen(
    viewModel: SpamConversationListViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (Long, String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedThreadIds by rememberSaveable(stateSaver = ThreadSelectionSaver) {
        mutableStateOf(emptySet<Long>())
    }
    val selectionMode = selectedThreadIds.isNotEmpty()
    BackHandler(enabled = selectionMode) { selectedThreadIds = emptySet() }
    var deleteCandidateThreadIds by remember { mutableStateOf(emptySet<Long>()) }
    val deleting by viewModel.deleting.collectAsState()
    val pendingDelete by viewModel.pendingDelete.collectAsState()
    val undoAvailable by viewModel.undoAvailable.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.conv_undo)
    val pendingMessage = stringResource(R.string.conv_spam_delete_pending, pendingDelete.size)
    LaunchedEffect(pendingDelete, undoAvailable) {
        if (!undoAvailable || pendingDelete.isEmpty()) return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = pendingMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Indefinite,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoPendingDelete()
    }
    LaunchedEffect(viewModel) {
        viewModel.deleteFeedback.collect { snackbarHostState.showSnackbar(it) }
    }
    val historyStatsState by viewModel.historyStatsState.collectAsState()
    val scanProgress by viewModel.historyScanProgress.collectAsState()
    val isScanProgressHidden by viewModel.isScanProgressHidden.collectAsState()
    var showHistoryDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val (listStyle, loadedBackground) = rememberResolvedListRenderState()

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startObserving()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopObserving()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopObserving()
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.navigationBarsPadding()) },
        topBar = {
            TopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets.union(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                ),
                navigationIcon = {
                    if (selectionMode) {
                        IconButton(onClick = { selectedThreadIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.conv_cd_cancel_selection))
                        }
                    } else {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.conv_cd_back)
                            )
                        }
                    }
                },
                title = {
                    Text(
                        if (selectionMode) {
                            stringResource(R.string.conv_selected_count, selectedThreadIds.size)
                        } else {
                            stringResource(R.string.conv_menu_spam_blocking)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (selectionMode) {
                        IconButton(
                            enabled = !deleting,
                            onClick = { deleteCandidateThreadIds = selectedThreadIds },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.conv_cd_delete))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                showHistoryDialog = true
                                viewModel.loadHistoryStats()
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = stringResource(R.string.conv_spam_history_scan_title)
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = conversationTopBarColors(selectionMode),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
        ) {
            if (deleting && !undoAvailable) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            scanProgress
                ?.takeUnless { it.isFinished && isScanProgressHidden }
                ?.let { progress ->
                    HistoricalSpamScanProgressBanner(
                        progress = progress,
                        onHide = viewModel::hideScanProgress
                    )
            }

            Box(modifier = Modifier.weight(1f)) {
                if (listStyle.hasBackgroundImage) {
                    ThemeBackgroundLayer(
                        backgroundStyle = listStyle.background,
                        loadedImage = loadedBackground,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                when (val state = uiState) {
                    is SpamConversationListUiState.Loading -> {
                        ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                            LoadingIndicator()
                        }
                    }

                    is SpamConversationListUiState.Error -> {
                        ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                            AppErrorState(
                                message = stringResource(R.string.conv_load_failed, state.message),
                                modifier = Modifier.fillMaxSize(),
                                onRetry = { viewModel.loadSpamConversations(force = true) },
                            )
                        }
                    }

                    is SpamConversationListUiState.Success -> {
                        val visibleConversations = remember(state.conversations, pendingDelete) {
                            if (pendingDelete.isEmpty()) state.conversations
                            else state.conversations.filterNot { it.threadId in pendingDelete }
                        }
                        val listState = rememberLazyListState()
                        var isRefreshing by remember { mutableStateOf(false) }
                        var previousFirstThreadId by remember { mutableStateOf<Long?>(null) }
                        val firstThreadId = visibleConversations.firstOrNull()?.threadId

                        LaunchedEffect(firstThreadId) {
                            // LazyColumn 默认锚定旧条目的 key；原本在顶部时应跟随新消息，翻阅历史时保持位置。
                            val wasAtTop = listState.firstVisibleItemScrollOffset == 0 &&
                                listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key == previousFirstThreadId
                            if (previousFirstThreadId != null && firstThreadId != previousFirstThreadId && wasAtTop) {
                                listState.requestScrollToItem(0)
                            }
                            previousFirstThreadId = firstThreadId
                        }

                        if (visibleConversations.isEmpty()) {
                            ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                                ConversationEmptyState(
                                    imageRes = R.drawable.illustration_spam_conversation_empty,
                                    text = stringResource(R.string.conv_empty_spam)
                                )
                            }
                            return@Box
                        }

                        val shouldLoadMore = remember {
                            derivedStateOf {
                                val lastVisibleItem =
                                    listState.layoutInfo.visibleItemsInfo.lastOrNull()
                                        ?: return@derivedStateOf false
                                lastVisibleItem.index >= listState.layoutInfo.totalItemsCount - 5
                            }
                        }

                        LaunchedEffect(shouldLoadMore.value) {
                            if (shouldLoadMore.value) {
                                viewModel.loadMore()
                            }
                        }

                        ExpressivePullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                viewModel.loadSpamConversations(force = true)
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LaunchedEffect(state) {
                                isRefreshing = false
                            }

                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(
                                    visibleConversations,
                                    key = { it.threadId }
                                ) { conversation ->
                                    val selected = conversation.threadId in selectedThreadIds
                                    ConversationItem(
                                        conversation = conversation.copy(unreadCount = 0),
                                        selected = selected,
                                        listStyle = listStyle,
                                        modifier = Modifier.animateItem(),
                                        onClick = {
                                            if (selectionMode) {
                                                selectedThreadIds =
                                                    if (selected) selectedThreadIds - conversation.threadId
                                                    else selectedThreadIds + conversation.threadId
                                            } else {
                                                onNavigateToDetail(
                                                    conversation.threadId,
                                                    conversation.address
                                                )
                                            }
                                        },
                                        onLongClick = {
                                            selectedThreadIds =
                                                selectedThreadIds + conversation.threadId
                                        }
                                    )
                                }
                                item {
                                    Spacer(
                                        modifier = Modifier.windowInsetsBottomHeight(
                                            WindowInsets.navigationBars
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (deleteCandidateThreadIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteCandidateThreadIds = emptySet() },
            title = { Text(stringResource(R.string.conv_delete_messages_title)) },
            text = { Text(stringResource(R.string.conv_spam_delete_message, deleteCandidateThreadIds.size)) },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        viewModel.deleteSelected(deleteCandidateThreadIds)
                        deleteCandidateThreadIds = emptySet()
                        selectedThreadIds = emptySet()
                    },
                ) {
                    Text(stringResource(R.string.conv_action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidateThreadIds = emptySet() }) {
                    Text(stringResource(R.string.conv_action_cancel))
                }
            },
        )
    }

    if (showHistoryDialog) {
        HistoricalSpamStatsDialog(
            state = historyStatsState,
            onDismiss = {
                showHistoryDialog = false
                viewModel.clearHistoryStats()
            },
            onStartScan = {
                showHistoryDialog = false
                viewModel.startHistoricalScan()
            }
        )
    }
}

@Composable
private fun HistoricalSpamScanProgressBanner(
    progress: HistorySpamScanProgress,
    onHide: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val title = stringResource(
                when (progress.phase) {
                    HistorySpamScanPhase.WAITING -> R.string.conv_spam_scan_waiting
                    HistorySpamScanPhase.RETRYING -> R.string.conv_spam_scan_retrying
                    HistorySpamScanPhase.PREPARING -> R.string.conv_spam_scan_preparing
                    HistorySpamScanPhase.SCANNING -> R.string.conv_spam_scan_scanning
                    HistorySpamScanPhase.FINALIZING -> R.string.conv_spam_scan_finalizing
                    HistorySpamScanPhase.COMPLETED -> R.string.conv_spam_scan_completed
                    HistorySpamScanPhase.FAILED -> R.string.conv_spam_scan_failed
                    HistorySpamScanPhase.CANCELLED -> R.string.conv_spam_scan_cancelled
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall
                )
                if (progress.isFinished) {
                    TextButton(onClick = onHide) {
                        Text(stringResource(R.string.conv_action_hide))
                    }
                }
            }
            val fraction = progress.fraction
            if (fraction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearWavyProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${progress.processed}/${progress.total} ${progress.percent}%",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (!progress.isFinished) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun HistoricalSpamStatsDialog(
    state: HistorySpamStatsUiState,
    onDismiss: () -> Unit,
    onStartScan: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.conv_spam_history_scan_title)) },
        text = {
            when (state) {
                HistorySpamStatsUiState.Idle,
                HistorySpamStatsUiState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoadingIndicator()
                        Text(
                            text = stringResource(R.string.conv_spam_stats_loading),
                            modifier = Modifier.padding(start = 16.dp)
                        )
                    }
                }

                is HistorySpamStatsUiState.Error -> {
                    Text(stringResource(R.string.conv_spam_stats_error, state.message))
                }

                is HistorySpamStatsUiState.Success -> {
                    val stats = state.stats
                    val totalLine = stringResource(R.string.conv_spam_stats_total, stats.totalCount)
                    val identifiedLine = stringResource(R.string.conv_spam_stats_identified, stats.identifiedCount)
                    val pendingLine = stringResource(R.string.conv_spam_stats_pending, stats.pendingCount)
                    val message = buildString {
                        appendLine(totalLine)
                        appendLine(identifiedLine)
                        append(pendingLine)
                    }
                    Text(message)
                }
            }
        },
        confirmButton = {
            when (state) {
                is HistorySpamStatsUiState.Success -> {
                    if (state.stats.pendingCount > 0) {
                        TextButton(onClick = onStartScan) {
                            Text(stringResource(R.string.conv_spam_start_scan))
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.conv_action_got_it))
                        }
                    }
                }

                is HistorySpamStatsUiState.Error -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.conv_action_got_it))
                    }
                }

                else -> Unit
            }
        },
        dismissButton = {
            val canDismiss = state !is HistorySpamStatsUiState.Success ||
                state.stats.pendingCount > 0
            if (canDismiss) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.conv_action_cancel))
                }
            }
        }
    )
}
