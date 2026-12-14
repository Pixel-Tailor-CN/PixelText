package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonClass

const val CURRENT_THEME_LIBRARY_SCHEMA_VERSION = 1
const val BUILTIN_THEME_ID = "builtin"
const val BUILTIN_THEME_DISPLAY_NAME = "Pixel Text 默认"
const val MIGRATED_THEME_DISPLAY_NAME = "我的原主题"
const val MAX_THEME_DISPLAY_NAME_LENGTH = 64
const val MAX_THEME_AUTHOR_LENGTH = 64
const val MAX_THEME_DESCRIPTION_LENGTH = 500
const val MAX_THEME_SOURCE_LENGTH = 256

private const val UNNAMED_THEME_DISPLAY_NAME = "未命名主题"

/** 应用外观模式，默认跟随系统；切换主题不改变该偏好。 */
@JsonClass(generateAdapter = false)
enum class ThemeModePreference { FOLLOW_SYSTEM, LIGHT, DARK }

/** 安装项来源，仅用于本机展示与迁移判断，不参与视觉解析。 */
@JsonClass(generateAdapter = false)
enum class ThemeSource { BUILTIN, CREATED, IMPORTED, COPIED, MIGRATED }

/** 主题公开信息，与本地显示别名严格分离；恢复原版和重命名都不改这里。 */
@JsonClass(generateAdapter = true)
data class ThemePublicInfo(
    val author: String? = null,
    val description: String? = null,
    val source: String? = null,
) {
    fun normalized(): ThemePublicInfo = copy(
        author = author.normalizedPublicText(MAX_THEME_AUTHOR_LENGTH),
        description = description.normalizedPublicText(MAX_THEME_DESCRIPTION_LENGTH),
        source = source.normalizedPublicText(MAX_THEME_SOURCE_LENGTH),
    )
}

