package vip.mystery0.pixel.text.ui.screen.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelectionKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeFieldOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.ui.component.theme.ThemeShowcasePage
import vip.mystery0.pixel.text.ui.theme.BackgroundDynamicColorStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeColorFieldStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorErrorReason
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorUiState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickPurpose
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickToken
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryErrorReason

private const val COMPACT_MAX_WIDTH_DP = 600f
private const val MEDIUM_MAX_WIDTH_DP = 840f
private const val SHORT_VIEWPORT_MAX_HEIGHT_DP = 480f
private const val LARGE_FONT_THRESHOLD = 1.3f
private const val DIALOG_STACK_MAX_WIDTH_DP = 340f
private const val EXPANDED_GRID_HORIZONTAL_PADDING_DP = 40f
private const val GRID_SPACING_DP = 12f
private const val MIN_CARD_WIDTH_NORMAL_DP = 168f
private const val MIN_CARD_WIDTH_LARGE_FONT_DP = 240f

enum class ThemeWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

enum class ThemeColorPickerOptionKind {
    AUTHOR_ORIGINAL,
    FOLLOW_GLOBAL,
    MATERIAL_ROLE,
    CUSTOM,
}

data class InitialThemeColorPickerSelection(
    val kind: ThemeColorPickerOptionKind,
    val role: MaterialColorRole?,
    val customArgb: String?,
    val showAuthorOriginalOption: Boolean,
)

enum class ThemeCompareField {
    COLOR_SOURCE,
    PALETTE_STYLE,
    CONTRAST_LEVEL,
    AMOLED_DARK,
    COLOR_SHARED,
    LIGHT_SEED,
    DARK_SEED,
    SHAPES_CORNERS,
    TYPOGRAPHY,
    CHROME,
    GLOBAL_BACKGROUND,
    GLOBAL_BACKGROUND_SHARING,
    LIST_LAYOUT,
    LIST_BACKGROUND,
    LIST_BACKGROUND_SHARING,
    LIST_ROW_BACKGROUND,
    LIST_ROW_OPACITY,
    LIST_SENDER,
    LIST_SUMMARY,
    LIST_TIME,
    LIST_UNREAD,
    LIST_SELECTED_ROW,
    DETAIL_BACKGROUND,
    DETAIL_BACKGROUND_SHARING,
    DETAIL_TINT_FROM_BG,
    DETAIL_BUBBLE_STYLE,
    DETAIL_SMART_CARD,
    DETAIL_PLACEHOLDER,
    DETAIL_RECEIVED_TEXT,
    DETAIL_SENT_TEXT,
    DETAIL_RECEIVED_BUBBLE,
    DETAIL_SENT_BUBBLE,
    DETAIL_INPUT_BACKGROUND,
}

enum class ThemeCompareChangeKind {
    MODIFIED,
    INHERIT_GLOBAL,
    NO_IMAGE,
}

data class ThemeCompareDiffEntry(
    val section: ThemeEditorSection,
    val mode: ThemeMode?,
    val field: ThemeCompareField,
    val changeKind: ThemeCompareChangeKind,
)

fun resolveThemeWindowWidthClass(maxWidthDp: Float): ThemeWindowWidthClass = when {
    maxWidthDp < COMPACT_MAX_WIDTH_DP -> ThemeWindowWidthClass.COMPACT
    maxWidthDp < MEDIUM_MAX_WIDTH_DP -> ThemeWindowWidthClass.MEDIUM
    else -> ThemeWindowWidthClass.EXPANDED
}

fun calculateThemeGridColumns(
    widthClass: ThemeWindowWidthClass,
    paneWidthDp: Float,
    fontScale: Float,
): Int {
    val isLargeFont = fontScale >= LARGE_FONT_THRESHOLD
    return when (widthClass) {
        ThemeWindowWidthClass.COMPACT -> if (isLargeFont) 1 else 2
        ThemeWindowWidthClass.MEDIUM -> if (isLargeFont) 2 else 3
        ThemeWindowWidthClass.EXPANDED -> {
            val minCardWidth = if (isLargeFont) MIN_CARD_WIDTH_LARGE_FONT_DP else MIN_CARD_WIDTH_NORMAL_DP
            val usableWidth = (paneWidthDp - EXPANDED_GRID_HORIZONTAL_PADDING_DP + GRID_SPACING_DP).coerceAtLeast(0f)
            (usableWidth / (minCardWidth + GRID_SPACING_DP)).toInt().coerceAtLeast(1)
        }
    }
}

