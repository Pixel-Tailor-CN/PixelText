package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonClass

const val CURRENT_THEME_LIBRARY_SCHEMA_VERSION = 1
const val BUILTIN_THEME_ID = "builtin"
const val BUILTIN_THEME_DISPLAY_NAME = "Pixel Text 默认"
const val MIGRATED_THEME_DISPLAY_NAME = "我的原主题"
const val MAX_THEME_DISPLAY_NAME_LENGTH = 64

private const val UNNAMED_THEME_DISPLAY_NAME = "未命名主题"

/** 应用外观模式，默认跟随系统；切换主题不改变该偏好。 */
@JsonClass(generateAdapter = false)
enum class ThemeModePreference { FOLLOW_SYSTEM, LIGHT, DARK }

/** 安装项来源，仅用于展示与迁移判断，不参与视觉解析。 */
@JsonClass(generateAdapter = false)
enum class ThemeSource { BUILTIN, CREATED, IMPORTED, COPIED, MIGRATED }

/**
 * 主题库的本地权威模型。
 *
 * [installedThemes] 中内置默认固定为第一项，其余按安装时间倒序。
 * 持久化读写前后应调用 [normalized] 校验库版本并局部清理损坏字段。
 */
@JsonClass(generateAdapter = true)
data class ThemeLibrary(
    val schemaVersion: Int = CURRENT_THEME_LIBRARY_SCHEMA_VERSION,
    val activeThemeId: String = BUILTIN_THEME_ID,
    val appearanceMode: ThemeModePreference = ThemeModePreference.FOLLOW_SYSTEM,
    val readingPreferences: ReadingPreferences = ReadingPreferences(),
    val installedThemes: List<InstalledTheme> = listOf(InstalledTheme.builtin()),
) {
    fun findTheme(themeId: String): InstalledTheme? =
        installedThemes.firstOrNull { it.id == themeId }

    /** 活动项缺失时回退内置默认，避免损坏索引导致崩溃。 */
    fun activeTheme(): InstalledTheme =
        findTheme(activeThemeId)
            ?: installedThemes.firstOrNull { it.id == BUILTIN_THEME_ID }
            ?: InstalledTheme.builtin()

    /**
     * 校验库版本并做局部规范化。版本校验必须先于任何默认值填充，
     * 不支持的新版本应交给调用方保留原库并提示，不能静默写回默认库。
     */
    fun normalized(): ThemeLibrary {
        require(schemaVersion == CURRENT_THEME_LIBRARY_SCHEMA_VERSION) {
            "unsupported theme library schema version=$schemaVersion"
        }
        val normalizedThemes = installedThemes.map { it.normalized() }
        val withBuiltin = if (normalizedThemes.any { it.id == BUILTIN_THEME_ID }) {
            normalizedThemes
        } else {
            listOf(InstalledTheme.builtin()) + normalizedThemes
        }
        val ordered = orderedInstalledThemes(withBuiltin)
        return copy(
            activeThemeId = if (ordered.any { it.id == activeThemeId }) {
                activeThemeId
            } else {
                BUILTIN_THEME_ID
            },
            readingPreferences = readingPreferences.normalized(),
            installedThemes = ordered,
        )
    }

    /** 切换只移动选中标记，保留个人改动、修订号和其他偏好。 */
    fun withActiveTheme(themeId: String): ThemeLibrary {
        if (themeId == activeThemeId || findTheme(themeId) == null) {
            return this
        }
        return copy(activeThemeId = themeId)
    }

    /**
     * 重命名只改本地显示别名，不修改原始公开名称，恢复原版后别名仍保留。
     * 内置默认不可重命名。
     */
    fun renameTheme(themeId: String, displayName: String): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        val alias = displayName.filterNot { it.isISOControl() }
            .trim()
            .take(MAX_THEME_DISPLAY_NAME_LENGTH)
        if (alias.isEmpty()) {
            return this
        }
        var changed = false
        val next = installedThemes.map { theme ->
            if (theme.id != themeId || theme.displayName == alias) {
                theme
            } else {
                changed = true
                theme.copy(displayName = alias)
            }
        }
        return if (changed) copy(installedThemes = next) else this
    }

    /**
     * 写入个人改动；内容未变化时不提升修订号。
     * 内置默认不可直接改写，编辑默认主题应另存为新主题。
     */
    fun withThemeOverrides(themeId: String, overrides: ThemeOverrides): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        var changed = false
        val next = installedThemes.map { theme ->
            if (theme.id != themeId || theme.overrides == overrides) {
                theme
            } else {
                changed = true
                theme.copy(
                    overrides = overrides,
                    revision = theme.revision + 1L,
                )
            }
        }
        return if (changed) copy(installedThemes = next) else this
    }

    /** 仅清除指定模式下的详情改动，保留另一模式、共图设置和其他页面改动。 */
    fun restoreDetailAppearance(themeId: String, mode: ThemeMode): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        val theme = findTheme(themeId) ?: return this
        val detail = theme.overrides.detail
        val nextDetail = when (mode) {
            ThemeMode.LIGHT -> detail.copy(
                light = ConversationDetailAppearanceOverrides(),
            )
            ThemeMode.DARK -> detail.copy(
                dark = ConversationDetailAppearanceOverrides(),
            )
        }
        if (nextDetail == detail) {
            return this
        }
        return withThemeOverrides(
            themeId = themeId,
            overrides = theme.overrides.copy(detail = nextDetail),
        )
    }

    /** 恢复整个原版：清空个人视觉改动，保留显示别名、来源和个人阅读偏好。 */
    fun restoreOriginal(themeId: String): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        var changed = false
        val next = installedThemes.map { theme ->
            if (theme.id != themeId || theme.overrides.isEmpty()) {
                theme
            } else {
                changed = true
                theme.copy(
                    overrides = ThemeOverrides(),
                    revision = theme.revision + 1L,
                )
            }
        }
        return if (changed) copy(installedThemes = next) else this
    }

    /** 删除安装项；删除当前主题时在同一次不可变变更中回退内置默认。 */
    fun deleteTheme(themeId: String): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID || findTheme(themeId) == null) {
            return this
        }
        val remaining = installedThemes.filterNot { it.id == themeId }
        return copy(
            activeThemeId = if (activeThemeId == themeId) BUILTIN_THEME_ID else activeThemeId,
            installedThemes = remaining,
        )
    }

    /**
     * 复制主题：以当前已保存的合成效果作为新条目的独立原版，初始无个人改动。
     * 新 ID、别名与安装时间由外部传入，重复或非法 ID 不改变原库。
     */
    fun duplicateTheme(
        themeId: String,
        newThemeId: String,
        installedAt: Long,
        displayName: String = "",
    ): ThemeLibrary {
        if (newThemeId.isBlank() ||
            newThemeId == BUILTIN_THEME_ID ||
            findTheme(newThemeId) != null
        ) {
            return this
        }
        val source = findTheme(themeId) ?: return this
        val name = displayName.filterNot { it.isISOControl() }
            .trim()
            .take(MAX_THEME_DISPLAY_NAME_LENGTH)
            .ifBlank { source.displayName }
        val duplicated = InstalledTheme(
            id = newThemeId,
            displayName = name,
            originalDisplayName = name,
            source = ThemeSource.COPIED,
            installedAt = installedAt,
            revision = 0L,
            original = source.effectiveVisuals(),
            overrides = ThemeOverrides(),
        )
        return copy(installedThemes = orderedInstalledThemes(installedThemes + duplicated))
    }

    /**
     * 逐字段三方合并编辑草稿：未改字段保留并发更新，同字段不同值报告冲突且不写入。
     * 共图开关与来源模式作为一个整体字段参与合并。
     * 调用方应按 [baseRevision] 与起始 [baseOverrides] 传入编辑会话快照。
     */
    fun mergeThemeOverrides(
        themeId: String,
        baseRevision: Long,
        baseOverrides: ThemeOverrides,
        draftOverrides: ThemeOverrides,
    ): ThemeOverridesMergeResult {
        if (themeId == BUILTIN_THEME_ID) {
            return ThemeOverridesMergeResult.ThemeNotEditable
        }
        val theme = findTheme(themeId) ?: return ThemeOverridesMergeResult.ThemeMissing
        val latest = theme.overrides.normalized()
        val base = baseOverrides.normalized()
        val draft = draftOverrides.normalized()
        if (theme.revision == baseRevision) {
            val nextLibrary = withThemeOverrides(themeId, draft)
            return ThemeOverridesMergeResult.Merged(
                library = nextLibrary,
                overrides = draft,
            )
        }

        val conflicts = linkedSetOf<ThemeOverrideField>()
        val merged = ThemeOverrides(
            globalBackground = ThemeBackgroundOverrides(
                light = mergeOverrideField(
                    ThemeOverrideField.GLOBAL_BACKGROUND_LIGHT,
                    base.globalBackground.light,
                    latest.globalBackground.light,
                    draft.globalBackground.light,
                    conflicts,
                ),
                dark = mergeOverrideField(
                    ThemeOverrideField.GLOBAL_BACKGROUND_DARK,
                    base.globalBackground.dark,
                    latest.globalBackground.dark,
                    draft.globalBackground.dark,
                    conflicts,
                ),
                sharing = mergeOverrideField(
                    ThemeOverrideField.GLOBAL_BACKGROUND_SHARING,
                    base.globalBackground.sharing,
                    latest.globalBackground.sharing,
                    draft.globalBackground.sharing,
                    conflicts,
                ),
            ),
            detail = ConversationDetailOverrides(
                light = mergeDetailAppearance(
                    mode = ThemeMode.LIGHT,
                    base = base.detail.light,
                    current = latest.detail.light,
                    draft = draft.detail.light,
                    conflicts = conflicts,
                ),
                dark = mergeDetailAppearance(
                    mode = ThemeMode.DARK,
                    base = base.detail.dark,
                    current = latest.detail.dark,
                    draft = draft.detail.dark,
                    conflicts = conflicts,
                ),
                backgroundSharing = mergeOverrideField(
                    ThemeOverrideField.DETAIL_BACKGROUND_SHARING,
                    base.detail.backgroundSharing,
                    latest.detail.backgroundSharing,
                    draft.detail.backgroundSharing,
                    conflicts,
                ),
                tintFromBackgroundImage = mergeOverrideField(
                    ThemeOverrideField.DETAIL_BACKGROUND_TINT,
                    base.detail.tintFromBackgroundImage,
                    latest.detail.tintFromBackgroundImage,
                    draft.detail.tintFromBackgroundImage,
                    conflicts,
                ),
            ),
        )

        if (conflicts.isNotEmpty()) {
            return ThemeOverridesMergeResult.Conflict(
                themeId = themeId,
                conflictingFields = conflicts,
            )
        }
        val nextLibrary = withThemeOverrides(themeId, merged)
        return ThemeOverridesMergeResult.Merged(
            library = nextLibrary,
            overrides = merged,
        )
    }

    /**
     * 全库引用集合：包含原版、个人改动、共享模式下隐藏的图片。
     * 图片回收与主题包导出都以此为基础，避免误删仍可恢复的文件。
     */
    fun referencedAssets(): Set<ThemeImageReference> =
        installedThemes.flatMap { it.referencedAssets() }.toSet()
}

