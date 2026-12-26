package vip.mystery0.pixel.text.ui.screen.theme

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.theme.AndroidThemePackageUriGateway
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_AUTHOR_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DESCRIPTION_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_EXTENSION
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSummary
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.ui.theme.calculateBoundedInSampleSize
import vip.mystery0.pixel.text.ui.theme.resolveGlobalColorScheme
import vip.mystery0.pixel.text.viewmodel.ThemeExportErrorReason
import vip.mystery0.pixel.text.viewmodel.ThemeExportEvent
import vip.mystery0.pixel.text.viewmodel.ThemeExportFeedback
import vip.mystery0.pixel.text.viewmodel.ThemeExportStep
import vip.mystery0.pixel.text.viewmodel.ThemeExportTextError
import vip.mystery0.pixel.text.viewmodel.ThemeExportViewModel

private const val EXPORT_LARGE_FONT_THRESHOLD = 1.3f
private const val EXPORT_THUMB_MAX_EDGE_PX = 360

/**
 * 主题库导出/分享底部面板（由主题库持有目标 ID 时展示）：
 * 绑定目标主题、支持有改动时原版/个人版二选一与重新冻结、显示公开摘要与全部导出图片缩略图风险提示，
 * 并通过同一冻结会话执行 SAF 保存与系统只读分享。
 */
