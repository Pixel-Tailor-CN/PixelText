package vip.mystery0.pixel.text.ui.screen

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.ResolvedThemeChrome
import vip.mystery0.pixel.text.viewmodel.ConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.UnreadBadgeViewModel

private const val CONVERSATIONS_ROUTE = "conversations"
private const val VERIFICATION_CODES_ROUTE = "verification_codes"
@Composable
fun HomeScreen(
    onNavigateToDetail: (Long, String) -> Unit,
    onNavigateToMessage: (Long, String, Long) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToMock: () -> Unit,
    onNavigateToArchive: () -> Unit,
    onNavigateToServices: () -> Unit,
    onNavigateToSpam: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDeveloperSupport: () -> Unit,
    onNavigateToDiagnosticReport: (source: String, exceptionType: String, exceptionSummary: String) -> Unit = { _, _, _ -> },
    allowEngagementPrompt: Boolean = true,
) {
    val conversationListViewModel: ConversationListViewModel = koinViewModel()
    val unreadBadgeViewModel: UnreadBadgeViewModel = koinViewModel()
    val unreadCount by unreadBadgeViewModel.unreadCount.collectAsState()
    val settings by conversationListViewModel.settings.collectAsState()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: CONVERSATIONS_ROUTE
    var areNavigationControlsVisible by remember { mutableStateOf(true) }
    val isBottomBarVisible = !settings.autoHideBottomBarEnabled || areNavigationControlsVisible
    var isConversationFloatingActionButtonVisible by remember { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val serviceUndoHost = remember { SnackbarHostState() }
    val startChat = { showNewChatSheet = true }

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        unreadBadgeViewModel.refreshAccessState()
        onPauseOrDispose { }
    }

    LaunchedEffect(currentRoute, settings.autoHideBottomBarEnabled) {
        areNavigationControlsVisible = true
    }

    BackHandler(enabled = currentRoute == VERIFICATION_CODES_ROUTE) {
        navController.popBackStack(CONVERSATIONS_ROUTE, inclusive = false)
    }

    val motion = MaterialTheme.motionScheme
    val animateTabs = settings.navigationTransitionStyle != NavigationTransitionStyle.NONE
    val density = LocalDensity.current
    val navBarInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomBarHeightDp = if (bottomBarHeightPx > 0) {
        with(density) { bottomBarHeightPx.toDp() }
    } else {
        80.dp + navBarInsetBottom
    }
    val barOffset = animateFloatAsState(
        targetValue = if (isBottomBarVisible) 0f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "bottomBarOffset",
    )
    val clampedBarOffset = barOffset.value.coerceIn(0f, 1f)
    val snackbarBottomPadding = lerp(bottomBarHeightDp, navBarInsetBottom, clampedBarOffset)

    // 底栏悬浮覆盖在全屏内容上方，隐藏时通过 offset 移出屏幕与点击区域，避免底部留出空白占位。
    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = CONVERSATIONS_ROUTE,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                if (animateTabs) fadeIn(motion.fastEffectsSpec()) else EnterTransition.None
            },
            exitTransition = {
                if (animateTabs) ExitTransition.KeepUntilTransitionsFinished else ExitTransition.None
            },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = {
                if (animateTabs) fadeOut(motion.fastEffectsSpec()) else ExitTransition.None
            },
            predictivePopEnterTransition = { _ -> EnterTransition.None },
            predictivePopExitTransition = { _ ->
                if (animateTabs) fadeOut(motion.fastEffectsSpec()) else ExitTransition.None
            },
        ) {
            composable(CONVERSATIONS_ROUTE) {
                ConversationListScreen(
                    allowEngagementPrompt = allowEngagementPrompt && !showNewChatSheet,
                    onNavigateToDeveloperSupport = onNavigateToDeveloperSupport,
                    viewModel = conversationListViewModel,
                    snackbarHostState = snackbarHostState,
                    serviceUndoHost = serviceUndoHost,
                    onNavigateToDetail = onNavigateToDetail,
                    onNavigateToSearch = onNavigateToSearch,
                    onNavigateToMock = onNavigateToMock,
                    onNavigateToArchive = onNavigateToArchive,
                    onNavigateToServices = onNavigateToServices,
                    onNavigateToSpam = onNavigateToSpam,
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToDiagnosticReport = onNavigateToDiagnosticReport,
                    onScrollDirectionChanged = { isScrollingDown ->
                        areNavigationControlsVisible = !isScrollingDown
                    },
                    onFloatingActionButtonVisibilityChanged = { visible ->
                        isConversationFloatingActionButtonVisible = visible
                    },
                    bottomBarContentPadding = bottomBarHeightDp,
                )
            }
            composable(VERIFICATION_CODES_ROUTE) {
                VerificationCodeScreen(
                    onNavigateToConversation = onNavigateToMessage,
                    onNavigateToMock = onNavigateToMock,
                    onNavigateToArchive = onNavigateToArchive,
                    onNavigateToSpam = onNavigateToSpam,
                    onNavigateToSettings = onNavigateToSettings,
                    conversationListViewModel = conversationListViewModel,
                    onScrollDirectionChanged = { isScrollingDown ->
                        areNavigationControlsVisible = !isScrollingDown
                    },
                    snackbarHostState = snackbarHostState,
                    bottomBarContentPadding = bottomBarHeightDp,
                )
            }
        }

        val chrome = LocalResolvedThemeRenderState.current?.chrome ?: ResolvedThemeChrome()
        NavigationBar(
            windowInsets = NavigationBarDefaults.windowInsets.union(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomBarHeightPx = it.height }
                .offset {
                    IntOffset(0, (bottomBarHeightPx * barOffset.value.coerceIn(0f, 1f)).roundToInt())
                },
            containerColor = if (chrome.surfaceBlend == ThemeSurfaceBlend.SEAMLESS) {
                MaterialTheme.colorScheme.background
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ) {
            HomeDestination.entries.forEach { destination ->
                val label = stringResource(destination.labelRes)
                NavigationBarItem(
                    selected = currentRoute == destination.route,
                    onClick = {
                        areNavigationControlsVisible = true
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        if (destination == HomeDestination.Conversations) {
                            BadgedBox(
                                badge = {
                                    if (settings.unreadBadgeEnabled && unreadCount > 0) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ) {
                                            Text(
                                                if (unreadCount > 99) "99+"
                                                else unreadCount.toString()
                                            )
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(
                                        R.drawable.ic_notification_sms
                                    ),
                                    contentDescription = label,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = label,
                            )
                        }
                    },
                    label = {
                        Text(
                            label,
                            style = if (currentRoute == destination.route) {
                                MaterialTheme.typography.labelMediumEmphasized
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                        )
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = isBottomBarVisible &&
                currentRoute == CONVERSATIONS_ROUTE &&
                isConversationFloatingActionButtonVisible,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(end = 16.dp, bottom = bottomBarHeightDp + 16.dp),
            enter = slideInVertically(
                animationSpec = motion.fastSpatialSpec(),
                initialOffsetY = { it / 2 },
            ) + fadeIn(motion.fastEffectsSpec()) +
                scaleIn(motion.fastSpatialSpec()),
            exit = slideOutVertically(
                animationSpec = motion.fastSpatialSpec(),
                targetOffsetY = { it / 2 },
            ) + fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec()),
        ) {
            val startChatLabel = stringResource(R.string.conv_start_chat)
            val renderState = LocalResolvedThemeRenderState.current
            val (fabContainer, fabContent) = chrome.fabColors(MaterialTheme.colorScheme)
            val fabCorner = renderState?.shapes?.buttonCornerDp ?: 16.dp
            ExtendedFloatingActionButton(
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = startChatLabel
                    role = Role.Button
                    onClick(label = startChatLabel) {
                        startChat()
                        true
                    }
                },
                expanded = true,
                shape = chrome.fabComposeShape(fabCorner),
                text = {
                    Text(
                        text = startChatLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                },
                icon = {
                    Icon(
                        Icons.AutoMirrored.Rounded.Chat,
                        contentDescription = null,
                    )
                },
                onClick = startChat,
                elevation = FloatingActionButtonDefaults.loweredElevation(),
                containerColor = fabContainer,
                contentColor = fabContent,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(bottom = snackbarBottomPadding),
        ) {
            SnackbarHost(snackbarHostState)
            SnackbarHost(serviceUndoHost)
        }
    }

    if (showNewChatSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNewChatSheet = false },
            sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
        ) {
            NewChatBottomSheet(
                onDismiss = { showNewChatSheet = false },
                onNavigateToDetail = onNavigateToDetail,
            )
        }
    }
}

private enum class HomeDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Conversations(
        route = CONVERSATIONS_ROUTE,
        labelRes = R.string.conv_tab_conversations,
        icon = Icons.Rounded.ChatBubble,
    ),
    VerificationCodes(
        route = VERIFICATION_CODES_ROUTE,
        labelRes = R.string.conv_tab_verification_codes,
        icon = Icons.Rounded.Password,
    ),
}