fun isShortViewport(maxHeightDp: Float): Boolean = maxHeightDp < SHORT_VIEWPORT_MAX_HEIGHT_DP

fun shouldStackDialogButtons(maxWidthDp: Float, fontScale: Float): Boolean =
    fontScale >= LARGE_FONT_THRESHOLD || maxWidthDp < DIALOG_STACK_MAX_WIDTH_DP

fun canSubmitCreationTheme(
    ready: ThemeEditorUiState.Ready,
    manualSeedChosen: Boolean,
): Boolean {
    if (ready.isSaving || ready.isTargetMissing) return false
    val photo = ready.creationPhoto ?: return true
    if (photo.isExtractingColor || photo.isPreparingBackground) return false
    if (manualSeedChosen) {
        // 进程重建后界面标记可能仍在，必须以当前会话实际写入的种子为准。
        val colors = ready.previewVisuals.colorSource
        return colors.kind == ThemeColorSourceKind.FIXED_SEED &&
            (colors.lightSeedColor != null || colors.darkSeedColor != null)
    }
    return photo.hasSelectedPhoto && photo.extractedSeedColor != null &&
        photo.photoError != ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR
}

fun canCustomizeMoreFromCreation(
    ready: ThemeEditorUiState.Ready,
    manualSeedChosen: Boolean,
): Boolean = canSubmitCreationTheme(ready, manualSeedChosen)

fun shouldAutoExitAfterPickerCancel(
    ready: ThemeEditorUiState.Ready,
    purpose: ThemeImagePickPurpose,
): Boolean {
    if (purpose != ThemeImagePickPurpose.CreationPhoto || !ready.isCreationFlow ||
        ready.hasUnsavedChanges || ready.isSaving
    ) return false
    val photo = ready.creationPhoto ?: return false
    return !photo.hasSelectedPhoto && photo.extractedSeedColor == null &&
        !photo.isExtractingColor && !photo.isPreparingBackground && photo.photoError == null
}

fun resolveInitialColorPickerSelection(
    status: ThemeColorFieldStatus,
): InitialThemeColorPickerSelection {
    val showAuthor = status.author != null
    return when (status.overrideKind) {
        ThemeFieldOverrideKind.UNCHANGED -> {
            val authorRef = status.author
            if (authorRef != null) {
                InitialThemeColorPickerSelection(
                    kind = ThemeColorPickerOptionKind.AUTHOR_ORIGINAL,
                    role = authorRef.takeIf { it.type == ThemeColorType.MATERIAL_ROLE }
                        ?.let { MaterialColorRole.fromStorageValue(it.value) },
                    customArgb = authorRef.takeIf { it.type == ThemeColorType.CUSTOM_ARGB }?.value,
                    showAuthorOriginalOption = true,
                )
            } else {
                InitialThemeColorPickerSelection(
                    kind = ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
                    role = null,
                    customArgb = null,
                    showAuthorOriginalOption = false,
                )
            }
        }
        ThemeFieldOverrideKind.INHERIT_GLOBAL -> InitialThemeColorPickerSelection(
            kind = ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
            role = null,
            customArgb = null,
            showAuthorOriginalOption = showAuthor,
        )
        ThemeFieldOverrideKind.CUSTOM -> {
            val effectiveRef = status.effective
            val role = effectiveRef
                ?.takeIf { it.type == ThemeColorType.MATERIAL_ROLE }
                ?.let { MaterialColorRole.fromStorageValue(it.value) }
            when {
                role != null -> InitialThemeColorPickerSelection(
                    kind = ThemeColorPickerOptionKind.MATERIAL_ROLE,
                    role = role,
                    customArgb = null,
                    showAuthorOriginalOption = showAuthor,
                )
                effectiveRef?.type == ThemeColorType.CUSTOM_ARGB -> InitialThemeColorPickerSelection(
                    kind = ThemeColorPickerOptionKind.CUSTOM,
                    role = null,
                    customArgb = effectiveRef.value,
                    showAuthorOriginalOption = showAuthor,
                )
                else -> InitialThemeColorPickerSelection(
                    kind = ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
                    role = null,
                    customArgb = null,
                    showAuthorOriginalOption = showAuthor,
                )
            }
        }
    }
}

