package vip.mystery0.pixel.text.ui.screen

import android.Manifest
import vip.mystery0.pixel.text.domain.model.ServiceMessageSummary
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride
import vip.mystery0.pixel.text.domain.service.ServiceMessagePromptPolicy
import vip.mystery0.pixel.text.ui.component.ServiceMessagePromptCard
import vip.mystery0.pixel.text.viewmodel.EnableState
import vip.mystery0.pixel.text.viewmodel.ServiceMessageEnableViewModel
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.PermissionChecker
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ConversationModel
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.ui.ObserveListScrollDirection
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.ui.component.AppErrorState
import vip.mystery0.pixel.text.ui.component.EngagementPromptCard
import vip.mystery0.pixel.text.ui.component.ExpressivePullToRefreshBox
import vip.mystery0.pixel.text.ui.component.SenderAvatar
import vip.mystery0.pixel.text.ui.createDefaultSmsAppRequestIntent
import vip.mystery0.pixel.text.ui.isDefaultSmsApp
import vip.mystery0.pixel.text.ui.message.DataInitializationProgressContent
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.LocalThemeMode
import vip.mystery0.pixel.text.ui.theme.ResolvedConversationListStyle
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemedBackdropOverlay
import vip.mystery0.pixel.text.ui.theme.rememberResolvedListRenderState
import vip.mystery0.pixel.text.ui.theme.resolveConversationListStyle
import vip.mystery0.pixel.text.ui.theme.resolveConversationSwipeLayerSpec
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.util.isDebugModeEnabled
import vip.mystery0.pixel.text.util.openAppReview
import vip.mystery0.pixel.text.viewmodel.ConversationListUiState
import vip.mystery0.pixel.text.viewmodel.ConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.EngagementPromptViewModel
import vip.mystery0.pixel.text.viewmodel.MarkAllReadResultEvent

internal val ThreadSelectionSaver = listSaver<Set<Long>, Long>(
    save = { it.toList() },
    restore = { it.toSet() },
)

@Composable
internal fun conversationTopBarColors(selectionMode: Boolean = false): TopAppBarColors {
    val seamless = LocalResolvedThemeRenderState.current?.chrome?.surfaceBlend == ThemeSurfaceBlend.SEAMLESS
    val colors = MaterialTheme.colorScheme
    val base = if (selectionMode) colors.surfaceContainerHigh else colors.background
    return TopAppBarDefaults.topAppBarColors(
        containerColor = base,
        scrolledContainerColor = if (selectionMode || seamless) base else colors.surfaceContainer,
    )
}

private enum class ConversationSwipeGestureDirection {
    Horizontal,
    Vertical
}

private const val CONVERSATION_VERTICAL_LOCK_RATIO = 1.05f
private const val CONVERSATION_HORIZONTAL_LOCK_RATIO = 1.25f
private const val CONVERSATION_SWIPE_THRESHOLD_FRACTION = 0.5f

