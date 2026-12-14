package vip.mystery0.pixel.text.domain.theme

import java.util.Locale

/** 主题预览三页签，对应列表、详情与验证码合成预览。 */
enum class ThemePreviewPage {
    CONVERSATIONS,
    DETAIL,
    VERIFICATION_CODE,
}

/** 主题编辑器四大分区：色彩背景、形状排版、会话列表、会话详情。 */
enum class ThemeEditorSection {
    GLOBAL,
    SHAPES_TYPOGRAPHY,
    LIST,
    DETAIL,
}

/** 会话列表可单独覆盖的颜色字段。 */
enum class ThemeListColorField {
    ROW_BACKGROUND,
    SENDER,
    SUMMARY,
    TIMESTAMP,
    UNREAD_INDICATOR,
    SELECTED_ROW_BACKGROUND,
}

/** 会话详情可单独覆盖的颜色字段。 */
enum class ThemeDetailColorField {
    RECEIVED_TEXT,
    SENT_TEXT,
    RECEIVED_BUBBLE,
    SENT_BUBBLE,
    RECEIVED_BUBBLE_BORDER,
    SENT_BUBBLE_BORDER,
    LINK,
    META_TEXT,
    INPUT_BACKGROUND,
    SEND_BUTTON,
}

/** 跨主题阅读偏好字段，参与保存时三方合并与冲突识别。 */
enum class ReadingPreferencesField {
    SHOW_SIM_INFO,
    INPUT_PLACEHOLDER,
    TEXT_SCALE,
}

/** 保存冲突字段统一标识：视觉覆盖字段或跨主题阅读偏好字段。 */
sealed interface ThemeSaveConflictField {
    data class Visual(val field: ThemeOverrideField) : ThemeSaveConflictField
    data class Reading(val field: ReadingPreferencesField) : ThemeSaveConflictField
}

/** 选色器四态输入：使用作者原版、显式跟随全局、Material 角色、自定义 ARGB。 */
sealed interface ThemeColorInput {
    data object UseAuthorOriginal : ThemeColorInput
    data object FollowGlobal : ThemeColorInput
    data class MaterialRole(
        val role: vip.mystery0.pixel.text.domain.theme.MaterialColorRole,
    ) : ThemeColorInput

    data class CustomArgb(val argb: String) : ThemeColorInput

    companion object {
        fun fromArgb(argb: Int): CustomArgb =
            CustomArgb(formatArgbHex(argb))
    }
}

/** 字段级颜色覆盖展示状态。 */
enum class ThemeFieldOverrideKind {
    UNCHANGED,
    CUSTOM,
    INHERIT_GLOBAL,
}

/** 字段级背景覆盖展示状态。 */
enum class ThemeBackgroundOverrideKind {
    UNCHANGED,
    INHERIT_GLOBAL,
    NONE,
    IMAGE,
    GRADIENT,
}

enum class ThemeTextValidationError {
    REQUIRED,
    TOO_LONG,
    CONTROL_CHARACTERS,
}

data class ThemeMetadataValidationResult(
    val normalizedName: String?,
    val nameError: ThemeTextValidationError?,
    val normalizedAuthor: String?,
    val authorError: ThemeTextValidationError?,
    val normalizedDescription: String?,
    val descriptionError: ThemeTextValidationError?,
) {
    val isValid: Boolean
        get() = nameError == null && authorError == null && descriptionError == null
}

data class ThemeDisplayNameValidationResult(
    val normalizedName: String?,
    val error: ThemeTextValidationError?,
) {
    val isValid: Boolean get() = normalizedName != null && error == null
}

data class ReadingPreferencesMergeResult(
    val preferences: ReadingPreferences,
    val conflicts: Set<ReadingPreferencesField>,
)

fun validateThemeDisplayName(raw: String): ThemeDisplayNameValidationResult {
    val trimmed = raw.trim()
    if (trimmed.any { it.isISOControl() }) {
        return ThemeDisplayNameValidationResult(null, ThemeTextValidationError.CONTROL_CHARACTERS)
    }
    if (trimmed.isEmpty()) {
        return ThemeDisplayNameValidationResult(null, ThemeTextValidationError.REQUIRED)
    }
    if (trimmed.unicodeCodePointCount() > MAX_THEME_DISPLAY_NAME_LENGTH) {
        return ThemeDisplayNameValidationResult(null, ThemeTextValidationError.TOO_LONG)
    }
    return ThemeDisplayNameValidationResult(trimmed, null)
}

