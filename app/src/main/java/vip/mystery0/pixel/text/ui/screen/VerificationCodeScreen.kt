package vip.mystery0.pixel.text.ui.screen

import android.app.role.RoleManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ParsedResult
import vip.mystery0.pixel.text.domain.model.VerificationCodeIndexModel
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.ui.ObserveListScrollDirection
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.ui.component.ExpressivePullToRefreshBox
import vip.mystery0.pixel.text.ui.isDefaultSmsApp
import vip.mystery0.pixel.text.ui.message.MessageMetaChip
import vip.mystery0.pixel.text.ui.message.cards.VerificationCodeCard
import vip.mystery0.pixel.text.ui.message.formatMessageTime
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.LocalThemeMode
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.rememberResolvedGlobalBackgroundState
import vip.mystery0.pixel.text.util.isDebugModeEnabled
import vip.mystery0.pixel.text.viewmodel.ConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.MarkAllReadResultEvent
import vip.mystery0.pixel.text.viewmodel.VerificationCodeEvent
import vip.mystery0.pixel.text.viewmodel.VerificationCodeViewModel

@Composable
fun VerificationCodeScreen(
    onNavigateToConversation: (Long, String, Long) -> Unit,
    onNavigateToMock: () -> Unit,
    onNavigateToArchive: () -> Unit,
    onNavigateToSpam: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onScrollDirectionChanged: (isScrollingDown: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VerificationCodeViewModel = koinViewModel(),
    conversationListViewModel: ConversationListViewModel,
    snackbarHostState: SnackbarHostState? = null,
    bottomBarContentPadding: Dp = 0.dp,
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val localSnackbarHostState = remember { SnackbarHostState() }
    val activeSnackbarHostState = snackbarHostState ?: localSnackbarHostState
    var showOverflowMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = LocalResources.current
    var accessRefreshKey by remember { mutableIntStateOf(0) }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        accessRefreshKey++
        viewModel.refresh()
    }
    val isDefaultSms = remember(accessRefreshKey) {
        context.isDefaultSmsApp()
    }
    val mode = LocalThemeMode.current
    val (globalBgStyle, loadedGlobalBg) = rememberResolvedGlobalBackgroundState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessRefreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is VerificationCodeEvent.ShowMessage -> activeSnackbarHostState.showSnackbar(event.message)
            }
        }
    }
    LaunchedEffect(conversationListViewModel) {
        conversationListViewModel.markAllReadResultEvents.collect { event ->
            val message = when (event) {
                is MarkAllReadResultEvent.Success ->
                    resources.getString(R.string.conv_mark_all_read_success, event.conversationCount)

                MarkAllReadResultEvent.NoUnread ->
                    resources.getString(R.string.conv_no_unread_conversations)

                is MarkAllReadResultEvent.Failure -> event.reason
            }
            activeSnackbarHostState.showSnackbar(message)
        }
    }
    ObserveListScrollDirection(listState, onScrollDirectionChanged = onScrollDirectionChanged)
    LaunchedEffect(listState, state.canLoadMore) {
        if (!state.canLoadMore) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (
                    lastVisible != null &&
                    lastVisible >= listState.layoutInfo.totalItemsCount - LOAD_MORE_THRESHOLD
                ) {
                    viewModel.loadNextMonth()
                }
            }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        snackbarHost = {
            if (snackbarHostState == null) {
                SnackbarHost(localSnackbarHostState)
            }
        },
        topBar = {
            TopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets.union(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                ),
                title = { Text(stringResource(R.string.conv_verification_codes_title)) },
                actions = {
                    HomeOverflowMenuButton(
                        expanded = showOverflowMenu,
                        onExpandedChange = { showOverflowMenu = it },
                        contentDescription = stringResource(R.string.conv_cd_more),
                        isDefaultSmsApp = isDefaultSms,
                        showDebugMenu = isDebugModeEnabled(),
                        onMockClicked = onNavigateToMock,
                        onArchiveClicked = onNavigateToArchive,
                        onSpamClicked = onNavigateToSpam,
                        onMarkAllReadClicked = conversationListViewModel::markAllConversationsAsRead,
                        onSettingsClicked = onNavigateToSettings,
                        onSetDefaultSmsAppClicked = {
                            if (!isDefaultSms) {
                                requestDefaultSmsRole(context, roleLauncher::launch)
                            }
                        },
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = conversationTopBarColors(),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .clipToBounds(),
        ) {
            if (globalBgStyle.hasVisualBackdrop) {
                ThemeBackgroundLayer(
                    backgroundStyle = globalBgStyle,
                    loadedImage = loadedGlobalBg,
                    mode = mode,
                    modifier = Modifier.matchParentSize(),
                )
            }
            ExpressivePullToRefreshBox(
                isRefreshing = !state.isInitializing && (state.isRefreshing || state.isRebuilding),
                onRefresh = {
                    if (!state.isRefreshing && !state.isRebuilding) viewModel.refresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isInitializing -> CenterMessage(stringResource(R.string.conv_verification_initializing), true)
                    state.errorMessage != null && state.pages.isEmpty() -> CenterMessage(
                        message = state.errorMessage!!,
                        loading = false,
                        actionLabel = stringResource(R.string.conv_verification_check_settings),
                        onAction = onNavigateToSettings,
                    )

                    state.pages.isEmpty() -> AppEmptyState(
                        text = stringResource(R.string.conv_verification_empty),
                        modifier = Modifier.fillMaxSize(),
                        hasVisualBackdrop = globalBgStyle.hasVisualBackdrop,
                    )
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomBarContentPadding + 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        state.pages.forEach { page ->
                            stickyHeader(key = "header_${page.month.monthKey}") {
                                Surface(
                                    color = if (globalBgStyle.hasVisualBackdrop) {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                ) {
                                    Text(
                                        text = formatMonth(page.month.monthKey),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                    )
                                }
                            }
                            items(page.messages, key = { it.messageId }) { message ->
                                val showOriginal = state.showOriginalByDefault !=
                                    (message.messageId in state.toggledMessageIds)
                                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                    VerificationIndexCard(
                                        message = message,
                                        timeDisplayFormat = state.messageTimeDisplayFormat,
                                        showOriginal = showOriginal,
                                        body = state.messageBodies[message.messageId],
                                        loadingBody = message.messageId in state.loadingBodies,
                                        onEnsureBodyLoaded = {
                                            viewModel.ensureMessageBodyLoaded(message.messageId)
                                        },
                                        onToggle = { viewModel.toggleMessageMode(message.messageId) },
                                        onNavigate = {
                                            onNavigateToConversation(
                                                message.threadId,
                                                message.address,
                                                message.messageId,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationIndexCard(
    message: VerificationCodeIndexModel,
    timeDisplayFormat: MessageTimeDisplayFormat,
    showOriginal: Boolean,
    body: String?,
    loadingBody: Boolean,
    onEnsureBodyLoaded: () -> Unit,
    onToggle: () -> Unit,
    onNavigate: () -> Unit,
) {
    LaunchedEffect(showOriginal, body, loadingBody) {
        if (showOriginal && body == null && !loadingBody) onEnsureBodyLoaded()
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                VerificationCodeCard(
                    content = body.orEmpty(),
                    result = ParsedResult.VerificationCode(
                        code = message.code,
                        signature = message.signature ?: message.displayName ?: message.address,
                    ),
                    showOriginal = showOriginal,
                    originalLoading = showOriginal && loadingBody,
                )
            }
            IconButton(onClick = onNavigate) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.conv_cd_open_conversation))
            }
        }

        val originalMessageStyle = LocalResolvedThemeRenderState.current?.detailStyle?.originalMessage
        val metaStyle = originalMessageStyle?.metaStyle ?: ThemeMetaStyle.PLAIN
        val metaOpacity = (originalMessageStyle?.metaBackdropOpacity ?: 0.78f).coerceIn(0.50f, 1f)
        val timestampColor = originalMessageStyle?.metaTextColor ?: MaterialTheme.colorScheme.onSurfaceVariant
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MessageMetaChip(
                text = formatMessageTime(message.timestamp, timeDisplayFormat),
                textColor = timestampColor,
                metaStyle = metaStyle,
                backdropOpacity = metaOpacity,
                enabled = false,
                onClick = {},
            )
            MessageMetaChip(
                text = stringResource(if (showOriginal) R.string.conv_verification_hide_original else R.string.conv_verification_show_original),
                textColor = MaterialTheme.colorScheme.primary,
                metaStyle = metaStyle,
                backdropOpacity = metaOpacity,
                enabled = !loadingBody,
                onClick = onToggle,
            )
        }
    }
}

@Composable
private fun CenterMessage(
    message: String,
    loading: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (loading) LoadingIndicator()
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

private fun requestDefaultSmsRole(context: Context, launch: (android.content.Intent) -> Unit) {
    val roleManager = context.getSystemService(RoleManager::class.java)
    launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
}

@Composable
private fun formatMonth(monthKey: String): String {
    val pattern = stringResource(R.string.conv_month_year_pattern)
    val locale = LocalLocale.current.platformLocale
    return runCatching {
        DateTimeFormatter.ofPattern(pattern, locale)
            .format(YearMonth.parse(monthKey))
    }.getOrDefault(monthKey)
}

private const val LOAD_MORE_THRESHOLD = 4
