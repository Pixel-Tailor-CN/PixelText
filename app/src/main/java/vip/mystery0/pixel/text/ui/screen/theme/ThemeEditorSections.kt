package vip.mystery0.pixel.text.ui.screen.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_BLUR_RADIUS_DP
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_SCRIM_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_BLUR_RADIUS_DP
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_SCRIM_OPACITY
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeAvatarShape
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeContrastLevel
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeFabColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeFabShape
import vip.mystery0.pixel.text.domain.theme.ThemeFieldOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePaletteStyle
import vip.mystery0.pixel.text.domain.theme.ThemeShapes
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.formatArgbHex
import vip.mystery0.pixel.text.ui.component.theme.CuratedThemeSeedColors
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

private const val MIN_LIST_ROW_OPACITY_UI = 0.50f
private const val MAX_LIST_ROW_OPACITY_UI = 1.00f

internal enum class EditorColorDialogTarget {
    LIST_ROW_BACKGROUND,
    LIST_SENDER,
    LIST_SUMMARY,
    LIST_TIMESTAMP,
    LIST_UNREAD_INDICATOR,
    LIST_SELECTED_ROW_BACKGROUND,
    DETAIL_RECEIVED_TEXT,
    DETAIL_RECEIVED_BUBBLE,
    DETAIL_RECEIVED_BUBBLE_BORDER,
    DETAIL_SENT_TEXT,
    DETAIL_SENT_BUBBLE,
    DETAIL_SENT_BUBBLE_BORDER,
    DETAIL_LINK,
    DETAIL_META_TEXT,
    DETAIL_INPUT_BACKGROUND,
    DETAIL_SEND_BUTTON,
}

private data class GradientPreset(
    val startArgb: Int,
    val endArgb: Int,
    val angle: Int,
)

private val CuratedLightGradients = listOf(
    GradientPreset(0xFFE8F0FE.toInt(), 0xFFF3E8FD.toInt(), 135),
    GradientPreset(0xFFFFEFE6.toInt(), 0xFFFFD8E4.toInt(), 135),
    GradientPreset(0xFFE0F4F1.toInt(), 0xFFE6F0FA.toInt(), 135),
    GradientPreset(0xFFFFF6D6.toInt(), 0xFFFFE4D6.toInt(), 135),
    GradientPreset(0xFFECEFF4.toInt(), 0xFFDDE3EC.toInt(), 180),
    GradientPreset(0xFFF3E5F5.toInt(), 0xFFE1F5FE.toInt(), 45),
)

private val CuratedDarkGradients = listOf(
    GradientPreset(0xFF101828.toInt(), 0xFF1F1635.toInt(), 135),
    GradientPreset(0xFF1E1418.toInt(), 0xFF2B1B24.toInt(), 135),
    GradientPreset(0xFF0E2022.toInt(), 0xFF132234.toInt(), 135),
    GradientPreset(0xFF211C12.toInt(), 0xFF2B1A16.toInt(), 135),
    GradientPreset(0xFF0A0A0D.toInt(), 0xFF181C24.toInt(), 180),
    GradientPreset(0xFF1B1328.toInt(), 0xFF0F2130.toInt(), 45),
)

// region Tab 1: 全局（色彩背景、形状排版、栏位融合）

