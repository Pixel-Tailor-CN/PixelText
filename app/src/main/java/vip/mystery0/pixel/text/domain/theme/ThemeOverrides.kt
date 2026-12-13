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

/** 日夜共图开关与来源模式必须成组修改，避免开启共图后来源回退。 */
@JsonClass(generateAdapter = true)
data class ThemeBackgroundSharingOverride(
    val useSameBackgroundImage: Boolean,
    val sharedBackgroundImageMode: ThemeMode,
)

/** 全局配色来源的个人修改；种子按模式独立保存，共用偏好单独覆盖。 */
@JsonClass(generateAdapter = true)
data class ThemeColorSourceOverrides(
    val kind: ThemeColorSourceKind? = null,
    val useSameSeed: ThemeToggleOverride = ThemeToggleOverride.UNSET,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
) {
    fun isEmpty(): Boolean =
        kind == null &&
            useSameSeed == ThemeToggleOverride.UNSET &&
            lightSeedColor == null &&
            darkSeedColor == null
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
    val background: ThemeBackground? = null,
) {
    fun isEmpty(): Boolean =
        rowBackgroundColor == null &&
            rowBackgroundOpacity == null &&
            senderColor == null &&
            summaryColor == null &&
            timestampColor == null &&
            unreadIndicatorColor == null &&
            background == null
}

@JsonClass(generateAdapter = true)
data class ConversationListOverrides(
    val light: ConversationListAppearanceOverrides = ConversationListAppearanceOverrides(),
    val dark: ConversationListAppearanceOverrides = ConversationListAppearanceOverrides(),
    val backgroundSharing: ThemeBackgroundSharingOverride? = null,
) {
    fun isEmpty(): Boolean =
        light.isEmpty() &&
            dark.isEmpty() &&
            backgroundSharing == null
}

/** 详情单套模式的颜色与背景改动，null 表示沿用原版。 */
@JsonClass(generateAdapter = true)
data class ConversationDetailAppearanceOverrides(
    val receivedTextColor: ThemeColorSelection? = null,
    val sentTextColor: ThemeColorSelection? = null,
    val receivedBubbleColor: ThemeColorSelection? = null,
    val sentBubbleColor: ThemeColorSelection? = null,
    val inputBackgroundColor: ThemeColorSelection? = null,
    val background: ThemeBackground? = null,
) {
    fun isEmpty(): Boolean =
        receivedTextColor == null &&
            sentTextColor == null &&
            receivedBubbleColor == null &&
            sentBubbleColor == null &&
            inputBackgroundColor == null &&
            background == null
}

@JsonClass(generateAdapter = true)
data class ConversationDetailOverrides(
    val light: ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(),
    val dark: ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(),
    val backgroundSharing: ThemeBackgroundSharingOverride? = null,
    val tintFromBackgroundImage: ThemeToggleOverride = ThemeToggleOverride.UNSET,
) {
    fun isEmpty(): Boolean =
        light.isEmpty() &&
            dark.isEmpty() &&
            backgroundSharing == null &&
            tintFromBackgroundImage == ThemeToggleOverride.UNSET
}

/** 个人视觉改动；整体为空时视为未自定义，不显示恢复入口。 */
@JsonClass(generateAdapter = true)
data class ThemeOverrides(
    val colorSource: ThemeColorSourceOverrides = ThemeColorSourceOverrides(),
    val globalBackground: ThemeBackgroundOverrides = ThemeBackgroundOverrides(),
    val list: ConversationListOverrides = ConversationListOverrides(),
    val detail: ConversationDetailOverrides = ConversationDetailOverrides(),
) {
    fun isEmpty(): Boolean =
        colorSource.isEmpty() &&
            globalBackground.isEmpty() &&
            list.isEmpty() &&
            detail.isEmpty()
}

