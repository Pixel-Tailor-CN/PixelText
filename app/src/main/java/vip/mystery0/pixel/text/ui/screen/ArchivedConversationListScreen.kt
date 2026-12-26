package vip.mystery0.pixel.text.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.ui.component.AppErrorState
import vip.mystery0.pixel.text.ui.component.ExpressivePullToRefreshBox
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemedBackdropOverlay
import vip.mystery0.pixel.text.ui.theme.rememberResolvedListRenderState
import vip.mystery0.pixel.text.viewmodel.ArchivedConversationListUiState
import vip.mystery0.pixel.text.viewmodel.ArchivedConversationListViewModel

@Composable
fun ArchivedConversationListScreen(
    viewModel: ArchivedConversationListViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (Long, String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    var selectedThreadIds by rememberSaveable(stateSaver = ThreadSelectionSaver) {
        mutableStateOf(emptySet<Long>())
    }
    val selectionMode = selectedThreadIds.isNotEmpty()
    BackHandler(enabled = selectionMode) { selectedThreadIds = emptySet() }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var deleteCandidateThreadIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val (listStyle, loadedBackground) = rememberResolvedListRenderState()

    LaunchedEffect(Unit) {
        viewModel.loadArchivedConversations()
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = {
            SnackbarHost(
                snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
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
                            stringResource(R.string.conv_archived_title)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (selectionMode) {
                        IconButton(
                            onClick = {
                                val selected = selectedThreadIds
                                selectedThreadIds = emptySet()
                                viewModel.unarchiveSelected(selected)
                            }
                        ) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = stringResource(R.string.conv_cd_unarchive))
                        }
                        IconButton(
                            onClick = {
                                deleteCandidateThreadIds = selectedThreadIds
                            }
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.conv_cd_delete))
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
            Box(modifier = Modifier.weight(1f)) {
                if (listStyle.hasBackgroundImage) {
                    ThemeBackgroundLayer(
                        backgroundStyle = listStyle.background,
                        loadedImage = loadedBackground,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                when (val state = uiState) {
                    is ArchivedConversationListUiState.Loading -> {
                        ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                            LoadingIndicator()
                        }
                    }

                    is ArchivedConversationListUiState.Error -> {
                        ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                            AppErrorState(
                                message = stringResource(R.string.conv_load_failed, state.message),
                                modifier = Modifier.fillMaxSize(),
                                onRetry = { viewModel.loadArchivedConversations(force = true) },
                            )
                        }
                    }

                    is ArchivedConversationListUiState.Success -> {
                        val listState = rememberLazyListState()
                        var isRefreshing by remember { mutableStateOf(false) }

                        if (state.conversations.isEmpty()) {
                            ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                                ConversationEmptyState(
                                    imageRes = R.drawable.illustration_archived_conversation_empty,
                                    text = stringResource(R.string.conv_empty_archived)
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
                                viewModel.loadArchivedConversations(force = true)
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
                                    state.conversations,
                                    key = { it.threadId }
                                ) { conversation ->
                                    val selected = conversation.threadId in selectedThreadIds
                                    ConversationItem(
                                        conversation = conversation,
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
            title = { Text(stringResource(R.string.conv_delete_dialog_title)) },
            text = { Text(stringResource(R.string.conv_delete_dialog_message, deleteCandidateThreadIds.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = deleteCandidateThreadIds
                        deleteCandidateThreadIds = emptySet()
                        selectedThreadIds = emptySet()
                        viewModel.hidePendingDelete(selected)
                        coroutineScope.launch {
                            val dismissJob = launch {
                                delay(3000.milliseconds)
                                snackbarHostState.currentSnackbarData?.dismiss()
                            }
                            val result = snackbarHostState.showSnackbar(
                                message = resources.getString(R.string.conv_deleted_conversations_count, selected.size),
                                actionLabel = resources.getString(R.string.conv_undo),
                                duration = SnackbarDuration.Indefinite
                            )
                            dismissJob.cancel()
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restorePendingDelete(selected)
                            } else {
                                viewModel.deleteSelected(selected)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.conv_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidateThreadIds = emptySet() }) {
                    Text(stringResource(R.string.conv_action_cancel))
                }
            }
        )
    }
}