@Composable
fun ConversationListScreen(
    viewModel: ConversationListViewModel = koinViewModel(),
    snackbarHostState: SnackbarHostState,
    serviceUndoHost: SnackbarHostState,
    onNavigateToDetail: (Long, String) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToMock: () -> Unit,
    onNavigateToArchive: () -> Unit,
    onNavigateToServices: () -> Unit,
    onNavigateToSpam: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDeveloperSupport: () -> Unit = {},
    onNavigateToDiagnosticReport: (source: String, exceptionType: String, exceptionSummary: String) -> Unit = { _, _, _ -> },
    allowEngagementPrompt: Boolean = true,
    engagementPromptViewModel: EngagementPromptViewModel = koinViewModel(),
    onScrollDirectionChanged: (isScrollingDown: Boolean) -> Unit = {},
    onFloatingActionButtonVisibilityChanged: (Boolean) -> Unit = {},
    bottomBarContentPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coordinator = koinViewModel<ServiceMessageEnableViewModel>()
    val serviceState by coordinator.prompt.collectAsState()
    val installed by coordinator.installed.collectAsState()
    val enableState by coordinator.state.collectAsState()
    ServiceDeleteFeedback(viewModel.serviceDeletion, snackbarHostState, serviceUndoHost)
    val move = rememberServiceMove(snackbarHostState)
    ServiceEnableDialog(coordinator)
    LifecycleResumeEffect(Unit) {
        coordinator.visit()
        onPauseOrDispose {}
    }
    val promptEntryToken by engagementPromptViewModel.entryToken.collectAsState()
    val promptVisible by engagementPromptViewModel.visible.collectAsState()
    LifecycleResumeEffect(allowEngagementPrompt) {
        engagementPromptViewModel.prepareEntry(allowEngagementPrompt)
        onPauseOrDispose { engagementPromptViewModel.suspendEntry() }
    }
    val appDisplayName = currentAppDisplayName()
    val showDebugMenu = isDebugModeEnabled()
    val (listStyle, loadedBackground) = rememberResolvedListRenderState()
    var hasPermission by remember {
        mutableStateOf(
            PermissionChecker.checkSelfPermission(
                context,
                Manifest.permission.READ_SMS
            ) == PermissionChecker.PERMISSION_GRANTED
        )
    }
    var showDefaultSmsSuggestion by rememberSaveable { mutableStateOf(true) }
    var showReadSmsPermissionDialog by remember { mutableStateOf(false) }
    var pendingPermissionsAfterDefaultPrompt by remember { mutableStateOf<List<String>>(emptyList()) }
    var hasLoadedConversationsAfterPermission by remember { mutableStateOf(false) }
    var selectedThreadIds by rememberSaveable(stateSaver = ThreadSelectionSaver) {
        mutableStateOf(emptySet<Long>())
    }
    val selectionMode = selectedThreadIds.isNotEmpty()
    BackHandler(enabled = selectionMode) { selectedThreadIds = emptySet() }
    var isDefaultSmsRoleHeld by remember(context) {
        mutableStateOf(context.isDefaultSmsApp())
    }

    fun isPermissionGranted(permission: String): Boolean {
        return PermissionChecker.checkSelfPermission(
            context,
            permission
        ) == PermissionChecker.PERMISSION_GRANTED
    }

    fun missingStartupPermissions(): Array<String> {
        return listOf(Manifest.permission.READ_SMS)
            .filterNot(::isPermissionGranted)
            .toTypedArray()
    }

    fun refreshPermissionState() {
        hasPermission = isPermissionGranted(Manifest.permission.READ_SMS)
    }

    val startupPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            refreshPermissionState()
            if (hasPermission) viewModel.retryInitialization()
            hasLoadedConversationsAfterPermission = false
        }
    )
    val defaultSmsAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultSmsRoleHeld = context.isDefaultSmsApp()
        refreshPermissionState()
        val permissions = pendingPermissionsAfterDefaultPrompt.filterNot(::isPermissionGranted)
        pendingPermissionsAfterDefaultPrompt = emptyList()
        if (isDefaultSmsRoleHeld && permissions.isNotEmpty()) {
            startupPermissionLauncher.launch(permissions.toTypedArray())
        }
    }

    fun requestPermissionsAfterDefaultPrompt(permissions: Array<String>) {
        if (permissions.isEmpty()) return
        if (context.isDefaultSmsApp()) {
            startupPermissionLauncher.launch(permissions)
        } else {
            pendingPermissionsAfterDefaultPrompt = permissions.toList()
            defaultSmsAppLauncher.launch(context.createDefaultSmsAppRequestIntent())
        }
    }

    LaunchedEffect(isDefaultSmsRoleHeld) {
        if (!isDefaultSmsRoleHeld) showDefaultSmsSuggestion = true
    }

    LaunchedEffect(Unit) {
        viewModel.refreshOrLoadConversations()
    }

    LaunchedEffect(hasPermission, isDefaultSmsRoleHeld) {
        if (!hasPermission) selectedThreadIds = emptySet()
        if (hasPermission && isDefaultSmsRoleHeld) {
            viewModel.ensureInitialization()
        }
    }

    LaunchedEffect(
        hasPermission,
        hasLoadedConversationsAfterPermission
    ) {
        if (!hasPermission) return@LaunchedEffect
        if (!hasLoadedConversationsAfterPermission) {
            hasLoadedConversationsAfterPermission = true
            viewModel.refreshOrLoadConversations()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, hasPermission, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultSmsRoleHeld = context.isDefaultSmsApp()
                val currentHasPermission = isPermissionGranted(Manifest.permission.READ_SMS)
                if (currentHasPermission != hasPermission) {
                    if (!currentHasPermission) {
                        hasLoadedConversationsAfterPermission = false
                    }
                }
                refreshPermissionState()
                viewModel.refreshOrLoadConversations()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val initialization by viewModel.initializationState.collectAsState()
    val initializationProgress by viewModel.initializationProgress.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val markAllReadProgress by viewModel.markAllReadProgress.collectAsState()
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    var previousSuccessfulFirstThreadId by remember { mutableStateOf<Long?>(null) }
    val successfulConversations = (uiState as? ConversationListUiState.Success)?.conversations
    val partition = (uiState as? ConversationListUiState.Success)?.partition
    LaunchedEffect(successfulConversations) {
        if (successfulConversations != null && selectedThreadIds.isNotEmpty()) {
            selectedThreadIds = selectedThreadIds.intersect(successfulConversations.map { it.threadId }.toSet())
        }
    }
    val latestSuccessfulConversations by rememberUpdatedState(successfulConversations)
    val currentSuccessfulFirstThreadId = successfulConversations?.firstOrNull()?.threadId
    val conversationSwipeGesturesEnabled = !selectionMode && !listState.isScrollInProgress

    LaunchedEffect(currentSuccessfulFirstThreadId) {
        if (successfulConversations == null) return@LaunchedEffect
        val previousFirstThreadId = previousSuccessfulFirstThreadId

        if (
            previousFirstThreadId != null &&
            previousFirstThreadId != currentSuccessfulFirstThreadId
        ) {
            withFrameNanos { }
            val previousFirstThreadIndex = latestSuccessfulConversations
                ?.indexOfFirst {
                    it.threadId == previousFirstThreadId
                }
                ?: -1
            if (
                previousFirstThreadIndex > 0 &&
                listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key == previousFirstThreadId
            ) {
                listState.scrollToItem(0)
            }
        }
        previousSuccessfulFirstThreadId = currentSuccessfulFirstThreadId
    }

    val coroutineScope = rememberCoroutineScope()
    var transientSnackbarJob by remember { mutableStateOf<Job?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var deleteCandidateThreadIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val promptAllowedNow = enableState == EnableState.Idle && allowEngagementPrompt && hasPermission && !selectionMode &&
        !showReadSmsPermissionDialog && !showOverflowMenu && deleteCandidateThreadIds.isEmpty() && markAllReadProgress == null &&
        (initialization?.isCurrent != false) && uiState is ConversationListUiState.Success
    var evaluatedEntry by remember { mutableIntStateOf(0) }
    LaunchedEffect(promptEntryToken, promptAllowedNow) {
        if (promptEntryToken > 0 && promptAllowedNow) {
            engagementPromptViewModel.showIfEligible()
            evaluatedEntry = promptEntryToken
        }
    }
    val showPrompt = promptVisible && promptAllowedNow
    var promptNow by remember(serviceState.firstShownAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(serviceState.firstShownAt, promptAllowedNow) {
        promptNow = System.currentTimeMillis()
        if (serviceState.firstShownAt in 1..promptNow) {
            val remaining = ServiceMessagePromptPolicy.LIFETIME - (promptNow - serviceState.firstShownAt)
            if (remaining > 0) delay(remaining.milliseconds)
            promptNow = System.currentTimeMillis()
        }
    }
    val showServicePrompt = partition != null && ServiceMessagePromptPolicy.eligible(
        serviceState, partition.candidates, promptNow, settings.serviceMessagesFoldEnabled,
        ready = initialization?.isCurrent == true && installed != null && hasPermission,
        blocked = !promptAllowedNow || showPrompt || promptEntryToken == 0 || evaluatedEntry != promptEntryToken,
    )
    // 新增置顶内容时仅在原本位于列表开头的情况下跟随，避免稳定键把新行挤出视口。
    val leadingKey = when {
        showPrompt -> "engagement_prompt"
        showServicePrompt -> "service_prompt"
        partition?.showServiceEntryAtTop == true -> "service_messages"
        else -> null
    }
    val followNewEntry = remember(leadingKey) {
        leadingKey != null && !listState.isScrollInProgress &&
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }
    LaunchedEffect(leadingKey) {
        if (followNewEntry) listState.requestScrollToItem(0)
    }
    LaunchedEffect(showServicePrompt, listState, serviceState.firstShownAt) {
        if (showServicePrompt && serviceState.firstShownAt == 0L) snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.any { it.key == "service_prompt" && it.size > 0 }
        }.collect { visible -> if (visible) coordinator.markShown() }
    }
    fun collapseServices() {
        coordinator.pin(false)
        coroutineScope.launch {
            if (snackbarHostState.showSnackbar(
                    resources.getString(R.string.service_collapsed),
                    resources.getString(R.string.conv_undo),
                    duration = SnackbarDuration.Short,
                ) == SnackbarResult.ActionPerformed) coordinator.pin(true)
        }
    }

    LaunchedEffect(showPrompt, listState) {
        if (showPrompt) snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.any { it.key == "engagement_prompt" && it.size > 0 }
        }.collect { inViewport ->
            if (inViewport) engagementPromptViewModel.confirmShown()
        }
    }
    val promptCard: @Composable () -> Unit = {
        EngagementPromptCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            onDismiss = { engagementPromptViewModel.dismissThen() },
            onReview = {
                engagementPromptViewModel.dismissThen {
                    if (!context.openAppReview()) {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.conv_open_play_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
            onSupport = { engagementPromptViewModel.dismissThen(onNavigateToDeveloperSupport) },
        )
    }

    LaunchedEffect(hasPermission, isDefaultSmsRoleHeld, selectionMode) {
        onFloatingActionButtonVisibilityChanged(hasPermission && isDefaultSmsRoleHeld && !selectionMode)
    }
    ObserveListScrollDirection(listState, onScrollDirectionChanged = onScrollDirectionChanged)

    fun showTransientSnackbar(message: String) {
        transientSnackbarJob?.cancel()
        transientSnackbarJob = coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun deleteWithUndo(threadIds: Set<Long>) {
        if (threadIds.isEmpty()) return
        viewModel.hidePendingDelete(threadIds)
        coroutineScope.launch {
            val dismissJob = launch {
                delay(3000.milliseconds)
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(R.string.conv_deleted_conversations_count, threadIds.size),
                actionLabel = resources.getString(R.string.conv_undo),
                duration = SnackbarDuration.Indefinite
            )
            dismissJob.cancel()
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restorePendingDelete(threadIds)
            } else {
                viewModel.deleteSelected(threadIds)
            }
        }
    }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.markAllReadResultEvents.collect { event ->
            val message = when (event) {
                is MarkAllReadResultEvent.Success ->
                    resources.getString(R.string.conv_mark_all_read_success, event.conversationCount)

                MarkAllReadResultEvent.NoUnread ->
                    resources.getString(R.string.conv_no_unread_conversations)

                is MarkAllReadResultEvent.Failure -> event.reason
            }
            showTransientSnackbar(message)
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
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
                        }
                    },
                    title = {
                        Text(
                            text = when {
                                selectionMode -> stringResource(R.string.conv_selected_count, selectedThreadIds.size)
                                else -> appDisplayName
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        if (selectionMode) {
                            if (settings.serviceMessagesFoldEnabled) {
                                IconButton(onClick = {
                                    val rows = successfulConversations.orEmpty().filter { it.threadId in selectedThreadIds }
                                    selectedThreadIds = emptySet()
                                    move(rows, ServiceMessageOverride.SERVICE)
                                }) {
                                    Icon(painterResource(R.drawable.ic_service_messages), stringResource(R.string.service_move_in))
                                }
                            }
                            IconButton(
                                onClick = {
                                    val selected = selectedThreadIds
                                    selectedThreadIds = emptySet()
                                    val conversations =
                                        (uiState as? ConversationListUiState.Success)
                                            ?.conversations
                                            .orEmpty()
                                            .filter { it.threadId in selected }
                                    viewModel.archiveSelected(conversations)
                                }
                            ) {
                                Icon(Icons.Rounded.Archive, contentDescription = stringResource(R.string.conv_cd_archive))
                            }
                            IconButton(
                                onClick = {
                                    deleteCandidateThreadIds = selectedThreadIds
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.conv_cd_delete))
                            }
                        } else {
                            IconButton(onClick = onNavigateToSearch) {
                                Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.conv_cd_search))
                            }
                            HomeOverflowMenuButton(
                                expanded = showOverflowMenu,
                                onExpandedChange = { showOverflowMenu = it },
                                contentDescription = stringResource(R.string.conv_cd_more_options),
                                isDefaultSmsApp = isDefaultSmsRoleHeld,
                                showDebugMenu = showDebugMenu,
                                onMockClicked = onNavigateToMock,
                                onArchiveClicked = onNavigateToArchive,
                                onServicesClicked = onNavigateToServices.takeIf {
                                    partition?.showServiceEntryInMenu == true ||
                                        (partition == null && settings.serviceMessagesFoldEnabled)
                                },
                                serviceUnread = partition?.serviceUnreadCount ?: 0,
                                onSpamClicked = onNavigateToSpam,
                                onMarkAllReadClicked = viewModel::markAllConversationsAsRead,
                                onSettingsClicked = onNavigateToSettings,
                                onSetDefaultSmsAppClicked = {
                                    if (!isDefaultSmsRoleHeld) {
                                        defaultSmsAppLauncher.launch(context.createDefaultSmsAppRequestIntent())
                                    }
                                },
                            )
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
                if (!isDefaultSmsRoleHeld && showDefaultSmsSuggestion) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.conv_default_sms_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(stringResource(R.string.conv_default_sms_banner_body), style = MaterialTheme.typography.bodyMedium)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TextButton(onClick = {
                                    showDefaultSmsSuggestion = false
                                    viewModel.refreshOrLoadConversations()
                                }) { Text(stringResource(R.string.conv_not_now)) }
                                Button(onClick = {
                                    requestPermissionsAfterDefaultPrompt(arrayOf(Manifest.permission.READ_SMS))
                                }) { Text(stringResource(R.string.conv_set_as_default)) }
                            }
                        }
                    }
                } else if (isDefaultSmsRoleHeld && !hasPermission) {
                    ListItem(
                        trailingContent = { TextButton(onClick = { showReadSmsPermissionDialog = true }) { Text(stringResource(R.string.conv_grant)) } },
                        content = { Text(stringResource(R.string.conv_missing_read_sms_permission)) },
                    )
                }
                if (isDefaultSmsRoleHeld && hasPermission) vip.mystery0.pixel.text.ui.message.MirrorSyncBanner()
                vip.mystery0.pixel.text.ui.message.mms.MmsDraftsAndPendingButton()
                Box(modifier = Modifier.weight(1f)) {
                    if (listStyle.hasBackgroundImage) {
                        ThemeBackgroundLayer(
                            backgroundStyle = listStyle.background,
                            loadedImage = loadedBackground,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    when (val state = uiState) {
                        is ConversationListUiState.Loading -> {
                            ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                                LoadingIndicator()
                            }
                        }

                        is ConversationListUiState.Error -> {
                            ThemedBackdropOverlay(hasBackgroundImage = listStyle.hasBackgroundImage) {
                                AppErrorState(
                                    message = stringResource(R.string.conv_load_failed, state.message),
                                    modifier = Modifier.fillMaxSize(),
                                    onRetry = { viewModel.refreshOrLoadConversations() },
                                )
                            }
                        }

                        is ConversationListUiState.Success -> {
                            if (state.conversations.isEmpty() && !state.partition.showServiceEntryAtTop) {
                                val emptyContent: @Composable (Boolean) -> Unit = { fillContainer ->
                                    ThemedBackdropOverlay(
                                        hasBackgroundImage = listStyle.hasBackgroundImage,
                                        fillContainer = fillContainer,
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            AppEmptyState(stringResource(R.string.conv_empty_conversations))
                                            if (!isDefaultSmsRoleHeld && !showDefaultSmsSuggestion) {
                                                Button(onClick = {
                                                    requestPermissionsAfterDefaultPrompt(
                                                        arrayOf(Manifest.permission.READ_SMS)
                                                    )
                                                }) {
                                                    Text(stringResource(R.string.conv_set_as_default_sms_app))
                                                }
                                                Spacer(Modifier.height(24.dp + bottomBarContentPadding))
                                            } else if (bottomBarContentPadding > 0.dp) {
                                                Spacer(Modifier.height(bottomBarContentPadding))
                                            }
                                        }
                                    }
                                }
                                if (showPrompt) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = bottomBarContentPadding + 88.dp),
                                    ) {
                                        item(key = "engagement_prompt") { promptCard() }
                                        item(key = "empty_conversations") { emptyContent(false) }
                                    }
                                } else {
                                    emptyContent(true)
                                }
                                return@Box
                            }

                            ExpressivePullToRefreshBox(
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    viewModel.refreshConversations()
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = bottomBarContentPadding + 88.dp),
                                ) {
                                    if (showPrompt) {
                                        item(key = "engagement_prompt") { promptCard() }
                                    } else if (showServicePrompt) {
                                        item(key = "service_prompt") {
                                            ServiceMessagePromptCard(
                                                count = state.partition.candidates.candidateCount,
                                                installed = installed == true,
                                                onEnable = { coordinator.enable() },
                                                onDismiss = coordinator::dismissPrompt,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                    if (state.partition.showServiceEntryAtTop) {
                                        item(key = "service_messages") {
                                            ServiceMessagesPinnedRow(
                                                summary = requireNotNull(state.partition.serviceSummary),
                                                style = listStyle,
                                                enabled = !selectionMode,
                                                gesturesEnabled = conversationSwipeGesturesEnabled,
                                                onOpen = onNavigateToServices,
                                                onRead = { viewModel.markServiceRead() },
                                                onCollapse = ::collapseServices,
                                            )
                                        }
                                    }
                                    items(
                                        state.conversations,
                                        key = { it.threadId }) { conversation ->
                                        val selected = conversation.threadId in selectedThreadIds
                                        SwipeableConversationItem(
                                            modifier = Modifier.animateItem(),
                                            conversation = conversation,
                                            selected = selected,
                                            listStyle = listStyle,
                                            rightSwipeAction = settings.rightSwipeAction,
                                            leftSwipeAction = settings.leftSwipeAction,
                                            gesturesEnabled = conversationSwipeGesturesEnabled,
                                            onSwipeAction = { action, swipedConversation ->
                                                when (action) {
                                                    ConversationSwipeAction.ARCHIVE -> {
                                                        viewModel.archiveConversation(
                                                            swipedConversation
                                                        )
                                                        showTransientSnackbar(resources.getString(R.string.conv_archived_one))
                                                    }

                                                    ConversationSwipeAction.DELETE ->
                                                        deleteWithUndo(
                                                            setOf(swipedConversation.threadId)
                                                        )

                                                    ConversationSwipeAction.TOGGLE_READ -> {
                                                        viewModel.toggleRead(swipedConversation)
                                                        showTransientSnackbar(
                                                            resources.getString(
                                                                if (swipedConversation.unreadCount > 0) {
                                                                    R.string.conv_marked_as_read
                                                                } else {
                                                                    R.string.conv_marked_as_unread
                                                                }
                                                            )
                                                        )
                                                    }

                                                    ConversationSwipeAction.NONE -> Unit
                                                }
                                            },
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
                        deleteWithUndo(selected)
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

    initialization?.takeUnless { it.isCurrent || !hasPermission || !isDefaultSmsRoleHeld }?.let { initialization ->
        val failed =
            initialization.status == vip.mystery0.pixel.text.domain.model.InitializationStatus.FAILED
        val permission =
            initialization.status == vip.mystery0.pixel.text.domain.model.InitializationStatus.WAITING_PERMISSION
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    stringResource(
                        if (initialization.isNewerVersion) R.string.conv_init_incompatible_version
                        else R.string.conv_init_preparing_data
                    )
                )
            },
            text = {
                when {
                    initialization.isNewerVersion -> Text(stringResource(R.string.conv_init_newer_version_desc))
                    permission -> Text(stringResource(R.string.conv_init_permission_desc))
                    failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(
                                when (initialization.errorCategory) {
                                    "io_error", "IOException" -> R.string.conv_init_error_io
                                    "spam_projection_not_ready", "stale_spam_prediction" -> R.string.conv_init_error_spam_not_ready
                                    else -> R.string.conv_init_error_generic
                                }
                            )
                        )
                        val errorCode = initialization.errorCategory?.takeIf { it.isNotBlank() } ?: "unknown"
                        Text(
                            text = stringResource(
                                R.string.conv_init_error_detail,
                                initialization.nextPhase.name,
                                errorCode,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> DataInitializationProgressContent(
                        phase = initialization.nextPhase,
                        progress = initializationProgress,
                    )
                }
            },
            dismissButton = {
                if (failed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            onNavigateToDiagnosticReport(
                                "init_error",
                                initialization.errorCategory.orEmpty(),
                                "phase=${initialization.nextPhase.name} category=${initialization.errorCategory.orEmpty()}",
                            )
                        }) {
                            Text(stringResource(R.string.conv_init_upload_logs))
                        }
                        TextButton(onClick = onNavigateToSettings) {
                            Text(stringResource(R.string.conv_action_settings))
                        }
                    }
                }
            },
            confirmButton = {
                if (!initialization.isNewerVersion && (failed || permission)) {
                    TextButton(onClick = viewModel::retryInitialization) { Text(stringResource(R.string.conv_action_retry)) }
                }
            },
        )
    }
    markAllReadProgress?.let { progress ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.conv_mark_all_read_title)) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LoadingIndicator(modifier = Modifier.size(32.dp))
                    Column {
                        Text(stringResource(R.string.conv_mark_all_read_progress_message))
                        Text(
                            "${progress.completed}/${progress.total} ${progress.percent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showReadSmsPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showReadSmsPermissionDialog = false },
            title = { Text(stringResource(R.string.conv_read_sms_permission_title)) },
            text = {
                Text(stringResource(R.string.conv_read_sms_permission_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReadSmsPermissionDialog = false
                        requestPermissionsAfterDefaultPrompt(missingStartupPermissions())
                    }
                ) {
                    Text(stringResource(R.string.conv_action_request_permission))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReadSmsPermissionDialog = false }) {
                    Text(stringResource(R.string.conv_action_later))
                }
            }
        )
    }

}

