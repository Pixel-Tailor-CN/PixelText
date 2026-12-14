package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonClass

/** 字段级颜色选择；null 表示未修改，INHERIT 表示显式跟随页面，CUSTOM 使用具体色值。 */
@JsonClass(generateAdapter = true)
data class ThemeColorSelection(
    val kind: ThemeColorSelectionKind = ThemeColorSelectionKind.INHERIT,
    val reference: ThemeColorReference? = null,
) {
    companion object {
        fun inherit(): ThemeColorSelection = ThemeColorSelection()

        fun custom(reference: ThemeColorReference): ThemeColorSelection =
            ThemeColorSelection(
                kind = ThemeColorSelectionKind.CUSTOM,
                reference = reference,
            )
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeColorSelectionKind { INHERIT, CUSTOM }

/** 可清空开关的字段级覆盖：未修改、显式开启、显式关闭。 */
@JsonClass(generateAdapter = false)
enum class ThemeToggleOverride { UNSET, ON, OFF }

/** 可清空文本的字段级覆盖（如主题可选输入框提示语）。 */
@JsonClass(generateAdapter = true)
data class ThemeTextOverride(
    val kind: ThemeTextOverrideKind = ThemeTextOverrideKind.CLEAR,
    val value: String? = null,
) {
    companion object {
        fun clear(): ThemeTextOverride = ThemeTextOverride(ThemeTextOverrideKind.CLEAR, null)
        fun custom(value: String): ThemeTextOverride = ThemeTextOverride(ThemeTextOverrideKind.VALUE, value)
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeTextOverrideKind { CLEAR, VALUE }

/** 日夜共图开关与来源模式必须成组修改，避免开启共图后来源回退。 */
@JsonClass(generateAdapter = true)
data class ThemeBackgroundSharingOverride(
    val useSameBackgroundImage: Boolean,
    val sharedBackgroundImageMode: ThemeMode,
)

/** 全局配色来源的个人修改；种子按模式独立保存，共用偏好、配色风格与纯黑暗黑单独覆盖。 */
@JsonClass(generateAdapter = true)
data class ThemeColorSourceOverrides(
    val kind: ThemeColorSourceKind? = null,
    val paletteStyle: ThemePaletteStyle? = null,
    val contrastLevel: ThemeContrastLevel? = null,
    val amoledDark: ThemeToggleOverride = ThemeToggleOverride.UNSET,
    val useSameSeed: ThemeToggleOverride = ThemeToggleOverride.UNSET,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
) {
    fun isEmpty(): Boolean =
        kind == null &&
            paletteStyle == null &&
            contrastLevel == null &&
            amoledDark == ThemeToggleOverride.UNSET &&
            useSameSeed == ThemeToggleOverride.UNSET &&
            lightSeedColor == null &&
            darkSeedColor == null
}

/** 形状与圆角系统的个人修改。 */
@JsonClass(generateAdapter = true)
data class ThemeShapesOverrides(
    val bubbleCornerDp: Float? = null,
    val bubbleTailStyle: ThemeBubbleTailStyle? = null,
    val bubbleTailCornerDp: Float? = null,
    val cardCornerDp: Float? = null,
    val inputCornerDp: Float? = null,
    val containerCornerDp: Float? = null,
    val buttonCornerDp: Float? = null,
    val avatarShape: ThemeAvatarShape? = null,
) {
    fun isEmpty(): Boolean =
        bubbleCornerDp == null &&
            bubbleTailStyle == null &&
            bubbleTailCornerDp == null &&
            cardCornerDp == null &&
            inputCornerDp == null &&
            containerCornerDp == null &&
            buttonCornerDp == null &&
            avatarShape == null
}

/** 主题字体字号与行距的个人修改。 */
@JsonClass(generateAdapter = true)
data class ThemeTypographyOverrides(
    val fontScale: Float? = null,
    val lineHeightMultiplier: Float? = null,
) {
    fun isEmpty(): Boolean =
        fontScale == null &&
            lineHeightMultiplier == null
}

/** 壳层与 FAB 的个人修改。 */
@JsonClass(generateAdapter = true)
data class ThemeChromeOverrides(
    val fabShape: ThemeFabShape? = null,
    val fabColorRole: ThemeFabColorRole? = null,
    val surfaceBlend: ThemeSurfaceBlend? = null,
) {
    fun isEmpty(): Boolean =
        fabShape == null &&
            fabColorRole == null &&
            surfaceBlend == null
}

@JsonClass(generateAdapter = true)
data class ThemeBackgroundOverrides(
    val light: ThemeBackground? = null,
    val dark: ThemeBackground? = null,
    val sharing: ThemeBackgroundSharingOverride? = null,
) {
    fun isEmpty(): Boolean =
        light == null && dark == null && sharing == null
}

/** 列表单套模式的样式改动，null 表示沿用原版。 */
@JsonClass(generateAdapter = true)
data class ConversationListAppearanceOverrides(
    val rowBackgroundColor: ThemeColorSelection? = null,
    val rowBackgroundOpacity: Float? = null,
    val senderColor: ThemeColorSelection? = null,
    val summaryColor: ThemeColorSelection? = null,
    val timestampColor: ThemeColorSelection? = null,
    val unreadIndicatorColor: ThemeColorSelection? = null,
    val selectedRowBackgroundColor: ThemeColorSelection? = null,
    val background: ThemeBackground? = null,
) {
    fun isEmpty(): Boolean =
        rowBackgroundColor == null &&
            rowBackgroundOpacity == null &&
            senderColor == null &&
            summaryColor == null &&
            timestampColor == null &&
            unreadIndicatorColor == null &&
            selectedRowBackgroundColor == null &&
            background == null
}

@JsonClass(generateAdapter = true)
data class ConversationListOverrides(
    val light: ConversationListAppearanceOverrides = ConversationListAppearanceOverrides(),
    val dark: ConversationListAppearanceOverrides = ConversationListAppearanceOverrides(),
    val backgroundSharing: ThemeBackgroundSharingOverride? = null,
    val layoutStyle: ThemeListLayoutStyle? = null,
    val cardCornerDp: Float? = null,
    val density: ThemeDensity? = null,
    val dividerStyle: ThemeListDividerStyle? = null,
) {
    fun isEmpty(): Boolean =
        light.isEmpty() &&
            dark.isEmpty() &&
            backgroundSharing == null &&
            layoutStyle == null &&
            cardCornerDp == null &&
            density == null &&
            dividerStyle == null
}

/** 详情单套模式的颜色与背景改动，null 表示沿用原版。 */
@JsonClass(generateAdapter = true)
data class ConversationDetailAppearanceOverrides(
    val receivedTextColor: ThemeColorSelection? = null,
    val sentTextColor: ThemeColorSelection? = null,
    val receivedBubbleColor: ThemeColorSelection? = null,
    val sentBubbleColor: ThemeColorSelection? = null,
    val receivedBubbleBorderColor: ThemeColorSelection? = null,
    val sentBubbleBorderColor: ThemeColorSelection? = null,
    val linkColor: ThemeColorSelection? = null,
    val metaTextColor: ThemeColorSelection? = null,
    val inputBackgroundColor: ThemeColorSelection? = null,
    val sendButtonColor: ThemeColorSelection? = null,
    val background: ThemeBackground? = null,
) {
    fun isEmpty(): Boolean =
        receivedTextColor == null &&
            sentTextColor == null &&
            receivedBubbleColor == null &&
            sentBubbleColor == null &&
            receivedBubbleBorderColor == null &&
            sentBubbleBorderColor == null &&
            linkColor == null &&
            metaTextColor == null &&
            inputBackgroundColor == null &&
            sendButtonColor == null &&
            background == null
}

@JsonClass(generateAdapter = true)
data class ConversationDetailOverrides(
    val light: ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(),
    val dark: ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(),
    val backgroundSharing: ThemeBackgroundSharingOverride? = null,
    val tintFromBackgroundImage: ThemeToggleOverride = ThemeToggleOverride.UNSET,
    val bubbleStyle: ThemeBubbleStyle? = null,
    val bubbleOpacity: Float? = null,
    val bubbleDensity: ThemeDensity? = null,
    val inputBorderEnabled: ThemeToggleOverride = ThemeToggleOverride.UNSET,
    val inputBackgroundOpacity: Float? = null,
    val metaStyle: ThemeMetaStyle? = null,
    val metaBackdropOpacity: Float? = null,
    val smartCardStyle: ThemeSmartCardStyle? = null,
    val smartCardOpacity: Float? = null,
    val inputPlaceholder: ThemeTextOverride? = null,
) {
    fun isEmpty(): Boolean =
        light.isEmpty() &&
            dark.isEmpty() &&
            backgroundSharing == null &&
            tintFromBackgroundImage == ThemeToggleOverride.UNSET &&
            bubbleStyle == null &&
            bubbleOpacity == null &&
            bubbleDensity == null &&
            inputBorderEnabled == ThemeToggleOverride.UNSET &&
            inputBackgroundOpacity == null &&
            metaStyle == null &&
            metaBackdropOpacity == null &&
            smartCardStyle == null &&
            smartCardOpacity == null &&
            inputPlaceholder == null
}

/** 个人视觉改动；整体为空时视为未自定义，不显示恢复入口。 */
@JsonClass(generateAdapter = true)
data class ThemeOverrides(
    val colorSource: ThemeColorSourceOverrides = ThemeColorSourceOverrides(),
    val shapes: ThemeShapesOverrides = ThemeShapesOverrides(),
    val typography: ThemeTypographyOverrides = ThemeTypographyOverrides(),
    val chrome: ThemeChromeOverrides = ThemeChromeOverrides(),
    val globalBackground: ThemeBackgroundOverrides = ThemeBackgroundOverrides(),
    val list: ConversationListOverrides = ConversationListOverrides(),
    val detail: ConversationDetailOverrides = ConversationDetailOverrides(),
) {
    fun isEmpty(): Boolean =
        colorSource.isEmpty() &&
            shapes.isEmpty() &&
            typography.isEmpty() &&
            chrome.isEmpty() &&
            globalBackground.isEmpty() &&
            list.isEmpty() &&
            detail.isEmpty()
}

/** 三方合并可识别的字段标识，用于向编辑器报告同字段冲突。 */
@JsonClass(generateAdapter = false)
enum class ThemeOverrideField {
    COLOR_SOURCE_KIND,
    COLOR_SOURCE_PALETTE_STYLE,
    COLOR_SOURCE_CONTRAST_LEVEL,
    COLOR_SOURCE_AMOLED_DARK,
    COLOR_SOURCE_USE_SAME_SEED,
    COLOR_SOURCE_LIGHT_SEED,
    COLOR_SOURCE_DARK_SEED,
    SHAPES_BUBBLE_CORNER,
    SHAPES_BUBBLE_TAIL_STYLE,
    SHAPES_BUBBLE_TAIL_CORNER,
    SHAPES_CARD_CORNER,
    SHAPES_INPUT_CORNER,
    SHAPES_CONTAINER_CORNER,
    SHAPES_BUTTON_CORNER,
    SHAPES_AVATAR_SHAPE,
    TYPOGRAPHY_FONT_SCALE,
    TYPOGRAPHY_LINE_HEIGHT,
    CHROME_FAB_SHAPE,
    CHROME_FAB_COLOR_ROLE,
    CHROME_SURFACE_BLEND,
    GLOBAL_BACKGROUND_LIGHT,
    GLOBAL_BACKGROUND_DARK,
    GLOBAL_BACKGROUND_SHARING,
    LIST_LIGHT_ROW_BACKGROUND_COLOR,
    LIST_LIGHT_ROW_BACKGROUND_OPACITY,
    LIST_LIGHT_SENDER_COLOR,
    LIST_LIGHT_SUMMARY_COLOR,
    LIST_LIGHT_TIMESTAMP_COLOR,
    LIST_LIGHT_UNREAD_INDICATOR_COLOR,
    LIST_LIGHT_SELECTED_ROW_COLOR,
    LIST_LIGHT_BACKGROUND,
    LIST_DARK_ROW_BACKGROUND_COLOR,
    LIST_DARK_ROW_BACKGROUND_OPACITY,
    LIST_DARK_SENDER_COLOR,
    LIST_DARK_SUMMARY_COLOR,
    LIST_DARK_TIMESTAMP_COLOR,
    LIST_DARK_UNREAD_INDICATOR_COLOR,
    LIST_DARK_SELECTED_ROW_COLOR,
    LIST_DARK_BACKGROUND,
    LIST_BACKGROUND_SHARING,
    LIST_LAYOUT_STYLE,
    LIST_CARD_CORNER,
    LIST_DENSITY,
    LIST_DIVIDER_STYLE,
    DETAIL_LIGHT_RECEIVED_TEXT_COLOR,
    DETAIL_LIGHT_SENT_TEXT_COLOR,
    DETAIL_LIGHT_RECEIVED_BUBBLE_COLOR,
    DETAIL_LIGHT_SENT_BUBBLE_COLOR,
    DETAIL_LIGHT_RECEIVED_BUBBLE_BORDER_COLOR,
    DETAIL_LIGHT_SENT_BUBBLE_BORDER_COLOR,
    DETAIL_LIGHT_LINK_COLOR,
    DETAIL_LIGHT_META_TEXT_COLOR,
    DETAIL_LIGHT_INPUT_BACKGROUND_COLOR,
    DETAIL_LIGHT_SEND_BUTTON_COLOR,
    DETAIL_LIGHT_BACKGROUND,
    DETAIL_DARK_RECEIVED_TEXT_COLOR,
    DETAIL_DARK_SENT_TEXT_COLOR,
    DETAIL_DARK_RECEIVED_BUBBLE_COLOR,
    DETAIL_DARK_SENT_BUBBLE_COLOR,
    DETAIL_DARK_RECEIVED_BUBBLE_BORDER_COLOR,
    DETAIL_DARK_SENT_BUBBLE_BORDER_COLOR,
    DETAIL_DARK_LINK_COLOR,
    DETAIL_DARK_META_TEXT_COLOR,
    DETAIL_DARK_INPUT_BACKGROUND_COLOR,
    DETAIL_DARK_SEND_BUTTON_COLOR,
    DETAIL_DARK_BACKGROUND,
    DETAIL_BACKGROUND_SHARING,
    DETAIL_BACKGROUND_TINT,
    DETAIL_BUBBLE_STYLE,
    DETAIL_BUBBLE_OPACITY,
    DETAIL_BUBBLE_DENSITY,
    DETAIL_INPUT_BORDER_ENABLED,
    DETAIL_INPUT_BACKGROUND_OPACITY,
    DETAIL_META_STYLE,
    DETAIL_META_BACKDROP_OPACITY,
    DETAIL_SMART_CARD_STYLE,
    DETAIL_SMART_CARD_OPACITY,
    DETAIL_INPUT_PLACEHOLDER,
}

sealed interface ThemeOverridesMergeResult {
    data class Merged(
        val library: ThemeLibrary,
        val overrides: ThemeOverrides,
    ) : ThemeOverridesMergeResult

    data class Conflict(
        val themeId: String,
        val conflictingFields: Set<ThemeOverrideField>,
    ) : ThemeOverridesMergeResult

    data object ThemeMissing : ThemeOverridesMergeResult

    data object ThemeNotEditable : ThemeOverridesMergeResult
}

/**
 * 合成原版与个人改动。背景保留有效共图开关、来源模式和两栏槽位，
 * 实际展示图由 [ThemeVisuals.resolveBackground] 另行解析，避免合成承担导出裁剪。
 */
fun InstalledTheme.effectiveVisuals(): ThemeVisuals = ThemeVisuals(
    colorSource = original.colorSource.resolve(overrides.colorSource).normalized(),
    shapes = original.shapes.resolve(overrides.shapes).normalized(),
    typography = original.typography.resolve(overrides.typography).normalized(),
    chrome = original.chrome.resolve(overrides.chrome),
    globalBackground = resolveBackgrounds(
        original = original.globalBackground,
        light = overrides.globalBackground.light,
        dark = overrides.globalBackground.dark,
        sharing = overrides.globalBackground.sharing,
    ).normalizedGlobal(),
    list = ConversationListVisuals(
        light = original.list.light.resolve(overrides.list.light),
        dark = original.list.dark.resolve(overrides.list.dark),
        backgrounds = resolveBackgrounds(
            original = original.list.backgrounds,
            light = overrides.list.light.background,
            dark = overrides.list.dark.background,
            sharing = overrides.list.backgroundSharing,
        ),
        layoutStyle = overrides.list.layoutStyle ?: original.list.layoutStyle,
        cardCornerDp = overrides.list.cardCornerDp
            ?.let { normalizeClampedFloat(it, MIN_LIST_CARD_CORNER_DP, MAX_LIST_CARD_CORNER_DP, original.list.cardCornerDp) }
            ?: original.list.cardCornerDp,
        density = overrides.list.density ?: original.list.density,
        dividerStyle = overrides.list.dividerStyle ?: original.list.dividerStyle,
    ),
    detail = ConversationDetailVisuals(
        light = original.detail.light.resolve(overrides.detail.light),
        dark = original.detail.dark.resolve(overrides.detail.dark),
        backgrounds = resolveBackgrounds(
            original = original.detail.backgrounds,
            light = overrides.detail.light.background,
            dark = overrides.detail.dark.background,
            sharing = overrides.detail.backgroundSharing,
        ),
        tintFromBackgroundImage = overrides.detail.tintFromBackgroundImage.resolve(original.detail.tintFromBackgroundImage),
        bubbleStyle = overrides.detail.bubbleStyle ?: original.detail.bubbleStyle,
        bubbleOpacity = overrides.detail.bubbleOpacity
            ?.let { normalizeClampedFloat(it, MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY, original.detail.bubbleOpacity) }
            ?: original.detail.bubbleOpacity,
        bubbleDensity = overrides.detail.bubbleDensity ?: original.detail.bubbleDensity,
        inputBorderEnabled = overrides.detail.inputBorderEnabled.resolve(original.detail.inputBorderEnabled),
        inputBackgroundOpacity = overrides.detail.inputBackgroundOpacity
            ?.let { normalizeClampedFloat(it, MIN_INPUT_OPACITY, MAX_INPUT_OPACITY, original.detail.inputBackgroundOpacity) }
            ?: original.detail.inputBackgroundOpacity,
        metaStyle = overrides.detail.metaStyle ?: original.detail.metaStyle,
        metaBackdropOpacity = overrides.detail.metaBackdropOpacity
            ?.let { normalizeClampedFloat(it, MIN_META_BACKDROP_OPACITY, MAX_META_BACKDROP_OPACITY, original.detail.metaBackdropOpacity) }
            ?: original.detail.metaBackdropOpacity,
        smartCardStyle = overrides.detail.smartCardStyle ?: original.detail.smartCardStyle,
        smartCardOpacity = overrides.detail.smartCardOpacity
            ?.let { normalizeClampedFloat(it, MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY, original.detail.smartCardOpacity) }
            ?: original.detail.smartCardOpacity,
        inputPlaceholder = when (val ph = overrides.detail.inputPlaceholder) {
            null -> original.detail.inputPlaceholder
            else -> when (ph.kind) {
                ThemeTextOverrideKind.CLEAR -> null
                ThemeTextOverrideKind.VALUE -> normalizeThemeInputPlaceholder(ph.value)
            }
        },
    ),
)

/** 全库回收所需的本地引用集合，包含原版、个人改动与共图隐藏槽位。 */
fun InstalledTheme.referencedAssets(): Set<ThemeImageReference> =
    original.referencedAssets() + overrides.referencedAssets()

fun ThemeOverrides.referencedAssets(): Set<ThemeImageReference> =
    globalBackground.referencedAssets() +
        list.referencedAssets() +
        detail.referencedAssets()

internal fun ThemeOverrides.normalized(): ThemeOverrides = copy(
    shapes = shapes.normalized(),
    typography = typography.normalized(),
    globalBackground = globalBackground.normalizedGlobal(),
    list = list.normalized(),
    detail = detail.normalized(),
)

private fun ThemeToggleOverride.resolve(original: Boolean): Boolean = when (this) {
    ThemeToggleOverride.UNSET -> original
    ThemeToggleOverride.ON -> true
    ThemeToggleOverride.OFF -> false
}

private fun ThemeColorSource.resolve(overrides: ThemeColorSourceOverrides): ThemeColorSource =
    ThemeColorSource(
        kind = overrides.kind ?: kind,
        paletteVersion = paletteVersion,
        paletteStyle = overrides.paletteStyle ?: paletteStyle,
        contrastLevel = overrides.contrastLevel ?: contrastLevel,
        amoledDark = overrides.amoledDark.resolve(amoledDark),
        useSameSeed = overrides.useSameSeed.resolve(useSameSeed),
        lightSeedColor = overrides.lightSeedColor ?: lightSeedColor,
        darkSeedColor = overrides.darkSeedColor ?: darkSeedColor,
    )

private fun ThemeShapes.resolve(overrides: ThemeShapesOverrides): ThemeShapes =
    ThemeShapes(
        bubbleCornerDp = overrides.bubbleCornerDp ?: bubbleCornerDp,
        bubbleTailStyle = overrides.bubbleTailStyle ?: bubbleTailStyle,
        bubbleTailCornerDp = overrides.bubbleTailCornerDp ?: bubbleTailCornerDp,
        cardCornerDp = overrides.cardCornerDp ?: cardCornerDp,
        inputCornerDp = overrides.inputCornerDp ?: inputCornerDp,
        containerCornerDp = overrides.containerCornerDp ?: containerCornerDp,
        buttonCornerDp = overrides.buttonCornerDp ?: buttonCornerDp,
        avatarShape = overrides.avatarShape ?: avatarShape,
    )

private fun ThemeTypography.resolve(overrides: ThemeTypographyOverrides): ThemeTypography =
    ThemeTypography(
        fontScale = overrides.fontScale ?: fontScale,
        lineHeightMultiplier = overrides.lineHeightMultiplier ?: lineHeightMultiplier,
    )

private fun ThemeChrome.resolve(overrides: ThemeChromeOverrides): ThemeChrome =
    ThemeChrome(
        fabShape = overrides.fabShape ?: fabShape,
        fabColorRole = overrides.fabColorRole ?: fabColorRole,
        surfaceBlend = overrides.surfaceBlend ?: surfaceBlend,
    )

private fun resolveBackgrounds(
    original: ThemeBackgrounds,
    light: ThemeBackground?,
    dark: ThemeBackground?,
    sharing: ThemeBackgroundSharingOverride?,
): ThemeBackgrounds {
    val resolvedSharing = sharing ?: ThemeBackgroundSharingOverride(
        useSameBackgroundImage = original.useSameBackgroundImage,
        sharedBackgroundImageMode = original.sharedBackgroundImageMode,
    )
    return ThemeBackgrounds(
        light = light ?: original.light,
        dark = dark ?: original.dark,
        useSameBackgroundImage = resolvedSharing.useSameBackgroundImage,
        sharedBackgroundImageMode = resolvedSharing.sharedBackgroundImageMode,
    )
}

private fun ConversationListAppearance.resolve(
    overrides: ConversationListAppearanceOverrides,
): ConversationListAppearance = ConversationListAppearance(
    rowBackgroundColor = overrides.rowBackgroundColor.resolve(rowBackgroundColor),
    rowBackgroundOpacity = overrides.rowBackgroundOpacity
        ?.takeIf { it.isFinite() }
        ?.coerceIn(0f, 1f)
        ?: normalizeConversationListRowOpacity(rowBackgroundOpacity),
    senderColor = overrides.senderColor.resolve(senderColor),
    summaryColor = overrides.summaryColor.resolve(summaryColor),
    timestampColor = overrides.timestampColor.resolve(timestampColor),
    unreadIndicatorColor = overrides.unreadIndicatorColor.resolve(unreadIndicatorColor),
    selectedRowBackgroundColor = overrides.selectedRowBackgroundColor.resolve(selectedRowBackgroundColor),
)

private fun ConversationDetailColors.resolve(
    overrides: ConversationDetailAppearanceOverrides,
): ConversationDetailColors = ConversationDetailColors(
    receivedTextColor = overrides.receivedTextColor.resolve(receivedTextColor),
    sentTextColor = overrides.sentTextColor.resolve(sentTextColor),
    receivedBubbleColor = overrides.receivedBubbleColor.resolve(receivedBubbleColor),
    sentBubbleColor = overrides.sentBubbleColor.resolve(sentBubbleColor),
    receivedBubbleBorderColor = overrides.receivedBubbleBorderColor.resolve(receivedBubbleBorderColor),
    sentBubbleBorderColor = overrides.sentBubbleBorderColor.resolve(sentBubbleBorderColor),
    linkColor = overrides.linkColor.resolve(linkColor),
    metaTextColor = overrides.metaTextColor.resolve(metaTextColor),
    inputBackgroundColor = overrides.inputBackgroundColor.resolve(inputBackgroundColor),
    sendButtonColor = overrides.sendButtonColor.resolve(sendButtonColor),
)

private fun ThemeColorSelection?.resolve(
    original: ThemeColorReference?,
): ThemeColorReference? {
    val selection = this ?: return original
    return when (selection.kind) {
        ThemeColorSelectionKind.INHERIT -> null
        ThemeColorSelectionKind.CUSTOM -> selection.reference
    }
}

private fun ThemeShapesOverrides.normalized(): ThemeShapesOverrides = copy(
    bubbleCornerDp = bubbleCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_CORNER_DP, MAX_BUBBLE_CORNER_DP),
    bubbleTailCornerDp = bubbleTailCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_TAIL_CORNER_DP, MAX_BUBBLE_TAIL_CORNER_DP),
    cardCornerDp = cardCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_CARD_CORNER_DP, MAX_CARD_CORNER_DP),
    inputCornerDp = inputCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_INPUT_CORNER_DP, MAX_INPUT_CORNER_DP),
    containerCornerDp = containerCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_CONTAINER_CORNER_DP, MAX_CONTAINER_CORNER_DP),
    buttonCornerDp = buttonCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_BUTTON_CORNER_DP, MAX_BUTTON_CORNER_DP),
)

