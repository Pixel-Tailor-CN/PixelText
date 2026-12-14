package vip.mystery0.pixel.text.ui.screen.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeFieldOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.ui.theme.BackgroundDynamicColorStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeColorFieldStatus
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorCreationPhotoState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorErrorReason
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorMetadataState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorUiState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickPurpose
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickToken
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryErrorReason

class ThemeUiHelpersTest {

    @Test
    fun windowWidthClassAndDynamicGridColumnsRespectBreakpointsAndLargeFont() {
        assertEquals(ThemeWindowWidthClass.COMPACT, resolveThemeWindowWidthClass(360f))
        assertEquals(ThemeWindowWidthClass.COMPACT, resolveThemeWindowWidthClass(599.9f))
        assertEquals(ThemeWindowWidthClass.MEDIUM, resolveThemeWindowWidthClass(600f))
        assertEquals(ThemeWindowWidthClass.MEDIUM, resolveThemeWindowWidthClass(839.9f))
        assertEquals(ThemeWindowWidthClass.EXPANDED, resolveThemeWindowWidthClass(840f))

        // 窄屏普通字号两列，字体放大至 1.3 倍时降为一列
        assertEquals(2, calculateThemeGridColumns(ThemeWindowWidthClass.COMPACT, 360f, 1.0f))
        assertEquals(1, calculateThemeGridColumns(ThemeWindowWidthClass.COMPACT, 360f, 1.3f))
        assertEquals(1, calculateThemeGridColumns(ThemeWindowWidthClass.COMPACT, 360f, 2.0f))

        // 中等宽度普通字号三列，大字两列
        assertEquals(3, calculateThemeGridColumns(ThemeWindowWidthClass.MEDIUM, 720f, 1.0f))
        assertEquals(2, calculateThemeGridColumns(ThemeWindowWidthClass.MEDIUM, 720f, 1.5f))

        // 宽屏按右侧可用宽度决定列数
        assertEquals(2, calculateThemeGridColumns(ThemeWindowWidthClass.EXPANDED, 460f, 1.0f))
        assertEquals(1, calculateThemeGridColumns(ThemeWindowWidthClass.EXPANDED, 460f, 1.5f))
        assertEquals(3, calculateThemeGridColumns(ThemeWindowWidthClass.EXPANDED, 720f, 1.0f))
        assertEquals(2, calculateThemeGridColumns(ThemeWindowWidthClass.EXPANDED, 720f, 1.5f))
        assertEquals(1, calculateThemeGridColumns(ThemeWindowWidthClass.EXPANDED, 120f, 2.0f))

        assertTrue(isShortViewport(479f))
        assertFalse(isShortViewport(480f))
        assertTrue(shouldStackDialogButtons(400f, 1.3f))
        assertTrue(shouldStackDialogButtons(320f, 1.0f))
        assertFalse(shouldStackDialogButtons(400f, 1.0f))
    }

    @Test
    fun creationSubmissionGuardsBlockIncompleteOrFailedPhotoAndAllowManualFallback() {
        val baseReady = readyState(
            isCreationFlow = true,
            creationPhoto = ThemeEditorCreationPhotoState(),
        )

        // 尚未选图时禁止保存空白默认主题
        assertFalse(canSubmitCreationTheme(baseReady, manualSeedChosen = false))
        assertFalse(canCustomizeMoreFromCreation(baseReady, manualSeedChosen = false))

        // 提色或背景生成中不能保存
        val extracting = baseReady.copy(
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = true,
                isExtractingColor = true,
            ),
        )
        assertFalse(canSubmitCreationTheme(extracting, manualSeedChosen = false))