private fun <T> mergeOverrideField(
    field: ThemeOverrideField,
    base: T,
    current: T,
    draft: T,
    conflicts: MutableSet<ThemeOverrideField>,
): T {
    return when {
        draft == base -> current
        current == base -> draft
        draft == current -> draft
        else -> {
            conflicts += field
            current
        }
    }
}

private fun mergeDetailAppearance(
    mode: ThemeMode,
    base: ConversationDetailAppearanceOverrides,
    current: ConversationDetailAppearanceOverrides,
    draft: ConversationDetailAppearanceOverrides,
    conflicts: MutableSet<ThemeOverrideField>,
): ConversationDetailAppearanceOverrides {
    fun field(lightField: ThemeOverrideField, darkField: ThemeOverrideField): ThemeOverrideField =
        if (mode == ThemeMode.LIGHT) lightField else darkField

    return ConversationDetailAppearanceOverrides(
        receivedTextColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_RECEIVED_TEXT_COLOR,
                ThemeOverrideField.DETAIL_DARK_RECEIVED_TEXT_COLOR,
            ),
            base.receivedTextColor,
            current.receivedTextColor,
            draft.receivedTextColor,
            conflicts,
        ),
        sentTextColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_SENT_TEXT_COLOR,
                ThemeOverrideField.DETAIL_DARK_SENT_TEXT_COLOR,
            ),
            base.sentTextColor,
            current.sentTextColor,
            draft.sentTextColor,
            conflicts,
        ),
        receivedBubbleColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_RECEIVED_BUBBLE_COLOR,
                ThemeOverrideField.DETAIL_DARK_RECEIVED_BUBBLE_COLOR,
            ),
            base.receivedBubbleColor,
            current.receivedBubbleColor,
            draft.receivedBubbleColor,
            conflicts,
        ),
        sentBubbleColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_SENT_BUBBLE_COLOR,
                ThemeOverrideField.DETAIL_DARK_SENT_BUBBLE_COLOR,
            ),
            base.sentBubbleColor,
            current.sentBubbleColor,
            draft.sentBubbleColor,
            conflicts,
        ),
        inputBackgroundColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_INPUT_BACKGROUND_COLOR,
                ThemeOverrideField.DETAIL_DARK_INPUT_BACKGROUND_COLOR,
            ),
            base.inputBackgroundColor,
            current.inputBackgroundColor,
            draft.inputBackgroundColor,
            conflicts,
        ),
        background = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_BACKGROUND,
                ThemeOverrideField.DETAIL_DARK_BACKGROUND,
            ),
            base.background,
            current.background,
            draft.background,
            conflicts,
        ),
    )
}