/** 三方合并可识别的字段标识，用于向编辑器报告同字段冲突。 */
@JsonClass(generateAdapter = false)
enum class ThemeOverrideField {
    COLOR_SOURCE_KIND,
    COLOR_SOURCE_USE_SAME_SEED,
    COLOR_SOURCE_LIGHT_SEED,
    COLOR_SOURCE_DARK_SEED,
    GLOBAL_BACKGROUND_LIGHT,
    GLOBAL_BACKGROUND_DARK,
    GLOBAL_BACKGROUND_SHARING,
    LIST_LIGHT_ROW_BACKGROUND_COLOR,
    LIST_LIGHT_ROW_BACKGROUND_OPACITY,
    LIST_LIGHT_SENDER_COLOR,
    LIST_LIGHT_SUMMARY_COLOR,
    LIST_LIGHT_TIMESTAMP_COLOR,
    LIST_LIGHT_UNREAD_INDICATOR_COLOR,
    LIST_LIGHT_BACKGROUND,
    LIST_DARK_ROW_BACKGROUND_COLOR,
    LIST_DARK_ROW_BACKGROUND_OPACITY,
    LIST_DARK_SENDER_COLOR,
    LIST_DARK_SUMMARY_COLOR,
    LIST_DARK_TIMESTAMP_COLOR,
    LIST_DARK_UNREAD_INDICATOR_COLOR,
    LIST_DARK_BACKGROUND,
    LIST_BACKGROUND_SHARING,
    DETAIL_LIGHT_RECEIVED_TEXT_COLOR,
    DETAIL_LIGHT_SENT_TEXT_COLOR,
    DETAIL_LIGHT_RECEIVED_BUBBLE_COLOR,
    DETAIL_LIGHT_SENT_BUBBLE_COLOR,
    DETAIL_LIGHT_INPUT_BACKGROUND_COLOR,
    DETAIL_LIGHT_BACKGROUND,
    DETAIL_DARK_RECEIVED_TEXT_COLOR,
    DETAIL_DARK_SENT_TEXT_COLOR,
    DETAIL_DARK_RECEIVED_BUBBLE_COLOR,
    DETAIL_DARK_SENT_BUBBLE_COLOR,
    DETAIL_DARK_INPUT_BACKGROUND_COLOR,
    DETAIL_DARK_BACKGROUND,
    DETAIL_BACKGROUND_SHARING,
    DETAIL_BACKGROUND_TINT,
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
    colorSource = original.colorSource.resolve(overrides.colorSource),
    globalBackground = resolveBackgrounds(
        original = original.globalBackground,
        light = overrides.globalBackground.light,
        dark = overrides.globalBackground.dark,
        sharing = overrides.globalBackground.sharing,
    ),
    list = ConversationListVisuals(
        light = original.list.light.resolve(overrides.list.light),
        dark = original.list.dark.resolve(overrides.list.dark),
        backgrounds = resolveBackgrounds(
            original = original.list.backgrounds,
            light = overrides.list.light.background,
            dark = overrides.list.dark.background,
            sharing = overrides.list.backgroundSharing,
        ),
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
        tintFromBackgroundImage = when (overrides.detail.tintFromBackgroundImage) {
            ThemeToggleOverride.UNSET -> original.detail.tintFromBackgroundImage
            ThemeToggleOverride.ON -> true
            ThemeToggleOverride.OFF -> false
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
    globalBackground = globalBackground.normalizedGlobal(),
    list = list.normalized(),
    detail = detail.normalized(),
)

private fun ThemeColorSource.resolve(overrides: ThemeColorSourceOverrides): ThemeColorSource =
    ThemeColorSource(
        kind = overrides.kind ?: kind,
        paletteVersion = paletteVersion,
        useSameSeed = when (overrides.useSameSeed) {
            ThemeToggleOverride.UNSET -> useSameSeed
            ThemeToggleOverride.ON -> true
            ThemeToggleOverride.OFF -> false
        },
        lightSeedColor = overrides.lightSeedColor ?: lightSeedColor,
        darkSeedColor = overrides.darkSeedColor ?: darkSeedColor,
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
        ?.coerceIn(0f, 1f)
        ?: rowBackgroundOpacity,
    senderColor = overrides.senderColor.resolve(senderColor),
    summaryColor = overrides.summaryColor.resolve(summaryColor),
    timestampColor = overrides.timestampColor.resolve(timestampColor),
    unreadIndicatorColor = overrides.unreadIndicatorColor.resolve(unreadIndicatorColor),
)

private fun ConversationDetailColors.resolve(
    overrides: ConversationDetailAppearanceOverrides,
): ConversationDetailColors = ConversationDetailColors(
    receivedTextColor = overrides.receivedTextColor.resolve(receivedTextColor),
    sentTextColor = overrides.sentTextColor.resolve(sentTextColor),
    receivedBubbleColor = overrides.receivedBubbleColor.resolve(receivedBubbleColor),
    sentBubbleColor = overrides.sentBubbleColor.resolve(sentBubbleColor),
    inputBackgroundColor = overrides.inputBackgroundColor.resolve(inputBackgroundColor),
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

private fun ThemeBackgroundOverrides.normalizedGlobal(): ThemeBackgroundOverrides = copy(
    light = light.normalizedGlobalOverride(),
    dark = dark.normalizedGlobalOverride(),
    sharing = sharing.normalized(),
)

private fun ThemeBackgroundOverrides.normalized(): ThemeBackgroundOverrides = copy(
    light = light.normalizedOverride(),
    dark = dark.normalizedOverride(),
    sharing = sharing.normalized(),
)

private fun ConversationListOverrides.normalized(): ConversationListOverrides = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgroundSharing = backgroundSharing.normalized(),
)

private fun ConversationListAppearanceOverrides.normalized():
    ConversationListAppearanceOverrides = copy(
    rowBackgroundColor = rowBackgroundColor.normalizedOverride(),
    rowBackgroundOpacity = rowBackgroundOpacity.normalizedOpacityOverride(),
    senderColor = senderColor.normalizedOverride(),
    summaryColor = summaryColor.normalizedOverride(),
    timestampColor = timestampColor.normalizedOverride(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOverride(),
    background = background.normalizedOverride(),
)

private fun ConversationDetailOverrides.normalized(): ConversationDetailOverrides = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgroundSharing = backgroundSharing.normalized(),
)

private fun ConversationDetailAppearanceOverrides.normalized():
    ConversationDetailAppearanceOverrides = copy(
    receivedTextColor = receivedTextColor.normalizedOverride(),
    sentTextColor = sentTextColor.normalizedOverride(),
    receivedBubbleColor = receivedBubbleColor.normalizedOverride(),
    sentBubbleColor = sentBubbleColor.normalizedOverride(),
    inputBackgroundColor = inputBackgroundColor.normalizedOverride(),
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

// 个人改动中的非法图片降级为未修改，保留原版可见图片。
private fun ThemeBackground?.normalizedOverride(): ThemeBackground? {
    val background = this ?: return null
    if (background.kind != ThemeBackgroundKind.IMAGE) {
        return background.copy(image = null)
    }
    val normalized = background.image.normalizedOrNull() ?: return null
    return ThemeBackground.image(normalized)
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