@Composable
private fun ConversationSwipeBox(
    state: SwipeToDismissBoxState,
    gesturesEnabled: Boolean,
    rightSwipeEnabled: Boolean,
    leftSwipeEnabled: Boolean,
    modifier: Modifier = Modifier,
    backgroundContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var lockedGestureDirection by remember(state) {
        mutableStateOf<ConversationSwipeGestureDirection?>(null)
    }

    LaunchedEffect(gesturesEnabled) {
        if (!gesturesEnabled) {
            lockedGestureDirection = null
        }
    }

    SwipeToDismissBox(
        state = state,
        modifier = modifier.pointerInput(gesturesEnabled, state, touchSlop) {
            if (!gesturesEnabled) {
                return@pointerInput
            }

            awaitEachGesture {
                lockedGestureDirection = null
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial
                )
                val downPosition = down.position
                val pointerId = down.id

                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
                    val dragOffset = change.position - downPosition
                    val absDx = abs(dragOffset.x)
                    val absDy = abs(dragOffset.y)

                    if (lockedGestureDirection == null) {
                        lockedGestureDirection = when {
                            absDy > touchSlop &&
                                    absDy > absDx * CONVERSATION_VERTICAL_LOCK_RATIO ->
                                ConversationSwipeGestureDirection.Vertical

                            absDx > touchSlop &&
                                    absDx > absDy * CONVERSATION_HORIZONTAL_LOCK_RATIO ->
                                ConversationSwipeGestureDirection.Horizontal

                            else -> null
                        }
                    }
                } while (event.changes.any { it.pressed })

                lockedGestureDirection = null
            }
        },
        enableDismissFromStartToEnd = rightSwipeEnabled,
        enableDismissFromEndToStart = leftSwipeEnabled,
        gesturesEnabled = gesturesEnabled &&
                lockedGestureDirection != ConversationSwipeGestureDirection.Vertical,
        backgroundContent = backgroundContent,
        content = content,
    )
}