@Composable
fun ThemeExportSheet(
    themeId: String,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val viewModel: ThemeExportViewModel = koinViewModel()
    val uriGateway: AndroidThemePackageUriGateway = koinInject()
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsState()
    val isBusy = when (val step = uiState.step) {
        is ThemeExportStep.Confirm -> step.isExporting
        is ThemeExportStep.Preparing -> true
        else -> false
    }
    val latestBusy = rememberUpdatedState(isBusy)
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = remember {
            { target -> target != SheetValue.Hidden || !latestBusy.value }
        },
    )

    // 仅记录发起 CreateDocument 时的主题 ID、冻结会话 ID 与代次（绝不保存私有 URI）。
    var pendingSafTargetKey by rememberSaveable { mutableStateOf<String?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(THEME_PACKAGE_MIME_TYPE),
    ) { uri ->
        val pending = decodeSafTargetKey(pendingSafTargetKey)
        pendingSafTargetKey = null
        if (uri != null && pending != null) {
            viewModel.exportToSaf(
                uriString = uri.toString(),
                expectedThemeId = pending.themeId,
                expectedSessionId = pending.sessionId,
                expectedGeneration = pending.generation,
            )
        }
    }

    LaunchedEffect(themeId) {
        viewModel.bindTarget(themeId)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ThemeExportEvent.LaunchSystemShare -> {
                    val chooserResult = uriGateway.buildShareChooserIntent(
                        shareFile = event.shareFile,
                        displayLabel = event.displayLabel,
                        displayName = buildSuggestedThemeExportFilename(event.displayLabel),
                        chooserTitle = resources.getString(R.string.theme_package_export_chooser_title),
                    )
                    chooserResult.fold(
                        onSuccess = { chooser ->
                            try {
                                context.startActivity(chooser)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.theme_package_export_no_share_app),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } catch (_: SecurityException) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.theme_package_export_err_permission),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onFailure = {
                            viewModel.reportShareLaunchFailed()
                            Toast.makeText(
                                context,
                                resources.getString(R.string.theme_package_export_err_share_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
                ThemeExportEvent.StaleSaveRejected -> {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.theme_package_export_stale_save),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    DisposableEffect(viewModel) {
        onDispose {
            if (context.findActivity()?.isChangingConfigurations != true) {
                viewModel.closeSession()
            }
        }
    }

    fun dismissSheet() {
        if (isBusy) return
        viewModel.closeSession()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = ::dismissSheet,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            when (val step = uiState.step) {
                ThemeExportStep.Loading -> ExportBusyState(
                    message = stringResource(R.string.theme_package_export_preparing),
                    onCancel = ::dismissSheet,
                )

                is ThemeExportStep.Preparing -> ExportBusyState(
                    message = stringResource(R.string.theme_package_export_preparing),
                    onCancel = if (step.canReturnToSelection) viewModel::backToSelection else null,
                )

                is ThemeExportStep.VersionSelection -> ExportVersionSelectionContent(
                    selection = step,
                    viewModel = viewModel,
                    onCancel = ::dismissSheet,
                )

                is ThemeExportStep.MissingAssets -> ExportMissingAssetsContent(
                    step = step,
                    onClose = ::dismissSheet,
                    onBack = viewModel::backToSelection,
                    onSwitchToPersonal = viewModel::switchToPersonalAfterMissingOriginal,
                    onReimportOriginal = {
                        viewModel.closeSession()
                        onImport()
                    },
                    onFixInEditor = {
                        viewModel.closeSession()
                        onEdit(themeId)
                    },
                )

                is ThemeExportStep.Confirm -> ExportConfirmContent(
                    confirm = step,
                    highTextContrastEnabled = uiState.highTextContrastEnabled,
                    resolveConfirmedAsset = viewModel::resolveConfirmedAsset,
                    onBack = viewModel::backToSelection,
                    onClose = ::dismissSheet,
                    onSaveToFile = save@{
                        // 同一个启动器只能保留一份待回调绑定，连点不能覆盖旧目标。
                        if (pendingSafTargetKey != null || step.themeId != themeId) return@save
                        val suggested = buildSuggestedThemeExportFilename(step.metadata.name)
                        pendingSafTargetKey = encodeSafTargetKey(
                            themeId = step.themeId,
                            sessionId = step.sessionId,
                            generation = step.generation,
                        )
                        try {
                            createDocumentLauncher.launch(suggested)
                        } catch (_: ActivityNotFoundException) {
                            pendingSafTargetKey = null
                            Toast.makeText(
                                context,
                                resources.getString(R.string.theme_package_export_no_save_app),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onShare = {
                        if (pendingSafTargetKey == null && step.themeId == themeId) viewModel.prepareShare()
                    },
                )

                is ThemeExportStep.Failed -> ExportFailedContent(
                    step = step,
                    onClose = ::dismissSheet,
                    onBack = viewModel::backToSelection,
                    onRetry = viewModel::retryPrepare,
                )
            }
        }
    }
}

@Composable
private fun ExportBusyState(
    message: String,
    onCancel: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LoadingIndicator()
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        OutlinedButton(
            enabled = onCancel != null,
            onClick = { onCancel?.invoke() },
            modifier = Modifier.heightIn(min = 48.dp),
            shape = CircleShape,
        ) {
            Text(stringResource(R.string.theme_package_import_action_cancel))
        }
    }
}

@Composable
private fun ExportVersionSelectionContent(
    selection: ThemeExportStep.VersionSelection,
    viewModel: ThemeExportViewModel,
    onCancel: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= EXPORT_LARGE_FONT_THRESHOLD

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.theme_package_export_choose_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        R.string.theme_package_export_choose_subtitle,
                        selection.themeDisplayName,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.theme_package_export_cd_close),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val origSelected = selection.selectedVariant == ThemePackageExportVariant.ORIGINAL
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .selectable(
                        selected = origSelected,
                        role = Role.RadioButton,
                        onClick = { viewModel.selectVariant(ThemePackageExportVariant.ORIGINAL) },
                    ),
                shape = RoundedCornerShape(24.dp),
                color = if (origSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (origSelected) 2.5.dp else 1.dp,
                    color = if (origSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = origSelected, onClick = null)
                        Text(
                            text = stringResource(R.string.theme_package_export_original),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        AssetCountBadge(selection.originalAssetCount)
                    }
                    Text(
                        text = if (!selection.originalAuthor.isNullOrBlank()) {
                            stringResource(
                                R.string.theme_package_export_original_desc_author,
                                selection.originalAuthor,
                            )
                        } else {
                            stringResource(R.string.theme_package_export_original_desc_no_author)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val personalSelected = selection.selectedVariant == ThemePackageExportVariant.PERSONAL
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .selectable(
                        selected = personalSelected,
                        role = Role.RadioButton,
                        onClick = { viewModel.selectVariant(ThemePackageExportVariant.PERSONAL) },
                    ),
                shape = RoundedCornerShape(24.dp),
                color = if (personalSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (personalSelected) 2.5.dp else 1.dp,
                    color = if (personalSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = personalSelected, onClick = null)
                        Text(
                            text = stringResource(R.string.theme_package_export_mine),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        AssetCountBadge(selection.personalAssetCount)
                    }
                    Text(
                        text = stringResource(R.string.theme_package_export_mine_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (personalSelected) {
                        val nameError = when {
                            ThemeExportTextError.NAME_REQUIRED in selection.textErrors ->
                                stringResource(R.string.theme_package_name_err_required)
                            ThemeExportTextError.NAME_TOO_LONG in selection.textErrors ->
                                stringResource(
                                    R.string.theme_package_name_err_too_long,
                                    MAX_THEME_DISPLAY_NAME_LENGTH,
                                )
                            ThemeExportTextError.INVALID_CHARACTERS in selection.textErrors ->
                                stringResource(R.string.theme_package_name_err_invalid)
                            else -> null
                        }
                        OutlinedTextField(
                            value = selection.personalName,
                            onValueChange = viewModel::onPersonalNameChange,
                            singleLine = true,
                            isError = nameError != null,
                            label = { Text(stringResource(R.string.theme_package_export_field_name)) },
                            supportingText = nameError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        val authorError = when {
                            ThemeExportTextError.AUTHOR_TOO_LONG in selection.textErrors ->
                                stringResource(
                                    R.string.theme_package_export_author_too_long,
                                    MAX_THEME_AUTHOR_LENGTH,
                                )
                            else -> null
                        }
                        OutlinedTextField(
                            value = selection.personalAuthor,
                            onValueChange = viewModel::onPersonalAuthorChange,
                            singleLine = true,
                            isError = authorError != null,
                            label = { Text(stringResource(R.string.theme_package_export_field_author)) },
                            supportingText = authorError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        val descError = when {
                            ThemeExportTextError.DESCRIPTION_TOO_LONG in selection.textErrors ->
                                stringResource(
                                    R.string.theme_package_export_description_too_long,
                                    MAX_THEME_DESCRIPTION_LENGTH,
                                )
                            else -> null
                        }
                        OutlinedTextField(
                            value = selection.personalDescription,
                            onValueChange = viewModel::onPersonalDescriptionChange,
                            minLines = 2,
                            maxLines = 4,
                            isError = descError != null,
                            label = { Text(stringResource(R.string.theme_package_export_field_description)) },
                            supportingText = descError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.theme_package_export_provenance,
                                    selection.provenance,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        val canProceed = selection.selectedVariant == ThemePackageExportVariant.ORIGINAL ||
            selection.textErrors.isEmpty()

        Spacer(Modifier.height(4.dp))
        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = viewModel::proceedFromSelection,
                    enabled = canProceed,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_export_next))
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_import_action_cancel))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_import_action_cancel))
                }
                Button(
                    onClick = viewModel::proceedFromSelection,
                    enabled = canProceed,
                    modifier = Modifier.weight(1.6f).heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_export_next))
                }
            }
        }
    }
}

@Composable
private fun ExportMissingAssetsContent(
    step: ThemeExportStep.MissingAssets,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onSwitchToPersonal: () -> Unit,
    onReimportOriginal: () -> Unit,
    onFixInEditor: () -> Unit,
) {
    val isOriginal = step.variant == ThemePackageExportVariant.ORIGINAL
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step.canReturnToSelection) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.theme_package_export_cd_back),
                    )
                }
            }
            Text(
                text = stringResource(R.string.theme_package_export_confirm_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.theme_package_export_cd_close),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (isOriginal) {
                                    R.string.theme_package_export_original_missing_title
                                } else {
                                    R.string.theme_package_export_personal_missing_title
                                },
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(
                                if (isOriginal) {
                                    R.string.theme_package_export_original_missing_body
                                } else {
                                    R.string.theme_package_export_personal_missing_body
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        step.missingSlots.forEach { slot ->
                            Text(
                                text = stringResource(slotLabelRes(slot)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (isOriginal) {
                    if (step.canFallbackToPersonal) {
                        Button(
                            onClick = onSwitchToPersonal,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_export_switch_to_mine))
                        }
                    }
                    OutlinedButton(
                        onClick = onReimportOriginal,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.theme_package_export_reimport_original))
                    }
                    if (!step.canFallbackToPersonal) {
                        OutlinedButton(
                            onClick = onFixInEditor,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.theme_package_export_go_fix))
                        }
                    }
                } else {
                    Button(
                        onClick = onFixInEditor,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text(stringResource(R.string.theme_package_export_go_fix))
                    }
                }
            }
        }

        ExportActionButtonsRow(
            enabled = false,
            isExporting = false,
            onSaveToFile = {},
            onShare = {},
        )
    }
}

