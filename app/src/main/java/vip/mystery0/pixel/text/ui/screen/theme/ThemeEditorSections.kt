package vip.mystery0.pixel.text.ui.screen.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH
import vip.mystery0.pixel.text.domain.theme.MIN_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeFieldOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.ui.component.theme.ThemeSegmentedSelector
import vip.mystery0.pixel.text.ui.component.theme.displayName
import vip.mystery0.pixel.text.ui.component.theme.toThemeHex
import vip.mystery0.pixel.text.ui.theme.BackgroundCustomizationUiStatus
import vip.mystery0.pixel.text.ui.theme.resolveConversationDetailDefaultColors
import vip.mystery0.pixel.text.ui.theme.resolveConversationListStyle
import vip.mystery0.pixel.text.ui.theme.resolveOr
import vip.mystery0.pixel.text.viewmodel.ThemeEditorViewModel
import vip.mystery0.pixel.text.viewmodel.theme.ThemeBackgroundSlotStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeColorFieldStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorUiState
import java.util.Locale
import kotlin.math.roundToInt

private const val MIN_LIST_ROW_OPACITY_UI = 0.60f
private const val MAX_LIST_ROW_OPACITY_UI = 1.00f

internal enum class EditorColorDialogTarget {
    LIST_ROW_BACKGROUND,
    LIST_SENDER,
    LIST_SUMMARY,
    LIST_TIMESTAMP,
    LIST_UNREAD_INDICATOR,
    DETAIL_RECEIVED_TEXT,
    DETAIL_RECEIVED_BUBBLE,
    DETAIL_SENT_TEXT,
    DETAIL_SENT_BUBBLE,
    DETAIL_INPUT_BACKGROUND,
}