fun validateThemeMetadata(
    name: String,
    author: String,
    description: String,
): ThemeMetadataValidationResult {
    val nameValidation = validateThemeDisplayName(name)
    val authorTrimmed = author.trim()
    val authorError = when {
        authorTrimmed.any { it.isISOControl() } -> ThemeTextValidationError.CONTROL_CHARACTERS
        authorTrimmed.unicodeCodePointCount() > MAX_THEME_AUTHOR_LENGTH -> ThemeTextValidationError.TOO_LONG
        else -> null
    }
    val descriptionTrimmed = description.trim()
    val descriptionError = when {
        descriptionTrimmed.any { it.isISOControl() } -> ThemeTextValidationError.CONTROL_CHARACTERS
        descriptionTrimmed.unicodeCodePointCount() > MAX_THEME_DESCRIPTION_LENGTH -> ThemeTextValidationError.TOO_LONG
        else -> null
    }
    return ThemeMetadataValidationResult(
        normalizedName = nameValidation.normalizedName,
        nameError = nameValidation.error,
        normalizedAuthor = if (authorError == null) authorTrimmed.ifEmpty { null } else null,
        authorError = authorError,
        normalizedDescription = if (descriptionError == null) descriptionTrimmed.ifEmpty { null } else null,
        descriptionError = descriptionError,
    )
}

/**
 * 若 [candidate] 与已有显示名重复，返回带递增序号且不超过 64 码点的建议名称；否则返回 null。
 */
fun suggestDuplicateThemeName(
    candidate: String,
    existingDisplayNames: Collection<String>,
): String? {
    val trimmed = candidate.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) {
        return null
    }
    val existing = existingDisplayNames.mapTo(HashSet(existingDisplayNames.size)) { it.trim() }
    if (trimmed !in existing) {
        return null
    }
    var index = 2
    while (true) {
        val suffix = " ($index)"
        val maxPrefix = (MAX_THEME_DISPLAY_NAME_LENGTH - suffix.unicodeCodePointCount()).coerceAtLeast(0)
        val prefix = trimmed.takeUnicodeCodePoints(maxPrefix).trimEnd()
        val suggestion = if (prefix.isEmpty()) suffix.trimStart() else "$prefix$suffix"
        if (suggestion !in existing) {
            return suggestion
        }
        index++
    }
}

/**
 * 个人阅读偏好三方合并：未改动字段保留并发捏合缩放或其他页面更新，同字段冲突时保留最新值并报告冲突。
 */
fun mergeReadingPreferences(
    base: ReadingPreferences,
    latest: ReadingPreferences,
    draft: ReadingPreferences,
): ReadingPreferencesMergeResult {
    val normBase = base.normalized()
    val normLatest = latest.normalized()
    val normDraft = draft.normalized()
    val conflicts = linkedSetOf<ReadingPreferencesField>()

    fun <T> mergeField(
        field: ReadingPreferencesField,
        baseValue: T,
        latestValue: T,
        draftValue: T,
    ): T = when {
        draftValue == baseValue -> latestValue
        latestValue == baseValue -> draftValue
        draftValue == latestValue -> draftValue
        else -> {
            conflicts += field
            latestValue
        }
    }

    val merged = ReadingPreferences(
        showSimInfo = mergeField(
            ReadingPreferencesField.SHOW_SIM_INFO,
            normBase.showSimInfo,
            normLatest.showSimInfo,
            normDraft.showSimInfo,
        ),
        inputPlaceholder = mergeField(
            ReadingPreferencesField.INPUT_PLACEHOLDER,
            normBase.inputPlaceholder,
            normLatest.inputPlaceholder,
            normDraft.inputPlaceholder,
        ),
        textScale = mergeField(
            ReadingPreferencesField.TEXT_SCALE,
            normBase.textScale,
            normLatest.textScale,
            normDraft.textScale,
        ),
    ).normalized()
    return ReadingPreferencesMergeResult(
        preferences = merged,
        conflicts = conflicts,
    )
}

internal fun String.unicodeCodePointCount(): Int {
    var count = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        val charCount = Character.charCount(codePoint)
        if (codePoint !in 0xD800..0xDFFF) {
            count++
        }
        index += charCount
    }
    return count
}

