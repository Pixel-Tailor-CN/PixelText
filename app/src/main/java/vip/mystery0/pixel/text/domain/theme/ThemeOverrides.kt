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

@JsonClass(generateAdapter = true)
data class ThemeBackgroundOverrides(
    val light: ThemeBackground? = null,
    val dark: ThemeBackground? = null,
    val sharing: ThemeBackgroundSharingOverride? = null,
) {
    fun isEmpty(): Boolean =
        light == null && dark == null && sharing == null
}

/** 会话详情单套模式的颜色与背景改动，null 表示沿用原版。 */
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
    val globalBackground: ThemeBackgroundOverrides = ThemeBackgroundOverrides(),
    val detail: ConversationDetailOverrides = ConversationDetailOverrides(),
) {
    fun isEmpty(): Boolean = globalBackground.isEmpty() && detail.isEmpty()
}

/** 三方合并可识别的字段标识，用于向编辑器报告同字段冲突。 */
@JsonClass(generateAdapter = false)
enum class ThemeOverrideField {
    GLOBAL_BACKGROUND_LIGHT,
    GLOBAL_BACKGROUND_DARK,
    GLOBAL_BACKGROUND_SHARING,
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
 * 合成原版与个人改动。详情背景仍保留“继承 / 无图 / 独立图片”三种状态，
 * 解析器据此决定是否回退全局背景；共图开关与来源模式作为一组解析。
 */
fun InstalledTheme.effectiveVisuals(): ThemeVisuals {
    val base = original
    return ThemeVisuals(
        colorSource = base.colorSource,
        globalBackground = resolveBackgrounds(
            original = base.globalBackground,
            overrides = overrides.globalBackground,
        ),
        detail = resolveDetail(
            original = base.detail,
            overrides = overrides.detail,
        ),
    )
}

/** 全库回收所需的引用集合，包含原版及个人改动中仍可恢复的图片。 */
fun InstalledTheme.referencedAssets(): Set<ThemeImageReference> =
    original.referencedAssets() + overrides.referencedAssets()

fun ThemeOverrides.referencedAssets(): Set<ThemeImageReference> =
    globalBackground.referencedAssets() + detail.referencedAssets()

internal fun ThemeOverrides.normalized(): ThemeOverrides = copy(
    globalBackground = globalBackground.normalized(),
    detail = detail.normalized(),
)

private fun resolveBackgrounds(
    original: ThemeBackgrounds,
    overrides: ThemeBackgroundOverrides,
): ThemeBackgrounds {
    val light = overrides.light ?: original.light
    val dark = overrides.dark ?: original.dark
    val sharing = overrides.sharing ?: ThemeBackgroundSharingOverride(
        useSameBackgroundImage = original.useSameBackgroundImage,
        sharedBackgroundImageMode = original.sharedBackgroundImageMode,
    )
    if (!sharing.useSameBackgroundImage) {
        return ThemeBackgrounds(light = light, dark = dark)
    }
    val shared = when (sharing.sharedBackgroundImageMode) {
        ThemeMode.LIGHT -> light
        ThemeMode.DARK -> dark
    }
    return ThemeBackgrounds(light = shared, dark = shared)
}

private fun resolveDetail(
    original: ConversationDetailVisuals,
    overrides: ConversationDetailOverrides,
): ConversationDetailVisuals {
    val lightSlot = overrides.light.background ?: original.backgrounds.light
    val darkSlot = overrides.dark.background ?: original.backgrounds.dark
    val sharing = overrides.backgroundSharing ?: ThemeBackgroundSharingOverride(
        useSameBackgroundImage = original.backgrounds.useSameBackgroundImage,
        sharedBackgroundImageMode = original.backgrounds.sharedBackgroundImageMode,
    )
    val light: ThemeBackground
    val dark: ThemeBackground
    if (sharing.useSameBackgroundImage) {
        val shared = when (sharing.sharedBackgroundImageMode) {
            ThemeMode.LIGHT -> lightSlot
            ThemeMode.DARK -> darkSlot
        }
        light = shared
        dark = shared
    } else {
        light = lightSlot
        dark = darkSlot
    }
    return ConversationDetailVisuals(
        light = original.light.resolve(overrides.light),
        dark = original.dark.resolve(overrides.dark),
        backgrounds = ThemeBackgrounds(light = light, dark = dark),
        tintFromBackgroundImage = when (overrides.tintFromBackgroundImage) {
            ThemeToggleOverride.UNSET -> original.tintFromBackgroundImage
            ThemeToggleOverride.ON -> true
            ThemeToggleOverride.OFF -> false
        },
    )
}

private fun ThemeBackgroundOverrides.normalized(): ThemeBackgroundOverrides {
    val normalizedSharing = sharing?.let {
        if (it.useSameBackgroundImage) {
            it
        } else {
            it.copy(sharedBackgroundImageMode = ThemeMode.LIGHT)
        }
    }
    return copy(
        light = light.normalizedOverride(),
        dark = dark.normalizedOverride(),
        sharing = normalizedSharing,
    )
}

private fun ConversationDetailOverrides.normalized(): ConversationDetailOverrides {
    val normalizedSharing = backgroundSharing?.let {
        if (it.useSameBackgroundImage) {
            it
        } else {
            it.copy(sharedBackgroundImageMode = ThemeMode.LIGHT)
        }
    }
    return copy(
        light = light.normalized(),
        dark = dark.normalized(),
        backgroundSharing = normalizedSharing,
    )
}

private fun ConversationDetailAppearanceOverrides.normalized():
    ConversationDetailAppearanceOverrides = copy(
    receivedTextColor = receivedTextColor.normalizedOverride(),
    sentTextColor = sentTextColor.normalizedOverride(),
    receivedBubbleColor = receivedBubbleColor.normalizedOverride(),
    sentBubbleColor = sentBubbleColor.normalizedOverride(),
    inputBackgroundColor = inputBackgroundColor.normalizedOverride(),
    background = background.normalizedOverride(),
)

private fun ThemeColorSelection?.normalizedOverride(): ThemeColorSelection? {
    val selection = this ?: return null
    return when (selection.kind) {
        ThemeColorSelectionKind.INHERIT -> ThemeColorSelection.inherit()
        ThemeColorSelectionKind.CUSTOM -> selection.reference
            .normalizedOrNull()
            ?.let { ThemeColorSelection.custom(it) }
    }
}

// 个人改动中的非法图片降级为未修改，保留原版可见图片。
private fun ThemeBackground?.normalizedOverride(): ThemeBackground? {
    val background = this ?: return null
    if (background.kind != ThemeBackgroundKind.IMAGE) {
        return background.copy(image = null)
    }
    val normalized = background.image.normalizedOrNull() ?: return null
    return ThemeBackground.image(normalized)
}

private fun ThemeBackgroundOverrides.referencedAssets(): Set<ThemeImageReference> =
    setOfNotNull(light.referencedAsset(), dark.referencedAsset())

private fun ConversationDetailOverrides.referencedAssets(): Set<ThemeImageReference> =
    setOfNotNull(
        light.background.referencedAsset(),
        dark.background.referencedAsset(),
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

private fun ThemeBackground?.referencedAsset(): ThemeImageReference? =
    this?.takeIf { it.kind == ThemeBackgroundKind.IMAGE }
        ?.image
        ?.takeIf { isValidPersistedThemeAssetId(it.assetId) }
