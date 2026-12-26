package vip.mystery0.pixel.text.ui.screen.theme

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_AUTHOR_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DESCRIPTION_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.ui.THEME_EDITOR_ROUTE
import vip.mystery0.pixel.text.ui.component.theme.CuratedThemeSeedColors
import vip.mystery0.pixel.text.ui.component.theme.MetadataFocusRequest
import vip.mystery0.pixel.text.ui.component.theme.ThemeColorPickerSheet
import vip.mystery0.pixel.text.ui.component.theme.ThemeCompareOriginalOverlay
import vip.mystery0.pixel.text.ui.component.theme.ThemeHighContrastBanner
import vip.mystery0.pixel.text.ui.component.theme.ThemeRestoreOriginalConfirmDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeSaveAsNewDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeSaveConflictDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeSeedColorPickerSheet
import vip.mystery0.pixel.text.ui.component.theme.ThemeShowcase
import vip.mystery0.pixel.text.ui.component.theme.ThemeTargetDeletedDialog
import vip.mystery0.pixel.text.ui.component.theme.ThemeUnsavedExitDialog
import vip.mystery0.pixel.text.ui.component.theme.focusOnValidationError
import vip.mystery0.pixel.text.ui.component.theme.toThemeHex
import vip.mystery0.pixel.text.ui.theme.LocalThemeLibrary
import vip.mystery0.pixel.text.ui.theme.LocalThemeMode
import vip.mystery0.pixel.text.ui.theme.rememberConversationBackgroundSeedColor
import vip.mystery0.pixel.text.ui.theme.rememberResolvedThemeBackground
import vip.mystery0.pixel.text.ui.theme.resolveBackgroundCustomizationUiStatus
import vip.mystery0.pixel.text.ui.theme.resolveConversationDetailDefaultColors
import vip.mystery0.pixel.text.ui.theme.resolveConversationListStyle
import vip.mystery0.pixel.text.ui.theme.resolveDetailColorScheme
import vip.mystery0.pixel.text.ui.theme.resolveGlobalColorScheme
import vip.mystery0.pixel.text.ui.theme.resolveOr
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.viewmodel.ThemeEditorViewModel
import vip.mystery0.pixel.text.viewmodel.theme.ThemeColorFieldStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorCreationPhotoState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorErrorReason
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorEvent
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorUiState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickPurpose
import java.io.File

private enum class SaveAsNewOrigin {
    CONFLICT,
    TARGET_MISSING,
    BUILTIN_VISUAL_CHANGES,
}