internal fun orderedInstalledThemes(themes: List<InstalledTheme>): List<InstalledTheme> {
    val builtin = themes.firstOrNull { it.id == BUILTIN_THEME_ID }
    val others = themes
        .filterNot { it.id == BUILTIN_THEME_ID }
        .sortedByDescending { it.installedAt }
    return listOfNotNull(builtin) + others
}

/** 个人阅读偏好跨主题共用，不进入主题包或恢复原版流程。 */
@JsonClass(generateAdapter = true)
data class ReadingPreferences(
    val showSimInfo: Boolean = true,
    val inputPlaceholder: String = DEFAULT_CONVERSATION_INPUT_PLACEHOLDER,
    val textScale: Float = DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE,
) {
    fun normalized(): ReadingPreferences {
        val normalizedPlaceholder = inputPlaceholder
            .trim()
            .take(MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH)
            .ifEmpty { DEFAULT_CONVERSATION_INPUT_PLACEHOLDER }
        val normalizedScale = textScale
            .takeIf { it.isFinite() }
            ?.coerceIn(
                MIN_CONVERSATION_DETAIL_TEXT_SCALE,
                MAX_CONVERSATION_DETAIL_TEXT_SCALE,
            )
            ?: DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
        return copy(
            inputPlaceholder = normalizedPlaceholder,
            textScale = normalizedScale,
        )
    }
}

