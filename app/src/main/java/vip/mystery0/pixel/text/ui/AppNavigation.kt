package vip.mystery0.pixel.text.ui

import android.net.Uri
import vip.mystery0.pixel.text.domain.hub.LearningFeedback
import vip.mystery0.pixel.text.ui.screen.PersonalLearningScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import vip.mystery0.pixel.text.domain.hub.isValidSampleReportId
import vip.mystery0.pixel.text.ui.screen.SampleReportListScreen
import vip.mystery0.pixel.text.ui.screen.SpamLearningGuideScreen
import vip.mystery0.pixel.text.ui.screen.SampleReportDetailScreen
import vip.mystery0.pixel.text.ui.screen.SAMPLE_REPORT_REFRESH_REQUESTED
import vip.mystery0.pixel.text.viewmodel.SampleReportListViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.domain.repository.ConversationContentFilter
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.ui.message.search.SearchScreen
import vip.mystery0.pixel.text.ui.screen.ArchivedConversationListScreen
import vip.mystery0.pixel.text.ui.screen.ConversationDetailScreen
import vip.mystery0.pixel.text.ui.screen.HomeScreen
import vip.mystery0.pixel.text.ui.screen.KeywordSpamSettingsScreen
import vip.mystery0.pixel.text.ui.screen.NotificationActionSettingsScreen
import vip.mystery0.pixel.text.ui.screen.SAMPLE_SUBMISSION_DRAFT_CATEGORY
import vip.mystery0.pixel.text.ui.screen.SAMPLE_SUBMISSION_DRAFT_CONTENT
import vip.mystery0.pixel.text.ui.screen.SAMPLE_SUBMISSION_DRAFT_SENDER
import vip.mystery0.pixel.text.ui.screen.SampleSubmissionScreen
import vip.mystery0.pixel.text.ui.screen.SettingsScreen
import vip.mystery0.pixel.text.ui.screen.DeveloperSupportScreen
import vip.mystery0.pixel.text.ui.screen.DiagnosticReportScreen
import vip.mystery0.pixel.text.ui.screen.OpenSourceScreen
import vip.mystery0.pixel.text.ui.screen.SmsNotificationIconSettingsScreen
import vip.mystery0.pixel.text.ui.screen.AppIdentitySettingsScreen
import vip.mystery0.pixel.text.ui.screen.SpamConversationListScreen
import vip.mystery0.pixel.text.ui.screen.SwipeActionSettingsScreen
import vip.mystery0.pixel.text.ui.screen.theme.ThemeEditorScreen
import vip.mystery0.pixel.text.ui.screen.theme.ThemeExportSheet
import vip.mystery0.pixel.text.ui.screen.theme.ThemeImportScreen
import vip.mystery0.pixel.text.ui.screen.theme.ThemeLibraryScreen
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec

/**
 * 通知点击等外部入口带过来的会话跳转目标。
 */
data class ConversationDeepLink(
    val threadId: Long,
    val address: String,
    val isSpam: Boolean = false,
)

data class SettingsDeepLink(
    val triggerResourceUpdateCheck: Boolean,
    val triggerSenderProfileUpdateCheck: Boolean = false,
    val requestId: Long,
)

private const val SPAM_LEARNING_GUIDE_ROUTE = "spam_learning_guide"