@Composable
private fun ExportConfirmContent(
    confirm: ThemeExportStep.Confirm,
    highTextContrastEnabled: Boolean,
    resolveConfirmedAsset: (String) -> File?,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onSaveToFile: () -> Unit,
    onShare: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (confirm.canReturnToSelection) {
                IconButton(
                    onClick = onBack,
                    enabled = !confirm.isExporting,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.theme_package_export_cd_back),
                    )
                }
            }
            Text(
                text = stringResource(R.string.theme_package_export_confirm_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                enabled = !confirm.isExporting,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.theme_package_export_cd_close),
                )
            }
        }

        // 公开信息摘要
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = confirm.metadata.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (confirm.canReturnToSelection) {
                        TextButton(
                            onClick = onBack,
                            enabled = !confirm.isExporting,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.theme_package_export_edit_details))
                        }
                    }
                }
                confirm.metadata.publicInfo.author?.let { author ->
                    Text(
                        text = stringResource(R.string.theme_package_export_author_line, author),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                confirm.metadata.publicInfo.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                confirm.metadata.publicInfo.source?.let { source ->
                    Text(
                        text = stringResource(R.string.theme_package_export_provenance, source),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(
                        R.string.theme_package_export_package_size,
                        formatPackageSize(confirm.estimatedPackageSizeBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    text = stringResource(R.string.theme_package_export_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (confirm.assetSummaries.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.theme_package_export_image_warning_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.theme_package_export_image_warning_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            Text(
                text = stringResource(
                    R.string.theme_package_export_images_header,
                    confirm.assetSummaries.size,
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth >= 320.dp && fontScale < EXPORT_LARGE_FONT_THRESHOLD
                val rows = if (twoColumns) {
                    confirm.assetSummaries.chunked(2)
                } else {
                    confirm.assetSummaries.map { listOf(it) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { summary ->
                                ExportAssetThumbnailCard(
                                    sessionId = confirm.sessionId,
                                    summary = summary,
                                    resolveConfirmedAsset = resolveConfirmedAsset,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (twoColumns && rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        } else {
            // 纯配色（无背景图）确认卡，不显示背景图片警告
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.theme_package_export_no_bg_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.theme_package_export_no_bg_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            ExportColorPaletteSummaryCard(
                visuals = confirm.confirmedVisuals,
                highTextContrastEnabled = highTextContrastEnabled,
            )
        }

        when (val feedback = confirm.feedback) {
            ThemeExportFeedback.SavedToFile -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.theme_package_export_saved_ok),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            is ThemeExportFeedback.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(exportErrorMessageRes(feedback.reason)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            null -> Unit
        }

        if (confirm.isExporting) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        ExportActionButtonsRow(
            enabled = !confirm.isExporting,
            isExporting = confirm.isExporting,
            onSaveToFile = onSaveToFile,
            onShare = onShare,
        )
    }
}

@Composable
private fun ExportAssetThumbnailCard(
    sessionId: String,
    summary: ThemePackageAssetSummary,
    resolveConfirmedAsset: (String) -> File?,
    modifier: Modifier = Modifier,
) {
    // 通过受限 IO 采样加载冻结会话资产缩略图；会话在确认与导出期内不提前释放。
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = sessionId,
        key2 = summary.logicalId,
    ) {
        value = withContext(Dispatchers.IO) {
            val file = resolveConfirmedAsset(summary.logicalId) ?: return@withContext null
            decodeBoundedThumbnail(file)
        }
    }

    val slotLabels = summary.slots
        .sortedBy { it.ordinal }
        .map { stringResource(slotLabelRes(it)) }
        .joinToString(" · ")

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val image = bitmap
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = slotLabels,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.theme_package_size_approx,
                    formatPackageSize(summary.sizeBytes),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExportColorPaletteSummaryCard(
    visuals: ThemeVisuals,
    highTextContrastEnabled: Boolean,
) {
    val context = LocalContext.current
    val lightFallback = remember(context) { dynamicLightColorScheme(context) }
    val darkFallback = remember(context) { dynamicDarkColorScheme(context) }
    val lightScheme = remember(visuals, lightFallback, highTextContrastEnabled) {
        resolveGlobalColorScheme(visuals, ThemeMode.LIGHT, lightFallback, highTextContrastEnabled)
    }
    val darkScheme = remember(visuals, darkFallback, highTextContrastEnabled) {
        resolveGlobalColorScheme(visuals, ThemeMode.DARK, darkFallback, highTextContrastEnabled)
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
                text = stringResource(R.string.theme_package_export_palette_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PaletteSwatchDot(lightScheme.primary)
                PaletteSwatchDot(lightScheme.secondary)
                PaletteSwatchDot(lightScheme.tertiaryContainer)
                PaletteSwatchDot(darkScheme.primary)
                Text(
                    text = stringResource(R.string.theme_package_export_palette_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatchDot(color: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

@Composable
private fun ExportFailedContent(
    step: ThemeExportStep.Failed,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(exportErrorMessageRes(step.reason)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step.canReturnToSelection) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_export_cd_back))
                }
            } else {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_import_action_close))
                }
            }
            if (step.canRetry) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.theme_package_export_retry))
                }
            }
        }
    }
}

@Composable
private fun ExportActionButtonsRow(
    enabled: Boolean,
    isExporting: Boolean,
    onSaveToFile: () -> Unit,
    onShare: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val stack = fontScale >= EXPORT_LARGE_FONT_THRESHOLD
    if (stack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onShare,
                enabled = enabled && !isExporting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.theme_package_export_share_system))
            }
            FilledTonalButton(
                onClick = onSaveToFile,
                enabled = enabled && !isExporting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.theme_package_export_save_file))
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onSaveToFile,
                enabled = enabled && !isExporting,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.theme_package_export_save_file))
            }
            Button(
                onClick = onShare,
                enabled = enabled && !isExporting,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.theme_package_export_share_system))
            }
        }
    }
}

