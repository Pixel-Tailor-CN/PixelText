package vip.mystery0.pixel.text.ui.screen.theme

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.ui.component.theme.ThemeShowcase
import vip.mystery0.pixel.text.viewmodel.ThemeImportEntryMode
import vip.mystery0.pixel.text.viewmodel.ThemeImportErrorReason
import vip.mystery0.pixel.text.viewmodel.ThemeImportEvent
import vip.mystery0.pixel.text.viewmodel.ThemeImportNameError
import vip.mystery0.pixel.text.viewmodel.ThemeImportPhase
import vip.mystery0.pixel.text.viewmodel.ThemeImportUiState
import vip.mystery0.pixel.text.viewmodel.ThemeImportViewModel

private val INTERNAL_IMPORT_MIME_TYPES = arrayOf(
    THEME_PACKAGE_MIME_TYPE,
    "application/zip",
    "application/x-zip-compressed",
    "application/octet-stream",
    "*/*",
)

private const val EXPANDED_WIDTH_DP = 840
private const val MEDIUM_MAX_WIDTH_DP = 720
private const val LARGE_FONT_THRESHOLD = 1.3f
private const val EXTRA_LARGE_FONT_THRESHOLD = 1.75f

/**
 * 应用内主题导入页面入口（供主题库导航至 `themes/import` 接入）：
 * 首次进入自动唤起系统文档选择器，首次取消选择时返回主题库。
 */
@Composable
fun ThemeImportScreen(onNavigateBack: () -> Unit) {
    val viewModel: ThemeImportViewModel = koinViewModel()
    val context = LocalContext.current
    val resources = LocalResources.current
    var navigatedOut by remember { mutableStateOf(false) }
    var hasLaunchedInitialPicker by rememberSaveable { mutableStateOf(false) }
    var pendingInitialPick by rememberSaveable { mutableStateOf(false) }
    // 只防止同一界面重复拉起，进程重建后仍允许用户主动重选。
    var pickerInFlight by remember { mutableStateOf(false) }

    fun navigateBackOnce() {
        if (!navigatedOut) {
            navigatedOut = true
            onNavigateBack()
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        pickerInFlight = false
        val isInitial = pendingInitialPick
        pendingInitialPick = false
        viewModel.onDocumentPicked(uri?.toString(), isInitialPick = isInitial)
    }

    fun launchPicker(isInitial: Boolean) {
        if (pickerInFlight) return
        pickerInFlight = true
        pendingInitialPick = isInitial
        try {
            openDocumentLauncher.launch(INTERNAL_IMPORT_MIME_TYPES)
        } catch (_: ActivityNotFoundException) {
            pickerInFlight = false
            pendingInitialPick = false
            Toast.makeText(
                context,
                resources.getString(R.string.theme_package_import_no_picker),
                Toast.LENGTH_SHORT,
            ).show()
            if (isInitial) {
                navigateBackOnce()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasLaunchedInitialPicker) {
            hasLaunchedInitialPicker = true
            launchPicker(isInitial = true)
        }
    }

    ThemeImportScreenContent(
        viewModel = viewModel,
        onClose = ::navigateBackOnce,
        onReselectFile = { launchPicker(isInitial = false) },
    )
}

@Composable
internal fun ThemeImportScreenContent(
    viewModel: ThemeImportViewModel,
    onClose: () -> Unit,
    onReselectFile: (() -> Unit)?,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsState()
    val isSubmitting = (uiState.phase as? ThemeImportPhase.Ready)?.isSubmitting == true

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ThemeImportEvent.NavigateBack -> onClose()
                is ThemeImportEvent.Completed -> {
                    val message = when {
                        event.switchedExisting || event.activated -> resources.getString(
                            R.string.theme_package_import_success_applied,
                            event.displayName,
                        )
                        else -> resources.getString(
                            R.string.theme_package_import_success_installed,
                            event.displayName,
                        )
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    onClose()
                }
            }
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            if (context.findActivity()?.isChangingConfigurations != true) {
                viewModel.releaseOnExit()
            }
        }
    }

    BackHandler(enabled = true) {
        if (!isSubmitting) {
            if (uiState.phase is ThemeImportPhase.Validating) {
                viewModel.cancelValidation()
            } else {
                viewModel.dismissAndRelease()
            }
        }
    }

    val readyPhase = uiState.phase as? ThemeImportPhase.Ready
    val isDuplicate = readyPhase?.duplicateMatch != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.theme_package_import_title))
                },
                navigationIcon = {
                    IconButton(
                        enabled = !isSubmitting,
                        onClick = {
                            if (uiState.phase is ThemeImportPhase.Validating) {
                                viewModel.cancelValidation()
                            } else {
                                viewModel.dismissAndRelease()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.theme_package_import_cd_close),
                        )
                    }
                },
                actions = {
                    if (isDuplicate) {
                        Surface(
                            modifier = Modifier.padding(end = 12.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.theme_package_import_installed_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (val phase = uiState.phase) {
                ThemeImportPhase.Idle -> ImportIdleResetContent(
                    showChooseFile = uiState.entryMode == ThemeImportEntryMode.INTERNAL &&
                        onReselectFile != null,
                    onClose = viewModel::dismissAndRelease,
                    onChooseFile = { onReselectFile?.invoke() },
                )

                ThemeImportPhase.Validating -> ImportValidatingContent(
                    onCancel = viewModel::cancelValidation,
                )

                is ThemeImportPhase.Invalid -> ImportInvalidContent(
                    reason = phase.reason,
                    showReselect = uiState.entryMode == ThemeImportEntryMode.INTERNAL &&
                        onReselectFile != null,
                    onClose = viewModel::dismissAndRelease,
                    onReselect = { onReselectFile?.invoke() },
                )

                is ThemeImportPhase.Ready -> ImportReadyContent(
                    uiState = uiState,
                    ready = phase,
                    viewModel = viewModel,
                )
            }
        }
    }
}

@Composable
private fun ImportIdleResetContent(
    showChooseFile: Boolean,
    onClose: () -> Unit,
    onChooseFile: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val stackButtons = fontScale >= LARGE_FONT_THRESHOLD
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.theme_package_import_session_reset_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.theme_package_import_session_reset_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                if (showChooseFile && stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onChooseFile,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_choose_file))
                        }
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_close))
                        }
                    }
                } else if (showChooseFile) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_close))
                        }
                        Button(
                            onClick = onChooseFile,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_choose_file))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.theme_package_import_action_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportValidatingContent(
    onCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LoadingIndicator()
                Text(
                    text = stringResource(R.string.theme_package_import_validating),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.theme_package_import_validating_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_import_action_cancel))
                }
            }
        }
    }
}