@Composable
fun ThemeEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: ThemeEditorViewModel,
    modifier: Modifier = Modifier,
    launchSpec: ThemeEditorLaunchSpec? = null,
) {
    val editorState by viewModel.uiState.collectAsStateWithLifecycle()
    val hostMode = LocalThemeMode.current
    // 仅初始化新会话。旋转或返回编辑器时保留用户手动选择的预览模式。
    var previewInitialized by remember(viewModel) {
        mutableStateOf(viewModel.uiState.value is ThemeEditorUiState.Ready)
    }
    val currentMode = (editorState as? ThemeEditorUiState.Ready)?.previewMode
    LaunchedEffect(viewModel, currentMode, hostMode) {
        if (!previewInitialized && currentMode != null) {
            if (currentMode == hostMode) {
                previewInitialized = true
            } else {
                viewModel.setPreviewMode(hostMode)
            }
        }
    }
    // 等待预览模式同步后再绘制样张，避免深色下首帧闪白。
    val uiState = if (!previewInitialized && currentMode != null && currentMode != hostMode) {
        ThemeEditorUiState.Loading
    } else {
        editorState
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel, launchSpec) {
        if (launchSpec != null && viewModel.uiState.value is ThemeEditorUiState.Idle) {
            viewModel.start(launchSpec)
        }
    }

    var showFullEditorInCreation by rememberSaveable { mutableStateOf(false) }
    var manualSeedConfirmed by rememberSaveable { mutableStateOf(false) }
    var focusRequest by remember(viewModel) { mutableStateOf<MetadataFocusRequest?>(null) }
    var pickerUnavailable by rememberSaveable { mutableStateOf(false) }
    var pendingInitialPick by rememberSaveable { mutableStateOf(false) }
    var autoLaunchedInitialPicker by rememberSaveable { mutableStateOf(false) }
    var initialSectionSynced by rememberSaveable { mutableStateOf(false) }
    var showSeedPicker by rememberSaveable { mutableStateOf(false) }
    var showRestoreAllDialog by rememberSaveable { mutableStateOf(false) }
    var saveAsNewOrigin by rememberSaveable { mutableStateOf<SaveAsNewOrigin?>(null) }
    var colorDialogTarget by rememberSaveable { mutableStateOf<EditorColorDialogTarget?>(null) }
    var pendingPickToken by rememberSaveable(stateSaver = ThemeImagePickTokenSaver) {
        mutableStateOf(null)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val token = pendingPickToken ?: return@rememberLauncherForActivityResult
        pendingPickToken = null
        val wasInitialPick = pendingInitialPick
        pendingInitialPick = false
        val current = viewModel.uiState.value as? ThemeEditorUiState.Ready
        if (current == null || current.targetThemeId != token.targetThemeId ||
            current.highTextContrastEnabled || current.isSaving || current.isTargetMissing
        ) {
            viewModel.cancelImagePick(token)
        } else if (uri != null) {
            if (token.purpose == ThemeImagePickPurpose.CreationPhoto) manualSeedConfirmed = false
            viewModel.submitPickedImage(token, uri.toString())
        } else {
            viewModel.cancelImagePick(token)
            if (wasInitialPick && shouldAutoExitAfterPickerCancel(current, token.purpose)) viewModel.requestExit()
        }
    }

    val readyState = uiState as? ThemeEditorUiState.Ready
    val manualSeedChosen = manualSeedConfirmed && readyState?.creationPhoto != null &&
        canSubmitCreationTheme(readyState, manualSeedChosen = true)

    fun launchPhotoPicker(purpose: ThemeImagePickPurpose, initial: Boolean = false) {
        val current = viewModel.uiState.value as? ThemeEditorUiState.Ready ?: return
        if (pendingPickToken != null || current.isSaving || current.isTargetMissing ||
            current.highTextContrastEnabled
        ) return
        val token = viewModel.beginImagePick(purpose)
        pendingPickToken = token
        pendingInitialPick = initial
        if (purpose == ThemeImagePickPurpose.CreationPhoto) pickerUnavailable = false
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
            return
        } catch (_: ActivityNotFoundException) {
            // 部分系统没有可用的图片选择器。
        } catch (_: SecurityException) {
            // 系统策略也可能拒绝启动选择器。
        } catch (_: IllegalStateException) {
            // 选择器已失去可启动的宿主。
        }
        viewModel.cancelImagePick(token)
        pendingPickToken = null
        pendingInitialPick = false
        if (purpose == ThemeImagePickPurpose.CreationPhoto) pickerUnavailable = true
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(AppStrings.get(R.string.theme_photo_picker_unavailable))
        }
    }

    // 旋转沿用已就绪的会话，进程重建时丢弃失去原草稿的浮层与进阶入口。
    LaunchedEffect(viewModel) {
        if (viewModel.uiState.value !is ThemeEditorUiState.Ready) {
            showFullEditorInCreation = false
            manualSeedConfirmed = false
            showRestoreAllDialog = false
            showSeedPicker = false
            saveAsNewOrigin = null
            colorDialogTarget = null
            initialSectionSynced = false
            pickerUnavailable = false
        }
    }
    LaunchedEffect(readyState?.highTextContrastEnabled) {
        if (readyState?.highTextContrastEnabled == true) {
            showSeedPicker = false
            colorDialogTarget = null
        }
    }
    LaunchedEffect(
        readyState?.highTextContrastEnabled,
        readyState?.isCreationFlow,
        readyState?.creationPhoto?.hasSelectedPhoto,
        readyState?.creationPhoto?.isExtractingColor,
        readyState?.creationPhoto?.photoError,
    ) {
        val ready = readyState ?: return@LaunchedEffect
        val photo = ready.creationPhoto ?: return@LaunchedEffect
        if (ready.isCreationFlow &&
            !photo.hasSelectedPhoto &&
            !photo.isExtractingColor &&
            photo.photoError == null &&
            !ready.highTextContrastEnabled &&
            !ready.hasUnsavedChanges &&
            pendingPickToken == null &&
            !autoLaunchedInitialPicker
        ) {
            autoLaunchedInitialPicker = true
            launchPhotoPicker(ThemeImagePickPurpose.CreationPhoto, initial = true)
        }
    }

    LaunchedEffect(readyState?.section) {
        val ready = readyState ?: return@LaunchedEffect
        if (!ready.isCreationFlow && !initialSectionSynced) {
            initialSectionSynced = true
            when (ready.section) {
                ThemeEditorSection.LIST -> viewModel.setPreviewPage(ThemePreviewPage.CONVERSATIONS)
                ThemeEditorSection.DETAIL -> viewModel.setPreviewPage(ThemePreviewPage.DETAIL)
                ThemeEditorSection.SMART_CARDS -> viewModel.setPreviewPage(ThemePreviewPage.VERIFICATION_CODE)
                ThemeEditorSection.GLOBAL -> Unit
            }
        }
    }

    val savedText = stringResource(R.string.settings_customization_saved)
    val savedAppliedText = stringResource(R.string.theme_editor_saved_applied)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ThemeEditorEvent.Saved -> {
                    launch { snackbarHostState.showSnackbar(if (event.applied) savedAppliedText else savedText) }
                }
                is ThemeEditorEvent.SavedAndExit -> {
                    onNavigateBack()
                }
                ThemeEditorEvent.NavigateBack -> {
                    onNavigateBack()
                }
                is ThemeEditorEvent.Error -> {
                    when (event.reason) {
                        ThemeEditorErrorReason.INVALID_NAME,
                        ThemeEditorErrorReason.INVALID_AUTHOR,
                        ThemeEditorErrorReason.INVALID_DESCRIPTION,
                        -> {
                            // 相同错误也会再次发事件，每次提交都重新定位。
                            viewModel.dismissExitPrompt()
                            showFullEditorInCreation = false
                            focusRequest = MetadataFocusRequest(event.reason)
                        }
                        else -> launch {
                            snackbarHostState.showSnackbar(AppStrings.get(editorErrorMessageRes(event.reason)))
                        }
                    }
                }
            }
        }
    }

    val returningToCreation = readyState?.isCreationFlow == true && showFullEditorInCreation
    BackHandler(
        enabled = readyState?.hasUnsavedChanges == true || readyState?.isSaving == true ||
            readyState?.comparingOriginal != null || returningToCreation,
    ) {
        when {
            readyState?.comparingOriginal != null -> viewModel.closeCompareOriginal()
            readyState?.isSaving == true -> Unit
            returningToCreation -> showFullEditorInCreation = false
            else -> viewModel.requestExit()
        }
    }

    val comparing = readyState?.comparingOriginal
    var lastCompare by remember { mutableStateOf<vip.mystery0.pixel.text.viewmodel.theme.ThemeCompareState?>(null) }
    var lastCompareMode by remember { mutableStateOf(hostMode) }
    var lastCompareHighContrast by remember { mutableStateOf(false) }
    if (comparing != null) {
        lastCompare = comparing
        lastCompareMode = readyState.previewMode
        lastCompareHighContrast = readyState.highTextContrastEnabled
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
    when (val state = uiState) {
        ThemeEditorUiState.Idle,
        ThemeEditorUiState.Loading,
        -> {
            Scaffold(
                modifier = modifier.fillMaxSize(),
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
                        title = { Text(stringResource(R.string.theme_create_untitled)) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                        ),
                    )
                },
                containerColor = MaterialTheme.colorScheme.background,
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
            }
        }

        is ThemeEditorUiState.LoadFailed -> {
            Scaffold(
                modifier = modifier.fillMaxSize(),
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
                        title = { Text(stringResource(R.string.theme_library_title)) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                        ),
                    )
                },
                containerColor = MaterialTheme.colorScheme.background,
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.widthIn(max = 420.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = stringResource(editorErrorMessageRes(state.reason)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.settings_action_back))
                                }
                                Button(
                                    onClick = viewModel::retryLoad,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.theme_action_retry))
                                }
                            }
                        }
                    }
                }
            }
        }

        is ThemeEditorUiState.Ready -> {
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val systemScheme = remember(context, configuration, state.previewMode) {
                when (state.previewMode) {
                    ThemeMode.LIGHT -> dynamicLightColorScheme(context)
                    ThemeMode.DARK -> dynamicDarkColorScheme(context)
                }
            }

            // 捕获不可变目标与资产映射，避免快速切页/切模式时 IO 协程读取错配对象（N1）
            val capturedAssets = state.previewAssets
            val capturedTargetId = state.targetThemeId
            val activeBgScope = when (state.section) {
                ThemeEditorSection.GLOBAL,
                ThemeEditorSection.SMART_CARDS,
                -> ThemeBackgroundScope.GLOBAL
                ThemeEditorSection.LIST -> ThemeBackgroundScope.LIST
                ThemeEditorSection.DETAIL -> ThemeBackgroundScope.DETAIL
            }
            val activeSlotStatus = state.backgroundStatus(activeBgScope, state.previewMode)
            val capturedBgRef = if (state.highTextContrastEnabled) null else activeSlotStatus.resolved.image
            val capturedBgFile = capturedBgRef?.let { capturedAssets[it] }
            val slotRevisionKey = remember(
                capturedTargetId,
                activeBgScope,
                state.previewMode,
                capturedBgRef,
                capturedBgFile?.path,
            ) {
                listOf(capturedTargetId, activeBgScope, state.previewMode, capturedBgRef?.assetId, capturedBgFile?.path)
            }
            val resolvedActiveBg = rememberResolvedThemeBackground(
                reference = capturedBgRef,
                repoScope = viewModel,
                revisionKey = slotRevisionKey,
                resolveFile = { ref ->
                    if (ref == capturedBgRef) {
                        capturedBgFile ?: runBlocking { viewModel.resolvePreviewAssetFile(ref) }
                    } else {
                        null
                    }
                },
            )
            val detailSeedResult = rememberConversationBackgroundSeedColor(
                background = resolvedActiveBg,
                enabled = activeBgScope == ThemeBackgroundScope.DETAIL &&
                    state.previewVisuals.detail.tintFromBackgroundImage &&
                    !state.highTextContrastEnabled,
            )
            val activeBgUiStatus = remember(
                state.highTextContrastEnabled,
                activeBgScope,
                state.previewVisuals.detail.tintFromBackgroundImage,
                capturedBgRef,
                resolvedActiveBg,
                detailSeedResult,
            ) {
                resolveBackgroundCustomizationUiStatus(
                    highTextContrastEnabled = state.highTextContrastEnabled,
                    generateColorsFromBackgroundImage = activeBgScope == ThemeBackgroundScope.DETAIL &&
                        state.previewVisuals.detail.tintFromBackgroundImage,
                    hasBackgroundReference = capturedBgRef != null,
                    backgroundLoading = resolvedActiveBg.isLoading,
                    backgroundAvailable = resolvedActiveBg.isAvailable,
                    colorsLoading = detailSeedResult.isLoading,
                    colorsApplied = detailSeedResult.seedColor != null,
                )
            }

            val globalColorScheme = remember(
                state.previewVisuals,
                state.previewMode,
                systemScheme,
                state.highTextContrastEnabled,
            ) {
                resolveGlobalColorScheme(
                    visuals = state.previewVisuals,
                    mode = state.previewMode,
                    systemColorScheme = systemScheme,
                    highTextContrastEnabled = state.highTextContrastEnabled,
                )
            }
            val detailColorScheme = remember(
                state.previewVisuals,
                state.previewMode,
                globalColorScheme,
                systemScheme,
                state.highTextContrastEnabled,
                detailSeedResult.seedColor,
                resolvedActiveBg,
            ) {
                resolveDetailColorScheme(
                    visuals = state.previewVisuals,
                    mode = state.previewMode,
                    globalColorScheme = globalColorScheme,
                    systemColorScheme = systemScheme,
                    highTextContrastEnabled = state.highTextContrastEnabled,
                    detailBackgroundSeedColor = detailSeedResult.seedColor,
                    isAssetAvailable = { ref -> resolvedActiveBg.isAssetAvailableFor(ref) },
                )
            }

            val showingCreateForm = state.isCreationFlow && !showFullEditorInCreation
            if (showingCreateForm) {
                ThemeCreationFormScreen(
                    ready = state,
                    launchSpec = launchSpec,
                    focusRequest = focusRequest,
                    pickerUnavailable = pickerUnavailable,
                    manualSeedChosen = manualSeedChosen,
                    globalColorScheme = globalColorScheme,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onBack = viewModel::requestExit,
                    onCustomizeMore = {
                        focusRequest = null
                        showFullEditorInCreation = true
                    },
                    onLaunchPhotoPicker = { launchPhotoPicker(ThemeImagePickPurpose.CreationPhoto) },
                    onOpenSeedPicker = { showSeedPicker = true },
                    modifier = modifier,
                )
            } else {
                // 旧版详情入口也可能传入内置主题的详情分区，仅主题库的阅读入口需要定位。
                val entry = LocalLifecycleOwner.current as? NavBackStackEntry
                ThemeFullEditorContent(
                    ready = state,
                    startAtReadingPreferences = !initialSectionSynced &&
                        entry?.destination?.route == THEME_EDITOR_ROUTE &&
                        launchSpec == ThemeEditorLaunchSpec.EditInstalled(BUILTIN_THEME_ID, ThemeEditorSection.DETAIL) &&
                        state.section == ThemeEditorSection.DETAIL,
                    isReturningToCreateForm = returningToCreation,
                    globalColorScheme = globalColorScheme,
                    detailColorScheme = detailColorScheme,
                    activeBgUiStatus = activeBgUiStatus,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onBack = {
                        if (state.isCreationFlow) {
                            showFullEditorInCreation = false
                        } else {
                            viewModel.requestExit()
                        }
                    },
                    onSaveClick = {
                        if (state.targetThemeId == BUILTIN_THEME_ID && state.requiresCreationNaming) {
                            saveAsNewOrigin = SaveAsNewOrigin.BUILTIN_VISUAL_CHANGES
                        } else {
                            viewModel.save(applyTheme = false, exitAfterSave = false)
                        }
                    },
                    onOpenSeedPicker = { showSeedPicker = true },
                    onExtractSeedFromPhoto = {
                        launchPhotoPicker(ThemeImagePickPurpose.GlobalExtractSeed(state.previewMode))
                    },
                    onPickBackground = { scope ->
                        launchPhotoPicker(ThemeImagePickPurpose.Background(scope, state.previewMode))
                    },
                    onOpenColorPicker = { colorDialogTarget = it },
                    onRequestRestoreAll = { showRestoreAllDialog = true },
                    modifier = modifier,
                )
            }

            if (showSeedPicker && !state.highTextContrastEnabled) {
                val currentSeed = state.previewVisuals.colorSource.seedFor(state.previewMode)
                    ?: state.creationPhoto?.extractedSeedColor
                ThemeSeedColorPickerSheet(
                    title = stringResource(R.string.theme_global_seed_color_title),
                    initialSeedColor = currentSeed,
                    onDismiss = { showSeedPicker = false },
                    onConfirm = { seedArgb ->
                        showSeedPicker = false
                        viewModel.setFixedSeedColor(state.previewMode, seedArgb)
                        if (showingCreateForm && state.creationPhoto != null) {
                            manualSeedConfirmed = true
                            pickerUnavailable = false
                        }
                    },
                )
            }

            val activeColorTarget = colorDialogTarget
            if (activeColorTarget != null && !state.highTextContrastEnabled) {
                val pickerSpec = resolveEditorColorPickerSpec(
                    ready = state,
                    target = activeColorTarget,
                    globalColorScheme = globalColorScheme,
                    detailColorScheme = detailColorScheme,
                )
                ThemeColorPickerSheet(
                    title = pickerSpec.title,
                    status = pickerSpec.status,
                    colorScheme = pickerSpec.colorScheme,
                    comparisonBackground = pickerSpec.comparisonBackground,
                    globalDefault = pickerSpec.globalDefault,
                    onDismiss = { colorDialogTarget = null },
                    onConfirm = { input ->
                        colorDialogTarget = null
                        when (activeColorTarget) {
                            EditorColorDialogTarget.LIST_ROW_BACKGROUND ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.ROW_BACKGROUND, input)
                            EditorColorDialogTarget.LIST_SENDER ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.SENDER, input)
                            EditorColorDialogTarget.LIST_SUMMARY ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.SUMMARY, input)
                            EditorColorDialogTarget.LIST_TIMESTAMP ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.TIMESTAMP, input)
                            EditorColorDialogTarget.LIST_UNREAD_INDICATOR ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.UNREAD_INDICATOR, input)
                            EditorColorDialogTarget.LIST_SELECTED_ROW_BACKGROUND ->
                                viewModel.setListColor(state.previewMode, ThemeListColorField.SELECTED_ROW_BACKGROUND, input)
                            EditorColorDialogTarget.DETAIL_RECEIVED_TEXT ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.RECEIVED_TEXT, input)
                            EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE, input)
                            EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE_BORDER ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE_BORDER, input)
                            EditorColorDialogTarget.DETAIL_SENT_TEXT ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.SENT_TEXT, input)
                            EditorColorDialogTarget.DETAIL_SENT_BUBBLE ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.SENT_BUBBLE, input)
                            EditorColorDialogTarget.DETAIL_SENT_BUBBLE_BORDER ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.SENT_BUBBLE_BORDER, input)
                            EditorColorDialogTarget.DETAIL_LINK ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.LINK, input)
                            EditorColorDialogTarget.DETAIL_META_TEXT ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.META_TEXT, input)
                            EditorColorDialogTarget.DETAIL_INPUT_BACKGROUND ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.INPUT_BACKGROUND, input)
                            EditorColorDialogTarget.DETAIL_SEND_BUTTON ->
                                viewModel.setDetailColor(state.previewMode, ThemeDetailColorField.SEND_BUTTON, input)
                        }
                    },
                    selectedActsAsBackground = pickerSpec.selectedActsAsBackground,
                )
            }

            if (showRestoreAllDialog) {
                ThemeRestoreOriginalConfirmDialog(
                    themeName = state.targetDisplayName,
                    confirmBody = stringResource(R.string.theme_restore_all_draft_confirm_body),
                    onDismiss = { showRestoreAllDialog = false },
                    onConfirm = {
                        showRestoreAllDialog = false
                        viewModel.restoreAllVisualsToOriginal()
                    },
                )
            }

            if (state.showUnsavedExitPrompt) {
                val canSaveDirectly = !state.isTargetMissing &&
                    (!state.isCreationFlow || canSubmitCreationTheme(state, manualSeedChosen))
                ThemeUnsavedExitDialog(
                    canSaveDirectly = canSaveDirectly,
                    unsavedCount = state.unsavedChangeCount,
                    onSaveAndExit = {
                        if (state.targetThemeId == BUILTIN_THEME_ID && state.requiresCreationNaming) {
                            viewModel.dismissExitPrompt()
                            saveAsNewOrigin = SaveAsNewOrigin.BUILTIN_VISUAL_CHANGES
                        } else {
                            viewModel.dismissExitPrompt()
                            viewModel.saveAndExit(applyTheme = false)
                        }
                    },
                    onDiscardAndExit = viewModel::confirmDiscardAndExit,
                    onKeepEditing = viewModel::dismissExitPrompt,
                )
            }

            val conflict = state.conflict
            if (conflict != null) {
                ThemeSaveConflictDialog(
                    conflict = conflict,
                    canReload = !state.isCreationFlow && state.targetThemeId != BUILTIN_THEME_ID,
                    onReloadLatest = viewModel::reloadFromLatest,
                    onSaveAsNew = {
                        viewModel.dismissConflict()
                        saveAsNewOrigin = SaveAsNewOrigin.CONFLICT
                    },
                    onDismiss = viewModel::dismissConflict,
                )
            }

            if (state.isTargetMissing && saveAsNewOrigin == null) {
                ThemeTargetDeletedDialog(
                    onSaveAsNew = { saveAsNewOrigin = SaveAsNewOrigin.TARGET_MISSING },
                    onDiscardAndExit = viewModel::confirmDiscardAndExit,
                )
            }

            val origin = saveAsNewOrigin
            if (origin != null) {
                val initialName = when (origin) {
                    SaveAsNewOrigin.CONFLICT -> state.conflict?.suggestedCopyName
                        ?: state.targetDisplayName
                    SaveAsNewOrigin.TARGET_MISSING -> state.targetDisplayName
                    SaveAsNewOrigin.BUILTIN_VISUAL_CHANGES -> state.metadata.name
                }
                ThemeSaveAsNewDialog(
                    initialName = initialName,
                    initialAuthor = state.metadata.author,
                    initialDescription = state.metadata.description,
                    suggestedDuplicateName = state.metadata.suggestedDuplicateName,
                    onDismiss = { saveAsNewOrigin = null },
                    onConfirm = { name, author, description, applyTheme ->
                        saveAsNewOrigin = null
                        viewModel.saveAsNewTheme(
                            name = name,
                            author = author,
                            description = description,
                            applyTheme = applyTheme,
                            exitAfterSave = true,
                        )
                    },
                )
            }
        }
    }

    AnimatedVisibility(
        visible = comparing != null,
        enter = slideInHorizontally(
            initialOffsetX = { it / 4 },
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        ) + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
        exit = slideOutHorizontally(
            targetOffsetX = { it / 4 },
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        ) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = Modifier.fillMaxSize(),
    ) {
        val snapshot = comparing ?: lastCompare
        if (snapshot != null) {
            ThemeCompareOriginalOverlay(
                compare = snapshot,
                initialMode = lastCompareMode,
                highTextContrastEnabled = lastCompareHighContrast,
                assetScope = viewModel,
                resolveAssetFile = viewModel::resolvePreviewAssetFile,
                onClose = viewModel::closeCompareOriginal,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCreationFormScreen(
    ready: ThemeEditorUiState.Ready,
    launchSpec: ThemeEditorLaunchSpec?,
    focusRequest: MetadataFocusRequest?,
    pickerUnavailable: Boolean,
    manualSeedChosen: Boolean,
    globalColorScheme: ColorScheme,
    snackbarHostState: SnackbarHostState,
    viewModel: ThemeEditorViewModel,
    onBack: () -> Unit,
    onCustomizeMore: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onOpenSeedPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val creationPhoto = ready.creationPhoto
    val titleRes = when {
        creationPhoto != null -> R.string.theme_create_from_photo
        launchSpec is ThemeEditorLaunchSpec.CreateFromExisting -> R.string.theme_create_from_existing
        else -> R.string.theme_create_from_color
    }
    val canCustomizeMore = canCustomizeMoreFromCreation(ready, manualSeedChosen)
    val canSubmit = canSubmitCreationTheme(ready, manualSeedChosen)

    val templateId = (launchSpec as? ThemeEditorLaunchSpec.CreateFromExisting)?.sourceThemeId
    BoxWithConstraints(modifier = modifier.fillMaxSize().imePadding()) {
        val widthClass = resolveThemeWindowWidthClass(maxWidth.value)
        val shortViewport = isShortViewport(maxHeight.value)
        val isExpanded = widthClass == ThemeWindowWidthClass.EXPANDED
        val fontScale = LocalDensity.current.fontScale
        val compactHeader = maxWidth < 340.dp || fontScale >= 1.45f
        val horizontalPadding = when (widthClass) {
            ThemeWindowWidthClass.COMPACT -> 16.dp
            ThemeWindowWidthClass.MEDIUM -> 24.dp
            ThemeWindowWidthClass.EXPANDED -> 20.dp
        }
        val saveBar: @Composable () -> Unit = {
            CreationStickyBottomBar(
                canSubmit = canSubmit,
                isSaving = ready.isSaving,
                stackButtons = shouldStackDialogButtons(maxWidth.value, fontScale),
                onSaveOnly = { viewModel.saveAndExit(applyTheme = false) },
                onSaveAndApply = viewModel::saveAndApply,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            )
        }
        val preview: @Composable () -> Unit = {
            if (ready.highTextContrastEnabled) {
                ThemeHighContrastBanner(text = stringResource(R.string.theme_editor_high_contrast_banner))
            }
            EditorThemeShowcase(ready = ready, viewModel = viewModel, modifier = Modifier.fillMaxWidth())
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, enabled = !ready.isSaving) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.settings_action_back),
                            )
                        }
                    },
                    title = {
                        if (!compactHeader) {
                            Text(stringResource(titleRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = onCustomizeMore,
                            enabled = canCustomizeMore,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_action_edit_more))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding().imePadding(),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp),
        ) { innerPadding ->
            Row(
                modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
            ) {
                if (isExpanded) {
                    Column(
                        modifier = Modifier.width(380.dp).fillMaxHeight()
                            .verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        preview()
                        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 固定数量的表单区块统一布局，屏外字段也有真实的定位和焦点节点。
                    Column(
                        modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPadding, vertical = if (shortViewport) 8.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (compactHeader) {
                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        if (!isExpanded) preview()
                        CreationControlsColumn(
                            ready = ready,
                            creationPhoto = creationPhoto,
                            templateId = templateId,
                            pickerUnavailable = pickerUnavailable,
                            manualSeedChosen = manualSeedChosen,
                            globalColorScheme = globalColorScheme,
                            viewModel = viewModel,
                            onLaunchPhotoPicker = onLaunchPhotoPicker,
                            onOpenSeedPicker = onOpenSeedPicker,
                        )
                        CreationMetadataSection(ready, viewModel, focusRequest)
                        // 横屏或键盘挤压视口时，让唯一的保存栏随表单滚动。
                        if (shortViewport) saveBar()
                    }
                    if (!shortViewport) saveBar()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreationControlsColumn(
    ready: ThemeEditorUiState.Ready,
    creationPhoto: ThemeEditorCreationPhotoState?,
    templateId: String?,
    pickerUnavailable: Boolean,
    manualSeedChosen: Boolean,
    globalColorScheme: ColorScheme,
    viewModel: ThemeEditorViewModel,
    onLaunchPhotoPicker: () -> Unit,
    onOpenSeedPicker: () -> Unit,
) {
    val visualEnabled = !ready.highTextContrastEnabled && !ready.isSaving && !ready.isTargetMissing
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (templateId != null) {
            val templateName = if (templateId == BUILTIN_THEME_ID) {
                stringResource(R.string.theme_builtin_name)
            } else {
                LocalThemeLibrary.current.findTheme(templateId)?.displayName
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = templateName?.let { stringResource(R.string.theme_create_existing_summary, it) }
                            ?: stringResource(R.string.theme_create_from_existing_sub),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.theme_create_existing_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (creationPhoto != null) {
            when {
                creationPhoto.isExtractingColor -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LoadingIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                text = stringResource(R.string.theme_create_palette_extracting),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }

                !manualSeedChosen && ((pickerUnavailable && creationPhoto.extractedSeedColor == null) ||
                    creationPhoto.photoError == ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR ||
                    (creationPhoto.photoError != null && creationPhoto.extractedSeedColor == null)) -> {
                    PhotoExtractionErrorCard(
                        message = stringResource(
                            if (pickerUnavailable) R.string.theme_photo_picker_unavailable
                            else editorErrorMessageRes(requireNotNull(creationPhoto.photoError)),
                        ),
                        enabled = visualEnabled,
                        onReselect = onLaunchPhotoPicker,
                        onPickColorInstead = onOpenSeedPicker,
                    )
                }

                !creationPhoto.hasSelectedPhoto && !manualSeedChosen -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.theme_create_waiting_photo),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(
                                onClick = onLaunchPhotoPicker,
                                enabled = visualEnabled,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.theme_action_choose_photo))
                            }
                        }
                    }
                }

                manualSeedChosen -> {
                    SeedColorQuickPickerCard(
                        enabled = visualEnabled,
                        selectedSeedColor = ready.previewVisuals.colorSource.seedFor(ready.previewMode),
                        onSelectSeed = { viewModel.setFixedSeedColor(ready.previewMode, it) },
                        onOpenCustomPicker = onOpenSeedPicker,
                    )
                    OutlinedButton(
                        onClick = onLaunchPhotoPicker,
                        enabled = visualEnabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.theme_create_reselect_photo))
                    }
                }

                else -> {
                    if (creationPhoto.photoError == null) {
                        ExtractedPaletteCard(
                            thumbnailBytes = creationPhoto.thumbnailBytes.takeUnless { ready.highTextContrastEnabled },
                            globalColorScheme = globalColorScheme,
                            enabled = visualEnabled && !creationPhoto.isPreparingBackground,
                            onChangePhoto = onLaunchPhotoPicker,
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.theme_create_photo_unreadable),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = stringResource(R.string.theme_create_photo_unreadable_bg_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Button(
                                    onClick = onLaunchPhotoPicker,
                                    enabled = visualEnabled,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.theme_create_reselect_photo))
                                }
                                OutlinedButton(
                                    onClick = onOpenSeedPicker,
                                    enabled = visualEnabled,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.theme_create_pick_color_instead))
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (creationPhoto.useAsBackground) 1.5.dp else 1.dp,
                            color = if (creationPhoto.useAsBackground) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            EditorSwitchRow(
                                title = stringResource(R.string.theme_create_use_as_bg_title),
                                subtitle = stringResource(
                                    if (creationPhoto.useAsBackground) {
                                        R.string.theme_create_use_as_bg_on
                                    } else {
                                        R.string.theme_create_use_as_bg_off
                                    },
                                ),
                                checked = creationPhoto.useAsBackground,
                                enabled = visualEnabled && !creationPhoto.isPreparingBackground &&
                                    creationPhoto.photoError == null,
                                onCheckedChange = viewModel::setUseCreationPhotoAsBackground,
                            )
                            if (creationPhoto.isPreparingBackground) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_customization_bg_colors_loading),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            SeedColorQuickPickerCard(
                enabled = visualEnabled,
                selectedSeedColor = ready.previewVisuals.colorSource.seedFor(ready.previewMode),
                onSelectSeed = { viewModel.setFixedSeedColor(ready.previewMode, it) },
                onOpenCustomPicker = onOpenSeedPicker,
            )
        }
    }
}