@JsonClass(generateAdapter = true)
data class InstalledTheme(
    val id: String,
    val displayName: String,
    val originalDisplayName: String = displayName,
    val source: ThemeSource = ThemeSource.CREATED,
    val installedAt: Long = 0L,
    val revision: Long = 0L,
    val original: ThemeVisuals = ThemeVisuals(),
    val overrides: ThemeOverrides = ThemeOverrides(),
) {
    /** 是否存在个人视觉改动；仅阅读偏好变化不会置真。 */
    val hasVisualOverrides: Boolean
        get() = !overrides.isEmpty()

    companion object {
        fun builtin(): InstalledTheme = InstalledTheme(
            id = BUILTIN_THEME_ID,
            displayName = BUILTIN_THEME_DISPLAY_NAME,
            originalDisplayName = BUILTIN_THEME_DISPLAY_NAME,
            source = ThemeSource.BUILTIN,
        )
    }
}

/** 主题原版的完整视觉配置，也是主题包中公开配置的来源。 */
@JsonClass(generateAdapter = true)
data class ThemeVisuals(
    val colorSource: ThemeColorSource = ThemeColorSource(),
    val globalBackground: ThemeBackgrounds = ThemeBackgrounds.none(),
    val detail: ConversationDetailVisuals = ConversationDetailVisuals(),
) {
    fun referencedAssets(): Set<ThemeImageReference> =
        globalBackground.referencedAssets() + detail.referencedAssets()
}