@Composable
internal fun GlobalEditorSectionContent(
    ready: ThemeEditorUiState.Ready,
    globalColorScheme: ColorScheme,
    globalBgStatus: BackgroundCustomizationUiStatus,
    viewModel: ThemeEditorViewModel,
    onOpenSeedPicker: () -> Unit,
    onExtractSeedFromPhoto: () -> Unit,
    onPickGlobalBackground: () -> Unit,
) {
    val visuals = ready.previewVisuals
    val colorSource = visuals.colorSource
    val visualEnabled = !ready.highTextContrastEnabled && !ready.isSaving && !ready.isTargetMissing
    val modeLabel = modeDisplayLabel(ready.previewMode)

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_global_color_section)) {
            EditorRadioRow(
                title = stringResource(R.string.theme_global_color_dynamic),
                subtitle = stringResource(R.string.theme_global_color_dynamic_sub),
                selected = colorSource.kind == ThemeColorSourceKind.SYSTEM_DYNAMIC,
                enabled = visualEnabled,
                onClick = { viewModel.setColorSourceKind(ThemeColorSourceKind.SYSTEM_DYNAMIC) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorRadioRow(
                title = stringResource(R.string.theme_global_color_fixed),
                subtitle = stringResource(R.string.theme_global_color_fixed_sub),
                selected = colorSource.kind == ThemeColorSourceKind.FIXED_SEED,
                enabled = visualEnabled,
                onClick = { viewModel.setColorSourceKind(ThemeColorSourceKind.FIXED_SEED) },
            )

            if (colorSource.kind == ThemeColorSourceKind.FIXED_SEED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                EditorSwitchRow(
                    title = stringResource(R.string.theme_global_same_seed),
                    checked = colorSource.useSameSeed,
                    enabled = visualEnabled,
                    onCheckedChange = viewModel::setUseSameSeed,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                val activeSeed = colorSource.seedFor(ready.previewMode)
                val seedModified = if (ready.isCreationFlow) {
                    false
                } else if (colorSource.useSameSeed || ready.previewMode == ThemeMode.LIGHT) {
                    ready.draftOverrides.colorSource.lightSeedColor != null
                } else {
                    ready.draftOverrides.colorSource.darkSeedColor != null
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                itemVerticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.theme_global_seed_color_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (visualEnabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    },
                                )
                                if (seedModified) {
                                    ModifiedBadge(stringResource(R.string.theme_badge_modified))
                                }
                            }
                            Text(
                                text = activeSeed?.let { Color(it).toThemeHex() }
                                    ?: stringResource(R.string.theme_global_seed_unset),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (seedModified && visualEnabled) {
                                IconButton(
                                    onClick = { viewModel.restoreColorSeed(ready.previewMode) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = stringResource(R.string.theme_action_undo_field),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(activeSeed?.let { Color(it) } ?: globalColorScheme.primary)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenSeedPicker,
                            enabled = visualEnabled,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.theme_action_pick_color),
                            )
                        }
                        OutlinedButton(
                            onClick = onExtractSeedFromPhoto,
                            enabled = visualEnabled,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Colorize,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.theme_action_extract_from_photo),
                            )
                        }
                    }
                }
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_global_bg_section)) {
            val slotStatus = ready.backgroundStatus(ThemeBackgroundScope.GLOBAL, ready.previewMode)
            val backgrounds = visuals.globalBackground
            val owning = isCurrentModeOwningBackground(backgrounds, ready.previewMode)

            Text(
                text = stringResource(R.string.theme_global_bg_scope),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorSwitchRow(
                title = stringResource(R.string.settings_customization_same_bg_title),
                checked = backgrounds.useSameBackgroundImage,
                enabled = visualEnabled,
                onCheckedChange = { shared ->
                    viewModel.setBackgroundSharing(
                        scope = ThemeBackgroundScope.GLOBAL,
                        useSame = shared,
                        sharedMode = ready.previewMode,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (!owning) {
                ControlledByOtherModeNotice(
                    sharedMode = backgrounds.sharedBackgroundImageMode,
                    onSwitchMode = { viewModel.setPreviewMode(backgrounds.sharedBackgroundImageMode) },
                )
            } else {
                BackgroundOverrideHeader(
                    overrideKind = slotStatus.overrideKind,
                    canUndo = visualEnabled && slotStatus.overrideKind != ThemeBackgroundOverrideKind.UNCHANGED,
                    onUndo = { viewModel.restoreBackground(ThemeBackgroundScope.GLOBAL, ready.previewMode) },
                )
                val hasGlobalImg = slotStatus.selected.kind == ThemeBackgroundKind.IMAGE
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (hasGlobalImg) {
                            stringResource(R.string.theme_global_bg_active)
                        } else {
                            stringResource(R.string.theme_global_bg_none)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (globalBgStatus.isBackgroundMissingOrInvalid) {
                        MissingBackgroundInlineAlert(
                            message = stringResource(R.string.theme_global_bg_missing),
                            enabled = visualEnabled,
                            onReselect = onPickGlobalBackground,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPickGlobalBackground,
                            enabled = visualEnabled,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.theme_action_choose_photo),
                            )
                        }
                        if (hasGlobalImg) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.setBackgroundNone(ThemeBackgroundScope.GLOBAL, ready.previewMode)
                                },
                                enabled = visualEnabled,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.theme_bg_mode_none))
                            }
                        }
                    }
                }
            }
        }

        if (!ready.isCreationFlow && ready.hasVisualChanges) {
            EditorSectionBlock(title = stringResource(R.string.theme_restore_section_title)) {
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_mode_global, modeLabel),
                    enabled = !ready.isSaving && !ready.isTargetMissing,
                    onClick = { viewModel.restoreGlobalForMode(ready.previewMode) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_shared_global),
                    enabled = !ready.isSaving && !ready.isTargetMissing,
                    onClick = viewModel::restoreGlobalShared,
                )
            }
        }
    }
}