private fun ThemeTypographyOverrides.normalized(): ThemeTypographyOverrides = copy(
    fontScale = fontScale?.takeIf { it.isFinite() }?.coerceIn(MIN_THEME_FONT_SCALE, MAX_THEME_FONT_SCALE),
    lineHeightMultiplier = lineHeightMultiplier?.takeIf { it.isFinite() }?.coerceIn(MIN_THEME_LINE_HEIGHT_MULTIPLIER, MAX_THEME_LINE_HEIGHT_MULTIPLIER),
)

private fun ThemeBackgroundOverrides.normalizedGlobal(): ThemeBackgroundOverrides = copy(
    light = light.normalizedGlobalOverride(),
    dark = dark.normalizedGlobalOverride(),
    sharing = sharing.normalized(),
)

private fun ConversationListOverrides.normalized(): ConversationListOverrides = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgroundSharing = backgroundSharing.normalized(),
    cardCornerDp = cardCornerDp?.takeIf { it.isFinite() }?.coerceIn(MIN_LIST_CARD_CORNER_DP, MAX_LIST_CARD_CORNER_DP),
)

private fun ConversationListAppearanceOverrides.normalized():
    ConversationListAppearanceOverrides = copy(
    rowBackgroundColor = rowBackgroundColor.normalizedOverride(),
    rowBackgroundOpacity = rowBackgroundOpacity.normalizedOpacityOverride(),
    senderColor = senderColor.normalizedOverride(),
    summaryColor = summaryColor.normalizedOverride(),
    timestampColor = timestampColor.normalizedOverride(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOverride(),
    selectedRowBackgroundColor = selectedRowBackgroundColor.normalizedOverride(),
    background = background.normalizedOverride(),
)

private fun ConversationDetailOverrides.normalized(): ConversationDetailOverrides = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgroundSharing = backgroundSharing.normalized(),
    bubbleOpacity = bubbleOpacity?.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY),
    inputBackgroundOpacity = inputBackgroundOpacity?.takeIf { it.isFinite() }?.coerceIn(MIN_INPUT_OPACITY, MAX_INPUT_OPACITY),
    metaBackdropOpacity = metaBackdropOpacity?.takeIf { it.isFinite() }?.coerceIn(MIN_META_BACKDROP_OPACITY, MAX_META_BACKDROP_OPACITY),
    smartCardOpacity = smartCardOpacity?.takeIf { it.isFinite() }?.coerceIn(MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY),
    inputPlaceholder = inputPlaceholder?.let { ph ->
        when (ph.kind) {
            ThemeTextOverrideKind.CLEAR -> ThemeTextOverride.clear()
            ThemeTextOverrideKind.VALUE -> normalizeThemeInputPlaceholder(ph.value)
                ?.let { ThemeTextOverride.custom(it) }
                ?: ThemeTextOverride.clear()
        }
    },
)