@Composable
internal fun SwipeableConversationItem(
    modifier: Modifier = Modifier,
    conversation: ConversationModel,
    selected: Boolean,
    listStyle: ResolvedConversationListStyle,
    rightSwipeAction: ConversationSwipeAction,
    leftSwipeAction: ConversationSwipeAction,
    gesturesEnabled: Boolean,
    onSwipeAction: (ConversationSwipeAction, ConversationModel) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    // 滑动是瞬时手势，撤销或重建列表时不能恢复已消费的删除/归档状态。
    val dismissState = remember(conversation.threadId) {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { distance ->
            distance * CONVERSATION_SWIPE_THRESHOLD_FRACTION
        }
    }
    val rightSwipeEnabled = rightSwipeAction != ConversationSwipeAction.NONE
    val leftSwipeEnabled = leftSwipeAction != ConversationSwipeAction.NONE
    if (!rightSwipeEnabled && !leftSwipeEnabled) {
        ConversationItem(
            modifier = modifier,
            conversation = conversation,
            selected = selected,
            listStyle = listStyle,
            onClick = onClick,
            onLongClick = onLongClick
        )
        return
    }

    ConversationSwipeBox(
        state = dismissState,
        modifier = modifier,
        gesturesEnabled = gesturesEnabled,
        rightSwipeEnabled = rightSwipeEnabled,
        leftSwipeEnabled = leftSwipeEnabled,
        backgroundContent = {
            ConversationSwipeActionBackground(
                state = dismissState,
                listStyle = listStyle,
                rightSwipeAction = rightSwipeAction,
                leftSwipeAction = leftSwipeAction,
                unread = conversation.unreadCount > 0,
            )
        }
    ) {
        val swiping by remember(dismissState) {
            derivedStateOf { dismissState.dismissDirection != SwipeToDismissBoxValue.Settled }
        }
        ConversationItem(
            conversation = conversation,
            selected = selected,
            listStyle = listStyle,
            rowBackgroundOverride = if (swiping && !selected) listStyle.opaqueRowBackgroundColor else null,
            onClick = onClick,
            onLongClick = onLongClick
        )
    }

    LaunchedEffect(dismissState.settledValue) {
        val direction = dismissState.settledValue
        if (direction == SwipeToDismissBoxValue.Settled) return@LaunchedEffect

        val action = if (direction == SwipeToDismissBoxValue.StartToEnd) rightSwipeAction else leftSwipeAction
        onSwipeAction(action, conversation)
        dismissState.reset()
    }
}