@Composable
internal fun ListEditorSectionContent(
    ready: ThemeEditorUiState.Ready,
    globalColorScheme: ColorScheme,
    listBgStatus: BackgroundCustomizationUiStatus,
    viewModel: ThemeEditorViewModel,
    onPickListBackground: () -> Unit,
    onOpenColorPicker: (EditorColorDialogTarget) -> Unit,
) {
    val visuals = ready.previewVisuals
    val visualEnabled = !ready.highTextContrastEnabled && !ready.isSaving && !ready.isTargetMissing
    val modeLabel = modeDisplayLabel(ready.previewMode)
    val listBgSlot = ready.backgroundStatus(ThemeBackgroundScope.LIST, ready.previewMode)
    val backgrounds = visuals.list.backgrounds
    val appearance = when (ready.previewMode) {
        ThemeMode.LIGHT -> visuals.list.light
        ThemeMode.DARK -> visuals.list.dark
    }
    val listStyle = resolveConversationListStyle(
        visuals = visuals,
        mode = ready.previewMode,
        colorScheme = globalColorScheme,
        highTextContrastEnabled = ready.highTextContrastEnabled,
        isAssetAvailable = { !listBgStatus.isBackgroundMissingOrInvalid },
    )

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_list_bg_section)) {
            BackgroundThreeStateBlock(
                scope = ThemeBackgroundScope.LIST,
                previewMode = ready.previewMode,
                backgrounds = backgrounds,
                slotStatus = listBgSlot,
                bgStatus = listBgStatus,
                scopeNote = null,
                visualEnabled = visualEnabled,
                viewModel = viewModel,
                onPickBackground = onPickListBackground,
            )
        }

        EditorSectionBlock(title = stringResource(R.string.theme_list_rows_section)) {
            val rowBgStatus = ready.listColorStatus(ready.previewMode, ThemeListColorField.ROW_BACKGROUND)
            EditorColorRow(
                title = stringResource(R.string.theme_list_row_color),
                status = rowBgStatus,
                colorScheme = globalColorScheme,
                fallback = globalColorScheme.surface,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_ROW_BACKGROUND) },
                onUndo = {
                    viewModel.setListColor(
                        ready.previewMode,
                        ThemeListColorField.ROW_BACKGROUND,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            val opacityEnabled = resolveListOpacitySliderEnabled(
                highTextContrastEnabled = ready.highTextContrastEnabled || ready.isSaving || ready.isTargetMissing,
                isListBackgroundActive = ready.isListBackgroundActiveForPreviewMode,
                isListBackgroundMissing = listBgStatus.isBackgroundMissingOrInvalid,
            )
            val opacityValue = appearance.rowBackgroundOpacity
                .coerceIn(MIN_LIST_ROW_OPACITY_UI, MAX_LIST_ROW_OPACITY_UI)
            val opacityPercent = (opacityValue * 100f).roundToInt()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.theme_list_row_opacity),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (opacityEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                    Text(
                        text = if (opacityEnabled) {
                            stringResource(R.string.theme_list_row_opacity_value, opacityPercent)
                        } else {
                            stringResource(R.string.theme_list_row_opacity_disabled)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (opacityEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                    )
                }
                val opacitySliderState = remember {
                    SliderState(
                        value = opacityValue,
                        trackRange = MIN_LIST_ROW_OPACITY_UI..MAX_LIST_ROW_OPACITY_UI,
                    )
                }.apply { value = opacityValue }
                Slider(
                    state = opacitySliderState,
                    onValueChange = { viewModel.setListRowBackgroundOpacity(ready.previewMode, it) },
                    enabled = opacityEnabled,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.theme_list_sender_color),
                status = ready.listColorStatus(ready.previewMode, ThemeListColorField.SENDER),
                colorScheme = globalColorScheme,
                fallback = globalColorScheme.onSurface,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_SENDER) },
                onUndo = {
                    viewModel.setListColor(
                        ready.previewMode,
                        ThemeListColorField.SENDER,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.theme_list_snippet_color),
                status = ready.listColorStatus(ready.previewMode, ThemeListColorField.SUMMARY),
                colorScheme = globalColorScheme,
                fallback = globalColorScheme.onSurfaceVariant,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_SUMMARY) },
                onUndo = {
                    viewModel.setListColor(
                        ready.previewMode,
                        ThemeListColorField.SUMMARY,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.theme_list_time_color),
                status = ready.listColorStatus(ready.previewMode, ThemeListColorField.TIMESTAMP),
                colorScheme = globalColorScheme,
                fallback = listStyle.unreadTimestampColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_TIMESTAMP) },
                onUndo = {
                    viewModel.setListColor(
                        ready.previewMode,
                        ThemeListColorField.TIMESTAMP,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.theme_list_unread_color),
                status = ready.listColorStatus(ready.previewMode, ThemeListColorField.UNREAD_INDICATOR),
                colorScheme = globalColorScheme,
                fallback = globalColorScheme.error,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_UNREAD_INDICATOR) },
                onUndo = {
                    viewModel.setListColor(
                        ready.previewMode,
                        ThemeListColorField.UNREAD_INDICATOR,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
        }

        if (!ready.isCreationFlow && ready.hasVisualChanges) {
            EditorSectionBlock(title = stringResource(R.string.theme_restore_section_title)) {
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_mode_list, modeLabel),
                    enabled = !ready.isSaving && !ready.isTargetMissing,
                    onClick = { viewModel.restoreListForMode(ready.previewMode) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_shared_list),
                    enabled = !ready.isSaving && !ready.isTargetMissing,
                    onClick = viewModel::restoreListShared,
                )
            }
        }
    }
}