fun buildColorPickerConfirmInput(
    kind: ThemeColorPickerOptionKind,
    role: MaterialColorRole?,
    customArgb: String?,
): ThemeColorInput? = when (kind) {
    ThemeColorPickerOptionKind.AUTHOR_ORIGINAL -> ThemeColorInput.UseAuthorOriginal
    ThemeColorPickerOptionKind.FOLLOW_GLOBAL -> ThemeColorInput.FollowGlobal
    ThemeColorPickerOptionKind.MATERIAL_ROLE -> role?.let { ThemeColorInput.MaterialRole(it) }
    ThemeColorPickerOptionKind.CUSTOM -> customArgb?.let { ThemeColorInput.CustomArgb(it) }
}

fun computeThemeCompareChanges(
    original: ThemeVisuals,
    effective: ThemeVisuals,
    overrides: ThemeOverrides,
): List<ThemeCompareDiffEntry> = buildList {
    if (overrides.colorSource.kind != null && original.colorSource.kind != effective.colorSource.kind) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.COLOR_SOURCE, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.paletteStyle != null && original.colorSource.paletteStyle != effective.colorSource.paletteStyle) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.PALETTE_STYLE, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.contrastLevel != null && original.colorSource.contrastLevel != effective.colorSource.contrastLevel) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.CONTRAST_LEVEL, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.amoledDark != ThemeToggleOverride.UNSET && original.colorSource.amoledDark != effective.colorSource.amoledDark) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.AMOLED_DARK, ThemeCompareChangeKind.MODIFIED))
    }
    if (!overrides.shapes.isEmpty() && original.shapes != effective.shapes) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.SHAPES_TYPOGRAPHY, null, ThemeCompareField.SHAPES_CORNERS, ThemeCompareChangeKind.MODIFIED))
    }
    if (!overrides.typography.isEmpty() && original.typography != effective.typography) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.SHAPES_TYPOGRAPHY, null, ThemeCompareField.TYPOGRAPHY, ThemeCompareChangeKind.MODIFIED))
    }
    if (!overrides.chrome.isEmpty() && original.chrome != effective.chrome) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.SHAPES_TYPOGRAPHY, null, ThemeCompareField.CHROME, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.useSameSeed != ThemeToggleOverride.UNSET &&
        original.colorSource.useSameSeed != effective.colorSource.useSameSeed
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.COLOR_SHARED, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.lightSeedColor != null &&
        original.colorSource.lightSeedColor != effective.colorSource.lightSeedColor
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.LIGHT, ThemeCompareField.LIGHT_SEED, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.colorSource.darkSeedColor != null &&
        original.colorSource.darkSeedColor != effective.colorSource.darkSeedColor
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.DARK, ThemeCompareField.DARK_SEED, ThemeCompareChangeKind.MODIFIED))
    }
    overrides.globalBackground.light?.let { bg ->
        if (original.globalBackground.light != effective.globalBackground.light) {
            val kind = if (bg.kind == ThemeBackgroundKind.NONE) ThemeCompareChangeKind.NO_IMAGE else ThemeCompareChangeKind.MODIFIED
            add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.LIGHT, ThemeCompareField.GLOBAL_BACKGROUND, kind))
        }
    }
    overrides.globalBackground.dark?.let { bg ->
        if (original.globalBackground.dark != effective.globalBackground.dark) {
            val kind = if (bg.kind == ThemeBackgroundKind.NONE) ThemeCompareChangeKind.NO_IMAGE else ThemeCompareChangeKind.MODIFIED
            add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.DARK, ThemeCompareField.GLOBAL_BACKGROUND, kind))
        }
    }
    if (overrides.globalBackground.sharing != null &&
        (original.globalBackground.useSameBackgroundImage != effective.globalBackground.useSameBackgroundImage ||
            original.globalBackground.sharedBackgroundImageMode != effective.globalBackground.sharedBackgroundImageMode)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.GLOBAL_BACKGROUND_SHARING, ThemeCompareChangeKind.MODIFIED))
    }

    fun addListModeDiffs(
        mode: ThemeMode,
        ov: vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides,
        origApp: vip.mystery0.pixel.text.domain.theme.ConversationListAppearance,
        effApp: vip.mystery0.pixel.text.domain.theme.ConversationListAppearance,
        origBg: vip.mystery0.pixel.text.domain.theme.ThemeBackground,
        effBg: vip.mystery0.pixel.text.domain.theme.ThemeBackground,
    ) {
        ov.background?.let { bg ->
            if (origBg != effBg) {
                add(ThemeCompareDiffEntry(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_BACKGROUND, bg.toCompareKind()))
            }
        }
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_ROW_BACKGROUND, ov.rowBackgroundColor, origApp.rowBackgroundColor != effApp.rowBackgroundColor)
        if (ov.rowBackgroundOpacity != null && origApp.rowBackgroundOpacity != effApp.rowBackgroundOpacity) {
            add(ThemeCompareDiffEntry(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_ROW_OPACITY, ThemeCompareChangeKind.MODIFIED))
        }
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_SENDER, ov.senderColor, origApp.senderColor != effApp.senderColor)
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_SUMMARY, ov.summaryColor, origApp.summaryColor != effApp.summaryColor)
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_TIME, ov.timestampColor, origApp.timestampColor != effApp.timestampColor)
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_UNREAD, ov.unreadIndicatorColor, origApp.unreadIndicatorColor != effApp.unreadIndicatorColor)
        addColorDiffIfChanged(ThemeEditorSection.LIST, mode, ThemeCompareField.LIST_SELECTED_ROW, ov.selectedRowBackgroundColor, origApp.selectedRowBackgroundColor != effApp.selectedRowBackgroundColor)
    }

    addListModeDiffs(
        ThemeMode.LIGHT,
        overrides.list.light,
        original.list.light,
        effective.list.light,
        original.list.backgrounds.light,
        effective.list.backgrounds.light,
    )
    addListModeDiffs(
        ThemeMode.DARK,
        overrides.list.dark,
        original.list.dark,
        effective.list.dark,
        original.list.backgrounds.dark,
        effective.list.backgrounds.dark,
    )
    if (overrides.list.backgroundSharing != null &&
        (original.list.backgrounds.useSameBackgroundImage != effective.list.backgrounds.useSameBackgroundImage ||
            original.list.backgrounds.sharedBackgroundImageMode != effective.list.backgrounds.sharedBackgroundImageMode)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.LIST, null, ThemeCompareField.LIST_BACKGROUND_SHARING, ThemeCompareChangeKind.MODIFIED))
    }
    if ((overrides.list.layoutStyle != null || overrides.list.cardCornerDp != null ||
            overrides.list.density != null || overrides.list.dividerStyle != null) &&
        (original.list.layoutStyle != effective.list.layoutStyle ||
            original.list.cardCornerDp != effective.list.cardCornerDp ||
            original.list.density != effective.list.density ||
            original.list.dividerStyle != effective.list.dividerStyle)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.LIST, null, ThemeCompareField.LIST_LAYOUT, ThemeCompareChangeKind.MODIFIED))
    }

    fun addDetailModeDiffs(
        mode: ThemeMode,
        ov: vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides,
        origColors: vip.mystery0.pixel.text.domain.theme.ConversationDetailColors,
        effColors: vip.mystery0.pixel.text.domain.theme.ConversationDetailColors,
        origBg: vip.mystery0.pixel.text.domain.theme.ThemeBackground,
        effBg: vip.mystery0.pixel.text.domain.theme.ThemeBackground,
    ) {
        ov.background?.let { bg ->
            if (origBg != effBg) {
                add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_BACKGROUND, bg.toCompareKind()))
            }
        }
        addColorDiffIfChanged(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_RECEIVED_TEXT, ov.receivedTextColor, origColors.receivedTextColor != effColors.receivedTextColor)
        addColorDiffIfChanged(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_SENT_TEXT, ov.sentTextColor, origColors.sentTextColor != effColors.sentTextColor)
        addColorDiffIfChanged(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_RECEIVED_BUBBLE, ov.receivedBubbleColor, origColors.receivedBubbleColor != effColors.receivedBubbleColor)
        addColorDiffIfChanged(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_SENT_BUBBLE, ov.sentBubbleColor, origColors.sentBubbleColor != effColors.sentBubbleColor)
        addColorDiffIfChanged(ThemeEditorSection.DETAIL, mode, ThemeCompareField.DETAIL_INPUT_BACKGROUND, ov.inputBackgroundColor, origColors.inputBackgroundColor != effColors.inputBackgroundColor)
    }

    addDetailModeDiffs(
        ThemeMode.LIGHT,
        overrides.detail.light,
        original.detail.light,
        effective.detail.light,
        original.detail.backgrounds.light,
        effective.detail.backgrounds.light,
    )
    addDetailModeDiffs(
        ThemeMode.DARK,
        overrides.detail.dark,
        original.detail.dark,
        effective.detail.dark,
        original.detail.backgrounds.dark,
        effective.detail.backgrounds.dark,
    )
    if (overrides.detail.backgroundSharing != null &&
        (original.detail.backgrounds.useSameBackgroundImage != effective.detail.backgrounds.useSameBackgroundImage ||
            original.detail.backgrounds.sharedBackgroundImageMode != effective.detail.backgrounds.sharedBackgroundImageMode)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_BACKGROUND_SHARING, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.detail.tintFromBackgroundImage != ThemeToggleOverride.UNSET &&
        original.detail.tintFromBackgroundImage != effective.detail.tintFromBackgroundImage
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_TINT_FROM_BG, ThemeCompareChangeKind.MODIFIED))
    }
    if ((overrides.detail.bubbleStyle != null || overrides.detail.bubbleOpacity != null ||
            overrides.detail.bubbleDensity != null || overrides.detail.metaStyle != null ||
            overrides.detail.metaBackdropOpacity != null) &&
        (original.detail.bubbleStyle != effective.detail.bubbleStyle ||
            original.detail.bubbleOpacity != effective.detail.bubbleOpacity ||
            original.detail.bubbleDensity != effective.detail.bubbleDensity ||
            original.detail.metaStyle != effective.detail.metaStyle ||
            original.detail.metaBackdropOpacity != effective.detail.metaBackdropOpacity)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_BUBBLE_STYLE, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.detail.inputBackgroundOpacity != null &&
        original.detail.inputBackgroundOpacity != effective.detail.inputBackgroundOpacity
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_INPUT_BACKGROUND, ThemeCompareChangeKind.MODIFIED))
    }
    if ((overrides.detail.smartCardStyle != null || overrides.detail.smartCardOpacity != null) &&
        (original.detail.smartCardStyle != effective.detail.smartCardStyle ||
            original.detail.smartCardOpacity != effective.detail.smartCardOpacity)
    ) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_SMART_CARD, ThemeCompareChangeKind.MODIFIED))
    }
    if (overrides.detail.inputPlaceholder != null && original.detail.inputPlaceholder != effective.detail.inputPlaceholder) {
        add(ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, null, ThemeCompareField.DETAIL_PLACEHOLDER, ThemeCompareChangeKind.MODIFIED))
    }
}