/**
 * 配色来源：系统动态色或固定种子；固定种子可让日夜共用同一颜色或分别调整。
 * [paletteVersion] 固定颜色生成算法版本，换机后按同一版本还原配色。
 */
@JsonClass(generateAdapter = true)
data class ThemeColorSource(
    val kind: ThemeColorSourceKind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
    val paletteVersion: Int = 1,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
)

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
 * 另一套模式的图片仍保存在模型中，供恢复、回收和导出判断使用。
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

private fun InstalledTheme.normalized(): InstalledTheme {
    val normalizedOriginalName = originalDisplayName.normalizedDisplayName(displayName)
    val normalizedAlias = displayName.normalizedDisplayName(normalizedOriginalName)
    return copy(
        displayName = normalizedAlias,
        originalDisplayName = normalizedOriginalName,
        original = original.normalized(),
        overrides = overrides.normalized(),
    )
}

private fun String.normalizedDisplayName(fallback: String): String {
    val cleaned = filterNot { it.isISOControl() }
        .trim()
        .take(MAX_THEME_DISPLAY_NAME_LENGTH)
    if (cleaned.isNotEmpty()) {
        return cleaned
    }
    val fallbackCleaned = fallback.filterNot { it.isISOControl() }
        .trim()
        .take(MAX_THEME_DISPLAY_NAME_LENGTH)
    return fallbackCleaned.ifEmpty { UNNAMED_THEME_DISPLAY_NAME }
}

private fun ThemeVisuals.normalized(): ThemeVisuals = copy(
    colorSource = colorSource.normalized(),
    globalBackground = globalBackground.normalized(),
    detail = detail.normalized(),
)

private fun ThemeColorSource.normalized(): ThemeColorSource {
    return when (kind) {
        ThemeColorSourceKind.SYSTEM_DYNAMIC -> ThemeColorSource()
        ThemeColorSourceKind.FIXED_SEED -> {
            val light = lightSeedColor
            if (light == null) {
                ThemeColorSource()
            } else {
                copy(
                    paletteVersion = paletteVersion.coerceAtLeast(1),
                    darkSeedColor = darkSeedColor ?: light,
                )
            }
        }
    }
}

private fun ThemeBackgrounds.normalized(): ThemeBackgrounds {
    val same = useSameBackgroundImage
    return copy(
        light = light.normalizedOriginal(),
        dark = dark.normalizedOriginal(),
        sharedBackgroundImageMode = if (same) sharedBackgroundImageMode else ThemeMode.LIGHT,
    )
}

// 原版中的非法图片降级为无图，避免回退到全局后意外显示其他图片。
private fun ThemeBackground.normalizedOriginal(): ThemeBackground {
    if (kind != ThemeBackgroundKind.IMAGE) {
        return copy(image = null)
    }
    val normalized = image.normalizedOrNull() ?: return ThemeBackground.none()
    return ThemeBackground.image(normalized)
}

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

private fun ThemeBackground.referencedAsset(): ThemeImageReference? =
    if (kind == ThemeBackgroundKind.IMAGE) {
        image?.takeIf { isValidPersistedThemeAssetId(it.assetId) }
    } else {
        null
    }
