package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import kotlin.time.Duration.Companion.milliseconds

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import kotlinx.coroutines.flow.collectLatest
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.ComposeSmsActivity
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.repository.ConversationContentFilter
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.ResolvedThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.ui.component.AppErrorState
import vip.mystery0.pixel.text.ui.message.MessageItem
import vip.mystery0.pixel.text.ui.theme.HighTextContrastMonitor
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.LocalSystemColorScheme
import vip.mystery0.pixel.text.ui.theme.LocalThemeLibrary
import vip.mystery0.pixel.text.ui.theme.LocalThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemedBackdropOverlay
import vip.mystery0.pixel.text.ui.theme.rememberConversationBackgroundSeedColor
import vip.mystery0.pixel.text.ui.theme.rememberResolvedThemeBackground
import vip.mystery0.pixel.text.ui.theme.resolveThemeRenderState
import vip.mystery0.pixel.text.viewmodel.ConversationDetailViewModel
import vip.mystery0.pixel.text.viewmodel.DeleteMessageResultEvent
import vip.mystery0.pixel.text.viewmodel.ManualSpamCheckState
import vip.mystery0.pixel.text.viewmodel.PersonalLearningViewModel
import vip.mystery0.pixel.text.domain.hub.LearningFeedback
import vip.mystery0.pixel.text.viewmodel.MessageUiState