private fun MutableList<ThemeCompareDiffEntry>.addColorDiffIfChanged(
    section: ThemeEditorSection,
    mode: ThemeMode,
    field: ThemeCompareField,
    selection: ThemeColorSelection?,
    changed: Boolean,
) {
    if (selection == null || !changed) return
    val kind = when (selection.kind) {
        ThemeColorSelectionKind.INHERIT -> ThemeCompareChangeKind.INHERIT_GLOBAL
        ThemeColorSelectionKind.CUSTOM -> ThemeCompareChangeKind.MODIFIED
    }
    add(ThemeCompareDiffEntry(section, mode, field, kind))
}

private fun vip.mystery0.pixel.text.domain.theme.ThemeBackground.toCompareKind(): ThemeCompareChangeKind =
    when (kind) {
        ThemeBackgroundKind.INHERIT -> ThemeCompareChangeKind.INHERIT_GLOBAL
        ThemeBackgroundKind.NONE -> ThemeCompareChangeKind.NO_IMAGE
        ThemeBackgroundKind.IMAGE,
        ThemeBackgroundKind.GRADIENT,
        -> ThemeCompareChangeKind.MODIFIED
    }

fun effectiveBackgroundSlotMode(
    backgrounds: ThemeBackgrounds,
    previewMode: ThemeMode,
): ThemeMode = if (backgrounds.useSameBackgroundImage) backgrounds.sharedBackgroundImageMode else previewMode