@Composable
internal fun DetailEditorSectionContent(
    ready: ThemeEditorUiState.Ready,
    detailColorScheme: ColorScheme,
    detailBgStatus: BackgroundCustomizationUiStatus,
    viewModel: ThemeEditorViewModel,
    onPickDetailBackground: () -> Unit,
    onOpenColorPicker: (EditorColorDialogTarget) -> Unit,
) {
    val visuals = ready.previewVisuals
    val visualEnabled = !ready.highTextContrastEnabled && !ready.isSaving && !ready.isTargetMissing
    val detailBgSlot = ready.backgroundStatus(ThemeBackgroundScope.DETAIL, ready.previewMode)
    val defaults = resolveConversationDetailDefaultColors(
        colorScheme = detailColorScheme,
        highTextContrastEnabled = ready.highTextContrastEnabled,
    )

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_detail_bg_section)) {
            BackgroundThreeStateBlock(
                scope = ThemeBackgroundScope.DETAIL,
                previewMode = ready.previewMode,
                backgrounds = visuals.detail.backgrounds,
                slotStatus = detailBgSlot,
                bgStatus = detailBgStatus,
                scopeNote = stringResource(R.string.theme_detail_bg_scope),
                visualEnabled = visualEnabled,
                viewModel = viewModel,
                onPickBackground = onPickDetailBackground,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorSwitchRow(
                title = stringResource(R.string.settings_customization_bg_colors_title),
                subtitle = stringResource(dynamicColorStatusMessageRes(detailBgStatus.dynamicColorStatus)),
                checked = visuals.detail.tintFromBackgroundImage,
                enabled = visualEnabled,
                onCheckedChange = viewModel::setDetailTintFromBackgroundImage,
            )
        }

        EditorSectionBlock(title = stringResource(R.string.theme_detail_appearance_section)) {
            EditorColorRow(
                title = stringResource(R.string.settings_customization_received_text),
                status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.RECEIVED_TEXT),
                colorScheme = detailColorScheme,
                fallback = defaults.textColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_RECEIVED_TEXT) },
                onUndo = {
                    viewModel.setDetailColor(
                        ready.previewMode,
                        ThemeDetailColorField.RECEIVED_TEXT,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.settings_customization_received_bubble),
                status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE),
                colorScheme = detailColorScheme,
                fallback = defaults.bubbleColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE) },
                onUndo = {
                    viewModel.setDetailColor(
                        ready.previewMode,
                        ThemeDetailColorField.RECEIVED_BUBBLE,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.settings_customization_sent_text),
                status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SENT_TEXT),
                colorScheme = detailColorScheme,
                fallback = defaults.textColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SENT_TEXT) },
                onUndo = {
                    viewModel.setDetailColor(
                        ready.previewMode,
                        ThemeDetailColorField.SENT_TEXT,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.settings_customization_sent_bubble),
                status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SENT_BUBBLE),
                colorScheme = detailColorScheme,
                fallback = defaults.bubbleColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SENT_BUBBLE) },
                onUndo = {
                    viewModel.setDetailColor(
                        ready.previewMode,
                        ThemeDetailColorField.SENT_BUBBLE,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            EditorColorRow(
                title = stringResource(R.string.settings_customization_input_bg),
                status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.INPUT_BACKGROUND),
                colorScheme = detailColorScheme,
                fallback = defaults.inputBackgroundColor,
                enabled = visualEnabled,
                onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_INPUT_BACKGROUND) },
                onUndo = {
                    viewModel.setDetailColor(
                        ready.previewMode,
                        ThemeDetailColorField.INPUT_BACKGROUND,
                        ThemeColorInput.UseAuthorOriginal,
                    )
                },
            )
        }
    }
}

