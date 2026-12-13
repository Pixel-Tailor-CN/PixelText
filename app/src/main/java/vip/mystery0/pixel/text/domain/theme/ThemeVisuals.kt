package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonClass

const val DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY = 0.86f

/** 页面背景的实际来源，供解析器区分页面自有图、回退全局图与显式无图。 */
@JsonClass(generateAdapter = false)
enum class ThemeBackgroundOrigin { PAGE, GLOBAL, NONE }

@JsonClass(generateAdapter = false)
enum class ThemeBackgroundScope { GLOBAL, LIST, DETAIL }

data class ResolvedThemeBackground(
    val image: ThemeImageReference?,
    val origin: ThemeBackgroundOrigin,
)

/** 原版视觉配置；列表与详情各自持有背景，只有继承时才回退全局背景。 */
@JsonClass(generateAdapter = true)
data class ThemeVisuals(
    val colorSource: ThemeColorSource = ThemeColorSource(),
    val globalBackground: ThemeBackgrounds = ThemeBackgrounds.none(),
    val list: ConversationListVisuals = ConversationListVisuals(),
    val detail: ConversationDetailVisuals = ConversationDetailVisuals(),
) {
    fun referencedAssets(): Set<ThemeImageReference> =
        globalBackground.referencedAssets() +
            list.referencedAssets() +
            detail.referencedAssets()

    /**
     * 解析实际展示的背景图。列表与详情先取自身选择，
     * 显式无图直接返回空，显式继承才回退全局背景。
     */
    fun resolveBackground(scope: ThemeBackgroundScope, mode: ThemeMode): ResolvedThemeBackground {
        return when (scope) {
            ThemeBackgroundScope.GLOBAL -> resolveGlobal(globalBackground.effectiveBackground(mode))
            ThemeBackgroundScope.LIST -> resolvePage(
                selected = list.backgrounds.effectiveBackground(mode),
                global = globalBackground,
                mode = mode,
            )
            ThemeBackgroundScope.DETAIL -> resolvePage(
                selected = detail.backgrounds.effectiveBackground(mode),
                global = globalBackground,
                mode = mode,
            )
        }
    }

    /**
     * 生成独立副本原版：共图时两栏都收敛到当前实际展示图，
     * 避免把被隐藏的个人图片带进公开副本。非共图模式的两栏本身都可见。
     */
    fun toIndependentOriginal(): ThemeVisuals {
        val independentGlobal = globalBackground.toIndependentOriginal {
            resolveBackground(ThemeBackgroundScope.GLOBAL, it)
        }
        val independentList = list.copy(
            backgrounds = list.backgrounds.toIndependentOriginal {
                resolveBackground(ThemeBackgroundScope.LIST, it)
            },
        )
        val independentDetail = detail.copy(
            backgrounds = detail.backgrounds.toIndependentOriginal {
                resolveBackground(ThemeBackgroundScope.DETAIL, it)
            },
        )
        return copy(
            globalBackground = independentGlobal,
            list = independentList,
            detail = independentDetail,
        )
    }
}

/**
 * 配色来源：系统动态色或固定种子。
 * [paletteVersion] 固定颜色生成算法版本；[useSameSeed] 控制日夜共用一个种子。
 * 即使当前选择系统色或共用种子，已保存的日夜种子也会保留，便于切回时不丢用户值。
 */