fun isCurrentModeOwningBackground(
    backgrounds: ThemeBackgrounds,
    previewMode: ThemeMode,
): Boolean = !backgrounds.useSameBackgroundImage || previewMode == backgrounds.sharedBackgroundImageMode

fun resolveListOpacitySliderEnabled(
    highTextContrastEnabled: Boolean,
    isListBackgroundActive: Boolean,
    isListBackgroundMissing: Boolean,
): Boolean = !highTextContrastEnabled && isListBackgroundActive && !isListBackgroundMissing

fun serializePickToken(token: ThemeImagePickToken): List<Any?> {
    val purposeKind: String
    val purposeScope: String?
    val purposeMode: String?
    when (val p = token.purpose) {
        ThemeImagePickPurpose.CreationPhoto -> {
            purposeKind = "creation_photo"
            purposeScope = null
            purposeMode = null
        }
        is ThemeImagePickPurpose.GlobalExtractSeed -> {
            purposeKind = "global_seed"
            purposeScope = null
            purposeMode = p.mode.name
        }
        is ThemeImagePickPurpose.Background -> {
            purposeKind = "background"
            purposeScope = p.scope.name
            purposeMode = p.mode.name
        }
    }
    return listOf(
        token.requestId,
        token.sessionEpoch,
        token.targetThemeId,
        purposeKind,
        purposeScope,
        purposeMode,
    )
}