@Composable
private fun ImportInvalidContent(
    reason: ThemeImportErrorReason,
    showReselect: Boolean,
    onClose: () -> Unit,
    onReselect: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val stackButtons = fontScale >= LARGE_FONT_THRESHOLD
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.errorContainer,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.theme_package_import_invalid_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(importErrorMessageRes(reason)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.theme_package_import_invalid_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                if (showReselect && stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onReselect,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_reselect))
                        }
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_close))
                        }
                    }
                } else if (showReselect) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_close))
                        }
                        Button(
                            onClick = onReselect,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_reselect))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.theme_package_import_action_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportReadyContent(
    uiState: ThemeImportUiState,
    ready: ThemeImportPhase.Ready,
    viewModel: ThemeImportViewModel,
) {
    val importScope = remember(ready.sessionId) { "import-session-${ready.sessionId}" }
    val revisionKey = remember(ready.sessionId, ready.fingerprint) {
        "${ready.sessionId}:${ready.fingerprint}"
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= EXPANDED_WIDTH_DP.dp
        val horizontalPadding = if (maxWidth >= 600.dp) 24.dp else 16.dp
        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 340.dp, max = 420.dp)
                        .weight(0.45f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (uiState.highTextContrastEnabled) {
                        HighContrastImportBanner()
                    }
                    ThemeShowcase(
                        visuals = ready.previewVisuals,
                        mode = ready.previewMode,
                        highTextContrastEnabled = uiState.highTextContrastEnabled,
                        assetScope = importScope,
                        revisionKey = revisionKey,
                        resolveFile = viewModel::resolvePreviewAsset,
                        onModeChange = viewModel::onPreviewModeChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ImportDetailsSection(ready = ready, viewModel = viewModel)
                    }
                    ImportBottomActionBar(ready = ready, viewModel = viewModel)
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MEDIUM_MAX_WIDTH_DP.dp)
                        .fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPadding, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (uiState.highTextContrastEnabled) {
                            HighContrastImportBanner()
                        }
                        ThemeShowcase(
                            visuals = ready.previewVisuals,
                            mode = ready.previewMode,
                            highTextContrastEnabled = uiState.highTextContrastEnabled,
                            assetScope = importScope,
                            revisionKey = revisionKey,
                            resolveFile = viewModel::resolvePreviewAsset,
                            onModeChange = viewModel::onPreviewModeChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ImportDetailsSection(ready = ready, viewModel = viewModel)
                    }
                    ImportBottomActionBar(ready = ready, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun HighContrastImportBanner() {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = stringResource(R.string.theme_package_import_high_contrast_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun ImportDetailsSection(
    ready: ThemeImportPhase.Ready,
    viewModel: ThemeImportViewModel,
) {
    val sizeText = formatPackageSize(ready.metadata.packageSizeBytes)
    val summaryText = when (ready.metadata.assetCount) {
        0 -> stringResource(R.string.theme_package_import_summary_no_images, sizeText)
        1 -> stringResource(R.string.theme_package_import_summary_image_single, sizeText)
        else -> stringResource(
            R.string.theme_package_import_summary_image_multi,
            ready.metadata.assetCount,
            sizeText,
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = ready.metadata.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            ready.metadata.publicInfo.author?.let { author ->
                Text(
                    text = stringResource(R.string.theme_package_import_author, author),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ready.metadata.publicInfo.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            ready.metadata.publicInfo.source?.let { source ->
                Text(
                    text = stringResource(R.string.theme_package_import_source, source),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val match = ready.duplicateMatch
    if (match != null) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.theme_package_import_already_installed_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    if (match.isActive) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = stringResource(R.string.theme_package_import_active_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Text(
                    text = if (match.hasVisualOverrides) {
                        stringResource(R.string.theme_package_import_local_entry_customized, match.displayName)
                    } else {
                        stringResource(R.string.theme_package_import_local_entry_plain, match.displayName)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = stringResource(R.string.theme_package_import_already_installed_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.theme_package_import_copy_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ImportDisplayNameField(
                    value = ready.inputDisplayName,
                    label = stringResource(R.string.theme_package_import_copy_name_label),
                    error = ready.nameValidationError,
                    enabled = !ready.isSubmitting,
                    onValueChange = viewModel::onDisplayNameChange,
                )
            }
        }
    } else if (ready.hasSameNameConflict || ready.nameValidationError != null) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ready.hasSameNameConflict) {
                    Text(
                        text = stringResource(R.string.theme_package_import_same_name_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.theme_package_import_same_name_body,
                            ready.suggestedDisplayName,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ImportDisplayNameField(
                    value = ready.inputDisplayName,
                    label = stringResource(R.string.theme_package_import_name_label),
                    error = ready.nameValidationError,
                    enabled = !ready.isSubmitting,
                    onValueChange = viewModel::onDisplayNameChange,
                )
            }
        }
    }

    ready.commitError?.let { errorReason ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(importErrorMessageRes(errorReason)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun ImportDisplayNameField(
    value: String,
    label: String,
    error: ThemeImportNameError?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val errorText = when (error) {
        ThemeImportNameError.REQUIRED -> stringResource(R.string.theme_package_name_err_required)
        ThemeImportNameError.TOO_LONG -> stringResource(
            R.string.theme_package_name_err_too_long,
            MAX_THEME_DISPLAY_NAME_LENGTH,
        )
        ThemeImportNameError.INVALID_CHARACTERS -> stringResource(R.string.theme_package_name_err_invalid)
        null -> null
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        isError = errorText != null,
        label = { Text(label) },
        supportingText = errorText?.let { msg -> { Text(msg) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ImportBottomActionBar(
    ready: ThemeImportPhase.Ready,
    viewModel: ThemeImportViewModel,
) {
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= LARGE_FONT_THRESHOLD
    val isExtraLargeFont = fontScale >= EXTRA_LARGE_FONT_THRESHOLD
    val canSaveName = !ready.isSubmitting && ready.nameValidationError == null

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            val narrowWidth = maxWidth < 360.dp
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (ready.isSubmitting) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ready.duplicateMatch != null) {
                        Button(
                            onClick = viewModel::switchToExisting,
                            enabled = !ready.isSubmitting,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_switch_existing))
                        }
                        if (isExtraLargeFont) {
                            FilledTonalButton(
                                onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_ONLY) },
                                enabled = canSaveName,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_save_copy))
                            }
                            OutlinedButton(
                                onClick = viewModel::dismissAndRelease,
                                enabled = !ready.isSubmitting,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_cancel))
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::dismissAndRelease,
                                    enabled = !ready.isSubmitting,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(R.string.theme_package_import_action_cancel))
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_ONLY) },
                                    enabled = canSaveName,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(R.string.theme_package_import_action_save_copy))
                                }
                            }
                        }
                    } else if (isLargeFont || narrowWidth) {
                        Button(
                            onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_AND_ACTIVATE) },
                            enabled = canSaveName,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_import_action_install_apply))
                        }
                        if (isExtraLargeFont) {
                            FilledTonalButton(
                                onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_ONLY) },
                                enabled = canSaveName,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_install))
                            }
                            OutlinedButton(
                                onClick = viewModel::dismissAndRelease,
                                enabled = !ready.isSubmitting,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_cancel))
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::dismissAndRelease,
                                    enabled = !ready.isSubmitting,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(R.string.theme_package_import_action_cancel))
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_ONLY) },
                                    enabled = canSaveName,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(R.string.theme_package_import_action_install))
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = viewModel::dismissAndRelease,
                                enabled = !ready.isSubmitting,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_cancel))
                            }
                            Spacer(Modifier.width(4.dp))
                            FilledTonalButton(
                                onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_ONLY) },
                                enabled = canSaveName,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_install))
                            }
                            Button(
                                onClick = { viewModel.install(ThemePackageInstallMode.INSTALL_AND_ACTIVATE) },
                                enabled = canSaveName,
                                modifier = Modifier.weight(1.25f).heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.theme_package_import_action_install_apply))
                            }
                        }
                    }
                }
            }
        }
    }
}