private fun ConversationDetailAppearanceOverrides.normalized():
    ConversationDetailAppearanceOverrides = copy(
    receivedTextColor = receivedTextColor.normalizedOverride(),
    sentTextColor = sentTextColor.normalizedOverride(),
    receivedBubbleColor = receivedBubbleColor.normalizedOverride(),
    sentBubbleColor = sentBubbleColor.normalizedOverride(),
    receivedBubbleBorderColor = receivedBubbleBorderColor.normalizedOverride(),
    sentBubbleBorderColor = sentBubbleBorderColor.normalizedOverride(),
    linkColor = linkColor.normalizedOverride(),
    metaTextColor = metaTextColor.normalizedOverride(),
    inputBackgroundColor = inputBackgroundColor.normalizedOverride(),
    sendButtonColor = sendButtonColor.normalizedOverride(),
    background = background.normalizedOverride(),
)

private fun ThemeBackgroundSharingOverride?.normalized(): ThemeBackgroundSharingOverride? {
    val sharing = this ?: return null
    return if (sharing.useSameBackgroundImage) {
        sharing
    } else {
        sharing.copy(sharedBackgroundImageMode = ThemeMode.LIGHT)
    }
}

private fun ThemeColorSelection?.normalizedOverride(): ThemeColorSelection? {
    val selection = this ?: return null
    return when (selection.kind) {
        ThemeColorSelectionKind.INHERIT -> ThemeColorSelection.inherit()
        ThemeColorSelectionKind.CUSTOM -> selection.reference
            .normalizedOrNull()
            ?.let { ThemeColorSelection.custom(it) }
    }
}