fun deserializePickToken(values: List<Any?>): ThemeImagePickToken? {
    if (values.size != 6) return null
    val requestId = (values[0] as? Long)?.takeIf { it > 0 } ?: return null
    val sessionEpoch = (values[1] as? Long)?.takeIf { it > 0 } ?: return null
    val targetThemeId = values[2]?.let { id ->
        (id as? String)?.takeIf { it.isNotBlank() } ?: return null
    }
    val purposeScope = ThemeBackgroundScope.entries.firstOrNull { it.name == values[4] }
    val purposeMode = ThemeMode.entries.firstOrNull { it.name == values[5] }
    val purpose = when (values[3]) {
        "creation_photo" -> {
            if (targetThemeId != null || values[4] != null || values[5] != null) return null
            ThemeImagePickPurpose.CreationPhoto
        }
        "global_seed" -> {
            if (values[4] != null) return null
            ThemeImagePickPurpose.GlobalExtractSeed(purposeMode ?: return null)
        }
        "background" -> ThemeImagePickPurpose.Background(
            scope = purposeScope ?: return null,
            mode = purposeMode ?: return null,
        )
        else -> return null
    }
    return ThemeImagePickToken(
        requestId = requestId,
        sessionEpoch = sessionEpoch,
        targetThemeId = targetThemeId,
        purpose = purpose,
    )
}

val ThemeImagePickTokenSaver: Saver<ThemeImagePickToken?, Any> = listSaver(
    save = { token -> if (token == null) emptyList() else serializePickToken(token) },
    restore = { saved -> if (saved.isEmpty()) null else deserializePickToken(saved) },
)

@StringRes
fun dynamicColorStatusMessageRes(status: BackgroundDynamicColorStatus): Int = when (status) {
    BackgroundDynamicColorStatus.HIGH_CONTRAST_PAUSED -> R.string.theme_customization_bg_colors_high_contrast
    BackgroundDynamicColorStatus.DISABLED -> R.string.settings_customization_bg_colors_off
    BackgroundDynamicColorStatus.NO_BACKGROUND -> R.string.settings_customization_bg_colors_none
    BackgroundDynamicColorStatus.LOADING -> R.string.settings_customization_bg_colors_loading
    BackgroundDynamicColorStatus.BACKGROUND_UNAVAILABLE -> R.string.theme_customization_bg_colors_unavailable
    BackgroundDynamicColorStatus.APPLIED -> R.string.settings_customization_bg_colors_applied
    BackgroundDynamicColorStatus.EXTRACTION_FAILED -> R.string.settings_customization_bg_colors_failed
}