@StringRes
private fun importErrorMessageRes(reason: ThemeImportErrorReason): Int = when (reason) {
    ThemeImportErrorReason.CORRUPT_OR_INCOMPLETE -> R.string.theme_package_import_err_corrupt
    ThemeImportErrorReason.UNSUPPORTED_FORMAT_OR_SCHEMA -> R.string.theme_package_import_err_unsupported_format
    ThemeImportErrorReason.UNSUPPORTED_VERSION -> R.string.theme_package_import_err_unsupported_version
    ThemeImportErrorReason.LIMIT_EXCEEDED -> R.string.theme_package_import_err_limit_exceeded
    ThemeImportErrorReason.MISSING_ASSET -> R.string.theme_package_import_err_missing_asset
    ThemeImportErrorReason.INSUFFICIENT_STORAGE -> R.string.theme_package_import_err_insufficient_storage
    ThemeImportErrorReason.PERMISSION_DENIED -> R.string.theme_package_import_err_permission_denied
    ThemeImportErrorReason.DISALLOWED_SOURCE -> R.string.theme_package_import_err_disallowed_source
    ThemeImportErrorReason.IO_UNREADABLE -> R.string.theme_package_import_err_unreadable
    ThemeImportErrorReason.CONCURRENT_CONFLICT -> R.string.theme_package_import_err_concurrent
    ThemeImportErrorReason.TARGET_MISSING -> R.string.theme_package_import_err_target_missing
    ThemeImportErrorReason.SESSION_EXPIRED -> R.string.theme_package_import_err_session_expired
}

internal fun formatPackageSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = (bytes / 1024.0).coerceAtLeast(1.0)
    if (kb < 1024.0) return "${kb.toInt()} KB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