@Composable
private fun ExtractedPaletteCard(
    thumbnailBytes: ByteArray?,
    globalColorScheme: ColorScheme,
    enabled: Boolean,
    onChangePhoto: () -> Unit,
) {
    // 请求切换时丢弃旧状态，解码完成前只展示占位图。
    val thumbBitmap = key(thumbnailBytes) {
        val bitmap by produceState<ImageBitmap?>(null) {
            val bytes = thumbnailBytes ?: return@produceState
            value = withContext(Dispatchers.Default) {
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
            }
        }
        bitmap
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp),
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.theme_create_palette_ready),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        globalColorScheme.primary,
                        globalColorScheme.secondary,
                        globalColorScheme.tertiary,
                        globalColorScheme.primaryContainer,
                    ).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onChangePhoto,
                enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.theme_create_change_photo))
            }
        }
    }
}

@Composable
private fun PhotoExtractionErrorCard(
    message: String,
    enabled: Boolean,
    onReselect: () -> Unit,
    onPickColorInstead: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                text = stringResource(R.string.theme_create_photo_failed_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            BoxWithConstraints {
                val stack = shouldStackDialogButtons(maxWidth.value, LocalDensity.current.fontScale)
                if (stack) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onReselect,
                            enabled = enabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_create_reselect_photo))
                        }
                        OutlinedButton(
                            onClick = onPickColorInstead,
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_create_pick_color_instead))
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onReselect,
                            enabled = enabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_create_reselect_photo))
                        }
                        OutlinedButton(
                            onClick = onPickColorInstead,
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_create_pick_color_instead))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeedColorQuickPickerCard(
    enabled: Boolean,
    selectedSeedColor: Int?,
    onSelectSeed: (Int) -> Unit,
    onOpenCustomPicker: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.theme_create_seed_section),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CuratedThemeSeedColors.forEach { presetArgb ->
                    val color = Color(presetArgb)
                    val isSelected = selectedSeedColor == presetArgb
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = color.toThemeHex()
                            }
                            .clickable(enabled = enabled) { onSelectSeed(presetArgb) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                            )
                        }
                    }
                }

                val isCustomSelected = selectedSeedColor != null && selectedSeedColor !in CuratedThemeSeedColors
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCustomSelected) Color(selectedSeedColor)
                            else MaterialTheme.colorScheme.secondaryContainer,
                        )
                        .border(
                            width = if (isCustomSelected) 2.5.dp else 1.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        )
                        .semantics {
                            selected = isCustomSelected
                        }
                        .clickable(enabled = enabled, onClick = onOpenCustomPicker),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.theme_create_seed_custom),
                        tint = if (isCustomSelected) {
                            if (Color(selectedSeedColor).luminance() > 0.5f) Color.Black else Color.White
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CreationMetadataSection(
    ready: ThemeEditorUiState.Ready,
    viewModel: ThemeEditorViewModel,
    focusRequest: MetadataFocusRequest?,
) {
    val meta = ready.metadata
    val enabled = !ready.isSaving
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.theme_create_info_section),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )

        OutlinedTextField(
            value = meta.name,
            onValueChange = viewModel::setName,
            enabled = enabled,
            label = { Text(stringResource(R.string.theme_field_name)) },
            placeholder = { Text(stringResource(R.string.theme_field_name_hint)) },
            singleLine = true,
            isError = meta.nameError != null,
            supportingText = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        meta.nameError?.let { stringResource(textValidationErrorMessageRes(it)) }.orEmpty(),
                    )
                    Text("${meta.name.trim().codePointCountCompat()}/$MAX_THEME_DISPLAY_NAME_LENGTH")
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_NAME }),
        )

        val suggestion = meta.suggestedDuplicateName
        if (suggestion != null && meta.name.trim().isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.theme_name_duplicate_hint, suggestion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = viewModel::applySuggestedName,
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.theme_action_apply_suggestion))
                    }
                }
            }
        }

        OutlinedTextField(
            value = meta.author,
            onValueChange = viewModel::setAuthor,
            enabled = enabled,
            label = { Text(stringResource(R.string.theme_field_author)) },
            singleLine = true,
            isError = meta.authorError != null,
            supportingText = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        meta.authorError?.let {
                            stringResource(
                                if (it == ThemeTextValidationError.TOO_LONG) R.string.theme_error_author_too_long
                                else textValidationErrorMessageRes(it),
                            )
                        }.orEmpty(),
                    )
                    Text("${meta.author.trim().codePointCountCompat()}/$MAX_THEME_AUTHOR_LENGTH")
                }
            },
            modifier = Modifier.fillMaxWidth()
                .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_AUTHOR }),
        )

        OutlinedTextField(
            value = meta.description,
            onValueChange = viewModel::setDescription,
            enabled = enabled,
            label = { Text(stringResource(R.string.theme_field_description)) },
            minLines = 2,
            maxLines = 5,
            isError = meta.descriptionError != null,
            supportingText = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        meta.descriptionError?.let {
                            stringResource(
                                if (it == ThemeTextValidationError.TOO_LONG) R.string.theme_error_description_too_long
                                else textValidationErrorMessageRes(it),
                            )
                        }.orEmpty(),
                    )
                    Text("${meta.description.trim().codePointCountCompat()}/$MAX_THEME_DESCRIPTION_LENGTH")
                }
            },
            modifier = Modifier.fillMaxWidth()
                .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_DESCRIPTION }),
        )
    }
}