/**
 * 主题库的本地权威模型。
 *
 * [installedThemes] 中内置默认固定为第一项，其余按安装时间倒序。
 * 持久化读写前应调用 [normalized] 校验库版本、安装 ID 与内置完整性。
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
     * 校验库版本、安装 ID 唯一性与内置完整性，然后做局部规范化。
     * 版本校验必须先于默认值填充；空白/重复 ID、伪造内置项应显式失败，
     * 不能悄悄丢弃其他安装项或把损坏库交给写入路径。
     */
    fun normalized(): ThemeLibrary {
        require(schemaVersion == CURRENT_THEME_LIBRARY_SCHEMA_VERSION) {
            "unsupported theme library schema version=$schemaVersion"
        }
        val ids = installedThemes.map { it.id }
        require(ids.all { it.isNotBlank() }) {
            "theme id must not be blank"
        }
        require(ids.size == ids.toSet().size) {
            "duplicate theme id"
        }
        // 保留项与内置来源必须在校验原始解码数据时完成，
        // 不能先清洗名称、图片或顶层继承后再与内置项比较。
        require(
            installedThemes
                .filter { it.id == BUILTIN_THEME_ID }
                .all { it == InstalledTheme.builtin() },
        ) {
            "builtin theme must not be customized"
        }
        require(
            installedThemes
                .filter { it.source == ThemeSource.BUILTIN }
                .all { it.id == BUILTIN_THEME_ID },
        ) {
            "builtin source is reserved for builtin theme"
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
     * 重命名只改本地显示别名，不修改公开原名或公开信息，恢复原版后别名仍保留。
     * 内置默认不可重命名。
     */
    fun renameTheme(themeId: String, displayName: String): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        val alias = displayName.normalizedDisplayAlias()
        if (alias.isEmpty()) {
            return this
        }
        return updateTheme(themeId) { theme ->
            if (theme.displayName == alias) {
                theme
            } else {
                theme.copy(displayName = alias)
            }
        }
    }

    /**
     * 以当前个人改动为基做局部编辑，未触及的字段与其他模式保持不变。
     * 内容未变化时不提升修订号；内置默认不可直接改写。
     */
    fun updateThemeOverrides(
        themeId: String,
        transform: (ThemeOverrides) -> ThemeOverrides,
    ): ThemeLibrary {
        if (themeId == BUILTIN_THEME_ID) {
            return this
        }
        return updateTheme(themeId) { theme ->
            val updated = transform(theme.overrides).normalized()
            if (updated == theme.overrides) {
                theme
            } else {
                theme.copy(
                    overrides = updated,
                    revision = theme.revision + 1L,
                )
            }
        }
    }

    /** 全量写入个人改动；正常编辑应优先使用 [updateThemeOverrides] 保留其他模式。 */
    fun withThemeOverrides(themeId: String, overrides: ThemeOverrides): ThemeLibrary =
        updateThemeOverrides(themeId) { overrides }

    /** 仅清除指定模式下的列表改动，保留另一模式、共图设置和其他分区改动。 */
    fun restoreListAppearance(themeId: String, mode: ThemeMode): ThemeLibrary =
        updateThemeOverrides(themeId) { current ->
            when (mode) {
                ThemeMode.LIGHT -> current.copy(
                    list = current.list.copy(light = ConversationListAppearanceOverrides()),
                )
                ThemeMode.DARK -> current.copy(
                    list = current.list.copy(dark = ConversationListAppearanceOverrides()),
                )
            }
        }

    /** 仅清除指定模式下的详情改动，保留另一模式、共图设置和其他分区改动。 */
    fun restoreDetailAppearance(themeId: String, mode: ThemeMode): ThemeLibrary =
        updateThemeOverrides(themeId) { current ->
            when (mode) {
                ThemeMode.LIGHT -> current.copy(
                    detail = current.detail.copy(
                        light = ConversationDetailAppearanceOverrides(),
                    ),
                )
                ThemeMode.DARK -> current.copy(
                    detail = current.detail.copy(
                        dark = ConversationDetailAppearanceOverrides(),
                    ),
                )
            }
        }

    /** 仅清除指定模式的种子色改动，保留另一模式种子与配色来源选择。 */
    fun restoreColorSeed(themeId: String, mode: ThemeMode): ThemeLibrary =
        updateThemeOverrides(themeId) { current ->
            when (mode) {
                ThemeMode.LIGHT -> current.copy(
                    colorSource = current.colorSource.copy(lightSeedColor = null),
                )
                ThemeMode.DARK -> current.copy(
                    colorSource = current.colorSource.copy(darkSeedColor = null),
                )
            }
        }

    /** 清除全部全局配色来源改动，保留种子原版值。 */
    fun restoreColorSource(themeId: String): ThemeLibrary =
        updateThemeOverrides(themeId) { current ->
            current.copy(colorSource = ThemeColorSourceOverrides())
        }

    /** 恢复整个原版：清空个人视觉改动，保留显示别名、公开信息和阅读偏好。 */
    fun restoreOriginal(themeId: String): ThemeLibrary =
        updateThemeOverrides(themeId) { ThemeOverrides() }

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
     * 共图时只保留实际展示图，隐藏的个人图片不会进入副本。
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
        val name = displayName.normalizedDisplayAlias().ifBlank { source.displayName }
        val duplicated = InstalledTheme(
            id = newThemeId,
            displayName = name,
            originalDisplayName = name,
            publicInfo = source.publicInfo.normalized(),
            source = ThemeSource.COPIED,
            installedAt = installedAt,
            revision = 0L,
            original = source.effectiveVisuals()
                .normalized()
                .toIndependentOriginal(),
            overrides = ThemeOverrides(),
        )
        return copy(installedThemes = orderedInstalledThemes(installedThemes + duplicated))
    }

    /**
     * 逐字段三方合并编辑草稿：未改字段保留并发更新，同字段不同值报告冲突且不写入。
     * 共图开关与来源模式、整体配色来源修改均按字段参与合并。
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
            val nextLibrary = updateThemeOverrides(themeId) { draft }
            return ThemeOverridesMergeResult.Merged(
                library = nextLibrary,
                overrides = draft,
            )
        }

        val conflicts = linkedSetOf<ThemeOverrideField>()
        val merged = ThemeOverrides(
            colorSource = ThemeColorSourceOverrides(
                kind = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_KIND,
                    base.colorSource.kind,
                    latest.colorSource.kind,
                    draft.colorSource.kind,
                    conflicts,
                ),
                paletteStyle = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_PALETTE_STYLE,
                    base.colorSource.paletteStyle,
                    latest.colorSource.paletteStyle,
                    draft.colorSource.paletteStyle,
                    conflicts,
                ),
                contrastLevel = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_CONTRAST_LEVEL,
                    base.colorSource.contrastLevel,
                    latest.colorSource.contrastLevel,
                    draft.colorSource.contrastLevel,
                    conflicts,
                ),
                amoledDark = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_AMOLED_DARK,
                    base.colorSource.amoledDark,
                    latest.colorSource.amoledDark,
                    draft.colorSource.amoledDark,
                    conflicts,
                ),
                useSameSeed = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_USE_SAME_SEED,
                    base.colorSource.useSameSeed,
                    latest.colorSource.useSameSeed,
                    draft.colorSource.useSameSeed,
                    conflicts,
                ),
                lightSeedColor = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_LIGHT_SEED,
                    base.colorSource.lightSeedColor,
                    latest.colorSource.lightSeedColor,
                    draft.colorSource.lightSeedColor,
                    conflicts,
                ),
                darkSeedColor = mergeOverrideField(
                    ThemeOverrideField.COLOR_SOURCE_DARK_SEED,
                    base.colorSource.darkSeedColor,
                    latest.colorSource.darkSeedColor,
                    draft.colorSource.darkSeedColor,
                    conflicts,
                ),
            ),
            shapes = ThemeShapesOverrides(
                bubbleCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_BUBBLE_CORNER,
                    base.shapes.bubbleCornerDp,
                    latest.shapes.bubbleCornerDp,
                    draft.shapes.bubbleCornerDp,
                    conflicts,
                ),
                bubbleTailStyle = mergeOverrideField(
                    ThemeOverrideField.SHAPES_BUBBLE_TAIL_STYLE,
                    base.shapes.bubbleTailStyle,
                    latest.shapes.bubbleTailStyle,
                    draft.shapes.bubbleTailStyle,
                    conflicts,
                ),
                bubbleTailCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_BUBBLE_TAIL_CORNER,
                    base.shapes.bubbleTailCornerDp,
                    latest.shapes.bubbleTailCornerDp,
                    draft.shapes.bubbleTailCornerDp,
                    conflicts,
                ),
                cardCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_CARD_CORNER,
                    base.shapes.cardCornerDp,
                    latest.shapes.cardCornerDp,
                    draft.shapes.cardCornerDp,
                    conflicts,
                ),
                inputCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_INPUT_CORNER,
                    base.shapes.inputCornerDp,
                    latest.shapes.inputCornerDp,
                    draft.shapes.inputCornerDp,
                    conflicts,
                ),
                containerCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_CONTAINER_CORNER,
                    base.shapes.containerCornerDp,
                    latest.shapes.containerCornerDp,
                    draft.shapes.containerCornerDp,
                    conflicts,
                ),
                buttonCornerDp = mergeOverrideField(
                    ThemeOverrideField.SHAPES_BUTTON_CORNER,
                    base.shapes.buttonCornerDp,
                    latest.shapes.buttonCornerDp,
                    draft.shapes.buttonCornerDp,
                    conflicts,
                ),
                avatarShape = mergeOverrideField(
                    ThemeOverrideField.SHAPES_AVATAR_SHAPE,
                    base.shapes.avatarShape,
                    latest.shapes.avatarShape,
                    draft.shapes.avatarShape,
                    conflicts,
                ),
            ),
            typography = ThemeTypographyOverrides(
                fontScale = mergeOverrideField(
                    ThemeOverrideField.TYPOGRAPHY_FONT_SCALE,
                    base.typography.fontScale,
                    latest.typography.fontScale,
                    draft.typography.fontScale,
                    conflicts,
                ),
                lineHeightMultiplier = mergeOverrideField(
                    ThemeOverrideField.TYPOGRAPHY_LINE_HEIGHT,
                    base.typography.lineHeightMultiplier,
                    latest.typography.lineHeightMultiplier,
                    draft.typography.lineHeightMultiplier,
                    conflicts,
                ),
            ),
            chrome = ThemeChromeOverrides(
                fabShape = mergeOverrideField(
                    ThemeOverrideField.CHROME_FAB_SHAPE,
                    base.chrome.fabShape,
                    latest.chrome.fabShape,
                    draft.chrome.fabShape,
                    conflicts,
                ),
                fabColorRole = mergeOverrideField(
                    ThemeOverrideField.CHROME_FAB_COLOR_ROLE,
                    base.chrome.fabColorRole,
                    latest.chrome.fabColorRole,
                    draft.chrome.fabColorRole,
                    conflicts,
                ),
                surfaceBlend = mergeOverrideField(
                    ThemeOverrideField.CHROME_SURFACE_BLEND,
                    base.chrome.surfaceBlend,
                    latest.chrome.surfaceBlend,
                    draft.chrome.surfaceBlend,
                    conflicts,
                ),
            ),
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
            list = ConversationListOverrides(
                light = mergeListAppearance(
                    mode = ThemeMode.LIGHT,
                    base = base.list.light,
                    current = latest.list.light,
                    draft = draft.list.light,
                    conflicts = conflicts,
                ),
                dark = mergeListAppearance(
                    mode = ThemeMode.DARK,
                    base = base.list.dark,
                    current = latest.list.dark,
                    draft = draft.list.dark,
                    conflicts = conflicts,
                ),
                backgroundSharing = mergeOverrideField(
                    ThemeOverrideField.LIST_BACKGROUND_SHARING,
                    base.list.backgroundSharing,
                    latest.list.backgroundSharing,
                    draft.list.backgroundSharing,
                    conflicts,
                ),
                layoutStyle = mergeOverrideField(
                    ThemeOverrideField.LIST_LAYOUT_STYLE,
                    base.list.layoutStyle,
                    latest.list.layoutStyle,
                    draft.list.layoutStyle,
                    conflicts,
                ),
                cardCornerDp = mergeOverrideField(
                    ThemeOverrideField.LIST_CARD_CORNER,
                    base.list.cardCornerDp,
                    latest.list.cardCornerDp,
                    draft.list.cardCornerDp,
                    conflicts,
                ),
                density = mergeOverrideField(
                    ThemeOverrideField.LIST_DENSITY,
                    base.list.density,
                    latest.list.density,
                    draft.list.density,
                    conflicts,
                ),
                dividerStyle = mergeOverrideField(
                    ThemeOverrideField.LIST_DIVIDER_STYLE,
                    base.list.dividerStyle,
                    latest.list.dividerStyle,
                    draft.list.dividerStyle,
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
                bubbleStyle = mergeOverrideField(
                    ThemeOverrideField.DETAIL_BUBBLE_STYLE,
                    base.detail.bubbleStyle,
                    latest.detail.bubbleStyle,
                    draft.detail.bubbleStyle,
                    conflicts,
                ),
                bubbleOpacity = mergeOverrideField(
                    ThemeOverrideField.DETAIL_BUBBLE_OPACITY,
                    base.detail.bubbleOpacity,
                    latest.detail.bubbleOpacity,
                    draft.detail.bubbleOpacity,
                    conflicts,
                ),
                bubbleDensity = mergeOverrideField(
                    ThemeOverrideField.DETAIL_BUBBLE_DENSITY,
                    base.detail.bubbleDensity,
                    latest.detail.bubbleDensity,
                    draft.detail.bubbleDensity,
                    conflicts,
                ),
                inputBorderEnabled = mergeOverrideField(
                    ThemeOverrideField.DETAIL_INPUT_BORDER_ENABLED,
                    base.detail.inputBorderEnabled,
                    latest.detail.inputBorderEnabled,
                    draft.detail.inputBorderEnabled,
                    conflicts,
                ),
                inputBackgroundOpacity = mergeOverrideField(
                    ThemeOverrideField.DETAIL_INPUT_BACKGROUND_OPACITY,
                    base.detail.inputBackgroundOpacity,
                    latest.detail.inputBackgroundOpacity,
                    draft.detail.inputBackgroundOpacity,
                    conflicts,
                ),
                metaStyle = mergeOverrideField(
                    ThemeOverrideField.DETAIL_META_STYLE,
                    base.detail.metaStyle,
                    latest.detail.metaStyle,
                    draft.detail.metaStyle,
                    conflicts,
                ),
                metaBackdropOpacity = mergeOverrideField(
                    ThemeOverrideField.DETAIL_META_BACKDROP_OPACITY,
                    base.detail.metaBackdropOpacity,
                    latest.detail.metaBackdropOpacity,
                    draft.detail.metaBackdropOpacity,
                    conflicts,
                ),
                smartCardStyle = mergeOverrideField(
                    ThemeOverrideField.DETAIL_SMART_CARD_STYLE,
                    base.detail.smartCardStyle,
                    latest.detail.smartCardStyle,
                    draft.detail.smartCardStyle,
                    conflicts,
                ),
                smartCardOpacity = mergeOverrideField(
                    ThemeOverrideField.DETAIL_SMART_CARD_OPACITY,
                    base.detail.smartCardOpacity,
                    latest.detail.smartCardOpacity,
                    draft.detail.smartCardOpacity,
                    conflicts,
                ),
                inputPlaceholder = mergeOverrideField(
                    ThemeOverrideField.DETAIL_INPUT_PLACEHOLDER,
                    base.detail.inputPlaceholder,
                    latest.detail.inputPlaceholder,
                    draft.detail.inputPlaceholder,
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
        val nextLibrary = updateThemeOverrides(themeId) { merged }
        return ThemeOverridesMergeResult.Merged(
            library = nextLibrary,
            overrides = merged,
        )
    }

    /**
     * 全库引用集合，仅供本机持久化、备份与图片回收判断。
     * 它包含原版、个人改动及共图隐藏槽位，绝不可直接作为主题包导出图集合；
     * 导出必须按选中版本的实际展示图另行解析。
     */
    fun referencedAssets(): Set<ThemeImageReference> =
        installedThemes.flatMap { it.referencedAssets() }.toSet()

    private fun updateTheme(
        themeId: String,
        transform: (InstalledTheme) -> InstalledTheme,
    ): ThemeLibrary {
        var changed = false
        val next = installedThemes.map { theme ->
            if (theme.id != themeId) {
                theme
            } else {
                val updated = transform(theme)
                if (updated == theme) {
                    theme
                } else {
                    changed = true
                    updated
                }
            }
        }
        return if (changed) copy(installedThemes = next) else this
    }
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