private fun Float?.normalizedOpacityOverride(): Float? =
    this
        ?.takeIf { it.isFinite() }
        ?.coerceIn(0f, 1f)

// 个人改动中的非法图片或非法渐变降级为未修改，保留原版可见背景。
private fun ThemeBackground?.normalizedOverride(): ThemeBackground? {
    val background = this ?: return null
    return when (background.kind) {
        ThemeBackgroundKind.IMAGE -> {
            val normalized = background.image.normalizedOrNull() ?: return null
            ThemeBackground.image(
                reference = normalized,
                blurRadiusDp = background.blurRadiusDp,
                scrimOpacity = background.scrimOpacity,
            )
        }
        ThemeBackgroundKind.GRADIENT -> {
            val start = background.gradientStartColor.normalizedOrNull() ?: return null
            ThemeBackground.gradient(
                startColor = start,
                endColor = background.gradientEndColor.normalizedOrNull(),
                angle = background.gradientAngle,
                scrimOpacity = background.scrimOpacity,
            )
        }
        ThemeBackgroundKind.INHERIT -> ThemeBackground.inherit()
        ThemeBackgroundKind.NONE -> ThemeBackground.none()
    }
}

// 顶层全局背景的 INHERIT 没有上级，显式继承统一落为显式无图。
private fun ThemeBackground?.normalizedGlobalOverride(): ThemeBackground? {
    val background = this ?: return null
    if (background.kind == ThemeBackgroundKind.INHERIT) {
        return ThemeBackground.none()
    }
    return background.normalizedOverride()
}

private fun ThemeBackgroundOverrides.referencedAssets(): Set<ThemeImageReference> =
    setOfNotNull(light.referencedAsset(), dark.referencedAsset())

private fun ConversationListOverrides.referencedAssets(): Set<ThemeImageReference> =
    setOfNotNull(
        light.background.referencedAsset(),
        dark.background.referencedAsset(),
    )

private fun ConversationDetailOverrides.referencedAssets(): Set<ThemeImageReference> =
    setOfNotNull(
        light.background.referencedAsset(),
        dark.background.referencedAsset(),
    )

private fun ThemeBackground?.referencedAsset(): ThemeImageReference? =
    this?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }
        ?.image
        ?.takeIf { isValidPersistedThemeAssetId(it.assetId) }
