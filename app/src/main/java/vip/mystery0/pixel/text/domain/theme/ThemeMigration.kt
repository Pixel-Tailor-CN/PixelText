package vip.mystery0.pixel.text.domain.theme

/** 旧版单套详情配置到主题库的迁移入口。 */
object ThemeMigration {
    /**
     * 已有新库时原样返回，避免重复导入。
     * 首次迁移写入、重读校验与失败重试由数据层负责；本入口只处理纯领域转换。
     */
    fun migrate(
        legacy: ThemeConfiguration,
        existingLibrary: ThemeLibrary?,
        newThemeId: String,
        installedAt: Long,
    ): ThemeLibrary = existingLibrary ?: legacy.toInitialLibrary(newThemeId, installedAt)
}

/** 旧版默认视觉：详情无图、无自定义色。仅调整阅读偏好时不应新增主题。 */
private val LEGACY_DEFAULT_VISUALS = ThemeVisuals(
    detail = ConversationDetailVisuals(
        backgrounds = ThemeBackgrounds.none(),
    ),
)

fun ThemeConfiguration.hasVisualCustomization(): Boolean {
    requireSupportedSchemaVersion()
    return normalized().conversationDetail.toThemeVisuals() != LEGACY_DEFAULT_VISUALS
}

/**
 * 把 v1 配置转换为初始主题库：先提取个人阅读偏好，
 * 有视觉定制时再保存为一个已启用条目；ID 与安装时间由外部传入。
 *
 * 版本校验必须先于 [normalized]，否则旧版本号会被改写，
 * 导致不支持的配置被静默当作当前版本迁移。
 */
fun ThemeConfiguration.toInitialLibrary(id: String, installedAt: Long): ThemeLibrary {
    require(id.isNotBlank()) { "migrated theme id must not be blank" }
    require(id != BUILTIN_THEME_ID) { "migrated theme id must not reuse builtin id" }
    requireSupportedSchemaVersion()

    val module = normalized().conversationDetail
    val readingPreferences = ReadingPreferences(
        showSimInfo = module.showSimInfo,
        inputPlaceholder = module.inputPlaceholder,
        textScale = module.textScale,
    ).normalized()
    val visuals = module.toThemeVisuals()
    if (visuals == LEGACY_DEFAULT_VISUALS) {
        return ThemeLibrary(readingPreferences = readingPreferences)
    }

    val migrated = InstalledTheme(
        id = id,
        displayName = MIGRATED_THEME_DISPLAY_NAME,
        originalDisplayName = MIGRATED_THEME_DISPLAY_NAME,
        source = ThemeSource.MIGRATED,
        installedAt = installedAt,
        revision = 0L,
        original = visuals,
        overrides = ThemeOverrides(),
    )
    return ThemeLibrary(
        activeThemeId = id,
        readingPreferences = readingPreferences,
        installedThemes = orderedInstalledThemes(
            listOf(InstalledTheme.builtin(), migrated),
        ),
    )
}

private fun ThemeConfiguration.requireSupportedSchemaVersion() {
    require(schemaVersion == CURRENT_THEME_SCHEMA_VERSION) {
        "unsupported legacy theme schema version=$schemaVersion"
    }
}

private fun ConversationDetailThemeModule.toThemeVisuals(): ThemeVisuals =
    ThemeVisuals(
        colorSource = ThemeColorSource(),
        globalBackground = ThemeBackgrounds.none(),
        detail = ConversationDetailVisuals(
            light = light.toDetailColors(),
            dark = dark.toDetailColors(),
            backgrounds = ThemeBackgrounds(
                light = light.backgroundImage.toThemeBackground(),
                dark = dark.backgroundImage.toThemeBackground(),
                useSameBackgroundImage = useSameBackgroundImage,
                // 关闭共图时残留的来源模式没有可见效果，不属于独立视觉定制。
                sharedBackgroundImageMode = if (useSameBackgroundImage) {
                    sharedBackgroundImageMode
                } else {
                    ThemeMode.LIGHT
                },
            ),
            tintFromBackgroundImage = generateColorsFromBackgroundImage,
        ),
    )

private fun ConversationDetailAppearance.toDetailColors(): ConversationDetailColors =
    ConversationDetailColors(
        receivedTextColor = receivedTextColor,
        sentTextColor = sentTextColor,
        receivedBubbleColor = receivedBubbleColor,
        sentBubbleColor = sentBubbleColor,
        inputBackgroundColor = inputBackgroundColor,
    )

// 旧库默认无背景保持无图，不转换为“继承全局”，以免升级后外观变化。
private fun ThemeImageReference?.toThemeBackground(): ThemeBackground =
    if (this == null) ThemeBackground.none() else ThemeBackground.image(this)