@Composable
fun AppNavigation(
    pendingDeepLink: ConversationDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
    pendingSettingsDeepLink: SettingsDeepLink? = null,
    onSettingsDeepLinkConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val currentEntry by navController.currentBackStackEntryAsState()
    val settingsRepository = koinInject<AppSettingsRepository>()
    val settings by settingsRepository.settings.collectAsState()
    val backupRepository = koinInject<vip.mystery0.pixel.text.domain.backup.BackupRepository>()
    val backupState by backupRepository.state.collectAsState()
    var showRestoreNotice by remember { mutableStateOf(backupState.restoreProtected) }
    if (showRestoreNotice) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRestoreNotice = false },
            title = { androidx.compose.material3.Text(stringResource(R.string.settings_restore_unfinished_title)) },
            text = { androidx.compose.material3.Text(stringResource(R.string.settings_restore_unfinished_body)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                showRestoreNotice = false
                navController.navigate("backup_restore")
            }) { androidx.compose.material3.Text(stringResource(R.string.settings_restore_unfinished_confirm)) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showRestoreNotice = false }) { androidx.compose.material3.Text(stringResource(R.string.settings_action_later)) } },
        )
    }
    var updateRequest by remember { mutableStateOf<SettingsDeepLink?>(null) }

    // 收到外部 deep link 时，直接跳转到对应会话详情
    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        navController.navigate(
            conversationDetailRoute(
                link.threadId,
                link.address,
                contentFilter = if (link.isSpam) {
                    ConversationContentFilter.SPAM
                } else {
                    ConversationContentFilter.NORMAL
                },
            )
        )
        onDeepLinkConsumed()
    }

    // 资源更新通知只进入设置页，并把一次性检查请求交给设置页处理。
    LaunchedEffect(pendingSettingsDeepLink) {
        val link = pendingSettingsDeepLink ?: return@LaunchedEffect
        updateRequest = link.takeIf { it.triggerResourceUpdateCheck || it.triggerSenderProfileUpdateCheck }
        navController.navigate("settings") {
            launchSingleTop = true
        }
        onSettingsDeepLinkConsumed()
    }

    ConversationNavHost(navController, "home", settings.navigationTransitionStyle) {
        composable("home") {
            HomeScreen(
                allowEngagementPrompt = currentEntry?.destination?.route == "home" &&
                    pendingDeepLink == null && pendingSettingsDeepLink == null && !showRestoreNotice,
                onNavigateToDeveloperSupport = { navController.navigate("developer_support") },
                onNavigateToDetail = { threadId, address ->
                    navController.navigate(conversationDetailRoute(threadId, address))
                },
                onNavigateToMessage = { threadId, address, messageId ->
                    navController.navigate(
                        conversationDetailRoute(threadId, address, messageId)
                    )
                },
                onNavigateToSearch = {
                    navController.navigate("search")
                },
                onNavigateToMock = {
                    navController.navigate("mock_messages")
                },
                onNavigateToServices = { navController.navigate("service_messages") },
                onNavigateToArchive = {
                    navController.navigate("archived_conversations")
                },
                onNavigateToSpam = {
                    navController.navigate("spam_conversations")
                },
                onNavigateToSettings = {
                    navController.navigate("settings")
                },
                onNavigateToDiagnosticReport = { source, exceptionType, exceptionSummary ->
                    navController.navigate(
                        diagnosticReportRoute(source, exceptionType, exceptionSummary),
                    )
                },
            )
        }
        composable("service_messages") {
            vip.mystery0.pixel.text.ui.screen.ServiceMessageListScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { id, address -> navController.navigate(conversationDetailRoute(id, address)) },
            )
        }
        composable("archived_conversations") {
            ArchivedConversationListScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { threadId, address ->
                    navController.navigate(conversationDetailRoute(threadId, address))
                }
            )
        }
        composable("spam_conversations") {
            SpamConversationListScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDetail = { threadId, address ->
                    navController.navigate(
                        conversationDetailRoute(
                            threadId,
                            address,
                            contentFilter = ConversationContentFilter.SPAM,
                        )
                    )
                }
            )
        }
        composable("backup_restore") {
            vip.mystery0.pixel.text.ui.screen.BackupRestoreScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable("open_source") {
            OpenSourceScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable("developer_support") {
            DeveloperSupportScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable(
            route = "diagnostic_report?source={source}&exceptionType={exceptionType}&exceptionSummary={exceptionSummary}",
            arguments = listOf(
                navArgument("source") {
                    type = NavType.StringType
                    defaultValue = "manual"
                },
                navArgument("exceptionType") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("exceptionSummary") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            DiagnosticReportScreen(
                onNavigateBack = { navController.popBackStack() },
                initialSource = vip.mystery0.pixel.text.domain.hub.DiagnosticLogSource.fromApiValue(
                    entry.arguments?.getString("source"),
                ),
                initialExceptionType = entry.arguments?.getString("exceptionType").orEmpty(),
                initialExceptionSummary = entry.arguments?.getString("exceptionSummary").orEmpty(),
            )
        }
        composable("settings") {
            SettingsScreen(
                onOpenLearningGuide = { navController.navigate(SPAM_LEARNING_GUIDE_ROUTE) },
                onNavigateToPersonalLearning = { navController.navigate("personal_learning") },
                onNavigateToBackup = { navController.navigate("backup_restore") },
                onNavigateToOpenSource = { navController.navigate("open_source") },
                onNavigateToDeveloperSupport = { navController.navigate("developer_support") },
                onNavigateToDiagnosticReport = {
                    navController.navigate(diagnosticReportRoute("manual", "", ""))
                },
                onNavigateBack = { navController.popBackStack() },
                onNavigateToSampleReports = {
                    navController.navigate("sample_reports")
                },
                onNavigateToSwipeActions = {
                    navController.navigate("swipe_actions")
                },
                onNavigateToNotificationActions = {
                    navController.navigate("notification_actions")
                },
                onNavigateToSmsNotificationIcons = {
                    navController.navigate("sms_notification_icons")
                },
                onNavigateToAppIdentity = { navController.navigate("app_identity") },
                onNavigateToSenderWhitelist = { navController.navigate("sender_whitelist") },
                onNavigateToKeywordSpam = {
                    navController.navigate("keyword_spam")
                },
                onNavigateToThemes = { navController.navigate(THEME_LIBRARY_ROUTE) },
                updateRequest = updateRequest,
                onResourceUpdateCheckRequestConsumed = {
                    updateRequest = null
                },
            )
        }
        composable("swipe_actions") {
            SwipeActionSettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("notification_actions") {
            NotificationActionSettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("sms_notification_icons") {
            SmsNotificationIconSettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("app_identity") {
            AppIdentitySettingsScreen(onNavigateBack = { navController.popBackStack() })
        }
        themeDestinations(navController)
        composable("search") {
            SearchScreen(
                onNavigateBack = { navController.popBackStack() },
                onResultClick = { message ->
                    navController.navigate(
                        if (message.threadId <= 0) {
                            "mirror_message/${if (message.isMms) "MMS" else "SMS"}/${if (message.isMms) -message.id else message.id}"
                        } else {
                            conversationDetailRoute(
                                threadId = message.threadId,
                                address = message.sender,
                                messageId = message.id,
                                contentFilter = if (message.spamScore >= SPAM_THRESHOLD) {
                                    ConversationContentFilter.SPAM
                                } else {
                                    ConversationContentFilter.NORMAL
                                },
                            )
                        }
                    )
                }
            )
        }
        composable("mock_messages") {
            vip.mystery0.pixel.text.ui.screen.mock.MockMessageScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}

private fun NavGraphBuilder.themeDestinations(navController: NavHostController) {
    composable(THEME_LIBRARY_ROUTE) { entry ->
        // 只保存菜单所选安装 ID，切换活动项或从系统文件选择器返回都不重新推断目标。
        var exportId by rememberSaveable { mutableStateOf<String?>(null) }
        fun openEditor(spec: ThemeEditorLaunchSpec) {
            if (navController.currentBackStackEntry == entry) {
                navController.navigate(themeEditorRoute(spec))
            }
        }
        fun openImport() {
            if (navController.currentBackStackEntry == entry) {
                navController.navigate(THEME_IMPORT_ROUTE)
            }
        }
        ThemeLibraryScreen(
            onNavigateBack = { navController.popThemeEntry(entry) },
            onOpenEditor = ::openEditor,
            onImport = ::openImport,
            onExport = { exportId = it },
            viewModel = koinViewModel(viewModelStoreOwner = entry),
        )
        exportId?.let { id ->
            key(id) {
                ThemeExportSheet(
                    themeId = id,
                    onDismiss = { exportId = null },
                    onImport = {
                        exportId = null
                        openImport()
                    },
                    onEdit = { target ->
                        exportId = null
                        openEditor(ThemeEditorLaunchSpec.EditInstalled(target))
                    },
                )
            }
        }
    }
    composable(THEME_IMPORT_ROUTE) { entry ->
        ThemeImportScreen(onNavigateBack = { navController.popThemeEntry(entry) })
    }
    composable(
        route = THEME_EDITOR_ROUTE,
        arguments = listOf(navArgument("source") { type = NavType.StringType }) +
            listOf("id", "section", "seed").map { name ->
                navArgument(name) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            },
    ) { entry ->
        val spec = remember(entry) {
            val args = entry.arguments
            themeEditorLaunchSpec(
                source = args?.getString("source"),
                id = args?.getString("id"),
                section = args?.getString("section"),
                seed = args?.getString("seed"),
            )
        }
        if (spec == null) {
            LaunchedEffect(entry) { navController.popThemeEntry(entry) }
        } else {
            ThemeEditorScreen(
                onNavigateBack = { navController.popThemeEntry(entry) },
                viewModel = koinViewModel(viewModelStoreOwner = entry),
                launchSpec = spec,
            )
        }
    }
    composable("conversation_detail_customization") { entry ->
        LegacyDetailEditor(entry, onNavigateBack = { navController.popThemeEntry(entry) })
    }
}

// 返回动画期间仍可能收到上一个页面的事件，只允许对应条目出栈。
private fun NavHostController.popThemeEntry(entry: NavBackStackEntry) {
    if (currentBackStackEntry == entry) popBackStack()
}

@Composable
private fun LegacyDetailEditor(entry: NavBackStackEntry, onNavigateBack: () -> Unit) {
    val repository = koinInject<ThemeLibraryRepository>()
    val state by repository.loadState.collectAsStateWithLifecycle()
    var boundId by rememberSaveable { mutableStateOf<String?>(null) }
    val spec = legacyDetailLaunchSpec(boundId, state)
    if (spec != null) {
        // 仅读取首次就绪的活动项，编辑期间的外部切换不能改变草稿归属。
        if (boundId == null) SideEffect { boundId = spec.themeId }
        ThemeEditorScreen(
            onNavigateBack = onNavigateBack,
            viewModel = koinViewModel(viewModelStoreOwner = entry),
            launchSpec = spec,
        )
        return
    }

    val scope = rememberCoroutineScope()
    var retrying by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state is ThemeLibraryLoadState.Failed && !retrying) {
                Text(stringResource(R.string.theme_library_load_error_title))
                TextButton(onClick = {
                    retrying = true
                    scope.launch {
                        try {
                            repository.retryLoad()
                        } finally {
                            retrying = false
                        }
                    }
                }) { Text(stringResource(R.string.theme_action_retry)) }
            } else {
                Text(stringResource(R.string.theme_library_loading))
            }
            TextButton(onClick = onNavigateBack) { Text(stringResource(R.string.settings_action_back)) }
        }
    }
}

@Composable
internal fun ExternalConversationNavigation(
    threadId: Long,
    address: String,
    initialMessageText: String,
    onClose: () -> Unit,
) {
    val navController = rememberNavController()
    val settings by koinInject<AppSettingsRepository>().settings.collectAsState()
    ConversationNavHost(
        navController = navController,
        startDestination = conversationDetailRoute(threadId, address),
        style = settings.navigationTransitionStyle,
        initialMessageText = initialMessageText,
        onCloseConversation = onClose,
    )
}

@Composable
private fun ConversationNavHost(
    navController: NavHostController,
    startDestination: String,
    style: NavigationTransitionStyle,
    initialMessageText: String = "",
    onCloseConversation: (() -> Unit)? = null,
    appScreens: NavGraphBuilder.() -> Unit = {},
) {
    val reportSnackbarHost = remember { SnackbarHostState() }
    var submittedReportId by rememberSaveable { mutableStateOf<String?>(null) }
    val reportSubmittedText = stringResource(R.string.settings_report_submitted)
    val reportViewLabel = stringResource(R.string.settings_action_view)
    LaunchedEffect(submittedReportId) {
        val id = submittedReportId ?: return@LaunchedEffect
        val result = reportSnackbarHost.showSnackbar(
            reportSubmittedText,
            actionLabel = reportViewLabel,
            withDismissAction = true,
        )
        submittedReportId = null
        if (result == SnackbarResult.ActionPerformed && isValidSampleReportId(id)) {
            navController.navigate("sample_report/$id")
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AppNavHost(navController, startDestination, style) {
            appScreens()
            composable(SPAM_LEARNING_GUIDE_ROUTE) {
                SpamLearningGuideScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable("sender_whitelist") {
                vip.mystery0.pixel.text.ui.screen.SenderWhitelistScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable("personal_learning") {
                PersonalLearningScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenLearningGuide = { navController.navigate(SPAM_LEARNING_GUIDE_ROUTE) },
                    onContributeSample = { content, category ->
                        navController.currentBackStackEntry?.savedStateHandle?.apply {
                            set(SAMPLE_SUBMISSION_DRAFT_CONTENT, content)
                            set(SAMPLE_SUBMISSION_DRAFT_SENDER, "")
                            set(SAMPLE_SUBMISSION_DRAFT_CATEGORY, category)
                            // 历史样本未保存当时的模型快照，不用当前版本冒充来源。
                            set("learning_feedback_label", "")
                            set("learning_feedback_base", "")
                            set("learning_feedback_generation", "")
                        }
                        navController.navigate("sample_submission")
                    },
                )
            }
            composable("keyword_spam") {
                KeywordSpamSettingsScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("sample_reports") { listEntry ->
                val refreshRequested by listEntry.savedStateHandle
                    .getStateFlow(SAMPLE_REPORT_REFRESH_REQUESTED, false).collectAsState()
                SampleReportListScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenLearningGuide = { navController.navigate(SPAM_LEARNING_GUIDE_ROUTE) },
                    onNewReport = {
                        if (navController.previousBackStackEntry?.destination?.route == "sample_submission") {
                            navController.popBackStack()
                        } else navController.navigate("sample_submission")
                    },
                    onOpenReport = { id ->
                        if (isValidSampleReportId(id)) navController.navigate("sample_report/$id")
                    },
                    refreshRequested = refreshRequested,
                    onRefreshRequestConsumed = { listEntry.savedStateHandle[SAMPLE_REPORT_REFRESH_REQUESTED] = false },
                )
            }
            composable("sample_report/{reportId}", arguments = listOf(navArgument("reportId") { type = NavType.StringType })) { detailEntry ->
                val listOwner = remember(detailEntry) {
                    navController.previousBackStackEntry?.takeIf { it.destination.route == "sample_reports" }
                }
                val sourceListViewModel = listOwner?.let { koinViewModel<SampleReportListViewModel>(viewModelStoreOwner = it) }
                SampleReportDetailScreen(detailEntry.arguments?.getString("reportId").orEmpty(),
                    onNavigateBack = { navController.popBackStack() },
                    onReportLoaded = { sourceListViewModel?.updateReport(it) },
                    onReportNotFound = { sourceListViewModel?.markReportUnavailable(it) })
            }
            composable("sample_submission") { submissionEntry ->
                val draftHandle = navController.previousBackStackEntry?.savedStateHandle
                // 转移到当前页面所属状态，旋转或恢复导航后不丢失原始草稿及反馈。
                fun initialString(key: String): String {
                    return submissionEntry.savedStateHandle.get<String>(key)
                        ?: draftHandle?.remove<String>(key).orEmpty().also { submissionEntry.savedStateHandle[key] = it }
                }
                val initialContent = remember(submissionEntry) { initialString(SAMPLE_SUBMISSION_DRAFT_CONTENT) }
                val initialSender = remember(submissionEntry) { initialString(SAMPLE_SUBMISSION_DRAFT_SENDER) }
                val initialCategory = remember(submissionEntry) { initialString(SAMPLE_SUBMISSION_DRAFT_CATEGORY) }
                val learningLabel = remember(submissionEntry) { initialString("learning_feedback_label") }
                val learningBase = remember(submissionEntry) { initialString("learning_feedback_base") }
                val learningGeneration = remember(submissionEntry) { initialString("learning_feedback_generation").toLongOrNull() }
                val learningFeedback = remember(submissionEntry) {
                    learningLabel.takeIf { it.isNotEmpty() }?.let {
                        LearningFeedback(baseModelVersion = learningBase, personalGeneration = learningGeneration, originalLabel = it)
                    }
                }
                SampleSubmissionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onSubmitted = { id ->
                        navController.previousBackStackEntry?.takeIf { it.destination.route == "sample_reports" }
                            ?.savedStateHandle?.set(SAMPLE_REPORT_REFRESH_REQUESTED, true)
                        navController.popBackStack()
                        submittedReportId = id
                    },
                    onViewReports = { navController.navigate("sample_reports") },
                    initialContent = initialContent,
                    initialSender = initialSender,
                    initialCategory = initialCategory,
                    initialLearningFeedback = learningFeedback,
                )
            }
            composable("mms_part/{sourceId}/{partId}") { entry ->
                val sourceId = entry.arguments?.getString("sourceId")?.toLongOrNull()
                val partId = entry.arguments?.getString("partId")?.toLongOrNull()
                if (sourceId != null && partId != null) vip.mystery0.pixel.text.ui.screen.MmsPartScreen(
                    vip.mystery0.pixel.text.domain.model.mms.MmsPartKey(
                        vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey(
                            vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.MMS, sourceId), partId),
                    onBack = { navController.popBackStack() })
            }
            composable("mirror_message/{transport}/{sourceId}") { entry ->
                val transport = entry.arguments?.getString("transport")?.let {
                    runCatching { vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.valueOf(it) }.getOrNull()
                }
                val sourceId = entry.arguments?.getString("sourceId")?.toLongOrNull()
                if (transport != null && sourceId != null) {
                    vip.mystery0.pixel.text.ui.screen.MirrorMessageDetailScreen(
                        vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey(transport, sourceId),
                        onBack = { navController.popBackStack() },
                        onOpenPart = { navController.navigate("mms_part/${it.message.sourceId}/${it.partId}") },
                    )
                }
            }
            composable(
                route = "conversation_detail/{threadId}/{address}" +
                    "?messageId={messageId}&contentFilter={contentFilter}",
                arguments = listOf(
                    navArgument("messageId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("contentFilter") {
                        type = NavType.StringType
                        defaultValue = ConversationContentFilter.NORMAL.name
                    },
                ),
            ) { backStackEntry ->
                val threadId =
                    backStackEntry.arguments?.getString("threadId")?.toLongOrNull() ?: -1L
                val address = backStackEntry.arguments?.getString("address") ?: ""
                val targetMessageId = backStackEntry.arguments?.getString("messageId")?.toLongOrNull()
                val contentFilter = backStackEntry.arguments?.getString("contentFilter")
                    ?.let { value ->
                        ConversationContentFilter.entries.firstOrNull {
                            it.name.equals(value, ignoreCase = true)
                        }
                    }
                    ?: ConversationContentFilter.NORMAL
                ConversationDetailScreen(
                    threadId = threadId,
                    address = address,
                    targetMessageId = targetMessageId,
                    requestedContentFilter = contentFilter,
                    onOpenMmsPart = { part -> navController.navigate(if (part.partId < 0)
                        "mirror_message/${part.message.transport.name}/${part.message.sourceId}" else "mms_part/${part.message.sourceId}/${part.partId}") },
                    initialMessageText = initialMessageText,
                    onNavigateBack = {
                        if (onCloseConversation != null) onCloseConversation() else navController.popBackStack()
                    },
                    onNavigateToPersonalLearning = { navController.navigate("personal_learning") },
                    onNavigateToSenderWhitelist = { navController.navigate("sender_whitelist") },
                    onNavigateToKeywordSpam = { navController.navigate("keyword_spam") },
                    onNavigateToLearningContribution = { content, sender, category, feedback ->
                        navController.currentBackStackEntry?.savedStateHandle?.apply {
                            set(SAMPLE_SUBMISSION_DRAFT_CONTENT, content)
                            set(SAMPLE_SUBMISSION_DRAFT_SENDER, sender)
                            set(SAMPLE_SUBMISSION_DRAFT_CATEGORY, category)
                            set("learning_feedback_label", feedback?.originalLabel.orEmpty())
                            set("learning_feedback_base", feedback?.baseModelVersion.orEmpty())
                            set("learning_feedback_generation", feedback?.personalGeneration?.toString().orEmpty())
                        }
                        navController.navigate("sample_submission")
                    },
                    onNavigateToSampleSubmission = { content, sender, category ->
                        navController.currentBackStackEntry?.savedStateHandle?.apply {
                            set(SAMPLE_SUBMISSION_DRAFT_CONTENT, content)
                            set(SAMPLE_SUBMISSION_DRAFT_SENDER, sender)
                            set(SAMPLE_SUBMISSION_DRAFT_CATEGORY, category)
                        }
                        navController.navigate("sample_submission")
                    }
                )
            }
        }
        SnackbarHost(reportSnackbarHost, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

@Composable
internal fun AppNavHost(
    navController: NavHostController,
    startDestination: String,
    style: NavigationTransitionStyle,
    builder: NavGraphBuilder.() -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { navigationEnterTransition(style) },
        exitTransition = { navigationExitTransition(style) },
        popEnterTransition = { navigationPopEnterTransition(style) },
        popExitTransition = { navigationPopExitTransition(style) },
        // Navigation 2.10 的手势返回默认使用独立缩放动画，需显式保持与所选风格一致。
        predictivePopEnterTransition = { _ -> navigationPopEnterTransition(style) },
        predictivePopExitTransition = { _ -> navigationPopExitTransition(style) },
        builder = builder,
    )
}

private fun conversationDetailRoute(
    threadId: Long,
    address: String,
    messageId: Long? = null,
    contentFilter: ConversationContentFilter = ConversationContentFilter.NORMAL,
): String {
    val baseRoute = "conversation_detail/$threadId/${Uri.encode(address)}"
    val messageParameter = messageId?.let { "&messageId=$it" }.orEmpty()
    return "$baseRoute?contentFilter=${contentFilter.name}$messageParameter"
}

private fun diagnosticReportRoute(
    source: String,
    exceptionType: String,
    exceptionSummary: String,
): String =
    "diagnostic_report?source=${Uri.encode(source)}" +
        "&exceptionType=${Uri.encode(exceptionType)}" +
        "&exceptionSummary=${Uri.encode(exceptionSummary)}"

private const val SPAM_THRESHOLD = 0.7f