@Composable
private fun CreationStickyBottomBar(
    canSubmit: Boolean,
    isSaving: Boolean,
    stackButtons: Boolean,
    onSaveOnly: () -> Unit,
    onSaveAndApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 2.dp,
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (stackButtons) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSaveAndApply,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.theme_action_save_and_apply))
                    }
                    OutlinedButton(
                        onClick = onSaveOnly,
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.theme_action_save_only))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveOnly,
                        enabled = canSubmit,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.theme_action_save_only))
                    }
                    Button(
                        onClick = onSaveAndApply,
                        enabled = canSubmit,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.theme_action_save_and_apply))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeFullEditorContent(
    ready: ThemeEditorUiState.Ready,
    startAtReadingPreferences: Boolean,
    isReturningToCreateForm: Boolean,
    globalColorScheme: ColorScheme,
    detailColorScheme: ColorScheme,
    activeBgUiStatus: vip.mystery0.pixel.text.ui.theme.BackgroundCustomizationUiStatus,
    snackbarHostState: SnackbarHostState,
    viewModel: ThemeEditorViewModel,
    onBack: () -> Unit,
    onSaveClick: () -> Unit,
    onOpenSeedPicker: () -> Unit,
    onExtractSeedFromPhoto: () -> Unit,
    onPickBackground: (ThemeBackgroundScope) -> Unit,
    onOpenColorPicker: (EditorColorDialogTarget) -> Unit,
    onRequestRestoreAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBuiltin = ready.targetThemeId == BUILTIN_THEME_ID
    val topBarTitle = when {
        isBuiltin -> stringResource(R.string.theme_builtin_name)
        ready.targetDisplayName.isNotBlank() -> ready.targetDisplayName
        else -> stringResource(R.string.theme_create_untitled)
    }
    val canViewOriginal = !ready.isCreationFlow &&
        !isBuiltin &&
        ready.targetThemeId != null
    val canRestore = !ready.isCreationFlow && ready.hasVisualChanges && !ready.isSaving && !ready.isTargetMissing
    val canSave = ready.hasUnsavedChanges && !ready.isSaving && !ready.isTargetMissing
    val modeLabel = modeDisplayLabel(ready.previewMode)
    var showOverflowMenu by remember { mutableStateOf(false) }
    var previewExpanded by rememberSaveable { mutableStateOf(true) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthClass = resolveThemeWindowWidthClass(maxWidth.value)
        // 固定预览、分区栏和顶栏之外至少留出一段可用的表单区域。
        val shortViewport = maxHeight < 600.dp
        val isExpanded = widthClass == ThemeWindowWidthClass.EXPANDED

        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            enabled = !ready.isSaving,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.settings_action_back),
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = topBarTitle,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                modifier = Modifier.semantics { heading() },
                            )
                            if (ready.hasUnsavedChanges && ready.unsavedChangeCount > 0) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.theme_editor_unsaved_count,
                                        ready.unsavedChangeCount,
                                        ready.unsavedChangeCount,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    actions = {
                        if (canViewOriginal) {
                            IconButton(
                                onClick = viewModel::openCompareOriginal,
                                enabled = !ready.isSaving,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                    contentDescription = stringResource(R.string.theme_action_view_original),
                                )
                            }
                        }
                        if (canRestore) {
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    enabled = !ready.isSaving,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.theme_restore_section_title),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                ) {
                                    when (ready.section) {
                                        ThemeEditorSection.GLOBAL -> {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_mode_global, modeLabel)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreGlobalForMode(ready.previewMode)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_shared_global)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreGlobalShared()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_shapes_typography)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreShapesAndTypography()
                                                },
                                            )
                                        }
                                        ThemeEditorSection.LIST -> {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_mode_list, modeLabel)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreListForMode(ready.previewMode)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_shared_list)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreListShared()
                                                },
                                            )
                                        }
                                        ThemeEditorSection.DETAIL -> {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_mode_detail, modeLabel)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreDetailForMode(ready.previewMode)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_shared_detail)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreDetailShared()
                                                },
                                            )
                                        }
                                        ThemeEditorSection.SMART_CARDS -> {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.theme_restore_smart_cards)) },
                                                leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.restoreSmartCards()
                                                },
                                            )
                                        }
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.theme_restore_all_draft),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.RestartAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            onRequestRestoreAll()
                                        },
                                    )
                                }
                            }
                        }
                        if (isReturningToCreateForm) {
                            TextButton(
                                onClick = onBack,
                                enabled = !ready.isSaving,
                            ) {
                                Text(stringResource(R.string.settings_action_done))
                            }
                        } else {
                            Button(
                                onClick = onSaveClick,
                                enabled = canSave,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                if (ready.isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    stringResource(
                                        if (ready.isSaving) R.string.settings_action_saving
                                        else R.string.settings_action_save,
                                    ),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding().imePadding(),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0.dp),
        ) { innerPadding ->
            val sectionListState = rememberLazyListState()
            LaunchedEffect(ready.section) {
                sectionListState.scrollToItem(0)
            }
            val onSectionSelected: (ThemeEditorSection) -> Unit = { next ->
                viewModel.setSection(next)
                when (next) {
                    ThemeEditorSection.LIST -> viewModel.setPreviewPage(ThemePreviewPage.CONVERSATIONS)
                    ThemeEditorSection.DETAIL -> viewModel.setPreviewPage(ThemePreviewPage.DETAIL)
                    ThemeEditorSection.SMART_CARDS -> viewModel.setPreviewPage(ThemePreviewPage.VERIFICATION_CODE)
                    ThemeEditorSection.GLOBAL -> Unit
                }
            }

            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                ) {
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
                        if (isBuiltin && !ready.isCreationFlow) {
                            BuiltinNoticeBanner()
                        }
                        EditorThemeShowcase(
                            ready = ready,
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    }

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        EditorSectionTabBar(
                            section = ready.section,
                            onSelect = onSectionSelected,
                        )
                        LazyColumn(
                            state = sectionListState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            item(key = "section_body_${ready.section}") {
                                ActiveEditorSectionBody(
                                    ready = ready,
                                    globalColorScheme = globalColorScheme,
                                    detailColorScheme = detailColorScheme,
                                    activeBgUiStatus = activeBgUiStatus,
                                    viewModel = viewModel,
                                    onOpenSeedPicker = onOpenSeedPicker,
                                    onExtractSeedFromPhoto = onExtractSeedFromPhoto,
                                    onPickBackground = onPickBackground,
                                    onOpenColorPicker = onOpenColorPicker,
                                )
                            }
                            item(key = "nav_spacer") {
                                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                            }
                        }
                    }
                }
            } else {
                val horizontalPadding = if (widthClass == ThemeWindowWidthClass.MEDIUM) 24.dp else 16.dp
                val formModifier = if (widthClass == ThemeWindowWidthClass.MEDIUM) {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                } else {
                    Modifier.fillMaxWidth()
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                ) {
                    // 置顶实时预览舞台（可一键折叠以获得更大编辑空间，调滑块时所见即所得）
                    if (!shortViewport && WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPadding, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (previewExpanded) {
                                EditorThemeShowcase(
                                    ready = ready,
                                    viewModel = viewModel,
                                    modifier = formModifier,
                                )
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    onClick = { previewExpanded = !previewExpanded },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = if (previewExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (previewExpanded) R.string.theme_editor_collapse_preview
                                            else R.string.theme_editor_expand_preview,
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    EditorSectionTabBar(
                        section = ready.section,
                        onSelect = onSectionSelected,
                    )

                    LazyColumn(
                        state = sectionListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            horizontal = horizontalPadding,
                            vertical = 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (shortViewport) {
                            item(key = "editor_preview_short") {
                                EditorThemeShowcase(
                                    ready = ready,
                                    viewModel = viewModel,
                                    modifier = formModifier,
                                )
                            }
                        }
                        if (ready.highTextContrastEnabled) {
                            item(key = "editor_hc_banner") {
                                ThemeHighContrastBanner(
                                    text = stringResource(R.string.theme_editor_high_contrast_banner),
                                    modifier = formModifier,
                                )
                            }
                        }
                        if (isBuiltin && !ready.isCreationFlow) {
                            item(key = "editor_builtin_notice") {
                                BuiltinNoticeBanner(modifier = formModifier)
                            }
                        }
                        item(key = "editor_section_body_${ready.section}") {
                            Column(modifier = formModifier) {
                                ActiveEditorSectionBody(
                                    ready = ready,
                                    globalColorScheme = globalColorScheme,
                                    detailColorScheme = detailColorScheme,
                                    activeBgUiStatus = activeBgUiStatus,
                                    viewModel = viewModel,
                                    onOpenSeedPicker = onOpenSeedPicker,
                                    onExtractSeedFromPhoto = onExtractSeedFromPhoto,
                                    onPickBackground = onPickBackground,
                                    onOpenColorPicker = onOpenColorPicker,
                                )
                            }
                        }
                        item(key = "editor_nav_spacer") {
                            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveEditorSectionBody(
    ready: ThemeEditorUiState.Ready,
    globalColorScheme: ColorScheme,
    detailColorScheme: ColorScheme,
    activeBgUiStatus: vip.mystery0.pixel.text.ui.theme.BackgroundCustomizationUiStatus,
    viewModel: ThemeEditorViewModel,
    onOpenSeedPicker: () -> Unit,
    onExtractSeedFromPhoto: () -> Unit,
    onPickBackground: (ThemeBackgroundScope) -> Unit,
    onOpenColorPicker: (EditorColorDialogTarget) -> Unit,
) {
    when (ready.section) {
        ThemeEditorSection.GLOBAL -> GlobalEditorSectionContent(
            ready = ready,
            globalColorScheme = globalColorScheme,
            globalBgStatus = activeBgUiStatus,
            viewModel = viewModel,
            onOpenSeedPicker = onOpenSeedPicker,
            onExtractSeedFromPhoto = onExtractSeedFromPhoto,
            onPickGlobalBackground = { onPickBackground(ThemeBackgroundScope.GLOBAL) },
        )
        ThemeEditorSection.LIST -> ListEditorSectionContent(
            ready = ready,
            globalColorScheme = globalColorScheme,
            listBgStatus = activeBgUiStatus,
            viewModel = viewModel,
            onPickListBackground = { onPickBackground(ThemeBackgroundScope.LIST) },
            onOpenColorPicker = onOpenColorPicker,
        )
        ThemeEditorSection.DETAIL -> DetailEditorSectionContent(
            ready = ready,
            detailColorScheme = detailColorScheme,
            detailBgStatus = activeBgUiStatus,
            viewModel = viewModel,
            onPickDetailBackground = { onPickBackground(ThemeBackgroundScope.DETAIL) },
            onOpenColorPicker = onOpenColorPicker,
        )
        ThemeEditorSection.SMART_CARDS -> SmartCardsEditorSectionContent(
            ready = ready,
            globalBgStatus = activeBgUiStatus,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun EditorSectionTabBar(
    section: ThemeEditorSection,
    onSelect: (ThemeEditorSection) -> Unit,
) {
    val tabs = listOf(
        ThemeEditorSection.GLOBAL to R.string.theme_editor_tab_global,
        ThemeEditorSection.LIST to R.string.theme_editor_tab_list,
        ThemeEditorSection.DETAIL to R.string.theme_editor_tab_detail,
        ThemeEditorSection.SMART_CARDS to R.string.theme_editor_tab_smart_cards,
    )
    val selectedIndex = tabs.indexOfFirst { it.first == section }.coerceAtLeast(0)
    val tabContent: @Composable () -> Unit = {
        tabs.forEach { (tabSection, labelRes) ->
            Tab(
                selected = tabSection == section,
                onClick = { onSelect(tabSection) },
                text = {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.titleSmall.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = resolveThemeWindowWidthClass(maxWidth.value) == ThemeWindowWidthClass.COMPACT
        if (compact || LocalDensity.current.fontScale >= 1.15f) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedIndex,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background,
                tabs = tabContent,
            )
        } else {
            PrimaryTabRow(
                selectedTabIndex = selectedIndex,
                containerColor = MaterialTheme.colorScheme.background,
                tabs = tabContent,
            )
        }
    }
}

@Composable
private fun BuiltinNoticeBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.theme_editor_builtin_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun EditorThemeShowcase(
    ready: ThemeEditorUiState.Ready,
    viewModel: ThemeEditorViewModel,
    modifier: Modifier = Modifier,
) {
    val capturedAssets = ready.previewAssets
    val capturedTargetId = ready.targetThemeId
    val revisionKey = remember(
        capturedTargetId,
        ready.previewMode,
        ready.unsavedChangeCount,
        capturedAssets,
    ) {
        listOf(capturedTargetId, ready.previewMode, ready.unsavedChangeCount, capturedAssets.keys)
    }
    val resolveFile: (ThemeImageReference) -> File? = remember(capturedTargetId, capturedAssets, viewModel) {
        { ref -> capturedAssets[ref] ?: runBlocking { viewModel.resolvePreviewAssetFile(ref) } }
    }

    ThemeShowcase(
        visuals = ready.previewVisuals,
        mode = ready.previewMode,
        highTextContrastEnabled = ready.highTextContrastEnabled,
        assetScope = viewModel,
        resolveFile = resolveFile,
        modifier = modifier,
        revisionKey = revisionKey,
        page = ready.previewPage.toShowcasePage(),
        onPageChange = { viewModel.setPreviewPage(it.toDomainPage()) },
        onModeChange = viewModel::setPreviewMode,
        showSimInfo = ready.readingPreferences.showSimInfo,
    )
}

private class EditorColorPickerSpec(
    val title: String,
    val status: ThemeColorFieldStatus,
    val colorScheme: ColorScheme,
    val comparisonBackground: Color,
    val globalDefault: Color,
    val selectedActsAsBackground: Boolean,
)

private fun resolveEditorColorPickerSpec(
    ready: ThemeEditorUiState.Ready,
    target: EditorColorDialogTarget,
    globalColorScheme: ColorScheme,
    detailColorScheme: ColorScheme,
): EditorColorPickerSpec {
    val visuals = ready.previewVisuals
    val mode = ready.previewMode
    val listStyle = resolveConversationListStyle(
        visuals = visuals,
        mode = mode,
        colorScheme = globalColorScheme,
        highTextContrastEnabled = ready.highTextContrastEnabled,
    )
    val detailDefaults = resolveConversationDetailDefaultColors(
        colorScheme = detailColorScheme,
        highTextContrastEnabled = ready.highTextContrastEnabled,
    )
    val detailColors = if (mode == ThemeMode.LIGHT) visuals.detail.light else visuals.detail.dark

    return when (target) {
        EditorColorDialogTarget.LIST_ROW_BACKGROUND -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_row_color),
            status = ready.listColorStatus(mode, ThemeListColorField.ROW_BACKGROUND),
            colorScheme = globalColorScheme,
            comparisonBackground = listStyle.senderColor,
            globalDefault = globalColorScheme.surface,
            selectedActsAsBackground = true,
        )
        EditorColorDialogTarget.LIST_SENDER -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_sender_color),
            status = ready.listColorStatus(mode, ThemeListColorField.SENDER),
            colorScheme = globalColorScheme,
            comparisonBackground = listStyle.opaqueRowBackgroundColor,
            globalDefault = globalColorScheme.onSurface,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.LIST_SUMMARY -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_snippet_color),
            status = ready.listColorStatus(mode, ThemeListColorField.SUMMARY),
            colorScheme = globalColorScheme,
            comparisonBackground = listStyle.opaqueRowBackgroundColor,
            globalDefault = globalColorScheme.onSurfaceVariant,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.LIST_TIMESTAMP -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_time_color),
            status = ready.listColorStatus(mode, ThemeListColorField.TIMESTAMP),
            colorScheme = globalColorScheme,
            comparisonBackground = listStyle.opaqueRowBackgroundColor,
            globalDefault = globalColorScheme.primary,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.LIST_UNREAD_INDICATOR -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_unread_color),
            status = ready.listColorStatus(mode, ThemeListColorField.UNREAD_INDICATOR),
            colorScheme = globalColorScheme,
            comparisonBackground = listStyle.opaqueRowBackgroundColor,
            globalDefault = globalColorScheme.error,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.LIST_SELECTED_ROW_BACKGROUND -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_list_selected_row_color),
            status = ready.listColorStatus(mode, ThemeListColorField.SELECTED_ROW_BACKGROUND),
            colorScheme = globalColorScheme,
            comparisonBackground = globalColorScheme.onSecondaryContainer,
            globalDefault = globalColorScheme.secondaryContainer,
            selectedActsAsBackground = true,
        )
        EditorColorDialogTarget.DETAIL_RECEIVED_TEXT -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.settings_customization_received_text),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.RECEIVED_TEXT),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColors.receivedBubbleColor.resolveOr(
                detailColorScheme,
                detailDefaults.bubbleColor,
            ),
            globalDefault = detailDefaults.textColor,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.settings_customization_received_bubble),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.RECEIVED_BUBBLE),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColors.receivedTextColor.resolveOr(
                detailColorScheme,
                detailDefaults.textColor,
            ),
            globalDefault = detailDefaults.bubbleColor,
            selectedActsAsBackground = true,
        )
        EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE_BORDER -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_detail_received_border_color),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.RECEIVED_BUBBLE_BORDER),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColorScheme.background,
            globalDefault = detailColorScheme.outlineVariant,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_SENT_TEXT -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.settings_customization_sent_text),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.SENT_TEXT),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColors.sentBubbleColor.resolveOr(
                detailColorScheme,
                detailDefaults.bubbleColor,
            ),
            globalDefault = detailDefaults.textColor,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_SENT_BUBBLE -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.settings_customization_sent_bubble),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.SENT_BUBBLE),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColors.sentTextColor.resolveOr(
                detailColorScheme,
                detailDefaults.textColor,
            ),
            globalDefault = detailDefaults.bubbleColor,
            selectedActsAsBackground = true,
        )
        EditorColorDialogTarget.DETAIL_SENT_BUBBLE_BORDER -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_detail_sent_border_color),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.SENT_BUBBLE_BORDER),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColorScheme.background,
            globalDefault = detailColorScheme.outlineVariant,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_LINK -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_detail_link_color),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.LINK),
            colorScheme = detailColorScheme,
            comparisonBackground = detailDefaults.bubbleColor,
            globalDefault = detailColorScheme.primary,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_META_TEXT -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_detail_meta_color),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.META_TEXT),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColorScheme.background,
            globalDefault = detailColorScheme.onSurfaceVariant,
            selectedActsAsBackground = false,
        )
        EditorColorDialogTarget.DETAIL_INPUT_BACKGROUND -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.settings_customization_input_bg),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.INPUT_BACKGROUND),
            colorScheme = detailColorScheme,
            comparisonBackground = detailColorScheme.onSurfaceVariant,
            globalDefault = detailDefaults.inputBackgroundColor,
            selectedActsAsBackground = true,
        )
        EditorColorDialogTarget.DETAIL_SEND_BUTTON -> EditorColorPickerSpec(
            title = AppStrings.get(R.string.theme_detail_send_btn_color),
            status = ready.detailColorStatus(mode, ThemeDetailColorField.SEND_BUTTON),
            colorScheme = detailColorScheme,
            comparisonBackground = detailDefaults.inputBackgroundColor,
            globalDefault = detailColorScheme.primary,
            selectedActsAsBackground = true,
        )
    }
}