@Composable
private fun AssetCountBadge(count: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = when (count) {
                0 -> stringResource(R.string.theme_package_export_badge_no_images)
                1 -> stringResource(R.string.theme_package_export_badge_images_single)
                else -> stringResource(R.string.theme_package_export_badge_images_multi, count)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun decodeBoundedThumbnail(file: File): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val sample = calculateBoundedInSampleSize(
            srcWidth = w,
            srcHeight = h,
            reqWidth = EXPORT_THUMB_MAX_EDGE_PX,
            reqHeight = EXPORT_THUMB_MAX_EDGE_PX,
            maxEdgePx = EXPORT_THUMB_MAX_EDGE_PX,
        )
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )?.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

private data class PendingSafTarget(
    val themeId: String,
    val sessionId: String,
    val generation: Long,
)

private fun encodeSafTargetKey(
    themeId: String,
    sessionId: String,
    generation: Long,
): String = "$themeId\u001F$sessionId\u001F$generation"

private fun decodeSafTargetKey(raw: String?): PendingSafTarget? {
    if (raw.isNullOrEmpty()) return null
    val parts = raw.split('\u001F')
    if (parts.size != 3) return null
    val generation = parts[2].toLongOrNull() ?: return null
    return PendingSafTarget(
        themeId = parts[0],
        sessionId = parts[1],
        generation = generation,
    )
}

internal fun buildSuggestedThemeExportFilename(displayName: String): String {
    val sanitized = displayName
        .replace('/', '_')
        .replace('\\', '_')
        .replace(':', '_')
        .filterNot { it.isISOControl() }
        .trim()
        .trim('.')
        .ifBlank { "theme" }
    return "$sanitized.$THEME_PACKAGE_EXTENSION"
}

@StringRes
private fun slotLabelRes(slot: ThemePackageAssetSlot): Int = when (slot) {
    ThemePackageAssetSlot.GLOBAL_LIGHT -> R.string.theme_package_slot_global_light
    ThemePackageAssetSlot.GLOBAL_DARK -> R.string.theme_package_slot_global_dark
    ThemePackageAssetSlot.LIST_LIGHT -> R.string.theme_package_slot_list_light
    ThemePackageAssetSlot.LIST_DARK -> R.string.theme_package_slot_list_dark
    ThemePackageAssetSlot.DETAIL_LIGHT -> R.string.theme_package_slot_detail_light
    ThemePackageAssetSlot.DETAIL_DARK -> R.string.theme_package_slot_detail_dark
}

@StringRes
private fun exportErrorMessageRes(reason: ThemeExportErrorReason): Int = when (reason) {
    ThemeExportErrorReason.TARGET_UNAVAILABLE -> R.string.theme_package_export_err_target_unavailable
    ThemeExportErrorReason.CONCURRENT_CONFLICT -> R.string.theme_package_export_err_concurrent
    ThemeExportErrorReason.INSUFFICIENT_STORAGE -> R.string.theme_package_export_err_storage
    ThemeExportErrorReason.INTEGRITY_FAILED -> R.string.theme_package_export_err_integrity
    ThemeExportErrorReason.PERMISSION_DENIED -> R.string.theme_package_export_err_permission
    ThemeExportErrorReason.IO_ERROR -> R.string.theme_package_export_err_io
}