@StringRes
fun libraryErrorMessageRes(reason: ThemeLibraryErrorReason): Int = when (reason) {
    ThemeLibraryErrorReason.LOAD_CORRUPT -> R.string.theme_library_load_error_corrupt
    ThemeLibraryErrorReason.LOAD_UNSUPPORTED_VERSION -> R.string.theme_library_load_error_version
    ThemeLibraryErrorReason.LOAD_IO -> R.string.theme_library_load_error_io
    ThemeLibraryErrorReason.SWITCH_FAILED -> R.string.theme_error_switch_failed
    ThemeLibraryErrorReason.THEME_NOT_FOUND -> R.string.theme_error_theme_not_found
    ThemeLibraryErrorReason.BUILTIN_PROTECTED -> R.string.theme_error_builtin_protected
    ThemeLibraryErrorReason.NAME_REQUIRED -> R.string.theme_error_name_required
    ThemeLibraryErrorReason.NAME_TOO_LONG -> R.string.theme_error_name_too_long
    ThemeLibraryErrorReason.NAME_INVALID_CHARACTERS -> R.string.theme_error_invalid_characters
    ThemeLibraryErrorReason.SAVE_FAILED -> R.string.theme_error_save_failed
}

@StringRes
fun editorErrorMessageRes(reason: ThemeEditorErrorReason): Int = when (reason) {
    ThemeEditorErrorReason.LIBRARY_LOAD_FAILED -> R.string.theme_library_load_error_title
    ThemeEditorErrorReason.SOURCE_THEME_MISSING -> R.string.theme_error_source_missing
    ThemeEditorErrorReason.IMAGE_UNREADABLE -> R.string.theme_create_photo_unreadable
    ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR -> R.string.theme_create_photo_failed
    ThemeEditorErrorReason.IMAGE_BACKGROUND_READ_FAILED -> R.string.theme_error_background_read_failed
    ThemeEditorErrorReason.INVALID_NAME -> R.string.theme_error_name_required
    ThemeEditorErrorReason.INVALID_AUTHOR -> R.string.theme_error_author_too_long
    ThemeEditorErrorReason.INVALID_DESCRIPTION -> R.string.theme_error_description_too_long
    ThemeEditorErrorReason.TARGET_MISSING -> R.string.theme_deleted_elsewhere_title
    ThemeEditorErrorReason.SAVE_CONFLICT -> R.string.theme_conflict_title
    ThemeEditorErrorReason.SAVE_FAILED -> R.string.theme_error_save_failed
}

@StringRes
fun textValidationErrorMessageRes(error: ThemeTextValidationError): Int = when (error) {
    ThemeTextValidationError.REQUIRED -> R.string.theme_error_name_required
    ThemeTextValidationError.TOO_LONG -> R.string.theme_error_name_too_long
    ThemeTextValidationError.CONTROL_CHARACTERS -> R.string.theme_error_invalid_characters
}

internal fun ThemePreviewPage.toShowcasePage(): ThemeShowcasePage = when (this) {
    ThemePreviewPage.CONVERSATIONS -> ThemeShowcasePage.CONVERSATION_LIST
    ThemePreviewPage.DETAIL -> ThemeShowcasePage.CONVERSATION_DETAIL
    ThemePreviewPage.VERIFICATION_CODE -> ThemeShowcasePage.VERIFICATION_CODE
}

internal fun ThemeShowcasePage.toDomainPage(): ThemePreviewPage = when (this) {
    ThemeShowcasePage.CONVERSATION_LIST -> ThemePreviewPage.CONVERSATIONS
    ThemeShowcasePage.CONVERSATION_DETAIL -> ThemePreviewPage.DETAIL
    ThemeShowcasePage.VERIFICATION_CODE -> ThemePreviewPage.VERIFICATION_CODE
}

internal fun String.codePointCountCompat(): Int {
    var count = 0
    var index = 0
    while (index < length) {
        val cp = codePointAt(index)
        val chars = Character.charCount(cp)
        if (cp !in 0xD800..0xDFFF) {
            count++
        }
        index += chars
    }
    return count
}