@Composable
internal fun DetailReadingSectionContent(
    ready: ThemeEditorUiState.Ready,
    viewModel: ThemeEditorViewModel,
    onRequestRestoreAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val readingEnabled = !ready.isSaving && !ready.isTargetMissing
    val modeLabel = modeDisplayLabel(ready.previewMode)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // 个人阅读偏好（所有主题共用，高对比度模式下始终可用）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.theme_reading_prefs_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .semantics { heading() },
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_badge_shared_all),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.theme_reading_prefs_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column {
                        EditorSwitchRow(
                            title = stringResource(R.string.settings_customization_show_sim),
                            checked = ready.readingPreferences.showSimInfo,
                            enabled = readingEnabled,
                            onCheckedChange = viewModel::setShowSimInfo,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = ready.readingPreferences.inputPlaceholder,
                                onValueChange = viewModel::setInputPlaceholder,
                                enabled = readingEnabled,
                                label = {
                                    Text(stringResource(R.string.settings_customization_input_placeholder_label))
                                },
                                placeholder = {
                                    Text(stringResource(R.string.settings_input_placeholder_default_hint))
                                },
                                singleLine = true,
                                supportingText = {
                                    Text(
                                        "${ready.readingPreferences.inputPlaceholder.codePointCountCompat()}/$MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH",
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            val scale = ready.readingPreferences.textScale
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(
                                        R.string.settings_customization_text_scale,
                                        "%.2f".format(Locale.US, scale),
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val clampedScale = scale.coerceIn(
                                    MIN_CONVERSATION_DETAIL_TEXT_SCALE,
                                    MAX_CONVERSATION_DETAIL_TEXT_SCALE,
                                )
                                val scaleSliderState = remember {
                                    SliderState(
                                        value = clampedScale,
                                        trackRange = MIN_CONVERSATION_DETAIL_TEXT_SCALE..MAX_CONVERSATION_DETAIL_TEXT_SCALE,
                                    )
                                }.apply { value = clampedScale }
                                Slider(
                                    state = scaleSliderState,
                                    onValueChange = viewModel::setTextScale,
                                    enabled = readingEnabled,
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = viewModel::restoreReadingDefaults,
                    enabled = readingEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.theme_reading_prefs_reset))
                }
            }
        }

        if (!ready.isCreationFlow && ready.hasVisualChanges) {
            EditorSectionBlock(title = stringResource(R.string.theme_restore_section_title)) {
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_mode_detail, modeLabel),
                    enabled = readingEnabled,
                    onClick = { viewModel.restoreDetailForMode(ready.previewMode) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_shared_detail),
                    enabled = readingEnabled,
                    onClick = viewModel::restoreDetailShared,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RestoreActionRow(
                    title = stringResource(R.string.theme_restore_all_draft),
                    subtitle = stringResource(R.string.theme_restore_all_draft_summary),
                    enabled = readingEnabled,
                    onClick = onRequestRestoreAll,
                )
            }
        }
    }
}

@Composable
private fun BackgroundThreeStateBlock(
    scope: ThemeBackgroundScope,
    previewMode: ThemeMode,
    backgrounds: ThemeBackgrounds,
    slotStatus: ThemeBackgroundSlotStatus,
    bgStatus: BackgroundCustomizationUiStatus,
    scopeNote: String?,
    visualEnabled: Boolean,
    viewModel: ThemeEditorViewModel,
    onPickBackground: () -> Unit,
) {
    val owning = isCurrentModeOwningBackground(backgrounds, previewMode)

    if (scopeNote != null) {
        Text(
            text = scopeNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    EditorSwitchRow(
        title = stringResource(R.string.settings_customization_same_bg_title),
        checked = backgrounds.useSameBackgroundImage,
        enabled = visualEnabled,
        onCheckedChange = { shared ->
            viewModel.setBackgroundSharing(
                scope = scope,
                useSame = shared,
                sharedMode = previewMode,
            )
        },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

    if (!owning) {
        ControlledByOtherModeNotice(
            sharedMode = backgrounds.sharedBackgroundImageMode,
            onSwitchMode = { viewModel.setPreviewMode(backgrounds.sharedBackgroundImageMode) },
        )
        return
    }

    BackgroundOverrideHeader(
        overrideKind = slotStatus.overrideKind,
        canUndo = visualEnabled && slotStatus.overrideKind != ThemeBackgroundOverrideKind.UNCHANGED,
        onUndo = { viewModel.restoreBackground(scope, previewMode) },
    )

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ThemeSegmentedSelector(
            options = listOf(
                ThemeBackgroundKind.INHERIT to stringResource(R.string.theme_bg_mode_inherit),
                ThemeBackgroundKind.IMAGE to stringResource(R.string.theme_bg_mode_custom),
                ThemeBackgroundKind.NONE to stringResource(R.string.theme_bg_mode_none),
            ),
            selected = slotStatus.selected.kind,
            onSelect = { kind ->
                when (kind) {
                    ThemeBackgroundKind.INHERIT -> viewModel.setBackgroundInheritGlobal(scope, previewMode)
                    ThemeBackgroundKind.NONE -> viewModel.setBackgroundNone(scope, previewMode)
                    ThemeBackgroundKind.IMAGE -> onPickBackground()
                }
            },
            groupDescription = stringResource(
                if (scope == ThemeBackgroundScope.LIST) R.string.theme_list_bg_section
                else R.string.theme_detail_bg_section,
            ),
            enabled = visualEnabled,
            usePrimaryForSelected = true,
        )

        val statusSummary = when (slotStatus.selected.kind) {
            ThemeBackgroundKind.INHERIT -> stringResource(R.string.theme_bg_inherit_summary)
            ThemeBackgroundKind.NONE -> stringResource(R.string.theme_bg_none_summary)
            ThemeBackgroundKind.IMAGE -> if (slotStatus.selected.image != null) {
                stringResource(R.string.theme_bg_custom_ready)
            } else {
                stringResource(R.string.theme_bg_custom_empty)
            }
        }
        Text(
            text = statusSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (bgStatus.isBackgroundMissingOrInvalid) {
            MissingBackgroundInlineAlert(
                message = stringResource(R.string.theme_bg_missing_inline),
                enabled = visualEnabled,
                onReselect = onPickBackground,
            )
        }

        if (slotStatus.selected.kind == ThemeBackgroundKind.IMAGE) {
            OutlinedButton(
                onClick = onPickBackground,
                enabled = visualEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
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

@Composable
private fun BackgroundOverrideHeader(
    overrideKind: ThemeBackgroundOverrideKind,
    canUndo: Boolean,
    onUndo: () -> Unit,
) {
    val badgeText = when (overrideKind) {
        ThemeBackgroundOverrideKind.UNCHANGED -> null
        ThemeBackgroundOverrideKind.INHERIT_GLOBAL -> stringResource(R.string.theme_badge_modified_inherit)
        ThemeBackgroundOverrideKind.NONE -> stringResource(R.string.theme_badge_modified_none)
        ThemeBackgroundOverrideKind.IMAGE -> stringResource(R.string.theme_badge_modified)
    }
    if (badgeText != null) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ModifiedBadge(badgeText)
            if (canUndo) {
                IconButton(
                    onClick = onUndo,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.theme_action_undo_field),
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlledByOtherModeNotice(
    sharedMode: ThemeMode,
    onSwitchMode: () -> Unit,
) {
    val ownerLabel = modeDisplayLabel(sharedMode)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.theme_bg_controlled_by, ownerLabel),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.theme_bg_controlled_note, ownerLabel),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onSwitchMode,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(ownerLabel)
        }
    }
}

@Composable
private fun MissingBackgroundInlineAlert(
    message: String,
    enabled: Boolean,
    onReselect: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(
                onClick = onReselect,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.theme_create_reselect_photo))
            }
        }
    }
}

@Composable
internal fun EditorSectionBlock(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun EditorRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
            )
        }
    }
}