private fun mergeListAppearance(
    mode: ThemeMode,
    base: ConversationListAppearanceOverrides,
    current: ConversationListAppearanceOverrides,
    draft: ConversationListAppearanceOverrides,
    conflicts: MutableSet<ThemeOverrideField>,
): ConversationListAppearanceOverrides {
    fun field(lightField: ThemeOverrideField, darkField: ThemeOverrideField): ThemeOverrideField =
        if (mode == ThemeMode.LIGHT) lightField else darkField

    return ConversationListAppearanceOverrides(
        rowBackgroundColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_ROW_BACKGROUND_COLOR,
                ThemeOverrideField.LIST_DARK_ROW_BACKGROUND_COLOR,
            ),
            base.rowBackgroundColor,
            current.rowBackgroundColor,
            draft.rowBackgroundColor,
            conflicts,
        ),
        rowBackgroundOpacity = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_ROW_BACKGROUND_OPACITY,
                ThemeOverrideField.LIST_DARK_ROW_BACKGROUND_OPACITY,
            ),
            base.rowBackgroundOpacity,
            current.rowBackgroundOpacity,
            draft.rowBackgroundOpacity,
            conflicts,
        ),
        senderColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_SENDER_COLOR,
                ThemeOverrideField.LIST_DARK_SENDER_COLOR,
            ),
            base.senderColor,
            current.senderColor,
            draft.senderColor,
            conflicts,
        ),
        summaryColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_SUMMARY_COLOR,
                ThemeOverrideField.LIST_DARK_SUMMARY_COLOR,
            ),
            base.summaryColor,
            current.summaryColor,
            draft.summaryColor,
            conflicts,
        ),
        timestampColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_TIMESTAMP_COLOR,
                ThemeOverrideField.LIST_DARK_TIMESTAMP_COLOR,
            ),
            base.timestampColor,
            current.timestampColor,
            draft.timestampColor,
            conflicts,
        ),
        unreadIndicatorColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_UNREAD_INDICATOR_COLOR,
                ThemeOverrideField.LIST_DARK_UNREAD_INDICATOR_COLOR,
            ),
            base.unreadIndicatorColor,
            current.unreadIndicatorColor,
            draft.unreadIndicatorColor,
            conflicts,
        ),
        selectedRowBackgroundColor = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_SELECTED_ROW_COLOR,
                ThemeOverrideField.LIST_DARK_SELECTED_ROW_COLOR,
            ),
            base.selectedRowBackgroundColor,
            current.selectedRowBackgroundColor,
            draft.selectedRowBackgroundColor,
            conflicts,
        ),
        background = mergeOverrideField(
            field(
                ThemeOverrideField.LIST_LIGHT_BACKGROUND,
                ThemeOverrideField.LIST_DARK_BACKGROUND,
            ),
            base.background,
            current.background,
            draft.background,
            conflicts,
        ),
    )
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
        receivedBubbleBorderColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_RECEIVED_BUBBLE_BORDER_COLOR,
                ThemeOverrideField.DETAIL_DARK_RECEIVED_BUBBLE_BORDER_COLOR,
            ),
            base.receivedBubbleBorderColor,
            current.receivedBubbleBorderColor,
            draft.receivedBubbleBorderColor,
            conflicts,
        ),
        sentBubbleBorderColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_SENT_BUBBLE_BORDER_COLOR,
                ThemeOverrideField.DETAIL_DARK_SENT_BUBBLE_BORDER_COLOR,
            ),
            base.sentBubbleBorderColor,
            current.sentBubbleBorderColor,
            draft.sentBubbleBorderColor,
            conflicts,
        ),
        linkColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_LINK_COLOR,
                ThemeOverrideField.DETAIL_DARK_LINK_COLOR,
            ),
            base.linkColor,
            current.linkColor,
            draft.linkColor,
            conflicts,
        ),
        metaTextColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_META_TEXT_COLOR,
                ThemeOverrideField.DETAIL_DARK_META_TEXT_COLOR,
            ),
            base.metaTextColor,
            current.metaTextColor,
            draft.metaTextColor,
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
        sendButtonColor = mergeOverrideField(
            field(
                ThemeOverrideField.DETAIL_LIGHT_SEND_BUTTON_COLOR,
                ThemeOverrideField.DETAIL_DARK_SEND_BUTTON_COLOR,
            ),
            base.sendButtonColor,
            current.sendButtonColor,
            draft.sendButtonColor,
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
            .takeUnicodeCodePoints(MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH)
            .trim()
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
    val publicInfo: ThemePublicInfo = ThemePublicInfo(),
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

private fun InstalledTheme.normalized(): InstalledTheme {
    val normalizedOriginalName = originalDisplayName.normalizedThemeName(displayName)
    val normalizedAlias = displayName.normalizedThemeName(normalizedOriginalName)
    return copy(
        displayName = normalizedAlias,
        originalDisplayName = normalizedOriginalName,
        publicInfo = publicInfo.normalized(),
        original = original.normalized(),
        overrides = overrides.normalized(),
    )
}

private fun String.normalizedThemeName(fallback: String): String {
    val cleaned = filterNot { it.isISOControl() }
        .trim()
        .takeUnicodeCodePoints(MAX_THEME_DISPLAY_NAME_LENGTH)
        .trim()
    if (cleaned.isNotEmpty()) {
        return cleaned
    }
    val fallbackCleaned = fallback.normalizedDisplayAlias()
    return fallbackCleaned.ifEmpty { UNNAMED_THEME_DISPLAY_NAME }
}

private fun String.normalizedDisplayAlias(): String =
    filterNot { it.isISOControl() }
        .trim()
        .takeUnicodeCodePoints(MAX_THEME_DISPLAY_NAME_LENGTH)
        .trim()

private fun String?.normalizedPublicText(maxLength: Int): String? =
    this
        ?.filterNot { it.isISOControl() }
        ?.trim()
        ?.takeUnicodeCodePoints(maxLength)
        ?.trim()
        ?.ifEmpty { null }

/** 按 Unicode 码点截断，避免拆开代理对或保留孤立代理。 */
internal fun String.takeUnicodeCodePoints(maxCodePoints: Int): String {
    if (maxCodePoints <= 0) {
        return ""
    }
    val builder = StringBuilder(length)
    var count = 0
    var index = 0
    while (index < length && count < maxCodePoints) {
        val codePoint = codePointAt(index)
        val charCount = Character.charCount(codePoint)
        if (codePoint in 0xD800..0xDFFF) {
            index += charCount
            continue
        }
        builder.appendCodePoint(codePoint)
        count++
        index += charCount
    }
    return builder.toString()
}