@Composable
private fun ConversationSwipeActionBackground(
    state: SwipeToDismissBoxState,
    listStyle: ResolvedConversationListStyle,
    rightSwipeAction: ConversationSwipeAction,
    leftSwipeAction: ConversationSwipeAction,
    unread: Boolean,
) {
    val direction by remember(state) { derivedStateOf { state.dismissDirection } }
    val action = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> rightSwipeAction
        SwipeToDismissBoxValue.EndToStart -> leftSwipeAction
        SwipeToDismissBoxValue.Settled -> return
    }
    if (action == ConversationSwipeAction.NONE) return

    var width by remember { mutableIntStateOf(0) }
    val activated by remember(state) {
        derivedStateOf {
            width > 0 && abs(state.requireOffset()) >= width * CONVERSATION_SWIPE_THRESHOLD_FRACTION
        }
    }
    val haptics = LocalHapticFeedback.current
    var notified by remember(state) { mutableStateOf(false) }
    LaunchedEffect(activated) {
        if (activated && !notified) {
            notified = true
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }

    val motion = MaterialTheme.motionScheme
    val scale = animateFloatAsState(
        if (activated) 1.2f else 1f, motion.fastSpatialSpec(), label = "swipeScale"
    )
    val label = rememberTextMeasurer().measure(
        text = action.swipeLabel(unread),
        style = MaterialTheme.typography.labelLarge,
        softWrap = false,
        maxLines = 1,
    )
    val density = LocalDensity.current
    val minWidth = with(density) { label.size.width + 64.dp.toPx() }
    val showLabel by remember(state, minWidth, listStyle.layoutStyle) {
        derivedStateOf {
            val margins = if (listStyle.layoutStyle == ThemeListLayoutStyle.EDGE_TO_EDGE) 0f
                else with(density) { 24.dp.toPx() }
            activated && minOf(abs(state.requireOffset()), width - margins) >= minWidth
        }
    }
    val labelAlpha = animateFloatAsState(
        if (showLabel) 1f else 0f, motion.fastEffectsSpec(), label = "swipeLabel"
    )
    val icon = rememberVectorPainter(action.swipeIcon())
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { width = it.width }
            .conversationRowMargins(listStyle)
            .clip(listStyle.rowShape())
            .drawBehind {
                val spec = resolveConversationSwipeLayerSpec(
                    swipeOffsetPx = state.requireOffset(),
                    action = action,
                    colorScheme = colors,
                    listStyle = listStyle,
                    rampStartPx = 8.dp.toPx(),
                    rampEndPx = 40.dp.toPx(),
                )
                if (!spec.drawBackground) return@drawBehind
                val exposed = spec.exposedWidthPx.coerceAtMost(size.width)
                val fromLeft = (direction == SwipeToDismissBoxValue.StartToEnd) !=
                    (layoutDirection == LayoutDirection.Rtl)
                val left = if (fromLeft) 0f else size.width - exposed
                drawRect(spec.containerColor, Offset(left, 0f), Size(exposed, size.height))

                // 回弹时按本帧实际空间再次判断，避免渐隐中的文字被前景切掉。
                val alpha = if (exposed >= minWidth && activated) labelAlpha.value else 0f
                val iconSize = minOf(24.dp.toPx() * scale.value, exposed)
                val gap = 8.dp.toPx()
                val center = left + exposed / 2f
                val shift = if (alpha > 0f) (gap + label.size.width) / 2f else 0f
                val iconCenter = if (fromLeft) center - shift else center + shift
                translate(iconCenter - iconSize / 2f, (size.height - iconSize) / 2f) {
                    with(icon) {
                        draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(spec.contentColor))
                    }
                }
                if (alpha > 0f) {
                    val labelX = center - label.size.width / 2f +
                        (if (fromLeft) 1f else -1f) * (iconSize + gap) / 2f
                    drawText(
                        textLayoutResult = label,
                        color = spec.contentColor.copy(alpha = alpha),
                        topLeft = Offset(labelX, (size.height - label.size.height) / 2f),
                    )
                }
            },
    )
}

