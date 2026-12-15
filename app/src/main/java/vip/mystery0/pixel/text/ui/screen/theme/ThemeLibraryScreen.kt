package vip.mystery0.pixel.text.ui.screen.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.runBlocking
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.ui.component.theme.ThemeCompareOriginalOverlay
import vip.mystery0.pixel.text.ui.component.theme.ThemeDeleteConfirmDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeHighContrastBanner
import vip.mystery0.pixel.text.ui.component.theme.ThemeRenameDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeRestoreOriginalConfirmDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeSegmentedSelector
import vip.mystery0.pixel.text.ui.component.theme.ThemeShowcase
import vip.mystery0.pixel.text.ui.component.theme.ThemeShowcaseThumbnail
import vip.mystery0.pixel.text.ui.theme.resolveThemeMode
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.viewmodel.ThemeLibraryViewModel
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryEvent
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryItem
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryUiState
import java.io.File

private enum class CreateSheetStep {
    METHODS,
    PICK_EXISTING,
}

@Composable
fun ThemeLibraryScreen(
    onNavigateBack: () -> Unit,
    onOpenEditor: (ThemeEditorLaunchSpec) -> Unit,
    onImport: () -> Unit,
    onExport: (String) -> Unit,
    viewModel: ThemeLibraryViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val systemDark = isSystemInDarkTheme()

    var showCreateSheet by rememberSaveable { mutableStateOf(false) }
    var createSheetStep by rememberSaveable { mutableStateOf(CreateSheetStep.METHODS) }
    var menuThemeId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameThemeId by rememberSaveable { mutableStateOf<String?>(null) }
    var restoreThemeId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteThemeId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val msg = when (event) {
                is ThemeLibraryEvent.Error -> AppStrings.get(libraryErrorMessageRes(event.reason))
                is ThemeLibraryEvent.Duplicated -> AppStrings.get(R.string.theme_event_duplicated)
                ThemeLibraryEvent.OriginalRestored -> AppStrings.get(R.string.theme_event_restored)
                is ThemeLibraryEvent.Deleted -> AppStrings.get(
                    if (event.fellBackToBuiltin) {
                        R.string.theme_event_deleted_fallback
                    } else {
                        R.string.theme_event_deleted
                    },
                )
                ThemeLibraryEvent.Renamed -> AppStrings.get(R.string.theme_event_renamed)
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    val readyState = uiState as? ThemeLibraryUiState.Ready
    val retryLabel = stringResource(R.string.theme_action_retry)
    LaunchedEffect(readyState?.switchError) {
        val switchErr = readyState?.switchError ?: return@LaunchedEffect
        val message = AppStrings.get(libraryErrorMessageRes(switchErr.reason))
        val res = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = retryLabel,
            duration = SnackbarDuration.Short,
        )
        if (res == SnackbarResult.ActionPerformed) {
            viewModel.retrySwitch()
        } else {
            viewModel.clearSwitchError()
        }
    }

    val comparing = readyState?.comparingOriginal
    var lastCompare by remember { mutableStateOf<vip.mystery0.pixel.text.viewmodel.theme.ThemeCompareState?>(null) }
    var lastCompareMode by remember { mutableStateOf(ThemeMode.LIGHT) }
    var lastCompareHighContrast by remember { mutableStateOf(false) }
    if (comparing != null) {
        lastCompare = comparing
        lastCompareMode = readyState.previewModeOverride
            ?: resolveThemeMode(readyState.appearanceMode, systemDark)
        lastCompareHighContrast = readyState.highTextContrastEnabled
    }

    Box(modifier = modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthClass = resolveThemeWindowWidthClass(maxWidth.value)
        val shortViewport = isShortViewport(maxHeight.value)
        val isExpanded = widthClass == ThemeWindowWidthClass.EXPANDED
        val gridState = rememberLazyGridState()
        val fabExpanded by remember {
            derivedStateOf { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset < 80 }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.settings_action_back),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.theme_library_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    actions = {
                        if (readyState != null) {
                            IconButton(
                                onClick = onImport,
                                enabled = !readyState.isMutating,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileDownload,
                                    contentDescription = stringResource(R.string.theme_action_import),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            floatingActionButton = {
                if (readyState != null) {
                    ExtendedFloatingActionButton(
                        modifier = Modifier.navigationBarsPadding(),
                        onClick = {
                            if (!readyState.isMutating) {
                                createSheetStep = CreateSheetStep.METHODS
                                showCreateSheet = true
                            }
                        },
                        expanded = fabExpanded,
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.theme_action_create),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            )
                        },
                    )
                }
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (readyState == null) Modifier.navigationBarsPadding() else Modifier,
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp),
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                when (val state = uiState) {
                    ThemeLibraryUiState.Loading -> {
                        ThemeLibraryLoadingContent()
                    }
                    is ThemeLibraryUiState.Failed -> {
                        ThemeLibraryFailedContent(
                            state = state,
                            onRetry = viewModel::retryLoad,
                        )
                    }
                    is ThemeLibraryUiState.Ready -> {
                        val effectivePreviewMode = state.previewModeOverride
                            ?: resolveThemeMode(state.appearanceMode, systemDark)
                        if (isExpanded) {
                            ThemeLibraryExpandedContent(
                                ready = state,
                                previewMode = effectivePreviewMode,
                                viewModel = viewModel,
                                onOpenEditor = onOpenEditor,
                                onImport = onImport,
                                onOpenCardMenu = { menuThemeId = it.id },
                            )
                        } else {
                            ThemeLibrarySinglePaneContent(
                                ready = state,
                                widthClass = widthClass,
                                shortViewport = shortViewport,
                                previewMode = effectivePreviewMode,
                                gridState = gridState,
                                viewModel = viewModel,
                                onOpenEditor = onOpenEditor,
                                onImport = onImport,
                                onOpenCardMenu = { menuThemeId = it.id },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet && readyState != null) {
        ThemeCreateMethodBottomSheet(
            step = createSheetStep,
            themes = readyState.themes,
            onStepChange = { createSheetStep = it },
            onDismiss = { showCreateSheet = false },
            onSelectPhoto = {
                showCreateSheet = false
                onOpenEditor(ThemeEditorLaunchSpec.CreateFromImage(initialSourceUri = null))
            },
            onSelectColor = {
                showCreateSheet = false
                onOpenEditor(ThemeEditorLaunchSpec.CreateFromColor(initialSeedColor = null))
            },
            onSelectExisting = { sourceId ->
                showCreateSheet = false
                onOpenEditor(ThemeEditorLaunchSpec.CreateFromExisting(sourceThemeId = sourceId))
            },
        )
    }

    val menuTarget = readyState?.themes?.firstOrNull { it.id == menuThemeId }
    if (menuTarget != null) {
        ThemeCardActionsBottomSheet(
            item = menuTarget,
            onDismiss = { menuThemeId = null },
            onCreateFromBuiltin = {
                menuThemeId = null
                onOpenEditor(ThemeEditorLaunchSpec.CreateFromExisting(BUILTIN_THEME_ID))
            },
            onEdit = {
                menuThemeId = null
                onOpenEditor(ThemeEditorLaunchSpec.EditInstalled(menuTarget.id, ThemeEditorSection.GLOBAL))
            },
            onViewOriginal = {
                menuThemeId = null
                viewModel.openCompareOriginal(menuTarget.id)
            },
            onRestoreOriginal = {
                menuThemeId = null
                restoreThemeId = menuTarget.id
            },
            onRename = {
                menuThemeId = null
                renameThemeId = menuTarget.id
            },
            onDuplicate = {
                menuThemeId = null
                viewModel.duplicateTheme(menuTarget.id)
            },
            onExportOrShare = {
                menuThemeId = null
                onExport(menuTarget.id)
            },
            onDelete = {
                menuThemeId = null
                deleteThemeId = menuTarget.id
            },
        )
    }

    val renameTarget = readyState?.themes?.firstOrNull { it.id == renameThemeId }
    if (renameTarget != null) {
        ThemeRenameDialog(
            initialName = renameTarget.displayName,
            onDismiss = { renameThemeId = null },
            onConfirm = { newName ->
                renameThemeId = null
                viewModel.renameTheme(renameTarget.id, newName)
            },
        )
    }

    val restoreTarget = readyState?.themes?.firstOrNull { it.id == restoreThemeId }
    if (restoreTarget != null) {
        ThemeRestoreOriginalConfirmDialog(
            themeName = restoreTarget.displayName,
            confirmBody = stringResource(R.string.theme_restore_confirm_body, restoreTarget.displayName),
            onDismiss = { restoreThemeId = null },
            onConfirm = {
                restoreThemeId = null
                viewModel.restoreOriginal(restoreTarget.id)
            },
        )
    }

    val deleteTarget = readyState?.themes?.firstOrNull { it.id == deleteThemeId }
    if (deleteTarget != null) {
        ThemeDeleteConfirmDialog(
            themeName = deleteTarget.displayName,
            isActive = deleteTarget.isSelected,
            onDismiss = { deleteThemeId = null },
            onConfirm = {
                deleteThemeId = null
                viewModel.deleteTheme(deleteTarget.id)
            },
        )
    }

    AnimatedVisibility(
        visible = comparing != null,
        enter = slideInHorizontally(
            initialOffsetX = { it / 4 },
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        ) + fadeIn(tween(220)),
        exit = slideOutHorizontally(
            targetOffsetX = { it / 4 },
            animationSpec = tween(220, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val snapshot = comparing ?: lastCompare
        if (snapshot != null) {
            ThemeCompareOriginalOverlay(
                compare = snapshot,
                initialMode = lastCompareMode,
                highTextContrastEnabled = lastCompareHighContrast,
                assetScope = viewModel,
                resolveAssetFile = viewModel::resolveAssetFile,
                onClose = viewModel::closeCompareOriginal,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    }
}

@Composable
private fun ThemeLibraryLoadingContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.theme_library_loading),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(2) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(120.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {}
            }
        }
    }
}

@Composable
private fun ThemeLibraryFailedContent(
    state: ThemeLibraryUiState.Failed,
    onRetry: () -> Unit,
) {
    val reasonRes = when (state.failure) {
        ThemeLibraryLoadFailure.CORRUPT -> R.string.theme_library_load_error_corrupt
        ThemeLibraryLoadFailure.UNSUPPORTED_VERSION -> R.string.theme_library_load_error_version
        ThemeLibraryLoadFailure.IO -> R.string.theme_library_load_error_io
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.highTextContrastEnabled) {
                ThemeHighContrastBanner(
                    text = stringResource(R.string.theme_editor_high_contrast_banner),
                )
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.theme_library_load_error_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(reasonRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.theme_library_load_error_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Button(
                        onClick = onRetry,
                        enabled = !state.isRetrying,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .heightIn(min = 48.dp),
                    ) {
                        if (state.isRetrying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onError,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.theme_action_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeLibrarySinglePaneContent(
    ready: ThemeLibraryUiState.Ready,
    widthClass: ThemeWindowWidthClass,
    shortViewport: Boolean,
    previewMode: ThemeMode,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    viewModel: ThemeLibraryViewModel,
    onOpenEditor: (ThemeEditorLaunchSpec) -> Unit,
    onImport: () -> Unit,
    onOpenCardMenu: (ThemeLibraryItem) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontalPadding = if (widthClass == ThemeWindowWidthClass.MEDIUM) 24.dp else 16.dp
        val maxContentWidth = if (widthClass == ThemeWindowWidthClass.MEDIUM) 720.dp else maxWidth
        val effectiveGridWidth = minOf(maxWidth, maxContentWidth)
        val columns = calculateThemeGridColumns(
            widthClass = widthClass,
            paneWidthDp = effectiveGridWidth.value,
            fontScale = fontScale,
        )
        val sideInset = ((maxWidth - effectiveGridWidth) / 2f).coerceAtLeast(0.dp) + horizontalPadding

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = sideInset,
                end = sideInset,
                top = 4.dp,
                bottom = 92.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ready.highTextContrastEnabled) {
                item(
                    key = "hc_banner",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    ThemeHighContrastBanner(
                        text = stringResource(R.string.theme_editor_high_contrast_banner),
                    )
                }
            }

            item(
                key = "live_preview",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                LibraryThemeShowcase(
                    ready = ready,
                    previewMode = previewMode,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item(
                key = "current_theme_bar",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                CurrentThemeHeaderRow(
                    activeTheme = ready.activeTheme,
                    onOpenEditor = onOpenEditor,
                )
            }

            item(
                key = "appearance_mode",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                AppearanceModeSection(
                    mode = ready.appearanceMode,
                    onSelect = { next ->
                        viewModel.setAppearanceMode(next)
                        viewModel.setPreviewModeOverride(null)
                    },
                )
            }

            if (ready.showFirstUseGuide) {
                item(
                    key = "first_use_guide",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    FirstUseGuidanceCard(
                        onCreateFromPhoto = {
                            onOpenEditor(ThemeEditorLaunchSpec.CreateFromImage(initialSourceUri = null))
                        },
                        onImport = onImport,
                    )
                }
            }

            item(
                key = "installed_header",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                InstalledSectionHeader(
                    count = ready.themes.size,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            items(
                items = ready.themes,
                key = { it.id },
            ) { item ->
                ThemeLibraryCard(
                    item = item,
                    previewMode = previewMode,
                    highTextContrastEnabled = ready.highTextContrastEnabled,
                    assetFiles = ready.assetFiles,
                    pendingSwitchThemeId = ready.pendingSwitchThemeId,
                    viewModel = viewModel,
                    onClick = { viewModel.selectTheme(item.id) },
                    onOpenMenu = { onOpenCardMenu(item) },
                )
            }

            item(
                key = "nav_spacer",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Column {
                    Spacer(modifier = Modifier.height(84.dp))
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Composable
private fun ThemeLibraryExpandedContent(
    ready: ThemeLibraryUiState.Ready,
    previewMode: ThemeMode,
    viewModel: ThemeLibraryViewModel,
    onOpenEditor: (ThemeEditorLaunchSpec) -> Unit,
    onImport: () -> Unit,
    onOpenCardMenu: (ThemeLibraryItem) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (ready.highTextContrastEnabled) {
                ThemeHighContrastBanner(
                    text = stringResource(R.string.theme_editor_high_contrast_banner),
                )
            }
            CurrentThemeHeaderRow(
                activeTheme = ready.activeTheme,
                onOpenEditor = onOpenEditor,
            )
            LibraryThemeShowcase(
                ready = ready,
                previewMode = previewMode,
                viewModel = viewModel,
                modifier = Modifier.fillMaxWidth(),
            )
            AppearanceModeSection(
                mode = ready.appearanceMode,
                onSelect = { next ->
                    viewModel.setAppearanceMode(next)
                    viewModel.setPreviewModeOverride(null)
                },
            )
            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }

        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val columns = calculateThemeGridColumns(
                widthClass = ThemeWindowWidthClass.EXPANDED,
                paneWidthDp = maxWidth.value,
                fontScale = fontScale,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (ready.showFirstUseGuide) {
                    item(
                        key = "first_use_guide",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        FirstUseGuidanceCard(
                            onCreateFromPhoto = {
                                onOpenEditor(ThemeEditorLaunchSpec.CreateFromImage(initialSourceUri = null))
                            },
                            onImport = onImport,
                        )
                    }
                }

                item(
                    key = "installed_header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    InstalledSectionHeader(
                        count = ready.themes.size,
                    )
                }

                items(
                    items = ready.themes,
                    key = { it.id },
                ) { item ->
                    ThemeLibraryCard(
                        item = item,
                        previewMode = previewMode,
                        highTextContrastEnabled = ready.highTextContrastEnabled,
                        assetFiles = ready.assetFiles,
                        pendingSwitchThemeId = ready.pendingSwitchThemeId,
                        viewModel = viewModel,
                        onClick = { viewModel.selectTheme(item.id) },
                        onOpenMenu = { onOpenCardMenu(item) },
                    )
                }

                item(
                    key = "nav_spacer",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Composable
private fun CurrentThemeHeaderRow(
    activeTheme: ThemeLibraryItem,
    onOpenEditor: (ThemeEditorLaunchSpec) -> Unit,
) {
    val activeTitle = if (activeTheme.isBuiltin) {
        stringResource(R.string.theme_builtin_name)
    } else {
        activeTheme.displayName
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!activeTheme.isBuiltin && activeTheme.hasVisualOverrides) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.theme_badge_customized),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = if (activeTheme.isBuiltin) {
                        stringResource(R.string.theme_builtin_subtitle)
                    } else {
                        activeTheme.publicInfo.author?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.theme_card_state_selected)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (activeTheme.isBuiltin) {
                TextButton(
                    onClick = {
                        onOpenEditor(ThemeEditorLaunchSpec.CreateFromExisting(BUILTIN_THEME_ID))
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.theme_action_customize),
                        style = MaterialTheme.typography.labelLarge.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            } else {
                TextButton(
                    onClick = {
                        onOpenEditor(
                            ThemeEditorLaunchSpec.EditInstalled(
                                themeId = activeTheme.id,
                                initialSection = ThemeEditorSection.GLOBAL,
                            ),
                        )
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.theme_action_edit),
                        style = MaterialTheme.typography.labelLarge.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryThemeShowcase(
    ready: ThemeLibraryUiState.Ready,
    previewMode: ThemeMode,
    viewModel: ThemeLibraryViewModel,
    modifier: Modifier = Modifier,
) {
    val active = ready.activeTheme
    val capturedAssets = ready.assetFiles
    val capturedThemeId = active.id
    val capturedRevision = active.revision
    val revisionKey = remember(capturedThemeId, capturedRevision, capturedAssets) {
        Triple(capturedThemeId, capturedRevision, capturedAssets.keys)
    }
    val resolveFile: (ThemeImageReference) -> File? = remember(capturedThemeId, capturedRevision, capturedAssets, viewModel) {
        { ref -> capturedAssets[ref] ?: runBlocking { viewModel.resolveAssetFile(ref) } }
    }

    ThemeShowcase(
        visuals = active.effectiveVisuals,
        mode = previewMode,
        highTextContrastEnabled = ready.highTextContrastEnabled,
        assetScope = viewModel,
        resolveFile = resolveFile,
        modifier = modifier,
        revisionKey = revisionKey,
        page = ready.previewPage.toShowcasePage(),
        onPageChange = { viewModel.setPreviewPage(it.toDomainPage()) },
        onModeChange = { viewModel.setPreviewModeOverride(it) },
        showSimInfo = ready.readingPreferences.showSimInfo,
    )
}

@Composable
private fun AppearanceModeSection(
    mode: ThemeModePreference,
    onSelect: (ThemeModePreference) -> Unit,
) {
    val options = listOf(
        Triple(ThemeModePreference.FOLLOW_SYSTEM, R.string.theme_mode_system, Icons.Rounded.BrightnessAuto),
        Triple(ThemeModePreference.LIGHT, R.string.theme_mode_light, Icons.Rounded.LightMode),
        Triple(ThemeModePreference.DARK, R.string.theme_mode_dark, Icons.Rounded.DarkMode),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.theme_section_app_mode),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() },
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (option, labelRes, icon) ->
                val selected = option == mode
                SegmentedButton(
                    selected = selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    icon = {},
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.Check else icon,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstUseGuidanceCard(
    onCreateFromPhoto: () -> Unit,
    onImport: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.theme_first_guide_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = stringResource(R.string.theme_first_guide_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            BoxWithConstraints {
                val fontScale = LocalDensity.current.fontScale
                val stackButtons = shouldStackDialogButtons(maxWidth.value, fontScale)
                if (stackButtons) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCreateFromPhoto,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_create_from_photo))
                        }
                        OutlinedButton(
                            onClick = onImport,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_action_import))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onCreateFromPhoto,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.theme_create_from_photo),
                            )
                        }
                        OutlinedButton(
                            onClick = onImport,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_action_import))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledSectionHeader(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (count > 1) {
            stringResource(R.string.theme_section_installed_count, count)
        } else {
            stringResource(R.string.theme_section_installed)
        },
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .semantics { heading() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThemeLibraryCard(
    item: ThemeLibraryItem,
    previewMode: ThemeMode,
    highTextContrastEnabled: Boolean,
    assetFiles: Map<ThemeImageReference, File>,
    pendingSwitchThemeId: String?,
    viewModel: ThemeLibraryViewModel,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val title = if (item.isBuiltin) {
        stringResource(R.string.theme_builtin_name)
    } else {
        item.displayName
    }
    val allReferencedAssets = remember(item.effectiveVisuals, item.originalVisuals) {
        item.effectiveVisuals.referencedAssets() + item.originalVisuals.referencedAssets()
    }
    val hasMissingAsset by produceState(
        initialValue = false,
        item.id,
        item.revision,
        assetFiles,
        highTextContrastEnabled,
    ) {
        if (highTextContrastEnabled || allReferencedAssets.isEmpty()) {
            value = false
        } else {
            val missingLocally = allReferencedAssets.filter { assetFiles[it] == null }
            value = if (missingLocally.isEmpty()) {
                false
            } else {
                missingLocally.any { ref -> viewModel.resolveAssetFile(ref) == null }
            }
        }
    }

    val containerColor by animateColorAsState(
        targetValue = if (item.isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "themeCardContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (item.isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "themeCardBorder",
    )
    val cardTitleColor = if (item.isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val cardSubtitleColor = when {
        hasMissingAsset -> MaterialTheme.colorScheme.error
        !item.isBuiltin && item.hasVisualOverrides -> MaterialTheme.colorScheme.primary
        item.isSelected -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val listThumbRef = remember(item.effectiveVisuals, previewMode, highTextContrastEnabled) {
        if (highTextContrastEnabled) null
        else item.effectiveVisuals.resolveBackground(ThemeBackgroundScope.LIST, previewMode).image
    }
    val capturedAssets = assetFiles
    val capturedThumbFile = listThumbRef?.let { capturedAssets[it] }
    val thumbResolveFile: (ThemeImageReference) -> File? = remember(
        item.id,
        item.revision,
        listThumbRef,
        capturedThumbFile,
        capturedAssets,
        viewModel,
    ) {
        { ref ->
            when {
                ref == listThumbRef && capturedThumbFile != null -> capturedThumbFile
                capturedAssets[ref] != null -> capturedAssets[ref]
                else -> runBlocking { viewModel.resolveAssetFile(ref) }
            }
        }
    }

    val selectedCd = if (item.isSelected) stringResource(R.string.theme_card_state_selected) else null
    val customizedCd = if (!item.isBuiltin && item.hasVisualOverrides) {
        stringResource(R.string.theme_card_state_customized)
    } else {
        null
    }
    val missingCd = if (hasMissingAsset) stringResource(R.string.theme_card_state_missing_image) else null
    val cardCd = listOfNotNull(title, selectedCd, customizedCd, missingCd).joinToString(", ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onOpenMenu,
            )
            .semantics(mergeDescendants = false) {
                selected = item.isSelected
                contentDescription = cardCd
            },
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(if (item.isSelected) 2.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                ThemeShowcaseThumbnail(
                    visuals = item.effectiveVisuals,
                    mode = previewMode,
                    highTextContrastEnabled = highTextContrastEnabled,
                    assetScope = viewModel,
                    resolveFile = thumbResolveFile,
                    revisionKey = Triple(item.id, item.revision, capturedThumbFile?.path),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = item.isSelected,
                    enter = scaleIn(spring(dampingRatio = 0.75f, stiffness = 500f)) + fadeIn(tween(150)),
                    exit = fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(24.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                if (pendingSwitchThemeId == item.id) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clearAndSetSemantics {},
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (item.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = cardTitleColor,
                    )
                    val subtitle = when {
                        hasMissingAsset -> stringResource(R.string.theme_badge_missing_image)
                        item.isBuiltin -> stringResource(R.string.theme_builtin_subtitle)
                        item.hasVisualOverrides -> stringResource(R.string.theme_badge_customized)
                        !item.publicInfo.author.isNullOrBlank() -> item.publicInfo.author
                        else -> ""
                    }
                    if (subtitle.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (hasMissingAsset) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = cardSubtitleColor,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = cardSubtitleColor,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.theme_card_more_cd, title),
                        tint = cardTitleColor,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeCreateMethodBottomSheet(
    step: CreateSheetStep,
    themes: List<ThemeLibraryItem>,
    onStepChange: (CreateSheetStep) -> Unit,
    onDismiss: () -> Unit,
    onSelectPhoto: () -> Unit,
    onSelectColor: () -> Unit,
    onSelectExisting: (String) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        // 两步各自持有列表位置，标题与选项共用同一个有界滚动容器。
        val methodsState = rememberLazyListState()
        val templatesState = rememberLazyListState()
        LazyColumn(
            state = if (step == CreateSheetStep.METHODS) methodsState else templatesState,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (step == CreateSheetStep.METHODS) {
                item {
                    Text(
                        text = stringResource(R.string.theme_create_sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
                item {
                    CreateMethodOptionCard(
                        icon = Icons.Rounded.Image,
                        title = stringResource(R.string.theme_create_from_photo),
                        subtitle = stringResource(R.string.theme_create_from_photo_sub),
                        extraNote = stringResource(R.string.theme_create_from_photo_note),
                        recommended = true,
                        onClick = onSelectPhoto,
                    )
                }
                item {
                    CreateMethodOptionCard(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.theme_create_from_color),
                        subtitle = stringResource(R.string.theme_create_from_color_sub),
                        recommended = false,
                        onClick = onSelectColor,
                    )
                }
                item {
                    CreateMethodOptionCard(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(R.string.theme_create_from_existing),
                        subtitle = stringResource(R.string.theme_create_from_existing_sub),
                        recommended = false,
                        onClick = { onStepChange(CreateSheetStep.PICK_EXISTING) },
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = { onStepChange(CreateSheetStep.METHODS) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.settings_action_back),
                            )
                        }
                        Text(
                            text = stringResource(R.string.theme_create_pick_existing_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
                items(
                    items = themes,
                    key = { it.id },
                ) { theme ->
                    val name = if (theme.isBuiltin) {
                        stringResource(R.string.theme_builtin_name)
                    } else {
                        theme.displayName
                    }
                    Surface(
                        onClick = { onSelectExisting(theme.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                val sub = when {
                                    theme.isBuiltin -> stringResource(R.string.theme_builtin_subtitle)
                                    theme.hasVisualOverrides -> stringResource(R.string.theme_badge_customized)
                                    !theme.publicInfo.author.isNullOrBlank() -> theme.publicInfo.author
                                    else -> ""
                                }
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateMethodOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    recommended: Boolean,
    onClick: () -> Unit,
    extraNote: String? = null,
) {
    val container = if (recommended) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val content = if (recommended) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = container,
        border = if (recommended) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = content)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = content,
                )
                if (recommended) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_badge_recommended),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = content)
            if (extraNote != null) {
                Text(text = extraNote, style = MaterialTheme.typography.labelSmall, color = content)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeCardActionsBottomSheet(
    item: ThemeLibraryItem,
    onDismiss: () -> Unit,
    onCreateFromBuiltin: () -> Unit,
    onEdit: () -> Unit,
    onViewOriginal: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExportOrShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val actions = item.availableActions
    val title = if (item.isBuiltin) {
        stringResource(R.string.theme_builtin_name)
    } else {
        item.displayName
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!item.isBuiltin && item.hasVisualOverrides) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_badge_customized),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (actions.canCreateFromBuiltin) {
                CardMenuActionRow(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.theme_action_create_from_builtin),
                    onClick = onCreateFromBuiltin,
                )
            }
            if (actions.canEdit) {
                CardMenuActionRow(
                    icon = Icons.Rounded.Edit,
                    label = stringResource(R.string.theme_action_edit),
                    onClick = onEdit,
                )
            }
            if (actions.canViewOriginal) {
                CardMenuActionRow(
                    icon = Icons.AutoMirrored.Rounded.CompareArrows,
                    label = stringResource(R.string.theme_action_view_original),
                    onClick = onViewOriginal,
                )
            }
            if (actions.canRestoreOriginal) {
                CardMenuActionRow(
                    icon = Icons.Rounded.RestartAlt,
                    label = stringResource(R.string.theme_action_restore_original),
                    onClick = onRestoreOriginal,
                )
            }

            if (actions.canRename || actions.canDuplicate || actions.canExportOrShare) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            }

            if (actions.canRename) {
                CardMenuActionRow(
                    icon = Icons.Rounded.DriveFileRenameOutline,
                    label = stringResource(R.string.theme_action_rename),
                    onClick = onRename,
                )
            }
            if (actions.canDuplicate) {
                CardMenuActionRow(
                    icon = Icons.Rounded.ContentCopy,
                    label = stringResource(R.string.theme_action_duplicate),
                    onClick = onDuplicate,
                )
            }
            if (actions.canExportOrShare) {
                CardMenuActionRow(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.theme_action_export_share),
                    onClick = onExportOrShare,
                )
            }

            if (actions.canDelete) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Surface(
                    onClick = onDelete,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.theme_action_delete),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardMenuActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