@Composable
fun ConversationDetailScreen(
    threadId: Long,
    address: String,
    targetMessageId: Long? = null,
    requestedContentFilter: ConversationContentFilter = ConversationContentFilter.NORMAL,
    onNavigateBack: () -> Unit,
    onNavigateToSampleSubmission: (
        content: String,
        sender: String,
        category: String,
    ) -> Unit,
    onNavigateToLearningContribution: (String, String, String, LearningFeedback?) -> Unit,
    onNavigateToPersonalLearning: () -> Unit,
    onNavigateToSenderWhitelist: () -> Unit,
    onNavigateToKeywordSpam: () -> Unit,
    learningViewModel: PersonalLearningViewModel = koinViewModel(),
    onOpenMmsPart: (vip.mystery0.pixel.text.domain.model.mms.MmsPartKey) -> Unit = {},
    isTablet: Boolean = false,
    initialMessageText: String = "",
    viewModel: ConversationDetailViewModel = koinViewModel(),
    settingsRepository: AppSettingsRepository = koinInject(),
    themeLibraryRepository: ThemeLibraryRepository = koinInject(),
    themeAssetRepository: ThemeAssetRepository = koinInject(),
    highTextContrastMonitor: HighTextContrastMonitor = koinInject(),
) {
    val appSettings by settingsRepository.settings.collectAsState()
    val library = LocalThemeLibrary.current
    val mode = LocalThemeMode.current
    val monitoredHighTextContrast by highTextContrastMonitor.enabled.collectAsState()
    val highTextContrast = LocalResolvedThemeRenderState.current?.highTextContrastEnabled
        ?: monitoredHighTextContrast
    val systemColorScheme = LocalSystemColorScheme.current ?: MaterialTheme.colorScheme
    val activeTheme = library.activeTheme()
    val visuals = remember(activeTheme) { activeTheme.effectiveVisuals() }
    val rawDetailBackgroundRef = remember(visuals, mode, highTextContrast) {
        if (highTextContrast) {
            null
        } else {
            visuals.resolveBackground(ThemeBackgroundScope.DETAIL, mode).image
        }
    }
    val loadedDetailBackground = rememberResolvedThemeBackground(
        reference = rawDetailBackgroundRef,
        themeAssetRepository = themeAssetRepository,
        revisionKey = activeTheme.revision,
    )
    val backgroundSeedResult = rememberConversationBackgroundSeedColor(
        background = loadedDetailBackground,
        enabled = visuals.detail.tintFromBackgroundImage && !highTextContrast,
    )
    val defaultInputPlaceholder = stringResource(R.string.domain_default_input_placeholder)
    val renderState = remember(
        visuals,
        library.readingPreferences,
        mode,
        systemColorScheme,
        highTextContrast,
        backgroundSeedResult.seedColor,
        defaultInputPlaceholder,
        loadedDetailBackground,
    ) {
        resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = library.readingPreferences,
            mode = mode,
            systemColorScheme = systemColorScheme,
            highTextContrastEnabled = highTextContrast,
            detailBackgroundSeedColor = backgroundSeedResult.seedColor,
            defaultInputPlaceholder = defaultInputPlaceholder,
            isAssetAvailable = { ref -> loadedDetailBackground.isAssetAvailableFor(ref) },
        )
    }
    val detailStyle = renderState.detailStyle
    val baseTypography = MaterialTheme.typography
    val detailTypography = remember(renderState.typography, baseTypography) {
        renderState.typography.applyTo(baseTypography)
    }
    val detailShapes = remember(renderState.shapes) {
        renderState.shapes.toMaterialShapes()
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalResolvedThemeRenderState provides renderState,
    ) {
    MaterialExpressiveTheme(
        colorScheme = renderState.detailColorScheme,
        shapes = detailShapes,
        typography = detailTypography,
    ) {
    val effectiveContentFilter = if (appSettings.spamIsolationEnabled) {
        requestedContentFilter
    } else {
        ConversationContentFilter.ALL
    }
    LaunchedEffect(threadId, address, effectiveContentFilter) {
        viewModel.loadThread(threadId, address, effectiveContentFilter)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startObservingTelephony()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopObservingTelephony()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.startObservingTelephony()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            viewModel.stopObservingTelephony()
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val latestReceivedSubId by viewModel.latestReceivedSubId.collectAsState()
    // 状态属于会话页面，而不是会被 Loading/Error 替换的列表分支。
    val listState = rememberSaveable(threadId, address, effectiveContentFilter, saver = LazyListState.Saver) {
        LazyListState()
    }
    var scrollAnchorId by rememberSaveable(threadId, address, effectiveContentFilter) { mutableStateOf<Long?>(null) }
    var scrollAnchorOffset by rememberSaveable(threadId, address, effectiveContentFilter) { mutableIntStateOf(0) }
    var scrollAnchorIndex by rememberSaveable(threadId, address, effectiveContentFilter) { mutableIntStateOf(0) }
    var restoreScroll by rememberSaveable(threadId, address, effectiveContentFilter) { mutableStateOf(false) }
    var resumeGeneration by remember { mutableIntStateOf(0) }
    val positionMessages by rememberUpdatedState((uiState as? MessageUiState.Success)?.messages.orEmpty())
    if (remember(positionMessages) { positionMessages.any { it.isMms } }) {
        vip.mystery0.pixel.text.ui.message.mms.MmsPlaybackSession(koinInject())
    }
    DisposableEffect(lifecycleOwner, listState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && !restoreScroll) {
                positionMessages.getOrNull(listState.firstVisibleItemIndex)?.let { message ->
                    scrollAnchorId = message.id
                    scrollAnchorIndex = listState.firstVisibleItemIndex
                    scrollAnchorOffset = listState.firstVisibleItemScrollOffset
                    restoreScroll = true
                }
            }
            if (event == Lifecycle.Event.ON_RESUME) resumeGeneration++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(restoreScroll, resumeGeneration, uiState is MessageUiState.Success) {
        if (!restoreScroll || uiState !is MessageUiState.Success ||
            !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        val anchor = scrollAnchorId ?: return@LaunchedEffect
        // 按消息身份恢复，新增消息插入列表头部时也不会落到另一条消息。
        val anchorIndex = viewModel.loadUntilMessage(anchor)
        withFrameNanos { }
        val messages = positionMessages
        if (messages.isNotEmpty()) {
            val index = messages.indexOfFirst { it.id == anchor }.takeIf { it >= 0 }
                ?: (anchorIndex ?: scrollAnchorIndex).coerceIn(messages.indices)
            listState.scrollToItem(index, scrollAnchorOffset)
        }
        restoreScroll = false
    }

    val conversationTitle by viewModel.conversationTitle.collectAsState()
    val smsSender: vip.mystery0.pixel.text.sms.SmsSendCoordinator = koinInject()
    val smsSendStates by smsSender.states.collectAsState()
    val manualSpamChecks by viewModel.manualSpamChecks.collectAsState()
    val newMessageKeys by viewModel.newMessageKeys.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val outgoingRepository: vip.mystery0.pixel.text.data.repository.OutgoingMmsRepository = koinInject()
    val outgoing by remember(outgoingRepository) { outgoingRepository.observeMessages() }.collectAsState(emptyList())
    val selectedMessageIds = remember { mutableStateListOf<Long>() }
    BackHandler(enabled = selectedMessageIds.isNotEmpty()) {
        selectedMessageIds.clear()
    }
    // 详情信息复用彩信附件路由，partId 为 -1 时进入消息详情页。
    val openMessageDetail: (vip.mystery0.pixel.text.domain.model.MessageModel) -> Unit = { message ->
        val transport = if (message.isMms)
            vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.MMS
        else vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.SMS
        onOpenMmsPart(vip.mystery0.pixel.text.domain.model.mms.MmsPartKey(
            vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey(
                transport, if (message.isMms) -message.id else message.id), -1))
    }
    var highlightedMessageId by remember(threadId, targetMessageId) {
        mutableStateOf<Long?>(null)
    }
    var locatedTargetMessageId by rememberSaveable(threadId, targetMessageId) {
        mutableStateOf<Long?>(null)
    }
    var deleteCandidateMessageIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showAddressInTitle by remember(threadId, address) {
        mutableStateOf(false)
    }
    var textScale by remember { mutableFloatStateOf(detailStyle.textScale) }
    var isZoomGestureActive by remember { mutableStateOf(false) }
    // Monotonic attempt id for pinch-scale persistence.
    var textScalePersistGeneration by remember { mutableIntStateOf(0) }
    // Last attempt whose success/failure UI handling finished; when behind persist generation,
    // ignore older StateFlow emissions so a slower prior save cannot clobber a newer preview.
    var textScaleResolvedGeneration by remember { mutableIntStateOf(0) }
    // Latest persist generation that failed during an active pinch and still needs end-of-gesture
    // consumption (Snackbar + optional rollback). 0 means none pending. Stale older generations
    // are ignored when a newer persistGeneration is current.
    var textScalePendingFailureGeneration by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(detailStyle.textScale) {
        if (!isZoomGestureActive &&
            textScalePersistGeneration == textScaleResolvedGeneration
        ) {
            textScale = detailStyle.textScale
        }
    }
    val zoomGestureModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var zoomActive = false
            val startScale = textScale
            var gestureScale = startScale
            do {
                val event = awaitPointerEvent()
                val multiTouch = event.changes.count { it.pressed } > 1
                if (multiTouch) {
                    isZoomGestureActive = true
                    val zoom = event.calculateZoom()
                    if (zoom != 1f) {
                        val updatedScale = (gestureScale * zoom)
                            .coerceIn(
                                MIN_CONVERSATION_DETAIL_TEXT_SCALE,
                                MAX_CONVERSATION_DETAIL_TEXT_SCALE,
                            )
                        if (updatedScale != gestureScale) {
                            gestureScale = updatedScale
                            textScale = updatedScale
                        }
                        zoomActive = true
                    }
                    if (zoomActive) {
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
            isZoomGestureActive = false

            // Consume pending latest failure exactly once before any new persist generation.
            val pendingFailureGeneration = textScalePendingFailureGeneration
            val hasReplacementWrite = zoomActive && gestureScale != startScale
            if (pendingFailureGeneration != 0 &&
                pendingFailureGeneration == textScalePersistGeneration &&
                pendingFailureGeneration > textScaleResolvedGeneration
            ) {
                if (!hasReplacementWrite) {
                    textScale =
                        themeLibraryRepository.library.value.readingPreferences.textScale
                }
                textScaleResolvedGeneration = pendingFailureGeneration
                textScalePendingFailureGeneration = 0
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.conv_text_scale_save_failed))
                }
            }

            if (hasReplacementWrite) {
                val finalScale = gestureScale
                val persistGeneration = textScalePersistGeneration + 1
                textScalePersistGeneration = persistGeneration
                // Persistence itself is non-cancellable inside the repository.
                // Failure UI uses an explicit pending-failure state machine (no LaunchedEffect).
                coroutineScope.launch {
                    val result = themeLibraryRepository.update { latest ->
                        latest.copy(
                            readingPreferences = latest.readingPreferences.copy(
                                textScale = finalScale,
                            )
                        )
                    }
                    // Stale failures/successes from generations older than current are ignored.
                    if (persistGeneration != textScalePersistGeneration) {
                        return@launch
                    }
                    if (result.isFailure) {
                        if (isZoomGestureActive) {
                            // Defer until gesture end; do not mark resolved yet.
                            textScalePendingFailureGeneration = persistGeneration
                        } else {
                            textScale =
                                themeLibraryRepository.library.value.readingPreferences.textScale
                            textScaleResolvedGeneration = persistGeneration
                            textScalePendingFailureGeneration = 0
                            snackbarHostState.showSnackbar(resources.getString(R.string.conv_text_scale_save_failed))
                        }
                    } else {
                        textScaleResolvedGeneration = persistGeneration
                        if (textScalePendingFailureGeneration == persistGeneration) {
                            textScalePendingFailureGeneration = 0
                        }
                    }
                }
            }
        }
    }
    val selectedMessage = if (selectedMessageIds.size == 1) {
        (uiState as? MessageUiState.Success)
            ?.messages
            ?.firstOrNull { it.id == selectedMessageIds.first() }
    } else {
        null
    }
    val selectedSpamCheckState = selectedMessage?.let { manualSpamChecks[it.id] }
    val canCheckSelectedSpam =
        selectedMessage != null &&
                selectedMessage.content.isNotBlank() &&
                selectedMessage.spamScore < 0f &&
                selectedSpamCheckState !is ManualSpamCheckState.Checking
    val canToggleConversationTitle =
        conversationTitle.isNotBlank() && conversationTitle != address
    val topBarTitle = when {
        showAddressInTitle && address.isNotBlank() -> address
        conversationTitle.isNotBlank() -> conversationTitle
        else -> address
    }
    val canReportSelectedSample = selectedMessage?.content?.isNotBlank() == true
    val correctableMessage = selectedMessage?.takeIf { !it.isMms && it.content.isNotBlank() }

    fun correctSelectedMessage() {
        correctableMessage?.let { message ->
            learningViewModel.begin(message)
            selectedMessageIds.clear()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.deleteMessageResultEvents.collect { event ->
            when (event) {
                is DeleteMessageResultEvent.Success -> {
                    val message = if (event.count > 0) {
                        resources.getString(R.string.conv_deleted_messages_count, event.count)
                    } else {
                        resources.getString(R.string.conv_no_messages_deleted)
                    }
                    snackbarHostState.showSnackbar(message)
                }

                is DeleteMessageResultEvent.Failure -> {
                    snackbarHostState.showSnackbar(event.reason)
                }
            }
        }
    }

    PersonalLearningDialog(
        viewModel = learningViewModel,
        onOpenWhitelist = onNavigateToSenderWhitelist,
        onOpenKeywords = onNavigateToKeywordSpam,
    )

    LaunchedEffect(learningViewModel) {
        learningViewModel.savedEvents.collectLatest { event ->
            event.contribution?.let { draft ->
                snackbarHostState.currentSnackbarData?.dismiss()
                onNavigateToLearningContribution(
                    draft.content,
                    draft.sender.ifBlank { address },
                    draft.category,
                    draft.feedback,
                )
                return@collectLatest
            }
            val text = resources.getString(
                when (event.ruleConflict) {
                    vip.mystery0.pixel.text.viewmodel.LearningRuleConflict.WHITELIST ->
                        R.string.conv_learning_saved_whitelist
                    vip.mystery0.pixel.text.viewmodel.LearningRuleConflict.KEYWORD ->
                        R.string.conv_learning_saved_keyword
                    null -> R.string.conv_learning_saved
                }
            )
            val result = snackbarHostState.showSnackbar(
                message = text,
                actionLabel = resources.getString(R.string.conv_learning_view_action),
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onNavigateToPersonalLearning()
            }
        }
    }

    val hasEffectiveBackground =
        !detailStyle.customizationSuppressed && detailStyle.background.hasVisualBackdrop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (hasEffectiveBackground) {
            ThemeBackgroundLayer(
                backgroundStyle = detailStyle.background,
                loadedImage = loadedDetailBackground,
                mode = mode,
                modifier = Modifier.matchParentSize(),
            )
        }
        val horizontalInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(scrollableState = listState)
        val seamless = renderState.chrome.surfaceBlend == ThemeSurfaceBlend.SEAMLESS
        Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = horizontalInsets,
        snackbarHost = { SnackbarHost(snackbarHostState) { Snackbar(it) } },
        topBar = {
            if (selectedMessageIds.isNotEmpty()) {
                TopAppBar(
                    title = { Text(selectedMessageIds.size.toString()) },
                    navigationIcon = {
                        IconButton(onClick = { selectedMessageIds.clear() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.conv_cd_clear_selection))
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            val clipboardManager =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            if (uiState is MessageUiState.Success) {
                                val state = uiState as MessageUiState.Success
                                val texts = state.messages.filter { it.id in selectedMessageIds }
                                    .map { it.content }
                                // SDK 的 getter 可空而 setter 非空，Kotlin 无法使用属性赋值。
                                @Suppress("UsePropertyAccessSyntax")
                                clipboardManager.setPrimaryClip(
                                    ClipData.newPlainText(
                                        resources.getString(R.string.conv_clipboard_label),
                                        texts.joinToString("\n")
                                    )
                                )
                            }
                            selectedMessageIds.clear()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.conv_cd_copy))
                        }
                        IconButton(onClick = {
                            deleteCandidateMessageIds = selectedMessageIds.toSet()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.conv_cd_delete))
                        }
                        if (correctableMessage != null) {
                            IconButton(onClick = ::correctSelectedMessage) {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = stringResource(R.string.conv_learning_correct_action),
                                )
                            }
                        }
                        if (selectedMessageIds.size == 1) {
                            var showMoreMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { showMoreMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.conv_cd_more))
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_message_details)) },
                                        enabled = selectedMessage != null,
                                        onClick = {
                                            showMoreMenu = false
                                            selectedMessageIds.clear()
                                            selectedMessage?.let(openMessageDetail)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_check_spam)) },
                                        enabled = canCheckSelectedSpam,
                                        onClick = {
                                            showMoreMenu = false
                                            selectedMessage?.let { viewModel.checkSpamOnce(it) }
                                            selectedMessageIds.clear()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_adjust_category)) },
                                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                                        enabled = correctableMessage != null,
                                        onClick = {
                                            showMoreMenu = false
                                            correctSelectedMessage()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_contribute_sample)) },
                                        enabled = canReportSelectedSample,
                                        onClick = {
                                            showMoreMenu = false
                                            selectedMessage?.let { message ->
                                                learningViewModel.prepareContribution(message, address) { content, sender, category, feedback ->
                                                    if (feedback != null) {
                                                        onNavigateToLearningContribution(content, sender, category, feedback)
                                                    } else {
                                                        onNavigateToSampleSubmission(content, sender, category)
                                                    }
                                                }
                                            }
                                            selectedMessageIds.clear()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_share)) },
                                        onClick = {
                                            showMoreMenu = false
                                            if (uiState is MessageUiState.Success) {
                                                val state = uiState as MessageUiState.Success
                                                val text =
                                                    state.messages.find { it.id == selectedMessageIds.first() }?.content
                                                        ?: ""
                                                val sendIntent = Intent().apply {
                                                    action = Intent.ACTION_SEND
                                                    putExtra(Intent.EXTRA_TEXT, text)
                                                    type = "text/plain"
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        sendIntent,
                                                        null
                                                    )
                                                )
                                            }
                                            selectedMessageIds.clear()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.conv_menu_forward)) },
                                        onClick = {
                                            showMoreMenu = false
                                            selectedMessage?.let { message ->
                                                val forwardIntent = Intent(
                                                    context,
                                                    ComposeSmsActivity::class.java
                                                ).apply {
                                                    action = Intent.ACTION_SENDTO
                                                    data = "smsto:".toUri()
                                                    putExtra("sms_body", message.content)
                                                    putExtra(Intent.EXTRA_TEXT, message.content)
                                                }
                                                context.startActivity(forwardIntent)
                                            }
                                            selectedMessageIds.clear()
                                        }
                                    )
                                }
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = topBarTitle,
                            modifier = Modifier.clickable(
                                enabled = canToggleConversationTitle,
                                onClick = {
                                    showAddressInTitle = !showAddressInTitle
                                }
                            )
                        )
                    },
                    navigationIcon = {
                        if (!isTablet) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.conv_cd_back)
                                )
                            }
                        }
                    },
                    actions = {
                        ConversationWhitelistAction(sender = address, snackbar = snackbarHostState)
                        IconButton(
                            onClick = {
                                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                    data = "tel:${Uri.encode(address)}".toUri()
                                }
                                runCatching {
                                    context.startActivity(dialIntent)
                                }.onFailure {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(resources.getString(R.string.conv_unable_open_dialer))
                                    }
                                }
                            },
                            enabled = address.isNotBlank()
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.conv_cd_call))
                        }
                        if (appSettings.serviceMessagesFoldEnabled && threadId > 0 &&
                            effectiveContentFilter != ConversationContentFilter.SPAM
                        ) {
                            ConversationServiceMenu(threadId, snackbarHostState)
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = if (seamless) MaterialTheme.colorScheme.background
                            else MaterialTheme.colorScheme.surfaceContainer,
                    )
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (hasEffectiveBackground) androidx.compose.ui.graphics.Color.Transparent
                        else MaterialTheme.colorScheme.background,
                    )
                    .windowInsetsPadding(horizontalInsets),
            ) {
                outgoing.filter { !it.deleted && it.sourceId == null && it.snapshot.recipientAddress == vip.mystery0.pixel.text.mms.outgoing.MmsRecipient.normalize(address) }
                    .forEach { vip.mystery0.pixel.text.ui.message.mms.OutgoingMmsStatus(it) }
                vip.mystery0.pixel.text.ui.message.mms.MessageComposer(
                    recipient = address,
                    preferredSubId = if (appSettings.replyFollowReceivedSimEnabled) latestReceivedSubId else null,
                    initialBody = initialMessageText,
                    isExternalInput = initialMessageText.isNotEmpty(),
                    sessionKey = "$threadId-$address",
                    containerColor = detailStyle.inputArea.backgroundColor,
                    cornerRadiusDp = detailStyle.inputArea.cornerDp,
                    borderEnabled = detailStyle.inputArea.borderEnabled,
                    sendButtonColor = detailStyle.inputArea.sendButtonColor,
                    hasVisualBackdrop = hasEffectiveBackground,
                    metaBackdropOpacity = detailStyle.originalMessage.metaBackdropOpacity,
                    placeholder = detailStyle.inputPlaceholder,
                    onSubmitted = {
                        // 发送是新的定位意图，不再恢复从附件选择器返回时的旧锚点。
                        restoreScroll = false
                        coroutineScope.launch { listState.animateScrollToItem(0) }
                    },
                )
                Spacer(
                    modifier = Modifier.windowInsetsBottomHeight(
                        WindowInsets.navigationBars.union(WindowInsets.ime)
                    )
                )
            }
        },
        containerColor = if (hasEffectiveBackground) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background
    ) { paddingValues ->
        when (val state = uiState) {
            is MessageUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }

            is MessageUiState.Error -> {
                AppErrorState(
                    message = stringResource(R.string.conv_load_failed, state.message),
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    onRetry = { viewModel.loadThread(threadId, address, effectiveContentFilter) },
                )
            }

            is MessageUiState.Success -> {
                val entranceMessageKeys = remember(state.messages, newMessageKeys) {
                    if (newMessageKeys.isEmpty()) emptySet() else {
                        state.messages.mapTo(mutableSetOf()) { it.stableKey } intersect newMessageKeys
                    }
                }
                val hasNewSentMessage = remember(state.messages, entranceMessageKeys) {
                    entranceMessageKeys.isNotEmpty() && state.messages.any { message ->
                        message.stableKey in entranceMessageKeys && !message.isReceived
                    }
                }
                LaunchedEffect(entranceMessageKeys, hasNewSentMessage) {
                    if (entranceMessageKeys.isEmpty()) return@LaunchedEffect
                    if (restoreScroll || !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        viewModel.consumeNewMessageKeys(entranceMessageKeys)
                        return@LaunchedEffect
                    }
                    if (hasNewSentMessage || listState.firstVisibleItemIndex <= 1) {
                        listState.animateScrollToItem(0)
                    }
                    viewModel.consumeNewMessageKeys(entranceMessageKeys)
                }

                LaunchedEffect(targetMessageId) {
                    val targetId = targetMessageId ?: return@LaunchedEffect
                    if (locatedTargetMessageId == targetId) return@LaunchedEffect
                    val targetIndex = viewModel.loadUntilMessage(targetId)
                    if (targetIndex == null) {
                        snackbarHostState.showSnackbar(resources.getString(R.string.conv_original_message_not_found))
                        return@LaunchedEffect
                    }

                    listState.animateScrollToItem(targetIndex)
                    locatedTargetMessageId = targetId
                    highlightedMessageId = targetId
                    delay(TARGET_MESSAGE_HIGHLIGHT_DURATION_MILLIS.milliseconds)
                    highlightedMessageId = null
                }

                LaunchedEffect(listState, state.messages.size) {
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
                        .collect { lastIndex ->
                            if (lastIndex != null && lastIndex >= state.messages.size - 5) {
                                viewModel.loadMore()
                            }
                        }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .then(zoomGestureModifier)
                ) {
                    if (state.messages.isEmpty()) {
                        ThemedBackdropOverlay(hasBackgroundImage = hasEffectiveBackground) {
                            AppEmptyState(stringResource(R.string.conv_empty_messages))
                        }
                    }
                    val messageSpacing = when (detailStyle.originalMessage.bubbleDensity) {
                        ThemeDensity.COMPACT -> 14.dp
                        ThemeDensity.STANDARD -> 22.dp
                        ThemeDensity.COMFORTABLE -> 30.dp
                    }
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !isZoomGestureActive,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(messageSpacing),
                        reverseLayout = true
                    ) {
                        items(
                            items = state.messages,
                            key = { it.stableKey }
                        ) { message ->
                            val isSelected = selectedMessageIds.contains(message.id)
                            val allowTextSelection = isSelected && selectedMessageIds.size == 1
                            val isTargetHighlighted = highlightedMessageId == message.id
                            Column(Modifier.animateItem().fillMaxWidth(), horizontalAlignment = Alignment.End) {
                            MessageItem(
                                message = message,
                                selectionMode = selectedMessageIds.isNotEmpty(),
                                allowTextSelection = allowTextSelection,
                                onOpenMmsPart = onOpenMmsPart,
                                isSelected = isSelected,
                                isHighlighted = isTargetHighlighted,
                                textScale = textScale,
                                originalMessageStyle = detailStyle.originalMessage,
                                showSimInfo = detailStyle.showSimInfo,
                                manualSpamCheckState = manualSpamChecks[message.id],
                                onCheckSpam = { viewModel.checkSpamOnce(message) },
                                onClick = {
                                    if (selectedMessageIds.isNotEmpty()) {
                                        if (isSelected) {
                                            selectedMessageIds.remove(message.id)
                                        } else {
                                            selectedMessageIds.add(message.id)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (selectedMessageIds.isEmpty()) {
                                        // 首次长按，进入多选模式
                                        selectedMessageIds.add(message.id)
                                    } else {
                                        // 已在多选模式，长按也切换选中状态
                                        if (isSelected) {
                                            selectedMessageIds.remove(message.id)
                                        } else {
                                            selectedMessageIds.add(message.id)
                                        }
                                    }
                                },
                                onDoubleClick = { openMessageDetail(message) },
                                interactionEnabled = !isZoomGestureActive,
                                timeDisplayFormat = appSettings.messageTimeDisplayFormat,
                                showSpamContentByDefault =
                                    appSettings.showSpamContentByDefault,
                                showVerificationCodeContentByDefault =
                                    appSettings.showVerificationCodeContentByDefault,
                                animateEntrance = message.stableKey in entranceMessageKeys,
                            )
                            if (!message.isMms) smsSendStates[message.id]?.let { status ->
                                Text(
                                    if (status == vip.mystery0.pixel.text.sms.SmsSendCoordinator.State.SENT) {
                                        stringResource(R.string.conv_sms_sent)
                                    } else {
                                        status.label
                                    },
                                    modifier = Modifier.padding(top = 4.dp, end = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status == vip.mystery0.pixel.text.sms.SmsSendCoordinator.State.UNKNOWN ||
                                        status == vip.mystery0.pixel.text.sms.SmsSendCoordinator.State.FAILED)
                                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (message.isMms) outgoing.firstOrNull { !it.deleted && it.providerReady && it.sourceId == -message.id }?.let {
                                vip.mystery0.pixel.text.ui.message.mms.OutgoingMmsStatus(it)
                            }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (deleteCandidateMessageIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteCandidateMessageIds = emptySet() },
            title = { Text(stringResource(R.string.conv_delete_messages_title)) },
            text = { Text(stringResource(R.string.conv_delete_messages_message, deleteCandidateMessageIds.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = deleteCandidateMessageIds
                        deleteCandidateMessageIds = emptySet()
                        selectedMessageIds.clear()
                        viewModel.deleteMessages(selected)
                    }
                ) {
                    Text(stringResource(R.string.conv_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidateMessageIds = emptySet() }) {
                    Text(stringResource(R.string.conv_action_cancel))
                }
            }
        )
    }
    }
    }
}


private const val TARGET_MESSAGE_HIGHLIGHT_DURATION_MILLIS = 1_100L