private fun ResolvedConversationListStyle.rowShape(): Shape = when (layoutStyle) {
    ThemeListLayoutStyle.EDGE_TO_EDGE -> androidx.compose.ui.graphics.RectangleShape
    ThemeListLayoutStyle.FLOATING_CARDS -> RoundedCornerShape(cardCornerDp)
    ThemeListLayoutStyle.GROUPED_CARDS -> RoundedCornerShape(cardCornerDp.coerceAtMost(14.dp))
}

private fun Modifier.conversationRowMargins(style: ResolvedConversationListStyle): Modifier =
    when (style.layoutStyle) {
        ThemeListLayoutStyle.EDGE_TO_EDGE -> this
        ThemeListLayoutStyle.FLOATING_CARDS -> padding(horizontal = 12.dp, vertical = 4.dp)
        ThemeListLayoutStyle.GROUPED_CARDS -> padding(horizontal = 12.dp, vertical = 1.5.dp)
    }

@Composable
fun ConversationItem(
    modifier: Modifier = Modifier,
    conversation: ConversationModel,
    selected: Boolean = false,
    listStyle: ResolvedConversationListStyle? = null,
    rowBackgroundOverride: Color? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val title = conversation.displayName?.takeIf { it.isNotBlank() } ?: conversation.address
    val highTextContrast = LocalResolvedThemeRenderState.current?.highTextContrastEnabled ?: false
    val resolvedStyle = listStyle ?: resolveConversationListStyle(
        visuals = ThemeVisuals(),
        mode = LocalThemeMode.current,
        colorScheme = MaterialTheme.colorScheme,
        highTextContrastEnabled = highTextContrast,
    )
    ConversationRow(
        modifier, title, conversation.timestamp, conversation.snippet, conversation.unreadCount,
        conversation.isMms, conversation.hasMms, selected, resolvedStyle, rowBackgroundOverride,
        service = false, enabled = true, onClick = onClick, onLongClick = onLongClick,
    ) {
        SenderAvatar(
            identifier = conversation.address,
            avatarPath = conversation.avatarPath,
            avatarSha256 = conversation.avatarSha256,
            selected = selected,
        )
    }
}