@Composable
internal fun EditorSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle == null) 56.dp else 72.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun EditorColorRow(
    title: String,
    status: ThemeColorFieldStatus,
    colorScheme: ColorScheme,
    fallback: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    onUndo: () -> Unit,
) {
    val resolved = status.effective.resolveOr(colorScheme, fallback)
    val badgeText = when (status.overrideKind) {
        ThemeFieldOverrideKind.UNCHANGED -> null
        ThemeFieldOverrideKind.INHERIT_GLOBAL -> stringResource(R.string.theme_badge_modified_inherit)
        ThemeFieldOverrideKind.CUSTOM -> stringResource(R.string.theme_badge_modified)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FlowRow(
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                )
                if (badgeText != null) {
                    ModifiedBadge(badgeText)
                }
            }
            Text(
                text = formatColorReferenceLabel(status.effective),
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
            )
        }

        if (status.overrideKind != ThemeFieldOverrideKind.UNCHANGED && enabled) {
            IconButton(
                onClick = onUndo,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.theme_action_undo_field),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(CircleShape)
                .background(resolved)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

@Composable
private fun RestoreActionRow(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle == null) 56.dp else 68.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = null,
            tint = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ModifiedBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun modeDisplayLabel(mode: ThemeMode): String = stringResource(
    if (mode == ThemeMode.LIGHT) R.string.theme_mode_light else R.string.theme_mode_dark,
)

@Composable
private fun formatColorReferenceLabel(reference: ThemeColorReference?): String {
    if (reference == null) {
        return stringResource(R.string.theme_color_label_follow_global)
    }
    return when (reference.type) {
        ThemeColorType.MATERIAL_ROLE -> {
            val role = MaterialColorRole.fromStorageValue(reference.value)
            role?.displayName()
                ?: stringResource(R.string.theme_color_label_follow_global)
        }
        ThemeColorType.CUSTOM_ARGB -> reference.value.ifBlank {
            stringResource(R.string.settings_customization_color_custom)
        }
    }
}