@JsonClass(generateAdapter = true)
data class ThemeColorSource(
    val kind: ThemeColorSourceKind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
    val paletteVersion: Int = 1,
    val useSameSeed: Boolean = true,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
) {
    fun seedFor(mode: ThemeMode): Int? {
        if (useSameSeed) {
            return lightSeedColor ?: darkSeedColor
        }
        return when (mode) {
            ThemeMode.LIGHT -> lightSeedColor
            ThemeMode.DARK -> darkSeedColor
        }
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeColorSourceKind { SYSTEM_DYNAMIC, FIXED_SEED }

/**
 * 页面背景的三种选择：继承上级、无图、独立图片。
 * 显式无图与显式继承都不会写成 null，便于解析和恢复时区分意图。
 */
@JsonClass(generateAdapter = true)
data class ThemeBackground(
    val kind: ThemeBackgroundKind = ThemeBackgroundKind.INHERIT,
    val image: ThemeImageReference? = null,
) {
    companion object {
        fun inherit(): ThemeBackground = ThemeBackground()

        fun none(): ThemeBackground = ThemeBackground(kind = ThemeBackgroundKind.NONE)

        fun image(reference: ThemeImageReference): ThemeBackground = ThemeBackground(
            kind = ThemeBackgroundKind.IMAGE,
            image = reference,
        )
    }
}

@JsonClass(generateAdapter = false)
enum class ThemeBackgroundKind { INHERIT, NONE, IMAGE }

/**
 * 日夜背景。共图时两套模式都显示 [sharedBackgroundImageMode] 的配置，
 * 另一套模式的图片仍保存在模型中，供恢复、回收和本地备份使用。
 */
@JsonClass(generateAdapter = true)
data class ThemeBackgrounds(
    val light: ThemeBackground = ThemeBackground(),
    val dark: ThemeBackground = ThemeBackground(),
    val useSameBackgroundImage: Boolean = false,
    val sharedBackgroundImageMode: ThemeMode = ThemeMode.LIGHT,
) {
    fun effectiveBackground(mode: ThemeMode): ThemeBackground {
        if (!useSameBackgroundImage) {
            return when (mode) {
                ThemeMode.LIGHT -> light
                ThemeMode.DARK -> dark
            }
        }
        return when (sharedBackgroundImageMode) {
            ThemeMode.LIGHT -> light
            ThemeMode.DARK -> dark
        }
    }

    fun referencedAssets(): Set<ThemeImageReference> =
        setOfNotNull(light.referencedAsset(), dark.referencedAsset())

    companion object {
        fun none(): ThemeBackgrounds = ThemeBackgrounds(
            light = ThemeBackground.none(),
            dark = ThemeBackground.none(),
        )
    }
}

/** 会话列表独立日夜样式；背景可与详情、全局不同。 */
@JsonClass(generateAdapter = true)
data class ConversationListVisuals(
    val light: ConversationListAppearance = ConversationListAppearance(),
    val dark: ConversationListAppearance = ConversationListAppearance(),
    val backgrounds: ThemeBackgrounds = ThemeBackgrounds(),
) {
    fun referencedAssets(): Set<ThemeImageReference> = backgrounds.referencedAssets()
}

@JsonClass(generateAdapter = true)
data class ConversationListAppearance(
    val rowBackgroundColor: ThemeColorReference? = null,
    val rowBackgroundOpacity: Float = DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
    val senderColor: ThemeColorReference? = null,
    val summaryColor: ThemeColorReference? = null,
    val timestampColor: ThemeColorReference? = null,
    val unreadIndicatorColor: ThemeColorReference? = null,
)

@JsonClass(generateAdapter = true)
data class ConversationDetailVisuals(
    val light: ConversationDetailColors = ConversationDetailColors(),
    val dark: ConversationDetailColors = ConversationDetailColors(),
    val backgrounds: ThemeBackgrounds = ThemeBackgrounds(),
    val tintFromBackgroundImage: Boolean = false,
) {
    fun referencedAssets(): Set<ThemeImageReference> = backgrounds.referencedAssets()
}

@JsonClass(generateAdapter = true)
data class ConversationDetailColors(
    val receivedTextColor: ThemeColorReference? = null,
    val sentTextColor: ThemeColorReference? = null,
    val receivedBubbleColor: ThemeColorReference? = null,
    val sentBubbleColor: ThemeColorReference? = null,
    val inputBackgroundColor: ThemeColorReference? = null,
)

internal fun ThemeVisuals.normalized(): ThemeVisuals = copy(
    colorSource = colorSource.normalized(),
    globalBackground = globalBackground.normalizedGlobal(),
    list = list.normalized(),
    detail = detail.normalized(),
)

internal fun ThemeColorSource.normalized(): ThemeColorSource {
    val normalizedKind = if (kind == ThemeColorSourceKind.FIXED_SEED &&
        lightSeedColor == null &&
        darkSeedColor == null
    ) {
        ThemeColorSourceKind.SYSTEM_DYNAMIC
    } else {
        kind
    }
    return copy(
        kind = normalizedKind,
        paletteVersion = paletteVersion.coerceAtLeast(1),
    )
}

internal fun normalizeConversationListRowOpacity(value: Float): Float =
    if (value.isFinite()) {
        value.coerceIn(0f, 1f)
    } else {
        DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
    }

private fun ThemeBackgrounds.normalized(): ThemeBackgrounds = copy(
    light = light.normalizedOriginal(),
    dark = dark.normalizedOriginal(),
    sharedBackgroundImageMode = if (useSameBackgroundImage) {
        sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    },
)

// 顶层全局背景没有上级，INHERIT 不是合法持久化状态，统一降级为无图。
private fun ThemeBackgrounds.normalizedGlobal(): ThemeBackgrounds = copy(
    light = light.normalizedGlobalSlot(),
    dark = dark.normalizedGlobalSlot(),
    sharedBackgroundImageMode = if (useSameBackgroundImage) {
        sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    },
)

private fun ThemeBackground.normalizedGlobalSlot(): ThemeBackground =
    if (kind == ThemeBackgroundKind.INHERIT) {
        ThemeBackground.none()
    } else {
        normalizedOriginal()
    }

// 原版中的非法图片降级为无图，避免回退到全局后意外显示其他图片。
private fun ThemeBackground.normalizedOriginal(): ThemeBackground {
    if (kind != ThemeBackgroundKind.IMAGE) {
        return copy(image = null)
    }
    val normalized = image.normalizedOrNull() ?: return ThemeBackground.none()
    return ThemeBackground.image(normalized)
}

private fun ConversationListVisuals.normalized(): ConversationListVisuals = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgrounds = backgrounds.normalized(),
)

private fun ConversationListAppearance.normalized(): ConversationListAppearance = copy(
    rowBackgroundColor = rowBackgroundColor.normalizedOrNull(),
    rowBackgroundOpacity = normalizeConversationListRowOpacity(rowBackgroundOpacity),
    senderColor = senderColor.normalizedOrNull(),
    summaryColor = summaryColor.normalizedOrNull(),
    timestampColor = timestampColor.normalizedOrNull(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOrNull(),
)

private fun ConversationDetailVisuals.normalized(): ConversationDetailVisuals = copy(
    light = light.normalized(),
    dark = dark.normalized(),
    backgrounds = backgrounds.normalized(),
)

private fun ConversationDetailColors.normalized(): ConversationDetailColors = copy(
    receivedTextColor = receivedTextColor.normalizedOrNull(),
    sentTextColor = sentTextColor.normalizedOrNull(),
    receivedBubbleColor = receivedBubbleColor.normalizedOrNull(),
    sentBubbleColor = sentBubbleColor.normalizedOrNull(),
    inputBackgroundColor = inputBackgroundColor.normalizedOrNull(),
)

private fun ThemeVisuals.resolveGlobal(selected: ThemeBackground): ResolvedThemeBackground {
    return if (selected.kind == ThemeBackgroundKind.IMAGE) {
        ResolvedThemeBackground(selected.image, ThemeBackgroundOrigin.PAGE)
    } else {
        ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
    }
}

private fun ThemeVisuals.resolvePage(
    selected: ThemeBackground,
    global: ThemeBackgrounds,
    mode: ThemeMode,
): ResolvedThemeBackground {
    return when (selected.kind) {
        ThemeBackgroundKind.IMAGE -> {
            ResolvedThemeBackground(selected.image, ThemeBackgroundOrigin.PAGE)
        }
        ThemeBackgroundKind.NONE -> {
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
        }
        ThemeBackgroundKind.INHERIT -> {
            val inherited = global.effectiveBackground(mode)
            if (inherited.kind == ThemeBackgroundKind.IMAGE) {
                ResolvedThemeBackground(inherited.image, ThemeBackgroundOrigin.GLOBAL)
            } else {
                ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE)
            }
        }
    }
}

private fun ThemeBackgrounds.toIndependentOriginal(
    resolve: (ThemeMode) -> ResolvedThemeBackground,
): ThemeBackgrounds {
    if (!useSameBackgroundImage) {
        return this
    }
    val actual = resolve(sharedBackgroundImageMode).image
    val visible = actual?.let { ThemeBackground.image(it) } ?: ThemeBackground.none()
    return ThemeBackgrounds(
        light = visible,
        dark = visible,
        useSameBackgroundImage = true,
        sharedBackgroundImageMode = sharedBackgroundImageMode,
    )
}

private fun ThemeBackground.referencedAsset(): ThemeImageReference? =
    if (kind == ThemeBackgroundKind.IMAGE) {
        image?.takeIf { isValidPersistedThemeAssetId(it.assetId) }
    } else {
        null
    }