@OptIn(ExperimentalLayoutApi::class)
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
    val shapes = visuals.shapes
    val typography = visuals.typography
    val chrome = visuals.chrome
    val enabled = !ready.isSaving && !ready.isTargetMissing
    val visualEnabled = !ready.highTextContrastEnabled && enabled

    val sharpPreset = ThemeShapes(
        bubbleCornerDp = 8f,
        bubbleTailStyle = ThemeBubbleTailStyle.SHARP,
        bubbleTailCornerDp = 2f,
        cardCornerDp = 8f,
        inputCornerDp = 12f,
        containerCornerDp = 10f,
        buttonCornerDp = 8f,
        avatarShape = ThemeAvatarShape.ROUNDED_SQUARE,
    )
    val standardPreset = ThemeShapes()
    val softPreset = ThemeShapes(
        bubbleCornerDp = 22f,
        bubbleTailStyle = ThemeBubbleTailStyle.CORNER_TAIL,
        bubbleTailCornerDp = 6f,
        cardCornerDp = 22f,
        inputCornerDp = 28f,
        containerCornerDp = 24f,
        buttonCornerDp = 22f,
        avatarShape = ThemeAvatarShape.SOFT_SQUARE,
    )
    val pillPreset = ThemeShapes(
        bubbleCornerDp = 26f,
        bubbleTailStyle = ThemeBubbleTailStyle.SYMMETRIC,
        bubbleTailCornerDp = 12f,
        cardCornerDp = 26f,
        inputCornerDp = 28f,
        containerCornerDp = 28f,
        buttonCornerDp = 28f,
        avatarShape = ThemeAvatarShape.CIRCLE,
    )

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_global_color_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorRadioRow(
                    title = stringResource(R.string.theme_global_color_dynamic),
                    subtitle = stringResource(R.string.theme_global_color_dynamic_sub),
                    selected = colorSource.kind == ThemeColorSourceKind.SYSTEM_DYNAMIC,
                    enabled = visualEnabled,
                    onClick = { viewModel.setColorSourceKind(ThemeColorSourceKind.SYSTEM_DYNAMIC) },
                )
            }
            EditorGroupedItem(first = false, last = colorSource.kind != ThemeColorSourceKind.FIXED_SEED) {
                EditorRadioRow(
                    title = stringResource(R.string.theme_global_color_fixed),
                    subtitle = stringResource(R.string.theme_global_color_fixed_sub),
                    selected = colorSource.kind == ThemeColorSourceKind.FIXED_SEED,
                    enabled = visualEnabled,
                    onClick = {
                        viewModel.setColorSourceKind(
                            kind = ThemeColorSourceKind.FIXED_SEED,
                            defaultSeedColor = globalColorScheme.primary.toArgb(),
                        )
                    },
                )
            }

            if (colorSource.kind == ThemeColorSourceKind.FIXED_SEED) {
                EditorGroupedItem(first = false, last = false) {
                    EditorSwitchRow(
                        title = stringResource(R.string.theme_global_same_seed),
                        checked = colorSource.useSameSeed,
                        enabled = visualEnabled,
                        onCheckedChange = viewModel::setUseSameSeed,
                    )
                }
                val activeSeed = colorSource.seedFor(ready.previewMode)
                val seedModified = if (ready.isCreationFlow) {
                    false
                } else if (colorSource.useSameSeed || ready.previewMode == ThemeMode.LIGHT) {
                    ready.draftOverrides.colorSource.lightSeedColor != null
                } else {
                    ready.draftOverrides.colorSource.darkSeedColor != null
                }
                EditorGroupedItem(first = false, last = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = activeSeed?.let { Color(it).toThemeHex() }
                                            ?: stringResource(R.string.theme_global_seed_unset),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (seedModified) {
                                        ModifiedBadge(stringResource(R.string.theme_badge_modified))
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (seedModified && visualEnabled) {
                                    IconButton(
                                        onClick = { viewModel.restoreColorSeed(ready.previewMode) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = stringResource(R.string.theme_action_undo_field),
                                            modifier = Modifier.size(18.dp),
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CuratedThemeSeedColors.take(8).forEach { swatchArgb ->
                                val selected = activeSeed == swatchArgb
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(swatchArgb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        )
                                        .clickable(enabled = visualEnabled) {
                                            viewModel.setFixedSeedColor(ready.previewMode, swatchArgb)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = if (Color(swatchArgb).luminance() > 0.179f) Color.Black else Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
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
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.theme_action_pick_color),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                            }
                            OutlinedButton(
                                onClick = onExtractSeedFromPhoto,
                                enabled = visualEnabled,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Colorize,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.theme_action_extract_from_photo),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_palette_atmosphere_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_palette_style_title),
                    options = listOf(
                        ThemePaletteStyle.TONAL_SPOT to stringResource(R.string.theme_palette_tonal_spot),
                        ThemePaletteStyle.VIBRANT to stringResource(R.string.theme_palette_vibrant),
                        ThemePaletteStyle.EXPRESSIVE to stringResource(R.string.theme_palette_expressive),
                        ThemePaletteStyle.NEUTRAL to stringResource(R.string.theme_palette_neutral),
                        ThemePaletteStyle.MONOCHROME to stringResource(R.string.theme_palette_monochrome),
                        ThemePaletteStyle.FIDELITY to stringResource(R.string.theme_palette_fidelity),
                    ),
                    selected = colorSource.paletteStyle,
                    enabled = visualEnabled,
                    onSelect = viewModel::setPaletteStyle,
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_contrast_level_title),
                    options = listOf(
                        ThemeContrastLevel.STANDARD to stringResource(R.string.theme_contrast_standard),
                        ThemeContrastLevel.MEDIUM to stringResource(R.string.theme_contrast_medium),
                        ThemeContrastLevel.HIGH to stringResource(R.string.theme_contrast_high),
                    ),
                    selected = colorSource.contrastLevel,
                    enabled = visualEnabled,
                    onSelect = viewModel::setContrastLevel,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorSwitchRow(
                    title = stringResource(R.string.theme_amoled_dark_title),
                    subtitle = stringResource(R.string.theme_amoled_dark_sub),
                    checked = colorSource.amoledDark,
                    enabled = visualEnabled,
                    onCheckedChange = viewModel::setAmoledDark,
                )
            }
        }

        val globalBgSlot = ready.backgroundStatus(ThemeBackgroundScope.GLOBAL, ready.previewMode)
        EditorSectionBlock(
            title = stringResource(R.string.theme_global_bg_section),
            headerTrailing = {
                BackgroundOverrideHeaderTrailing(
                    overrideKind = globalBgSlot.overrideKind,
                    canUndo = visualEnabled && globalBgSlot.overrideKind != ThemeBackgroundOverrideKind.UNCHANGED,
                    onUndo = { viewModel.restoreBackground(ThemeBackgroundScope.GLOBAL, ready.previewMode) },
                )
            },
        ) {
            BackgroundControlBlock(
                scope = ThemeBackgroundScope.GLOBAL,
                allowInherit = false,
                previewMode = ready.previewMode,
                backgrounds = visuals.globalBackground,
                slotStatus = globalBgSlot,
                bgStatus = globalBgStatus,
                scopeNote = stringResource(R.string.theme_global_bg_scope),
                visualEnabled = visualEnabled,
                viewModel = viewModel,
                onPickBackground = onPickGlobalBackground,
            )
        }

        EditorSectionBlock(title = stringResource(R.string.theme_shape_presets_section)) {
            EditorGroupedItem(first = true, last = true) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val presets = listOf(
                        stringResource(R.string.theme_shape_preset_sharp) to sharpPreset,
                        stringResource(R.string.theme_shape_preset_standard) to standardPreset,
                        stringResource(R.string.theme_shape_preset_soft) to softPreset,
                        stringResource(R.string.theme_shape_preset_pill) to pillPreset,
                    )
                    presets.forEach { (label, preset) ->
                        FilterChip(
                            selected = shapes == preset,
                            onClick = { viewModel.applyShapePreset(preset) },
                            enabled = enabled,
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_element_corners_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_container_corner_radius_title),
                    valueLabel = "${shapes.containerCornerDp.roundToInt()} dp",
                    value = shapes.containerCornerDp,
                    range = MIN_CONTAINER_CORNER_DP..MAX_CONTAINER_CORNER_DP,
                    enabled = enabled,
                    showReset = shapes.containerCornerDp != DEFAULT_CONTAINER_CORNER_DP,
                    onReset = { viewModel.setContainerCornerDp(DEFAULT_CONTAINER_CORNER_DP) },
                    onValueChange = { viewModel.setContainerCornerDp(it.roundToInt().toFloat()) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_button_corner_radius_title),
                    valueLabel = "${shapes.buttonCornerDp.roundToInt()} dp",
                    value = shapes.buttonCornerDp,
                    range = MIN_BUTTON_CORNER_DP..MAX_BUTTON_CORNER_DP,
                    enabled = enabled,
                    showReset = shapes.buttonCornerDp != DEFAULT_BUTTON_CORNER_DP,
                    onReset = { viewModel.setButtonCornerDp(DEFAULT_BUTTON_CORNER_DP) },
                    onValueChange = { viewModel.setButtonCornerDp(it.roundToInt().toFloat()) },
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_avatar_shape_title),
                    options = listOf(
                        ThemeAvatarShape.CIRCLE to stringResource(R.string.theme_avatar_circle),
                        ThemeAvatarShape.ROUNDED_SQUARE to stringResource(R.string.theme_avatar_rounded_square),
                        ThemeAvatarShape.SOFT_SQUARE to stringResource(R.string.theme_avatar_soft_square),
                    ),
                    selected = shapes.avatarShape,
                    enabled = enabled,
                    onSelect = viewModel::setAvatarShape,
                )
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_typography_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_font_scale_title),
                    valueLabel = "%.2fx".format(Locale.US, typography.fontScale),
                    value = typography.fontScale,
                    range = MIN_THEME_FONT_SCALE..MAX_THEME_FONT_SCALE,
                    enabled = enabled,
                    showReset = typography.fontScale != DEFAULT_THEME_FONT_SCALE,
                    onReset = { viewModel.setThemeFontScale(DEFAULT_THEME_FONT_SCALE) },
                    onValueChange = { viewModel.setThemeFontScale((it * 20f).roundToInt() / 20f) },
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_line_height_title),
                    valueLabel = "%.2fx".format(Locale.US, typography.lineHeightMultiplier),
                    value = typography.lineHeightMultiplier,
                    range = MIN_THEME_LINE_HEIGHT_MULTIPLIER..MAX_THEME_LINE_HEIGHT_MULTIPLIER,
                    enabled = enabled,
                    showReset = typography.lineHeightMultiplier != DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
                    onReset = { viewModel.setThemeLineHeightMultiplier(DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER) },
                    onValueChange = { viewModel.setThemeLineHeightMultiplier((it * 20f).roundToInt() / 20f) },
                )
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_global_surface_blend_section)) {
            EditorGroupedItem(first = true, last = true) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_surface_blend_title),
                    options = listOf(
                        ThemeSurfaceBlend.STANDARD to stringResource(R.string.theme_surface_blend_standard),
                        ThemeSurfaceBlend.SEAMLESS to stringResource(R.string.theme_surface_blend_seamless),
                    ),
                    selected = chrome.surfaceBlend,
                    enabled = visualEnabled,
                    onSelect = viewModel::setSurfaceBlend,
                )
            }
        }
    }
}