@Composable
private fun ServiceMessagesPinnedRow(
    summary: ServiceMessageSummary,
    style: ResolvedConversationListStyle,
    enabled: Boolean,
    gesturesEnabled: Boolean,
    onOpen: () -> Unit,
    onRead: () -> Unit,
    onCollapse: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val swipe = remember {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { it * CONVERSATION_SWIPE_THRESHOLD_FRACTION }
    }
    val direction by remember(swipe) { derivedStateOf { swipe.dismissDirection } }
    LaunchedEffect(swipe.settledValue) {
        if (swipe.settledValue == SwipeToDismissBoxValue.EndToStart) {
            onCollapse()
            swipe.reset()
        }
    }
    Box {
        ConversationSwipeBox(
            state = swipe,
            rightSwipeEnabled = false,
            leftSwipeEnabled = true,
            gesturesEnabled = gesturesEnabled,
            backgroundContent = {
                if (direction != SwipeToDismissBoxValue.Settled) Box(
                    Modifier.fillMaxSize().conversationRowMargins(style).clip(style.rowShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterEnd) {
                    Text(stringResource(R.string.service_collapse), color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            },
        ) {
            val snippet = if (summary.latestIsMms) stringResource(R.string.conv_mms_snippet_prefix, summary.latestSnippet).trim()
                else summary.latestSnippet
            ConversationRow(
                Modifier, stringResource(R.string.service_title), summary.latestTimestamp,
                stringResource(R.string.service_snippet, summary.latestDisplayName, snippet), summary.unreadCount,
                isMms = false, hasMms = false, selected = false, resolvedStyle = style,
                rowBackgroundOverride = if (direction == SwipeToDismissBoxValue.Settled) null
                    else style.opaqueRowBackgroundColor,
                service = true, enabled = enabled, onClick = onOpen, onLongClick = { expanded = true },
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_service_messages),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (summary.unreadCount > 0) DropdownMenuItem(
                text = { Text(stringResource(R.string.conv_menu_mark_all_read)) },
                onClick = { expanded = false; onRead() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.service_collapse)) },
                onClick = { expanded = false; onCollapse() },
            )
        }
    }
}

@Composable
private fun ConversationRow(
    modifier: Modifier,
    title: String,
    timestamp: Long,
    snippet: String,
    unreadCount: Int,
    isMms: Boolean,
    hasMms: Boolean,
    selected: Boolean,
    resolvedStyle: ResolvedConversationListStyle,
    rowBackgroundOverride: Color?,
    service: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    avatar: @Composable () -> Unit,
) {
    val containerColor = rowBackgroundOverride ?: if (selected) {
        resolvedStyle.selectedRowBackgroundColor
    } else {
        resolvedStyle.rowBackgroundColor
    }
    val indicatorBorderColor = resolvedStyle.opaqueRowBackgroundColor
    val senderColor = if (selected) {
        resolvedStyle.selectedRowContentColor
    } else {
        resolvedStyle.senderColor
    }
    val timestampColor = if (selected) {
        resolvedStyle.selectedRowContentColor
    } else if (unreadCount > 0) {
        resolvedStyle.unreadTimestampColor
    } else {
        resolvedStyle.readTimestampColor
    }
    val summaryColor = if (selected) {
        resolvedStyle.selectedRowContentColor
    } else if (unreadCount > 0) {
        resolvedStyle.unreadSummaryColor
    } else {
        resolvedStyle.readSummaryColor
    }
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    val verticalPadding = when (resolvedStyle.density) {
        ThemeDensity.COMPACT -> 10.dp
        ThemeDensity.STANDARD -> 15.dp
        ThemeDensity.COMFORTABLE -> 20.dp
    }
    val rowShape = resolvedStyle.rowShape()
    val outerModifier = modifier.fillMaxWidth().conversationRowMargins(resolvedStyle)
    val borderModifier = if (resolvedStyle.dividerStyle == ThemeListDividerStyle.CARD_BORDER && !selected) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), rowShape)
    } else {
        Modifier
    }

    Column(modifier = outerModifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
                .clip(rowShape)
                .background(containerColor, rowShape)
                .then(borderModifier)
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = 16.dp, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                avatar()
                if (!selected && !service && unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(resolvedStyle.unreadIndicatorColor)
                            .align(Alignment.TopEnd)
                            .border(2.dp, indicatorBorderColor, CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = if (unreadCount > 0) MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold
                        ) else MaterialTheme.typography.bodyLarge,
                        color = senderColor,
                        maxLines = if (largeFont) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatTimeShort(timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = timestampColor,
                        softWrap = false,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasMms) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.conv_badge_mms),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isMms) {
                            stringResource(R.string.conv_mms_snippet_prefix, snippet).trim()
                        } else {
                            snippet
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = summaryColor,
                        maxLines = if (largeFont) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (service && unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        ServiceBadge(unreadCount)
                    }
                }
            }
        }
        if (resolvedStyle.dividerStyle == ThemeListDividerStyle.HAIRLINE &&
            resolvedStyle.layoutStyle == ThemeListLayoutStyle.EDGE_TO_EDGE
        ) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 80.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
fun HomeOverflowMenuButton(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    contentDescription: String,
    isDefaultSmsApp: Boolean,
    showDebugMenu: Boolean,
    onMockClicked: () -> Unit,
    onArchiveClicked: () -> Unit,
    onSpamClicked: () -> Unit,
    onMarkAllReadClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
    onSetDefaultSmsAppClicked: () -> Unit,
    onServicesClicked: (() -> Unit)? = null,
    serviceUnread: Int = 0,
) {
    val renderState = LocalResolvedThemeRenderState.current
    val menuCorner = (renderState?.shapes?.containerCornerDp ?: 20.dp).coerceIn(14.dp, 22.dp)
    val itemTextStyle = MaterialTheme.typography.bodyLarge.copy(
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val itemPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Box {
        IconButton(
            onClick = { onExpandedChange(true) },
            colors = if (expanded) {
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                IconButtonDefaults.iconButtonColors()
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = contentDescription,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            offset = DpOffset(x = 0.dp, y = 4.dp),
            shape = RoundedCornerShape(menuCorner),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(min = 204.dp),
        ) {
            if (!isDefaultSmsApp) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.conv_menu_set_default_sms_app),
                            style = itemTextStyle.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Message,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    contentPadding = itemPadding,
                    onClick = {
                        onExpandedChange(false)
                        onSetDefaultSmsAppClicked()
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    color = dividerColor,
                )
            }

            if (onServicesClicked != null) DropdownMenuItem(
                text = { Text(stringResource(R.string.service_title), style = itemTextStyle) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_service_messages), null, tint = MaterialTheme.colorScheme.primary)
                },
                trailingIcon = if (serviceUnread > 0) ({ ServiceBadge(serviceUnread) }) else null,
                contentPadding = itemPadding,
                onClick = { onExpandedChange(false); onServicesClicked() },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.conv_menu_mark_all_read),
                        style = itemTextStyle,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                contentPadding = itemPadding,
                onClick = {
                    onExpandedChange(false)
                    onMarkAllReadClicked()
                },
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                color = dividerColor,
            )

            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.conv_menu_archived_messages),
                        style = itemTextStyle,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                contentPadding = itemPadding,
                onClick = {
                    onExpandedChange(false)
                    onArchiveClicked()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.conv_menu_spam_blocking),
                        style = itemTextStyle,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                contentPadding = itemPadding,
                onClick = {
                    onExpandedChange(false)
                    onSpamClicked()
                },
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                color = dividerColor,
            )

            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.conv_action_settings),
                        style = itemTextStyle,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                contentPadding = itemPadding,
                onClick = {
                    onExpandedChange(false)
                    onSettingsClicked()
                },
            )
            if (showDebugMenu) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.conv_menu_mock),
                            style = itemTextStyle,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    contentPadding = itemPadding,
                    onClick = {
                        onExpandedChange(false)
                        onMockClicked()
                    },
                )
            }
        }
    }
}