        val preparingBg = baseReady.copy(
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = true,
                extractedSeedColor = 0xFF6750A4.toInt(),
                useAsBackground = true,
                isPreparingBackground = true,
            ),
        )
        assertFalse(canSubmitCreationTheme(preparingBg, manualSeedChosen = false))

        // 提色失败时必须先选色
        val failedPhoto = baseReady.copy(
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = false,
                photoError = ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR,
            ),
        )
        assertFalse(canSubmitCreationTheme(failedPhoto, manualSeedChosen = false))
        assertFalse(canCustomizeMoreFromCreation(failedPhoto, manualSeedChosen = false))

        // 手选必须真正写入草稿，单独恢复界面标记无效
        val seed = 0xFF6750A4.toInt()
        val fixed = ThemeVisuals(colorSource = ThemeColorSource(ThemeColorSourceKind.FIXED_SEED, lightSeedColor = seed))
        val manual = failedPhoto.copy(previewVisuals = fixed, hasVisualChanges = true, hasUnsavedChanges = true)
        assertTrue(canSubmitCreationTheme(manual, manualSeedChosen = true))
        assertTrue(canCustomizeMoreFromCreation(manual, manualSeedChosen = true))
        assertFalse(canSubmitCreationTheme(manual, manualSeedChosen = false))
        assertFalse(canSubmitCreationTheme(failedPhoto, manualSeedChosen = true))
        assertFalse(canSubmitCreationTheme(baseReady, manualSeedChosen = true))
        assertFalse(canCustomizeMoreFromCreation(baseReady, manualSeedChosen = true))
        val direct = baseReady.copy(previewVisuals = fixed, hasUnsavedChanges = true)
        assertTrue(canSubmitCreationTheme(direct, manualSeedChosen = true))
        assertFalse(canSubmitCreationTheme(direct, manualSeedChosen = false))
        assertFalse(canSubmitCreationTheme(direct.copy(isTargetMissing = true), manualSeedChosen = true))
        assertFalse(canSubmitCreationTheme(preparingBg.copy(previewVisuals = fixed), manualSeedChosen = true))

        // 仅取色也可保存
        val extracted = baseReady.copy(
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = true,
                extractedSeedColor = 0xFF9A3F5B.toInt(),
                useAsBackground = false,
            ),
        )
        assertTrue(canSubmitCreationTheme(extracted, manualSeedChosen = false))
        assertTrue(canCustomizeMoreFromCreation(extracted, manualSeedChosen = false))

        // 换图过程中旧种子仍在，即使已经手选过也必须等新请求结束。
        val selectedPhoto = requireNotNull(extracted.creationPhoto)
        val retrying = extracted.copy(
            previewVisuals = fixed,
            creationPhoto = selectedPhoto.copy(isExtractingColor = true),
        )
        for (manualChosen in listOf(false, true)) {
            assertTrue(canSubmitCreationTheme(extracted.copy(previewVisuals = fixed), manualChosen))
            assertFalse(canSubmitCreationTheme(retrying, manualChosen))
            assertFalse(canCustomizeMoreFromCreation(retrying, manualChosen))
        }
        val failedRetry = extracted.copy(
            creationPhoto = selectedPhoto.copy(photoError = ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR),
        )
        assertFalse(canSubmitCreationTheme(failedRetry, manualSeedChosen = false))
        val expired = extracted.copy(
            creationPhoto = selectedPhoto.copy(photoError = ThemeEditorErrorReason.IMAGE_UNREADABLE),
        )
        assertTrue(canSubmitCreationTheme(expired, manualSeedChosen = false))

        // 保存中禁止重复提交
        assertFalse(canSubmitCreationTheme(extracted.copy(isSaving = true), manualSeedChosen = false))
    }

    @Test
    fun pickerCancelAutoExitsOnlyOnInitialUnpickedCreationPhoto() {
        val initialEmpty = readyState(
            isCreationFlow = true,
            creationPhoto = ThemeEditorCreationPhotoState(hasSelectedPhoto = false, photoError = null),
        )
        assertTrue(shouldAutoExitAfterPickerCancel(initialEmpty, ThemeImagePickPurpose.CreationPhoto))

        val edited = initialEmpty.copy(hasUnsavedChanges = true, metadata = ThemeEditorMetadataState(name = "Ocean"))
        assertFalse(shouldAutoExitAfterPickerCancel(edited, ThemeImagePickPurpose.CreationPhoto))
        assertFalse(shouldAutoExitAfterPickerCancel(initialEmpty.copy(isSaving = true), ThemeImagePickPurpose.CreationPhoto))
        assertFalse(shouldAutoExitAfterPickerCancel(initialEmpty, ThemeImagePickPurpose.GlobalExtractSeed(ThemeMode.DARK)))

        val alreadyPicked = readyState(
            isCreationFlow = true,
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = true,
                extractedSeedColor = 0xFF1565C0.toInt(),
            ),
        )
        assertFalse(shouldAutoExitAfterPickerCancel(alreadyPicked, ThemeImagePickPurpose.CreationPhoto))

        val errored = readyState(
            isCreationFlow = true,
            creationPhoto = ThemeEditorCreationPhotoState(
                hasSelectedPhoto = false,
                photoError = ThemeEditorErrorReason.IMAGE_UNREADABLE,
            ),
        )
        assertFalse(shouldAutoExitAfterPickerCancel(errored, ThemeImagePickPurpose.CreationPhoto))
        assertFalse(
            shouldAutoExitAfterPickerCancel(
                initialEmpty,
                ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
            ),
        )
    }

    @Test
    fun fourStateColorPickerDistinguishesAuthorOriginalFollowGlobalRoleAndCustom() {
        val authorRole = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, MaterialColorRole.PRIMARY_CONTAINER.storageValue)
        val customHex = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF112233")

        // 有作者值且未改动时，选中原版并显示该选项
        val unchangedWithAuthor = resolveInitialColorPickerSelection(
            ThemeColorFieldStatus(
                effective = authorRole,
                author = authorRole,
                overrideKind = ThemeFieldOverrideKind.UNCHANGED,
            ),
        )
        assertTrue(unchangedWithAuthor.showAuthorOriginalOption)
        assertEquals(ThemeColorPickerOptionKind.AUTHOR_ORIGINAL, unchangedWithAuthor.kind)

        // 无作者值且未改动时，默认跟随全局并隐藏原版选项
        val unchangedNoAuthor = resolveInitialColorPickerSelection(
            ThemeColorFieldStatus(
                effective = null,
                author = null,
                overrideKind = ThemeFieldOverrideKind.UNCHANGED,
            ),
        )
        assertFalse(unchangedNoAuthor.showAuthorOriginalOption)
        assertEquals(ThemeColorPickerOptionKind.FOLLOW_GLOBAL, unchangedNoAuthor.kind)

        // 显式覆盖作者色时仍可恢复原版
        val explicitInherit = resolveInitialColorPickerSelection(
            ThemeColorFieldStatus(
                effective = null,
                author = authorRole,
                overrideKind = ThemeFieldOverrideKind.INHERIT_GLOBAL,
            ),
        )
        assertTrue(explicitInherit.showAuthorOriginalOption)
        assertEquals(ThemeColorPickerOptionKind.FOLLOW_GLOBAL, explicitInherit.kind)

        // 自定义角色与自定义色值分别回填
        val customRoleSel = resolveInitialColorPickerSelection(
            ThemeColorFieldStatus(
                effective = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, MaterialColorRole.TERTIARY.storageValue),
                author = authorRole,
                overrideKind = ThemeFieldOverrideKind.CUSTOM,
            ),
        )
        assertEquals(ThemeColorPickerOptionKind.MATERIAL_ROLE, customRoleSel.kind)
        assertEquals(MaterialColorRole.TERTIARY, customRoleSel.role)

        val customHexSel = resolveInitialColorPickerSelection(
            ThemeColorFieldStatus(
                effective = customHex,
                author = null,
                overrideKind = ThemeFieldOverrideKind.CUSTOM,
            ),
        )
        assertEquals(ThemeColorPickerOptionKind.CUSTOM, customHexSel.kind)
        assertEquals("#FF112233", customHexSel.customArgb)

        assertEquals(
            ThemeColorInput.UseAuthorOriginal,
            buildColorPickerConfirmInput(ThemeColorPickerOptionKind.AUTHOR_ORIGINAL, null, null),
        )
        assertEquals(
            ThemeColorInput.FollowGlobal,
            buildColorPickerConfirmInput(ThemeColorPickerOptionKind.FOLLOW_GLOBAL, null, null),
        )
        assertEquals(
            ThemeColorInput.MaterialRole(MaterialColorRole.SECONDARY),
            buildColorPickerConfirmInput(ThemeColorPickerOptionKind.MATERIAL_ROLE, MaterialColorRole.SECONDARY, null),
        )
        assertEquals(
            ThemeColorInput.CustomArgb("#FF445566"),
            buildColorPickerConfirmInput(ThemeColorPickerOptionKind.CUSTOM, null, "#FF445566"),
        )
    }

    @Test
    fun compareChangesEnumeratesAllVisualDiffsIncludingExplicitInheritAndNoImageOverAuthor() {
        val original = ThemeVisuals(
            globalBackground = ThemeBackgrounds(
                light = ThemeBackground.image(ThemeImageReference("ocean_light")),
                dark = ThemeBackground.none(),
            ),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(
                    sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF1565C0"),
                ),
            ),
        )
        val overrides = ThemeOverrides(
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    background = ThemeBackground.none(),
                ),
            ),
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.inherit(),
                ),
                tintFromBackgroundImage = ThemeToggleOverride.ON,
            ),
        )
        val effective = InstalledTheme(
            id = "custom_1",
            displayName = "Ocean",
            original = original,
            overrides = overrides,
        ).effectiveVisuals()

        assertTrue(computeThemeCompareChanges(original, original, ThemeOverrides()).isEmpty())

        val diffs = computeThemeCompareChanges(original, effective, overrides)
        assertEquals(3, diffs.size)
        assertTrue(
            diffs.contains(
                ThemeCompareDiffEntry(
                    section = ThemeEditorSection.LIST,
                    mode = ThemeMode.LIGHT,
                    field = ThemeCompareField.LIST_BACKGROUND,
                    changeKind = ThemeCompareChangeKind.NO_IMAGE,
                ),
            ),
        )
        assertTrue(
            diffs.contains(
                ThemeCompareDiffEntry(
                    section = ThemeEditorSection.DETAIL,
                    mode = ThemeMode.LIGHT,
                    field = ThemeCompareField.DETAIL_SENT_BUBBLE,
                    changeKind = ThemeCompareChangeKind.INHERIT_GLOBAL,
                ),
            ),
        )
        assertTrue(
            diffs.contains(
                ThemeCompareDiffEntry(
                    section = ThemeEditorSection.DETAIL,
                    mode = null,
                    field = ThemeCompareField.DETAIL_TINT_FROM_BG,
                    changeKind = ThemeCompareChangeKind.MODIFIED,
                ),
            ),
        )

        val darkOverrides = ThemeOverrides(
            colorSource = ThemeColorSourceOverrides(
                kind = ThemeColorSourceKind.FIXED_SEED,
                useSameSeed = ThemeToggleOverride.OFF,
                lightSeedColor = 0xFF556677.toInt(),
                darkSeedColor = 0xFF003355.toInt(),
            ),
            list = ConversationListOverrides(
                dark = ConversationListAppearanceOverrides(
                    background = ThemeBackground.none(),
                    rowBackgroundOpacity = 0.72f,
                    senderColor = ThemeColorSelection.custom(ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFAACCEE")),
                ),
            ),
            detail = ConversationDetailOverrides(
                dark = ConversationDetailAppearanceOverrides(
                    background = ThemeBackground.image(ThemeImageReference("dark_sky")),
                    inputBackgroundColor = ThemeColorSelection.custom(ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF002244")),
                ),
            ),
        )
        val darkVisuals = InstalledTheme(
            id = "custom_2", displayName = "Sky", original = original, overrides = darkOverrides,
        ).effectiveVisuals()
        val modified = ThemeCompareChangeKind.MODIFIED
        val expected = setOf(
            ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.COLOR_SOURCE, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, null, ThemeCompareField.COLOR_SHARED, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.LIGHT, ThemeCompareField.LIGHT_SEED, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.GLOBAL, ThemeMode.DARK, ThemeCompareField.DARK_SEED, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.LIST, ThemeMode.DARK, ThemeCompareField.LIST_BACKGROUND, ThemeCompareChangeKind.NO_IMAGE),
            ThemeCompareDiffEntry(ThemeEditorSection.LIST, ThemeMode.DARK, ThemeCompareField.LIST_ROW_OPACITY, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.LIST, ThemeMode.DARK, ThemeCompareField.LIST_SENDER, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, ThemeMode.DARK, ThemeCompareField.DETAIL_BACKGROUND, modified),
            ThemeCompareDiffEntry(ThemeEditorSection.DETAIL, ThemeMode.DARK, ThemeCompareField.DETAIL_INPUT_BACKGROUND, modified),
        )
        val actual = computeThemeCompareChanges(original, darkVisuals, darkOverrides)
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
        assertTrue(computeThemeCompareChanges(darkVisuals, darkVisuals, darkOverrides).isEmpty())
    }

    @Test
    fun backgroundOwnershipSharingAndListOpacityGuardsMatchDesign() {
        val sharedLight = ThemeBackgrounds(
            light = ThemeBackground.image(ThemeImageReference("bg_l")),
            dark = ThemeBackground.image(ThemeImageReference("bg_d")),
            useSameBackgroundImage = true,
            sharedBackgroundImageMode = ThemeMode.LIGHT,
        )
        assertEquals(ThemeMode.LIGHT, effectiveBackgroundSlotMode(sharedLight, ThemeMode.DARK))
        assertTrue(isCurrentModeOwningBackground(sharedLight, ThemeMode.LIGHT))
        assertFalse(isCurrentModeOwningBackground(sharedLight, ThemeMode.DARK))

        val separate = sharedLight.copy(useSameBackgroundImage = false)
        assertEquals(ThemeMode.DARK, effectiveBackgroundSlotMode(separate, ThemeMode.DARK))
        assertTrue(isCurrentModeOwningBackground(separate, ThemeMode.DARK))

        assertTrue(resolveListOpacitySliderEnabled(highTextContrastEnabled = false, isListBackgroundActive = true, isListBackgroundMissing = false))
        assertFalse(resolveListOpacitySliderEnabled(highTextContrastEnabled = true, isListBackgroundActive = true, isListBackgroundMissing = false))
        assertFalse(resolveListOpacitySliderEnabled(highTextContrastEnabled = false, isListBackgroundActive = false, isListBackgroundMissing = false))
        assertFalse(resolveListOpacitySliderEnabled(highTextContrastEnabled = false, isListBackgroundActive = true, isListBackgroundMissing = true))
    }

    @Test
    fun pickTokenRoundTripPreservesPurposeModeScopeAndEpochAcrossRotation() {
        val tokens = listOf(
            ThemeImagePickToken(1L, 2L, null, ThemeImagePickPurpose.CreationPhoto),
            ThemeImagePickToken(3L, 4L, "custom_a", ThemeImagePickPurpose.GlobalExtractSeed(ThemeMode.DARK)),
            ThemeImagePickToken(5L, 6L, "custom_b", ThemeImagePickPurpose.Background(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT)),
        )
        tokens.forEach { token ->
            val restored = deserializePickToken(serializePickToken(token))
            assertEquals(token, restored)
        }
        val literal = listOf<Any?>(5L, 6L, "custom_b", "background", "DETAIL", "LIGHT")
        assertEquals(tokens[0], deserializePickToken(listOf(1L, 2L, null, "creation_photo", null, null)))
        assertEquals(tokens[1], deserializePickToken(listOf(3L, 4L, "custom_a", "global_seed", null, "DARK")))
        assertEquals(tokens[2], deserializePickToken(literal))
        for (length in literal.indices) assertNull(deserializePickToken(literal.take(length)))
        val malformed = listOf(
            literal + "extra",
            listOf(5.5, 6L, "custom_b", "background", "DETAIL", "LIGHT"),
            listOf(5L, -1L, "custom_b", "background", "DETAIL", "LIGHT"),
            listOf(0L, 6L, "custom_b", "background", "DETAIL", "LIGHT"),
            listOf(null, 6L, null, "creation_photo", null, null),
            listOf(5L, null, null, "creation_photo", null, null),
            listOf(5L, 6L, 123, "global_seed", null, "LIGHT"),
            listOf(5L, 6L, " ", "background", "LIST", "DARK"),
            listOf(5L, 6L, null, "unknown", null, null),
            listOf(5L, 6L, null, "creation_photo", "DETAIL", null),
            listOf(5L, 6L, "custom_a", "creation_photo", null, null),
            listOf(5L, 6L, null, "creation_photo", null, "LIGHT"),
            listOf(5L, 6L, null, "global_seed", null, null),
            listOf(5L, 6L, null, "global_seed", "LIST", "LIGHT"),
            listOf(5L, 6L, null, "global_seed", null, "NIGHT"),
            listOf(5L, 6L, null, "background", "INVALID", "LIGHT"),
            listOf(5L, 6L, null, "background", null, "LIGHT"),
            listOf(5L, 6L, null, "background", "DETAIL", null),
            listOf(5L, 6L, null, "background", "LIST", "DAY"),
        )
        malformed.forEach { assertNull("非法令牌 $it", deserializePickToken(it)) }
        assertNull(deserializePickToken(emptyList()))
        assertNull(deserializePickToken(listOf("bad")))
    }

    @Test
    fun statusAndErrorMappingsCoverAllEnumsDistinctly() {
        val statuses = mapOf(
            BackgroundDynamicColorStatus.DISABLED to R.string.settings_customization_bg_colors_off,
            BackgroundDynamicColorStatus.APPLIED to R.string.settings_customization_bg_colors_applied,
            BackgroundDynamicColorStatus.NO_BACKGROUND to R.string.settings_customization_bg_colors_none,
            BackgroundDynamicColorStatus.EXTRACTION_FAILED to R.string.settings_customization_bg_colors_failed,
            BackgroundDynamicColorStatus.LOADING to R.string.settings_customization_bg_colors_loading,
            BackgroundDynamicColorStatus.HIGH_CONTRAST_PAUSED to R.string.theme_customization_bg_colors_high_contrast,
            BackgroundDynamicColorStatus.BACKGROUND_UNAVAILABLE to R.string.theme_customization_bg_colors_unavailable,
        )
        val libraryErrors = mapOf(
            ThemeLibraryErrorReason.SWITCH_FAILED to R.string.theme_error_switch_failed,
            ThemeLibraryErrorReason.LOAD_IO to R.string.theme_library_load_error_io,
            ThemeLibraryErrorReason.LOAD_CORRUPT to R.string.theme_library_load_error_corrupt,
            ThemeLibraryErrorReason.LOAD_UNSUPPORTED_VERSION to R.string.theme_library_load_error_version,
            ThemeLibraryErrorReason.NAME_TOO_LONG to R.string.theme_error_name_too_long,
            ThemeLibraryErrorReason.NAME_INVALID_CHARACTERS to R.string.theme_error_invalid_characters,
            ThemeLibraryErrorReason.NAME_REQUIRED to R.string.theme_error_name_required,
            ThemeLibraryErrorReason.BUILTIN_PROTECTED to R.string.theme_error_builtin_protected,
            ThemeLibraryErrorReason.THEME_NOT_FOUND to R.string.theme_error_theme_not_found,
            ThemeLibraryErrorReason.SAVE_FAILED to R.string.theme_error_save_failed,
        )
        val editorErrors = mapOf(
            ThemeEditorErrorReason.IMAGE_UNREADABLE to R.string.theme_create_photo_unreadable,
            ThemeEditorErrorReason.IMAGE_BACKGROUND_READ_FAILED to R.string.theme_error_background_read_failed,
            ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR to R.string.theme_create_photo_failed,
            ThemeEditorErrorReason.TARGET_MISSING to R.string.theme_deleted_elsewhere_title,
            ThemeEditorErrorReason.SOURCE_THEME_MISSING to R.string.theme_error_source_missing,
            ThemeEditorErrorReason.INVALID_NAME to R.string.theme_error_name_required,
            ThemeEditorErrorReason.INVALID_AUTHOR to R.string.theme_error_author_too_long,
            ThemeEditorErrorReason.INVALID_DESCRIPTION to R.string.theme_error_description_too_long,
            ThemeEditorErrorReason.LIBRARY_LOAD_FAILED to R.string.theme_library_load_error_title,
            ThemeEditorErrorReason.SAVE_FAILED to R.string.theme_error_save_failed,
            ThemeEditorErrorReason.SAVE_CONFLICT to R.string.theme_conflict_title,
        )
        val validationErrors = mapOf(
            ThemeTextValidationError.CONTROL_CHARACTERS to R.string.theme_error_invalid_characters,
            ThemeTextValidationError.REQUIRED to R.string.theme_error_name_required,
            ThemeTextValidationError.TOO_LONG to R.string.theme_error_name_too_long,
        )
        assertEquals(statuses, BackgroundDynamicColorStatus.entries.associateWith(::dynamicColorStatusMessageRes))
        assertEquals(statuses.size, statuses.values.toSet().size)
        assertEquals(libraryErrors, ThemeLibraryErrorReason.entries.associateWith(::libraryErrorMessageRes))
        assertEquals(editorErrors, ThemeEditorErrorReason.entries.associateWith(::editorErrorMessageRes))
        assertEquals(validationErrors, ThemeTextValidationError.entries.associateWith(::textValidationErrorMessageRes))
    }

    private fun readyState(
        isCreationFlow: Boolean,
        creationPhoto: ThemeEditorCreationPhotoState? = null,
    ): ThemeEditorUiState.Ready = ThemeEditorUiState.Ready(
        isCreationFlow = isCreationFlow,
        requiresCreationNaming = isCreationFlow,
        targetThemeId = null,
        targetDisplayName = "",
        isTargetActive = false,
        isTargetMissing = false,
        section = ThemeEditorSection.GLOBAL,
        previewPage = ThemePreviewPage.CONVERSATIONS,
        previewMode = ThemeMode.LIGHT,
        highTextContrastEnabled = false,
        previewVisuals = ThemeVisuals(),
        originalVisuals = ThemeVisuals(),
        draftOverrides = ThemeOverrides(),
        readingPreferences = ReadingPreferences(),
        previewAssets = emptyMap(),
        isListBackgroundActiveForPreviewMode = false,
        hasVisualChanges = false,
        hasReadingChanges = false,
        hasUnsavedChanges = false,
        unsavedChangeCount = 0,
        isSaving = false,
        showUnsavedExitPrompt = false,
        metadata = ThemeEditorMetadataState(),
        creationPhoto = creationPhoto,
        conflict = null,
        lastError = null,
        comparingOriginal = null,
    )
}