// endregion

// region Tab 2: 会话列表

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
    val enabled = !ready.isSaving && !ready.isTargetMissing
    val visualEnabled = !ready.highTextContrastEnabled && enabled
    val listBgSlot = ready.backgroundStatus(ThemeBackgroundScope.LIST, ready.previewMode)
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
        EditorSectionBlock(title = stringResource(R.string.theme_list_layout_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_list_layout_style_title),
                    options = listOf(
                        ThemeListLayoutStyle.EDGE_TO_EDGE to stringResource(R.string.theme_list_layout_edge),
                        ThemeListLayoutStyle.FLOATING_CARDS to stringResource(R.string.theme_list_layout_cards),
                        ThemeListLayoutStyle.GROUPED_CARDS to stringResource(R.string.theme_list_layout_grouped),
                    ),
                    selected = visuals.list.layoutStyle,
                    enabled = enabled,
                    onSelect = viewModel::setListLayoutStyle,
                )
            }
            if (visuals.list.layoutStyle != ThemeListLayoutStyle.EDGE_TO_EDGE) {
                EditorGroupedItem(first = false, last = false) {
                    EditorSliderRow(
                        title = stringResource(R.string.theme_list_card_corner_title),
                        valueLabel = "${visuals.list.cardCornerDp.roundToInt()} dp",
                        value = visuals.list.cardCornerDp,
                        range = MIN_LIST_CARD_CORNER_DP..MAX_LIST_CARD_CORNER_DP,
                        enabled = enabled,
                        showReset = visuals.list.cardCornerDp != DEFAULT_LIST_CARD_CORNER_DP,
                        onReset = { viewModel.setListCardCornerDp(DEFAULT_LIST_CARD_CORNER_DP) },
                        onValueChange = { viewModel.setListCardCornerDp(it.roundToInt().toFloat()) },
                    )
                }
            }
            EditorGroupedItem(first = false, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_density_title),
                    options = listOf(
                        ThemeDensity.COMPACT to stringResource(R.string.theme_density_compact),
                        ThemeDensity.STANDARD to stringResource(R.string.theme_density_standard),
                        ThemeDensity.COMFORTABLE to stringResource(R.string.theme_density_comfortable),
                    ),
                    selected = visuals.list.density,
                    enabled = enabled,
                    onSelect = viewModel::setListDensity,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_list_divider_title),
                    options = listOf(
                        ThemeListDividerStyle.NONE to stringResource(R.string.theme_list_divider_none),
                        ThemeListDividerStyle.HAIRLINE to stringResource(R.string.theme_list_divider_hairline),
                        ThemeListDividerStyle.CARD_BORDER to stringResource(R.string.theme_list_divider_border),
                    ),
                    selected = visuals.list.dividerStyle,
                    enabled = enabled,
                    onSelect = viewModel::setListDividerStyle,
                )
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_list_fab_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_fab_shape_title),
                    options = listOf(
                        ThemeFabShape.ROUNDED to stringResource(R.string.theme_fab_shape_rounded),
                        ThemeFabShape.PILL to stringResource(R.string.theme_fab_shape_pill),
                        ThemeFabShape.CIRCLE to stringResource(R.string.theme_fab_shape_circle),
                    ),
                    selected = visuals.chrome.fabShape,
                    enabled = enabled,
                    onSelect = viewModel::setFabShape,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_fab_color_role_title),
                    options = listOf(
                        ThemeFabColorRole.TERTIARY_CONTAINER to stringResource(R.string.theme_fab_role_tertiary),
                        ThemeFabColorRole.PRIMARY_CONTAINER to stringResource(R.string.theme_fab_role_primary_container),
                        ThemeFabColorRole.PRIMARY to stringResource(R.string.theme_fab_role_primary),
                        ThemeFabColorRole.SECONDARY_CONTAINER to stringResource(R.string.theme_fab_role_secondary),
                    ),
                    selected = visuals.chrome.fabColorRole,
                    enabled = visualEnabled,
                    onSelect = viewModel::setFabColorRole,
                )
            }
        }

        EditorSectionBlock(
            title = stringResource(R.string.theme_list_bg_section),
            headerTrailing = {
                BackgroundOverrideHeaderTrailing(
                    overrideKind = listBgSlot.overrideKind,
                    canUndo = visualEnabled && listBgSlot.overrideKind != ThemeBackgroundOverrideKind.UNCHANGED,
                    onUndo = { viewModel.restoreBackground(ThemeBackgroundScope.LIST, ready.previewMode) },
                )
            },
        ) {
            BackgroundControlBlock(
                scope = ThemeBackgroundScope.LIST,
                allowInherit = true,
                previewMode = ready.previewMode,
                backgrounds = visuals.list.backgrounds,
                slotStatus = listBgSlot,
                bgStatus = listBgStatus,
                scopeNote = null,
                visualEnabled = visualEnabled,
                viewModel = viewModel,
                onPickBackground = onPickListBackground,
            )
        }

        EditorSectionBlock(title = stringResource(R.string.theme_list_rows_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_row_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.ROW_BACKGROUND),
                    colorScheme = globalColorScheme,
                    fallback = globalColorScheme.surface,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_ROW_BACKGROUND) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.ROW_BACKGROUND, ThemeColorInput.UseAuthorOriginal) },
                )
            }

            val opacityEnabled = resolveListOpacitySliderEnabled(
                highTextContrastEnabled = ready.highTextContrastEnabled || ready.isSaving || ready.isTargetMissing,
                isListBackgroundActive = ready.isListBackgroundActiveForPreviewMode,
                isListBackgroundMissing = listBgStatus.isBackgroundMissingOrInvalid,
            )
            val opacityValue = appearance.rowBackgroundOpacity.coerceIn(MIN_LIST_ROW_OPACITY_UI, MAX_LIST_ROW_OPACITY_UI)
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_list_row_opacity),
                    valueLabel = if (opacityEnabled) {
                        stringResource(R.string.theme_list_row_opacity_value, (opacityValue * 100f).roundToInt())
                    } else {
                        stringResource(R.string.theme_list_row_opacity_disabled)
                    },
                    value = opacityValue,
                    range = MIN_LIST_ROW_OPACITY_UI..MAX_LIST_ROW_OPACITY_UI,
                    enabled = opacityEnabled,
                    showReset = false,
                    onReset = {},
                    onValueChange = { viewModel.setListRowBackgroundOpacity(ready.previewMode, it) },
                )
            }

            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_sender_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.SENDER),
                    colorScheme = globalColorScheme,
                    fallback = globalColorScheme.onSurface,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_SENDER) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.SENDER, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_snippet_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.SUMMARY),
                    colorScheme = globalColorScheme,
                    fallback = globalColorScheme.onSurfaceVariant,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_SUMMARY) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.SUMMARY, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_time_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.TIMESTAMP),
                    colorScheme = globalColorScheme,
                    fallback = listStyle.unreadTimestampColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_TIMESTAMP) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.TIMESTAMP, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_unread_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.UNREAD_INDICATOR),
                    colorScheme = globalColorScheme,
                    fallback = globalColorScheme.error,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_UNREAD_INDICATOR) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.UNREAD_INDICATOR, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorColorRow(
                    title = stringResource(R.string.theme_list_selected_row_color),
                    status = ready.listColorStatus(ready.previewMode, ThemeListColorField.SELECTED_ROW_BACKGROUND),
                    colorScheme = globalColorScheme,
                    fallback = globalColorScheme.secondaryContainer,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.LIST_SELECTED_ROW_BACKGROUND) },
                    onUndo = { viewModel.setListColor(ready.previewMode, ThemeListColorField.SELECTED_ROW_BACKGROUND, ThemeColorInput.UseAuthorOriginal) },
                )
            }
        }
    }
}