internal fun formatArgbHex(argb: Int): String {
    val unsigned = argb.toLong() and 0xFFFFFFFFL
    return "#%08X".format(Locale.US, unsigned)
}

internal fun normalizeArgbString(raw: String): String? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("#")) {
        return null
    }
    val hex = trimmed.substring(1)
    val full = when (hex.length) {
        6 -> "FF$hex"
        8 -> hex
        else -> return null
    }
    if (full.any { !(it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F') }) {
        return null
    }
    return "#${full.uppercase(Locale.US)}"
}

internal fun ThemeVisuals.withSeedVisual(seedColor: Int): ThemeVisuals = copy(
    colorSource = ThemeColorSource(
        kind = ThemeColorSourceKind.FIXED_SEED,
        paletteVersion = 1,
        useSameSeed = true,
        lightSeedColor = seedColor,
        darkSeedColor = null,
    ),
)

internal fun ThemeVisuals.replacingBackgroundAssets(
    mapping: Map<ThemeImageReference, ThemeImageReference>,
): ThemeVisuals {
    if (mapping.isEmpty()) return this
    return copy(
        globalBackground = globalBackground.replacingAssets(mapping),
        list = list.copy(backgrounds = list.backgrounds.replacingAssets(mapping)),
        detail = detail.copy(backgrounds = detail.backgrounds.replacingAssets(mapping)),
    )
}

internal fun ThemeOverrides.replacingBackgroundAssets(
    mapping: Map<ThemeImageReference, ThemeImageReference>,
): ThemeOverrides {
    if (mapping.isEmpty()) return this
    return copy(
        globalBackground = globalBackground.copy(
            light = globalBackground.light?.replacingAsset(mapping),
            dark = globalBackground.dark?.replacingAsset(mapping),
        ),
        list = list.copy(
            light = list.light.copy(background = list.light.background?.replacingAsset(mapping)),
            dark = list.dark.copy(background = list.dark.background?.replacingAsset(mapping)),
        ),
        detail = detail.copy(
            light = detail.light.copy(background = detail.light.background?.replacingAsset(mapping)),
            dark = detail.dark.copy(background = detail.dark.background?.replacingAsset(mapping)),
        ),
    )
}

internal fun ThemeVisuals.allSlotImageReferences(): Set<ThemeImageReference> = buildSet {
    globalBackground.light.image?.takeIf { globalBackground.light.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
    globalBackground.dark.image?.takeIf { globalBackground.dark.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
    list.backgrounds.light.image?.takeIf { list.backgrounds.light.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
    list.backgrounds.dark.image?.takeIf { list.backgrounds.dark.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
    detail.backgrounds.light.image?.takeIf { detail.backgrounds.light.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
    detail.backgrounds.dark.image?.takeIf { detail.backgrounds.dark.kind == ThemeBackgroundKind.IMAGE }?.let(::add)
}

internal fun ThemeOverrides.allSlotImageReferences(): Set<ThemeImageReference> = buildSet {
    globalBackground.light?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
    globalBackground.dark?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
    list.light.background?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
    list.dark.background?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
    detail.light.background?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
    detail.dark.background?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }?.image?.let(::add)
}

private fun ThemeBackgrounds.replacingAssets(
    mapping: Map<ThemeImageReference, ThemeImageReference>,
): ThemeBackgrounds = copy(
    light = light.replacingAsset(mapping),
    dark = dark.replacingAsset(mapping),
)

private fun ThemeBackground.replacingAsset(
    mapping: Map<ThemeImageReference, ThemeImageReference>,
): ThemeBackground {
    if (kind != ThemeBackgroundKind.IMAGE) return this
    val ref = image ?: return this
    val mapped = mapping[ref] ?: return this
    return ThemeBackground.image(mapped)
}

internal fun countOverrideChanges(
    base: ThemeOverrides,
    draft: ThemeOverrides,
): Int {
    var count = 0
    if (base.colorSource.kind != draft.colorSource.kind) count++
    if (base.colorSource.paletteStyle != draft.colorSource.paletteStyle) count++
    if (base.colorSource.contrastLevel != draft.colorSource.contrastLevel) count++
    if (base.colorSource.amoledDark != draft.colorSource.amoledDark) count++
    if (base.colorSource.useSameSeed != draft.colorSource.useSameSeed) count++
    if (base.colorSource.lightSeedColor != draft.colorSource.lightSeedColor) count++
    if (base.colorSource.darkSeedColor != draft.colorSource.darkSeedColor) count++
    if (base.shapes.bubbleCornerDp != draft.shapes.bubbleCornerDp) count++
    if (base.shapes.bubbleTailStyle != draft.shapes.bubbleTailStyle) count++
    if (base.shapes.bubbleTailCornerDp != draft.shapes.bubbleTailCornerDp) count++
    if (base.shapes.cardCornerDp != draft.shapes.cardCornerDp) count++
    if (base.shapes.inputCornerDp != draft.shapes.inputCornerDp) count++
    if (base.shapes.containerCornerDp != draft.shapes.containerCornerDp) count++
    if (base.shapes.buttonCornerDp != draft.shapes.buttonCornerDp) count++
    if (base.shapes.avatarShape != draft.shapes.avatarShape) count++
    if (base.typography.fontScale != draft.typography.fontScale) count++
    if (base.typography.lineHeightMultiplier != draft.typography.lineHeightMultiplier) count++
    if (base.chrome.fabShape != draft.chrome.fabShape) count++
    if (base.chrome.fabColorRole != draft.chrome.fabColorRole) count++
    if (base.chrome.surfaceBlend != draft.chrome.surfaceBlend) count++
    if (base.globalBackground.light != draft.globalBackground.light) count++
    if (base.globalBackground.dark != draft.globalBackground.dark) count++
    if (base.globalBackground.sharing != draft.globalBackground.sharing) count++
    count += countListChanges(base.list.light, draft.list.light)
    count += countListChanges(base.list.dark, draft.list.dark)
    if (base.list.backgroundSharing != draft.list.backgroundSharing) count++
    if (base.list.layoutStyle != draft.list.layoutStyle) count++
    if (base.list.cardCornerDp != draft.list.cardCornerDp) count++
    if (base.list.density != draft.list.density) count++
    if (base.list.dividerStyle != draft.list.dividerStyle) count++
    count += countDetailChanges(base.detail.light, draft.detail.light)
    count += countDetailChanges(base.detail.dark, draft.detail.dark)
    if (base.detail.backgroundSharing != draft.detail.backgroundSharing) count++
    if (base.detail.tintFromBackgroundImage != draft.detail.tintFromBackgroundImage) count++
    if (base.detail.bubbleStyle != draft.detail.bubbleStyle) count++
    if (base.detail.bubbleOpacity != draft.detail.bubbleOpacity) count++
    if (base.detail.bubbleDensity != draft.detail.bubbleDensity) count++
    if (base.detail.inputBorderEnabled != draft.detail.inputBorderEnabled) count++
    if (base.detail.inputBackgroundOpacity != draft.detail.inputBackgroundOpacity) count++
    if (base.detail.metaStyle != draft.detail.metaStyle) count++
    if (base.detail.metaBackdropOpacity != draft.detail.metaBackdropOpacity) count++
    if (base.detail.smartCardStyle != draft.detail.smartCardStyle) count++
    if (base.detail.smartCardOpacity != draft.detail.smartCardOpacity) count++
    if (base.detail.inputPlaceholder != draft.detail.inputPlaceholder) count++
    return count
}

internal fun countVisualChanges(
    base: ThemeVisuals,
    draft: ThemeVisuals,
): Int {
    var count = 0
    if (base.colorSource.kind != draft.colorSource.kind) count++
    if (base.colorSource.paletteStyle != draft.colorSource.paletteStyle) count++
    if (base.colorSource.contrastLevel != draft.colorSource.contrastLevel) count++
    if (base.colorSource.amoledDark != draft.colorSource.amoledDark) count++
    if (base.colorSource.useSameSeed != draft.colorSource.useSameSeed) count++
    if (base.colorSource.lightSeedColor != draft.colorSource.lightSeedColor) count++
    if (base.colorSource.darkSeedColor != draft.colorSource.darkSeedColor) count++
    if (base.shapes.bubbleCornerDp != draft.shapes.bubbleCornerDp) count++
    if (base.shapes.bubbleTailStyle != draft.shapes.bubbleTailStyle) count++
    if (base.shapes.bubbleTailCornerDp != draft.shapes.bubbleTailCornerDp) count++
    if (base.shapes.cardCornerDp != draft.shapes.cardCornerDp) count++
    if (base.shapes.inputCornerDp != draft.shapes.inputCornerDp) count++
    if (base.shapes.containerCornerDp != draft.shapes.containerCornerDp) count++
    if (base.shapes.buttonCornerDp != draft.shapes.buttonCornerDp) count++
    if (base.shapes.avatarShape != draft.shapes.avatarShape) count++
    if (base.typography.fontScale != draft.typography.fontScale) count++
    if (base.typography.lineHeightMultiplier != draft.typography.lineHeightMultiplier) count++
    if (base.chrome.fabShape != draft.chrome.fabShape) count++
    if (base.chrome.fabColorRole != draft.chrome.fabColorRole) count++
    if (base.chrome.surfaceBlend != draft.chrome.surfaceBlend) count++
    if (base.globalBackground.light != draft.globalBackground.light) count++
    if (base.globalBackground.dark != draft.globalBackground.dark) count++
    if (base.globalBackground.useSameBackgroundImage != draft.globalBackground.useSameBackgroundImage ||
        base.globalBackground.sharedBackgroundImageMode != draft.globalBackground.sharedBackgroundImageMode
    ) count++
    if (base.list.light != draft.list.light) {
        if (base.list.light.rowBackgroundColor != draft.list.light.rowBackgroundColor) count++
        if (base.list.light.rowBackgroundOpacity != draft.list.light.rowBackgroundOpacity) count++
        if (base.list.light.senderColor != draft.list.light.senderColor) count++
        if (base.list.light.summaryColor != draft.list.light.summaryColor) count++
        if (base.list.light.timestampColor != draft.list.light.timestampColor) count++
        if (base.list.light.unreadIndicatorColor != draft.list.light.unreadIndicatorColor) count++
        if (base.list.light.selectedRowBackgroundColor != draft.list.light.selectedRowBackgroundColor) count++
    }
    if (base.list.dark != draft.list.dark) {
        if (base.list.dark.rowBackgroundColor != draft.list.dark.rowBackgroundColor) count++
        if (base.list.dark.rowBackgroundOpacity != draft.list.dark.rowBackgroundOpacity) count++
        if (base.list.dark.senderColor != draft.list.dark.senderColor) count++
        if (base.list.dark.summaryColor != draft.list.dark.summaryColor) count++
        if (base.list.dark.timestampColor != draft.list.dark.timestampColor) count++
        if (base.list.dark.unreadIndicatorColor != draft.list.dark.unreadIndicatorColor) count++
        if (base.list.dark.selectedRowBackgroundColor != draft.list.dark.selectedRowBackgroundColor) count++
    }
    if (base.list.backgrounds.light != draft.list.backgrounds.light) count++
    if (base.list.backgrounds.dark != draft.list.backgrounds.dark) count++
    if (base.list.backgrounds.useSameBackgroundImage != draft.list.backgrounds.useSameBackgroundImage ||
        base.list.backgrounds.sharedBackgroundImageMode != draft.list.backgrounds.sharedBackgroundImageMode
    ) count++
    if (base.list.layoutStyle != draft.list.layoutStyle) count++
    if (base.list.cardCornerDp != draft.list.cardCornerDp) count++
    if (base.list.density != draft.list.density) count++
    if (base.list.dividerStyle != draft.list.dividerStyle) count++
    if (base.detail.light != draft.detail.light) {
        if (base.detail.light.receivedTextColor != draft.detail.light.receivedTextColor) count++
        if (base.detail.light.sentTextColor != draft.detail.light.sentTextColor) count++
        if (base.detail.light.receivedBubbleColor != draft.detail.light.receivedBubbleColor) count++
        if (base.detail.light.sentBubbleColor != draft.detail.light.sentBubbleColor) count++
        if (base.detail.light.receivedBubbleBorderColor != draft.detail.light.receivedBubbleBorderColor) count++
        if (base.detail.light.sentBubbleBorderColor != draft.detail.light.sentBubbleBorderColor) count++
        if (base.detail.light.linkColor != draft.detail.light.linkColor) count++
        if (base.detail.light.metaTextColor != draft.detail.light.metaTextColor) count++
        if (base.detail.light.inputBackgroundColor != draft.detail.light.inputBackgroundColor) count++
        if (base.detail.light.sendButtonColor != draft.detail.light.sendButtonColor) count++
    }
    if (base.detail.dark != draft.detail.dark) {
        if (base.detail.dark.receivedTextColor != draft.detail.dark.receivedTextColor) count++
        if (base.detail.dark.sentTextColor != draft.detail.dark.sentTextColor) count++
        if (base.detail.dark.receivedBubbleColor != draft.detail.dark.receivedBubbleColor) count++
        if (base.detail.dark.sentBubbleColor != draft.detail.dark.sentBubbleColor) count++
        if (base.detail.dark.receivedBubbleBorderColor != draft.detail.dark.receivedBubbleBorderColor) count++
        if (base.detail.dark.sentBubbleBorderColor != draft.detail.dark.sentBubbleBorderColor) count++
        if (base.detail.dark.linkColor != draft.detail.dark.linkColor) count++
        if (base.detail.dark.metaTextColor != draft.detail.dark.metaTextColor) count++
        if (base.detail.dark.inputBackgroundColor != draft.detail.dark.inputBackgroundColor) count++
        if (base.detail.dark.sendButtonColor != draft.detail.dark.sendButtonColor) count++
    }
    if (base.detail.backgrounds.light != draft.detail.backgrounds.light) count++
    if (base.detail.backgrounds.dark != draft.detail.backgrounds.dark) count++
    if (base.detail.backgrounds.useSameBackgroundImage != draft.detail.backgrounds.useSameBackgroundImage ||
        base.detail.backgrounds.sharedBackgroundImageMode != draft.detail.backgrounds.sharedBackgroundImageMode
    ) count++
    if (base.detail.tintFromBackgroundImage != draft.detail.tintFromBackgroundImage) count++
    if (base.detail.bubbleStyle != draft.detail.bubbleStyle) count++
    if (base.detail.bubbleOpacity != draft.detail.bubbleOpacity) count++
    if (base.detail.bubbleDensity != draft.detail.bubbleDensity) count++
    if (base.detail.inputBorderEnabled != draft.detail.inputBorderEnabled) count++
    if (base.detail.inputBackgroundOpacity != draft.detail.inputBackgroundOpacity) count++
    if (base.detail.metaStyle != draft.detail.metaStyle) count++
    if (base.detail.metaBackdropOpacity != draft.detail.metaBackdropOpacity) count++
    if (base.detail.smartCardStyle != draft.detail.smartCardStyle) count++
    if (base.detail.smartCardOpacity != draft.detail.smartCardOpacity) count++
    if (base.detail.inputPlaceholder != draft.detail.inputPlaceholder) count++
    return count
}

internal fun countReadingChanges(
    base: ReadingPreferences,
    draft: ReadingPreferences,
): Int {
    var count = 0
    if (base.showSimInfo != draft.showSimInfo) count++
    if (base.inputPlaceholder != draft.inputPlaceholder) count++
    if (base.textScale != draft.textScale) count++
    return count
}

private fun countListChanges(
    base: ConversationListAppearanceOverrides,
    draft: ConversationListAppearanceOverrides,
): Int {
    var count = 0
    if (base.rowBackgroundColor != draft.rowBackgroundColor) count++
    if (base.rowBackgroundOpacity != draft.rowBackgroundOpacity) count++
    if (base.senderColor != draft.senderColor) count++
    if (base.summaryColor != draft.summaryColor) count++
    if (base.timestampColor != draft.timestampColor) count++
    if (base.unreadIndicatorColor != draft.unreadIndicatorColor) count++
    if (base.selectedRowBackgroundColor != draft.selectedRowBackgroundColor) count++
    if (base.background != draft.background) count++
    return count
}

private fun countDetailChanges(
    base: ConversationDetailAppearanceOverrides,
    draft: ConversationDetailAppearanceOverrides,
): Int {
    var count = 0
    if (base.receivedTextColor != draft.receivedTextColor) count++
    if (base.sentTextColor != draft.sentTextColor) count++
    if (base.receivedBubbleColor != draft.receivedBubbleColor) count++
    if (base.sentBubbleColor != draft.sentBubbleColor) count++
    if (base.receivedBubbleBorderColor != draft.receivedBubbleBorderColor) count++
    if (base.sentBubbleBorderColor != draft.sentBubbleBorderColor) count++
    if (base.linkColor != draft.linkColor) count++
    if (base.metaTextColor != draft.metaTextColor) count++
    if (base.inputBackgroundColor != draft.inputBackgroundColor) count++
    if (base.sendButtonColor != draft.sendButtonColor) count++
    if (base.background != draft.background) count++
    return count
}