@Composable
private fun ConversationSwipeAction.swipeLabel(unread: Boolean): String {
    return when (this) {
        ConversationSwipeAction.ARCHIVE -> stringResource(R.string.conv_swipe_archive)
        ConversationSwipeAction.DELETE -> stringResource(R.string.conv_action_delete)
        ConversationSwipeAction.TOGGLE_READ -> stringResource(
            if (unread) R.string.conv_swipe_mark_read else R.string.conv_swipe_mark_unread
        )
        ConversationSwipeAction.NONE -> ""
    }
}

private fun ConversationSwipeAction.swipeIcon(): ImageVector {
    return when (this) {
        ConversationSwipeAction.ARCHIVE -> Icons.Rounded.Archive
        ConversationSwipeAction.DELETE -> Icons.Rounded.Delete
        ConversationSwipeAction.TOGGLE_READ -> Icons.Rounded.DoneAll
        ConversationSwipeAction.NONE -> Icons.Rounded.Close
    }
}

fun formatTimeShort(timestamp: Long): String {
    val instant = Instant.ofEpochMilli(timestamp)
    val dateTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
    val now = LocalDateTime.now()

    val midnightToday = now.toLocalDate().atStartOfDay()
    val midnightThisWeek = midnightToday.minusDays(6)

    return when {
        // 今天：显示时间
        dateTime.isAfter(midnightToday) -> {
            dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
        }
        // 本周：显示星期
        dateTime.isAfter(midnightThisWeek) -> {
            val dayOfWeek = dateTime.dayOfWeek.value // 1 (Mon) to 7 (Sun)
            val dayResIds = listOf(
                R.string.conv_weekday_mon,
                R.string.conv_weekday_tue,
                R.string.conv_weekday_wed,
                R.string.conv_weekday_thu,
                R.string.conv_weekday_fri,
                R.string.conv_weekday_sat,
                R.string.conv_weekday_sun,
            )
            AppStrings.get(dayResIds[dayOfWeek - 1])
        }
        // 今年：显示月日
        dateTime.year == now.year -> {
            dateTime.format(
                DateTimeFormatter.ofPattern(
                    AppStrings.get(R.string.conv_date_pattern_month_day),
                    Locale.getDefault(),
                )
            )
        }
        // 去年及更早：显示年月日
        else -> {
            dateTime.format(
                DateTimeFormatter.ofPattern(
                    AppStrings.get(R.string.conv_date_pattern_year_month_day),
                    Locale.getDefault(),
                )
            )
        }
    }
}

@Composable
fun NewChatBottomSheet(
    onDismiss: () -> Unit,
    onNavigateToDetail: (Long, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var resolving by remember { mutableStateOf(false) }
    val valid = phoneNumber.any { it in '0'..'9' } &&
        phoneNumber.all { it in '0'..'9' || it.isWhitespace() || it == '+' || it == '-' }
    val showError = phoneNumber.isNotBlank() && !valid

    fun openConversation(number: String) {
        if (resolving) return
        resolving = true
        scope.launch {
            val threadId = getThreadIdForAddress(context, number)
            onDismiss()
            onNavigateToDetail(threadId, number)
        }
    }

    val next: () -> Unit = { if (valid) openConversation(phoneNumber.trim()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextField(
            value = phoneNumber,
            onValueChange = { phoneNumber = it },
            enabled = !resolving,
            label = { Text(stringResource(R.string.conv_recipient_label)) },
            placeholder = { Text(stringResource(R.string.conv_enter_phone_number)) },
            isError = showError,
            supportingText = if (showError) {
                { Text(stringResource(R.string.conv_invalid_phone_number)) }
            } else null,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { next() }),
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
        )
        Button(
            onClick = next,
            enabled = valid && !resolving,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(stringResource(R.string.conv_action_next))
        }
        PickRecipientButton(enabled = !resolving, onPicked = ::openConversation)
    }
}

@Composable
internal fun PickRecipientButton(enabled: Boolean = true, onPicked: (String) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var showContactPermissionDialog by remember { mutableStateOf(false) }
    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val number = withContext(Dispatchers.IO) {
                try {
                    val contactId = context.contentResolver.query(
                        uri, arrayOf(ContactsContract.Contacts._ID), null, null, null,
                    )?.use { if (it.moveToFirst()) it.getLong(0) else null }
                        ?: return@withContext null
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                        arrayOf(contactId.toString()),
                        "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
                    )?.use { if (it.moveToFirst()) it.getString(0) else null }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            if (number.isNullOrBlank()) {
                Toast.makeText(context, R.string.conv_contact_number_unavailable, Toast.LENGTH_SHORT).show()
            } else {
                onPicked(number)
            }
        }
    }

    fun launchContactPicker() {
        try {
            contactPickerLauncher.launch(null)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, R.string.conv_contact_number_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    val contactPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchContactPicker()
        } else {
            Toast.makeText(
                context,
                resources.getString(R.string.conv_contacts_permission_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val contactDefaultSmsAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (context.isDefaultSmsApp()) {
            contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    fun requestContactPermissionAfterDefaultPrompt() {
        if (context.isDefaultSmsApp()) {
            contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        } else {
            contactDefaultSmsAppLauncher.launch(context.createDefaultSmsAppRequestIntent())
        }
    }

    OutlinedButton(
        enabled = enabled,
        onClick = {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                launchContactPicker()
            } else {
                showContactPermissionDialog = true
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(stringResource(R.string.conv_pick_contact))
    }

    if (showContactPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showContactPermissionDialog = false },
            title = { Text(stringResource(R.string.conv_contacts_permission_title)) },
            text = {
                Text(stringResource(R.string.conv_contacts_permission_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showContactPermissionDialog = false
                        requestContactPermissionAfterDefaultPrompt()
                    }
                ) {
                    Text(stringResource(R.string.conv_action_request_permission))
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactPermissionDialog = false }) {
                    Text(stringResource(R.string.conv_action_later))
                }
            }
        )
    }
}

private suspend fun getThreadIdForAddress(context: Context, address: String): Long =
    withContext(Dispatchers.IO) {
        try {
            Telephony.Threads.getOrCreateThreadId(context, setOf(address))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 保留按号码编辑的入口，与外部发信一致。
            -1L
        }
    }