// endregion

// region Tab 3: 会话详情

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
    val enabled = !ready.isSaving && !ready.isTargetMissing
    val visualEnabled = !ready.highTextContrastEnabled && enabled
    val detailBgSlot = ready.backgroundStatus(ThemeBackgroundScope.DETAIL, ready.previewMode)
    val defaults = resolveConversationDetailDefaultColors(
        colorScheme = detailColorScheme,
        highTextContrastEnabled = ready.highTextContrastEnabled,
    )
    val detailBgActive = detailBgSlot.resolved.hasVisualBackdrop && !detailBgStatus.isBackgroundMissingOrInvalid
    val showBorderColors = visuals.detail.bubbleStyle == ThemeBubbleStyle.FILLED_OUTLINED ||
        visuals.detail.bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_bubble_style_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_bubble_fill_style_title),
                    options = listOf(
                        ThemeBubbleStyle.FILLED to stringResource(R.string.theme_bubble_style_filled),
                        ThemeBubbleStyle.FILLED_OUTLINED to stringResource(R.string.theme_bubble_style_outlined_fill),
                        ThemeBubbleStyle.OUTLINED_TRANSLUCENT to stringResource(R.string.theme_bubble_style_translucent),
                        ThemeBubbleStyle.FLAT_MINIMAL to stringResource(R.string.theme_bubble_style_flat),
                    ),
                    selected = visuals.detail.bubbleStyle,
                    enabled = visualEnabled,
                    onSelect = viewModel::setDetailBubbleStyle,
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_bubble_tail_style_title),
                    options = listOf(
                        ThemeBubbleTailStyle.CORNER_TAIL to stringResource(R.string.theme_bubble_tail_corner),
                        ThemeBubbleTailStyle.SYMMETRIC to stringResource(R.string.theme_bubble_tail_symmetric),
                        ThemeBubbleTailStyle.SPEECH_TAIL to stringResource(R.string.theme_bubble_tail_speech),
                        ThemeBubbleTailStyle.SHARP to stringResource(R.string.theme_bubble_tail_sharp),
                    ),
                    selected = visuals.shapes.bubbleTailStyle,
                    enabled = enabled,
                    onSelect = viewModel::setBubbleTailStyle,
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_bubble_corner_radius_title),
                    valueLabel = "${visuals.shapes.bubbleCornerDp.roundToInt()} dp",
                    value = visuals.shapes.bubbleCornerDp,
                    range = MIN_BUBBLE_CORNER_DP..MAX_BUBBLE_CORNER_DP,
                    enabled = enabled && visuals.shapes.bubbleTailStyle != ThemeBubbleTailStyle.SHARP,
                    showReset = visuals.shapes.bubbleCornerDp != DEFAULT_BUBBLE_CORNER_DP,
                    onReset = { viewModel.setBubbleCornerDp(DEFAULT_BUBBLE_CORNER_DP) },
                    onValueChange = { viewModel.setBubbleCornerDp(it.roundToInt().toFloat()) },
                )
            }
            if (visuals.shapes.bubbleTailStyle == ThemeBubbleTailStyle.CORNER_TAIL) {
                EditorGroupedItem(first = false, last = false) {
                    EditorSliderRow(
                        title = stringResource(R.string.theme_bubble_tail_corner_title),
                        valueLabel = "${visuals.shapes.bubbleTailCornerDp.roundToInt()} dp",
                        value = visuals.shapes.bubbleTailCornerDp,
                        range = MIN_BUBBLE_TAIL_CORNER_DP..MAX_BUBBLE_TAIL_CORNER_DP,
                        enabled = enabled,
                        showReset = visuals.shapes.bubbleTailCornerDp != DEFAULT_BUBBLE_TAIL_CORNER_DP,
                        onReset = { viewModel.setBubbleTailCornerDp(DEFAULT_BUBBLE_TAIL_CORNER_DP) },
                        onValueChange = { viewModel.setBubbleTailCornerDp(it.roundToInt().toFloat()) },
                    )
                }
            }
            EditorGroupedItem(first = false, last = false) {
                val opacityActive = visualEnabled && (detailBgActive || visuals.detail.bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT)
                EditorSliderRow(
                    title = stringResource(R.string.theme_bubble_opacity_title),
                    valueLabel = if (opacityActive) {
                        "${(visuals.detail.bubbleOpacity * 100f).roundToInt()}%"
                    } else {
                        stringResource(R.string.theme_list_row_opacity_disabled)
                    },
                    value = visuals.detail.bubbleOpacity,
                    range = MIN_BUBBLE_OPACITY..MAX_BUBBLE_OPACITY,
                    enabled = opacityActive,
                    showReset = opacityActive && visuals.detail.bubbleOpacity != DEFAULT_BUBBLE_OPACITY,
                    onReset = { viewModel.setDetailBubbleOpacity(DEFAULT_BUBBLE_OPACITY) },
                    onValueChange = viewModel::setDetailBubbleOpacity,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_bubble_density_title),
                    options = listOf(
                        ThemeDensity.COMPACT to stringResource(R.string.theme_density_compact),
                        ThemeDensity.STANDARD to stringResource(R.string.theme_density_standard),
                        ThemeDensity.COMFORTABLE to stringResource(R.string.theme_density_comfortable),
                    ),
                    selected = visuals.detail.bubbleDensity,
                    enabled = enabled,
                    onSelect = viewModel::setDetailBubbleDensity,
                )
            }
        }

        EditorSectionBlock(
            title = stringResource(R.string.theme_detail_bg_section),
            headerTrailing = {
                BackgroundOverrideHeaderTrailing(
                    overrideKind = detailBgSlot.overrideKind,
                    canUndo = visualEnabled && detailBgSlot.overrideKind != ThemeBackgroundOverrideKind.UNCHANGED,
                    onUndo = { viewModel.restoreBackground(ThemeBackgroundScope.DETAIL, ready.previewMode) },
                )
            },
        ) {
            BackgroundControlBlock(
                scope = ThemeBackgroundScope.DETAIL,
                allowInherit = true,
                previewMode = ready.previewMode,
                backgrounds = visuals.detail.backgrounds,
                slotStatus = detailBgSlot,
                bgStatus = detailBgStatus,
                scopeNote = stringResource(R.string.theme_detail_bg_scope),
                visualEnabled = visualEnabled,
                viewModel = viewModel,
                onPickBackground = onPickDetailBackground,
                trailingExtra = {
                    EditorGroupedItem(first = false, last = true) {
                        EditorSwitchRow(
                            title = stringResource(R.string.settings_customization_bg_colors_title),
                            subtitle = stringResource(dynamicColorStatusMessageRes(detailBgStatus.dynamicColorStatus)),
                            checked = visuals.detail.tintFromBackgroundImage,
                            enabled = visualEnabled,
                            onCheckedChange = viewModel::setDetailTintFromBackgroundImage,
                        )
                    }
                },
            )
        }

        EditorSectionBlock(title = stringResource(R.string.theme_detail_appearance_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.settings_customization_received_bubble),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE),
                    colorScheme = detailColorScheme,
                    fallback = defaults.bubbleColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.settings_customization_received_text),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.RECEIVED_TEXT),
                    colorScheme = detailColorScheme,
                    fallback = defaults.textColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_RECEIVED_TEXT) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.RECEIVED_TEXT, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            if (showBorderColors) {
                EditorGroupedItem(first = false, last = false) {
                    EditorColorRow(
                        title = stringResource(R.string.theme_detail_received_border_color),
                        status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE_BORDER),
                        colorScheme = detailColorScheme,
                        fallback = detailColorScheme.outlineVariant,
                        enabled = visualEnabled,
                        onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_RECEIVED_BUBBLE_BORDER) },
                        onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.RECEIVED_BUBBLE_BORDER, ThemeColorInput.UseAuthorOriginal) },
                    )
                }
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.settings_customization_sent_bubble),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SENT_BUBBLE),
                    colorScheme = detailColorScheme,
                    fallback = defaults.bubbleColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SENT_BUBBLE) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.SENT_BUBBLE, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.settings_customization_sent_text),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SENT_TEXT),
                    colorScheme = detailColorScheme,
                    fallback = defaults.textColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SENT_TEXT) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.SENT_TEXT, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            if (showBorderColors) {
                EditorGroupedItem(first = false, last = false) {
                    EditorColorRow(
                        title = stringResource(R.string.theme_detail_sent_border_color),
                        status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SENT_BUBBLE_BORDER),
                        colorScheme = detailColorScheme,
                        fallback = detailColorScheme.outlineVariant,
                        enabled = visualEnabled,
                        onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SENT_BUBBLE_BORDER) },
                        onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.SENT_BUBBLE_BORDER, ThemeColorInput.UseAuthorOriginal) },
                    )
                }
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_detail_link_color),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.LINK),
                    colorScheme = detailColorScheme,
                    fallback = detailColorScheme.primary,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_LINK) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.LINK, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorColorRow(
                    title = stringResource(R.string.theme_detail_meta_color),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.META_TEXT),
                    colorScheme = detailColorScheme,
                    fallback = detailColorScheme.onSurfaceVariant,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_META_TEXT) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.META_TEXT, ThemeColorInput.UseAuthorOriginal) },
                )
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_detail_meta_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_detail_meta_style_title),
                    options = listOf(
                        ThemeMetaStyle.PLAIN to stringResource(R.string.theme_detail_meta_plain),
                        ThemeMetaStyle.FROSTED_PILL to stringResource(R.string.theme_detail_meta_frosted),
                        ThemeMetaStyle.OUTLINED_PILL to stringResource(R.string.theme_detail_meta_outlined),
                    ),
                    selected = visuals.detail.metaStyle,
                    enabled = visualEnabled,
                    onSelect = viewModel::setDetailMetaStyle,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_detail_meta_opacity_title),
                    valueLabel = "${(visuals.detail.metaBackdropOpacity * 100f).roundToInt()}%",
                    value = visuals.detail.metaBackdropOpacity,
                    range = MIN_META_BACKDROP_OPACITY..MAX_META_BACKDROP_OPACITY,
                    enabled = visualEnabled,
                    showReset = visualEnabled && visuals.detail.metaBackdropOpacity != DEFAULT_META_BACKDROP_OPACITY,
                    onReset = { viewModel.setDetailMetaBackdropOpacity(DEFAULT_META_BACKDROP_OPACITY) },
                    onValueChange = viewModel::setDetailMetaBackdropOpacity,
                )
            }
        }

        EditorSectionBlock(title = stringResource(R.string.theme_detail_input_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.settings_customization_input_bg),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.INPUT_BACKGROUND),
                    colorScheme = detailColorScheme,
                    fallback = defaults.inputBackgroundColor,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_INPUT_BACKGROUND) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.INPUT_BACKGROUND, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_detail_input_opacity_title),
                    valueLabel = "${(visuals.detail.inputBackgroundOpacity * 100f).roundToInt()}%",
                    value = visuals.detail.inputBackgroundOpacity,
                    range = MIN_INPUT_OPACITY..MAX_INPUT_OPACITY,
                    enabled = visualEnabled,
                    showReset = visualEnabled && visuals.detail.inputBackgroundOpacity != DEFAULT_INPUT_OPACITY,
                    onReset = { viewModel.setDetailInputBackgroundOpacity(DEFAULT_INPUT_OPACITY) },
                    onValueChange = viewModel::setDetailInputBackgroundOpacity,
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_input_corner_radius_title),
                    valueLabel = "${visuals.shapes.inputCornerDp.roundToInt()} dp",
                    value = visuals.shapes.inputCornerDp,
                    range = MIN_INPUT_CORNER_DP..MAX_INPUT_CORNER_DP,
                    enabled = enabled,
                    showReset = visuals.shapes.inputCornerDp != DEFAULT_INPUT_CORNER_DP,
                    onReset = { viewModel.setInputCornerDp(DEFAULT_INPUT_CORNER_DP) },
                    onValueChange = { viewModel.setInputCornerDp(it.roundToInt().toFloat()) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorColorRow(
                    title = stringResource(R.string.theme_detail_send_btn_color),
                    status = ready.detailColorStatus(ready.previewMode, ThemeDetailColorField.SEND_BUTTON),
                    colorScheme = detailColorScheme,
                    fallback = detailColorScheme.primary,
                    enabled = visualEnabled,
                    onClick = { onOpenColorPicker(EditorColorDialogTarget.DETAIL_SEND_BUTTON) },
                    onUndo = { viewModel.setDetailColor(ready.previewMode, ThemeDetailColorField.SEND_BUTTON, ThemeColorInput.UseAuthorOriginal) },
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSwitchRow(
                    title = stringResource(R.string.theme_detail_input_border_title),
                    checked = visuals.detail.inputBorderEnabled,
                    enabled = visualEnabled,
                    onCheckedChange = viewModel::setDetailInputBorderEnabled,
                )
            }
            EditorGroupedItem(first = false, last = true) {
                val placeholderText = visuals.detail.inputPlaceholder.orEmpty()
                val placeholderModified = !ready.isCreationFlow && ready.draftOverrides.detail.inputPlaceholder != null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.theme_detail_input_placeholder_title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.theme_detail_input_placeholder_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (placeholderModified && enabled) {
                            IconButton(
                                onClick = viewModel::restoreDetailThemeInputPlaceholder,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = stringResource(R.string.theme_action_undo_field),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = placeholderText,
                        onValueChange = viewModel::setDetailThemeInputPlaceholder,
                        enabled = enabled,
                        placeholder = { Text(stringResource(R.string.theme_detail_input_placeholder_hint)) },
                        singleLine = true,
                        trailingIcon = if (placeholderText.isNotEmpty() && enabled) {
                            {
                                IconButton(onClick = { viewModel.setDetailThemeInputPlaceholder("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.theme_action_clear),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else null,
                        supportingText = {
                            Text("${placeholderText.codePointCountCompat()}/$MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

// endregion

// region Tab 4: 智能卡片

@Composable
internal fun SmartCardsEditorSectionContent(
    ready: ThemeEditorUiState.Ready,
    globalBgStatus: BackgroundCustomizationUiStatus,
    viewModel: ThemeEditorViewModel,
) {
    val visuals = ready.previewVisuals
    val enabled = !ready.isSaving && !ready.isTargetMissing
    val visualEnabled = !ready.highTextContrastEnabled && enabled
    val globalBgSlot = ready.backgroundStatus(ThemeBackgroundScope.GLOBAL, ready.previewMode)
    val detailBgSlot = ready.backgroundStatus(ThemeBackgroundScope.DETAIL, ready.previewMode)
    val anyCardBackdropActive = (globalBgSlot.resolved.hasVisualBackdrop && !globalBgStatus.isBackgroundMissingOrInvalid) ||
        detailBgSlot.resolved.hasVisualBackdrop

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        EditorSectionBlock(title = stringResource(R.string.theme_smart_card_section)) {
            EditorGroupedItem(first = true, last = false) {
                EditorChipGroupRow(
                    title = stringResource(R.string.theme_smart_card_style_title),
                    options = listOf(
                        ThemeSmartCardStyle.TINTED to stringResource(R.string.theme_smart_card_tinted),
                        ThemeSmartCardStyle.CLEAN_SURFACE to stringResource(R.string.theme_smart_card_clean),
                        ThemeSmartCardStyle.OUTLINED to stringResource(R.string.theme_smart_card_outlined),
                    ),
                    selected = visuals.detail.smartCardStyle,
                    enabled = visualEnabled,
                    onSelect = viewModel::setDetailSmartCardStyle,
                )
            }
            EditorGroupedItem(first = false, last = false) {
                EditorSliderRow(
                    title = stringResource(R.string.theme_card_corner_radius_title),
                    valueLabel = "${visuals.shapes.cardCornerDp.roundToInt()} dp",
                    value = visuals.shapes.cardCornerDp,
                    range = MIN_CARD_CORNER_DP..MAX_CARD_CORNER_DP,
                    enabled = enabled,
                    showReset = visuals.shapes.cardCornerDp != DEFAULT_CARD_CORNER_DP,
                    onReset = { viewModel.setCardCornerDp(DEFAULT_CARD_CORNER_DP) },
                    onValueChange = { viewModel.setCardCornerDp(it.roundToInt().toFloat()) },
                )
            }
            EditorGroupedItem(first = false, last = true) {
                val cardOpacityActive = visualEnabled && anyCardBackdropActive
                EditorSliderRow(
                    title = stringResource(R.string.theme_smart_card_opacity_title),
                    valueLabel = if (cardOpacityActive) {
                        "${(visuals.detail.smartCardOpacity * 100f).roundToInt()}%"
                    } else {
                        stringResource(R.string.theme_list_row_opacity_disabled)
                    },
                    value = visuals.detail.smartCardOpacity,
                    range = MIN_SMART_CARD_OPACITY..MAX_SMART_CARD_OPACITY,
                    enabled = cardOpacityActive,
                    showReset = cardOpacityActive && visuals.detail.smartCardOpacity != DEFAULT_SMART_CARD_OPACITY,
                    onReset = { viewModel.setDetailSmartCardOpacity(DEFAULT_SMART_CARD_OPACITY) },
                    onValueChange = viewModel::setDetailSmartCardOpacity,
                )
            }
        }
    }
}

// endregion

// region 背景四态控制（继承/无图/渐变/图片 + 模糊度/遮罩）

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackgroundControlBlock(
    scope: ThemeBackgroundScope,
    allowInherit: Boolean,
    previewMode: ThemeMode,
    backgrounds: ThemeBackgrounds,
    slotStatus: ThemeBackgroundSlotStatus,
    bgStatus: BackgroundCustomizationUiStatus,
    scopeNote: String?,
    visualEnabled: Boolean,
    viewModel: ThemeEditorViewModel,
    onPickBackground: () -> Unit,
    trailingExtra: (@Composable () -> Unit)? = null,
) {
    val owning = isCurrentModeOwningBackground(backgrounds, previewMode)
    val hasExtra = trailingExtra != null
    val presets = if (previewMode == ThemeMode.DARK) CuratedDarkGradients else CuratedLightGradients

    EditorGroupedItem(first = true, last = false) {
        EditorSwitchRow(
            title = stringResource(R.string.settings_customization_same_bg_title),
            subtitle = scopeNote,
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
    }

    if (!owning) {
        EditorGroupedItem(first = false, last = !hasExtra) {
            ControlledByOtherModeNotice(
                sharedMode = backgrounds.sharedBackgroundImageMode,
                onSwitchMode = { viewModel.setPreviewMode(backgrounds.sharedBackgroundImageMode) },
            )
        }
    } else {
        EditorGroupedItem(first = false, last = !hasExtra) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val options = buildList {
                    if (allowInherit) {
                        add(ThemeBackgroundKind.INHERIT to stringResource(R.string.theme_bg_mode_inherit))
                    }
                    add(ThemeBackgroundKind.NONE to stringResource(R.string.theme_bg_mode_none))
                    add(ThemeBackgroundKind.GRADIENT to stringResource(R.string.theme_bg_mode_gradient))
                    add(ThemeBackgroundKind.IMAGE to stringResource(R.string.theme_bg_mode_custom))
                }

                ThemeSegmentedSelector(
                    options = options,
                    selected = slotStatus.selected.kind,
                    onSelect = { next ->
                        when (next) {
                            ThemeBackgroundKind.INHERIT -> viewModel.setBackgroundInheritGlobal(scope, previewMode)
                            ThemeBackgroundKind.NONE -> viewModel.setBackgroundNone(scope, previewMode)
                            ThemeBackgroundKind.GRADIENT -> {
                                val fallback = presets.first()
                                viewModel.setBackgroundGradient(
                                    scope = scope,
                                    mode = previewMode,
                                    startColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, formatArgbHex(fallback.startArgb)),
                                    endColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, formatArgbHex(fallback.endArgb)),
                                    angle = fallback.angle,
                                )
                            }
                            ThemeBackgroundKind.IMAGE -> {
                                if (slotStatus.selected.kind != ThemeBackgroundKind.IMAGE) {
                                    onPickBackground()
                                }
                            }
                        }
                    },
                    groupDescription = stringResource(R.string.theme_global_bg_section),
                    enabled = visualEnabled,
                    usePrimaryForSelected = false,
                )

                when (slotStatus.selected.kind) {
                    ThemeBackgroundKind.INHERIT -> {
                        Text(
                            text = stringResource(R.string.theme_bg_inherit_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ThemeBackgroundKind.NONE -> {
                        Text(
                            text = stringResource(R.string.theme_bg_none_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ThemeBackgroundKind.GRADIENT -> {
                        GradientPickerStrip(
                            selected = slotStatus.selected,
                            presets = presets,
                            enabled = visualEnabled,
                            onSelectPreset = { preset ->
                                viewModel.setBackgroundGradient(
                                    scope = scope,
                                    mode = previewMode,
                                    startColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, formatArgbHex(preset.startArgb)),
                                    endColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, formatArgbHex(preset.endArgb)),
                                    angle = preset.angle,
                                )
                            },
                        )
                        BackgroundScrimSlider(
                            scrimOpacity = slotStatus.selected.scrimOpacity,
                            enabled = visualEnabled,
                            onChange = { viewModel.setBackgroundScrimOpacity(scope, previewMode, it) },
                        )
                    }
                    ThemeBackgroundKind.IMAGE -> {
                        if (bgStatus.isBackgroundMissingOrInvalid) {
                            MissingBackgroundInlineAlert(
                                message = stringResource(R.string.theme_bg_missing_inline),
                                enabled = visualEnabled,
                                onReselect = onPickBackground,
                            )
                        }
                        OutlinedButton(
                            onClick = onPickBackground,
                            enabled = visualEnabled,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.theme_action_choose_photo),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            )
                        }
                        BackgroundBlurSlider(
                            blurRadiusDp = slotStatus.selected.blurRadiusDp,
                            enabled = visualEnabled,
                            onChange = { viewModel.setBackgroundBlurRadius(scope, previewMode, it) },
                        )
                        BackgroundScrimSlider(
                            scrimOpacity = slotStatus.selected.scrimOpacity,
                            enabled = visualEnabled,
                            onChange = { viewModel.setBackgroundScrimOpacity(scope, previewMode, it) },
                        )
                    }
                }
            }
        }
    }

    trailingExtra?.invoke()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradientPickerStrip(
    selected: ThemeBackground,
    presets: List<GradientPreset>,
    enabled: Boolean,
    onSelectPreset: (GradientPreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.theme_bg_gradient_presets),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            presets.forEach { preset ->
                val startHex = formatArgbHex(preset.startArgb)
                val endHex = formatArgbHex(preset.endArgb)
                val isSelected = selected.gradientStartColor?.value == startHex &&
                    selected.gradientEndColor?.value == endHex
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(preset.startArgb), Color(preset.endArgb)),
                            ),
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable(enabled = enabled) { onSelectPreset(preset) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundBlurSlider(
    blurRadiusDp: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    val clamped = blurRadiusDp.coerceIn(MIN_THEME_BLUR_RADIUS_DP, MAX_THEME_BLUR_RADIUS_DP)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.theme_bg_blur_title),
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (enabled) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            ) {
                Text(
                    text = "${clamped.roundToInt()} dp",
                    style = MaterialTheme.typography.labelMedium.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Slider(
            value = clamped,
            onValueChange = { onChange(it.roundToInt().toFloat()) },
            valueRange = MIN_THEME_BLUR_RADIUS_DP..MAX_THEME_BLUR_RADIUS_DP,
            enabled = enabled,
        )
    }
}

@Composable
private fun BackgroundScrimSlider(
    scrimOpacity: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    val clamped = scrimOpacity.coerceIn(MIN_THEME_SCRIM_OPACITY, MAX_THEME_SCRIM_OPACITY)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.theme_bg_scrim_title),
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (enabled) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            ) {
                Text(
                    text = "${(clamped * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Slider(
            value = clamped,
            onValueChange = onChange,
            valueRange = MIN_THEME_SCRIM_OPACITY..MAX_THEME_SCRIM_OPACITY,
            enabled = enabled,
        )
    }
}

// endregion

// region 通用 Expressive 分组控件

@Composable
internal fun EditorSectionBlock(
    title: String,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).padding(end = 8.dp).semantics { heading() },
            )
            if (headerTrailing != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = headerTrailing,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            content()
        }
    }
}

@Composable
private fun EditorGroupedItem(
    first: Boolean,
    last: Boolean,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = if (first) 22.dp else 4.dp,
        topEnd = if (first) 22.dp else 4.dp,
        bottomStart = if (last) 22.dp else 4.dp,
        bottomEnd = if (last) 22.dp else 4.dp,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> EditorChipGroupRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (option, label) ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    showReset: Boolean,
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit,
) {
    val clamped = value.coerceIn(range.start, range.endInclusive)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (showReset && enabled) {
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.theme_action_undo_field),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Slider(
            value = clamped,
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
        )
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
            .defaultMinSize(minHeight = 60.dp)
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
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
            .defaultMinSize(minHeight = 56.dp)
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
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

@OptIn(ExperimentalLayoutApi::class)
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
    val swatchColor = status.effective.resolveOr(colorScheme, fallback)
    val valueText = when (val ref = status.effective) {
        null -> stringResource(R.string.theme_color_label_follow_global)
        else -> when (ref.type) {
            ThemeColorType.MATERIAL_ROLE -> MaterialColorRole.fromStorageValue(ref.value)?.displayName()
                ?: ref.value
            ThemeColorType.CUSTOM_ARGB -> ref.value
        }
    }
    val badgeText = when (status.overrideKind) {
        ThemeFieldOverrideKind.UNCHANGED -> null
        ThemeFieldOverrideKind.CUSTOM -> stringResource(R.string.theme_badge_modified)
        ThemeFieldOverrideKind.INHERIT_GLOBAL -> stringResource(R.string.theme_badge_modified_inherit)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
                )
                if (badgeText != null) {
                    ModifiedBadge(badgeText)
                }
            }
        }
        if (status.overrideKind != ThemeFieldOverrideKind.UNCHANGED && enabled) {
            IconButton(
                onClick = onUndo,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.theme_action_undo_field),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .clip(CircleShape)
                .background(swatchColor)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

@Composable
private fun BackgroundOverrideHeaderTrailing(
    overrideKind: ThemeBackgroundOverrideKind,
    canUndo: Boolean,
    onUndo: () -> Unit,
) {
    if (overrideKind == ThemeBackgroundOverrideKind.UNCHANGED && !canUndo) return
    val badgeText = when (overrideKind) {
        ThemeBackgroundOverrideKind.UNCHANGED -> null
        ThemeBackgroundOverrideKind.INHERIT_GLOBAL -> stringResource(R.string.theme_badge_modified_inherit)
        ThemeBackgroundOverrideKind.NONE -> stringResource(R.string.theme_badge_modified_none)
        ThemeBackgroundOverrideKind.IMAGE,
        ThemeBackgroundOverrideKind.GRADIENT,
        -> stringResource(R.string.theme_badge_modified)
    }
    if (badgeText != null) {
        ModifiedBadge(badgeText)
    }
    if (canUndo) {
        IconButton(
            onClick = onUndo,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = stringResource(R.string.theme_action_undo_field),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.theme_bg_controlled_by, ownerLabel),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.theme_bg_controlled_note, ownerLabel),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onSwitchMode) {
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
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
            TextButton(
                onClick = onReselect,
                enabled = enabled,
            ) {
                Text(
                    text = stringResource(R.string.theme_create_reselect_photo),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun ModifiedBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun modeDisplayLabel(mode: ThemeMode): String = stringResource(
    if (mode == ThemeMode.LIGHT) R.string.theme_mode_light else R.string.theme_mode_dark,
)
