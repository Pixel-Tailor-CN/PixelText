package vip.mystery0.pixel.text.data.theme

import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailThemeModule
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditField
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.orderedInstalledThemes

internal const val LEGACY_CREATED_THEME_DISPLAY_NAME = "我的主题"

/**
 * 旧详情自定义页仍以单套 [ThemeConfiguration] 读写。这里把它投影到新库指定主题，
 * 并在写回时只应用阅读偏好与详情字段差异，避免覆盖列表、全局、另一模式与隐藏原图。
 */
internal fun ThemeLibrary.toLegacyConfiguration(): ThemeConfiguration =
    toLegacyConfiguration(activeTheme().id)
        ?: error("active theme missing from theme library")

internal fun ThemeLibrary.toLegacyConfiguration(themeId: String): ThemeConfiguration? {
    val theme = findTheme(themeId) ?: return null
    val visuals = theme.effectiveVisuals()
    return ThemeConfiguration(
        conversationDetail = ConversationDetailThemeModule(
            light = visuals.detail.light.toLegacyAppearance(
                visuals.detail.backgrounds.light,
            ),
            dark = visuals.detail.dark.toLegacyAppearance(
                visuals.detail.backgrounds.dark,
            ),
            useSameBackgroundImage = visuals.detail.backgrounds.useSameBackgroundImage,
            sharedBackgroundImageMode = visuals.detail.backgrounds.sharedBackgroundImageMode,
            generateColorsFromBackgroundImage = visuals.detail.tintFromBackgroundImage,
            showSimInfo = readingPreferences.showSimInfo,
            inputPlaceholder = readingPreferences.inputPlaceholder,
            textScale = readingPreferences.textScale,
        ),
    ).normalized()
}

/** 旧详情编辑器三方合并结果；冲突字段不写入。 */
internal data class LegacyConfigurationMergeResult(
    val configuration: ThemeConfiguration,
    val conflicts: Set<ThemeConfigurationEditField>,
)

internal fun mergeLegacyConfigurations(
    base: ThemeConfiguration,
    latest: ThemeConfiguration,
    draft: ThemeConfiguration,
): LegacyConfigurationMergeResult {
    val baseDetail = base.normalized().conversationDetail
    val latestDetail = latest.normalized().conversationDetail
    val draftDetail = draft.normalized().conversationDetail
    val conflicts = linkedSetOf<ThemeConfigurationEditField>()

    fun <T> field(
        field: ThemeConfigurationEditField,
        baseValue: T,
        latestValue: T,
        draftValue: T,
    ): T = mergeField(field, baseValue, latestValue, draftValue, conflicts)

    fun appearance(
        lightMode: Boolean,
        baseValue: ConversationDetailAppearance,
        latestValue: ConversationDetailAppearance,
        draftValue: ConversationDetailAppearance,
    ): ConversationDetailAppearance = ConversationDetailAppearance(
        receivedTextColor = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_RECEIVED_TEXT_COLOR
            else ThemeConfigurationEditField.DARK_RECEIVED_TEXT_COLOR,
            baseValue.receivedTextColor,
            latestValue.receivedTextColor,
            draftValue.receivedTextColor,
        ),
        sentTextColor = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_SENT_TEXT_COLOR
            else ThemeConfigurationEditField.DARK_SENT_TEXT_COLOR,
            baseValue.sentTextColor,
            latestValue.sentTextColor,
            draftValue.sentTextColor,
        ),
        receivedBubbleColor = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_RECEIVED_BUBBLE_COLOR
            else ThemeConfigurationEditField.DARK_RECEIVED_BUBBLE_COLOR,
            baseValue.receivedBubbleColor,
            latestValue.receivedBubbleColor,
            draftValue.receivedBubbleColor,
        ),
        sentBubbleColor = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_SENT_BUBBLE_COLOR
            else ThemeConfigurationEditField.DARK_SENT_BUBBLE_COLOR,
            baseValue.sentBubbleColor,
            latestValue.sentBubbleColor,
            draftValue.sentBubbleColor,
        ),
        inputBackgroundColor = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_INPUT_BACKGROUND_COLOR
            else ThemeConfigurationEditField.DARK_INPUT_BACKGROUND_COLOR,
            baseValue.inputBackgroundColor,
            latestValue.inputBackgroundColor,
            draftValue.inputBackgroundColor,
        ),
        backgroundImage = field(
            if (lightMode) ThemeConfigurationEditField.LIGHT_BACKGROUND
            else ThemeConfigurationEditField.DARK_BACKGROUND,
            baseValue.backgroundImage,
            latestValue.backgroundImage,
            draftValue.backgroundImage,
        ),
    )

    val sharing = field(
        ThemeConfigurationEditField.BACKGROUND_SHARING,
        normalizedPair(baseDetail),
        normalizedPair(latestDetail),
        normalizedPair(draftDetail),
    )
    val merged = ConversationDetailThemeModule(
        light = appearance(true, baseDetail.light, latestDetail.light, draftDetail.light),
        dark = appearance(false, baseDetail.dark, latestDetail.dark, draftDetail.dark),
        useSameBackgroundImage = sharing.first,
        sharedBackgroundImageMode = sharing.second,
        generateColorsFromBackgroundImage = field(
            ThemeConfigurationEditField.TINT_FROM_BACKGROUND_IMAGE,
            baseDetail.generateColorsFromBackgroundImage,
            latestDetail.generateColorsFromBackgroundImage,
            draftDetail.generateColorsFromBackgroundImage,
        ),
        showSimInfo = field(
            ThemeConfigurationEditField.SHOW_SIM_INFO,
            baseDetail.showSimInfo,
            latestDetail.showSimInfo,
            draftDetail.showSimInfo,
        ),
        inputPlaceholder = field(
            ThemeConfigurationEditField.INPUT_PLACEHOLDER,
            baseDetail.inputPlaceholder,
            latestDetail.inputPlaceholder,
            draftDetail.inputPlaceholder,
        ),
        textScale = field(
            ThemeConfigurationEditField.TEXT_SCALE,
            baseDetail.textScale,
            latestDetail.textScale,
            draftDetail.textScale,
        ),
    )
    return LegacyConfigurationMergeResult(
        configuration = ThemeConfiguration(conversationDetail = merged).normalized(),
        conflicts = conflicts,
    )
}

internal data class LegacyConfigurationApplication(
    val library: ThemeLibrary,
    val targetThemeId: String,
)

/**
 * 把合并后的旧配置写回指定安装项；缺失目标不复活，内置首次视觉改动生成独立原版。
 */
internal fun applyLegacyConfiguration(
    library: ThemeLibrary,
    themeId: String,
    base: ThemeConfiguration,
    target: ThemeConfiguration,
    newThemeId: String,
    installedAt: Long,
): LegacyConfigurationApplication? {
    val theme = library.findTheme(themeId) ?: return null
    val normalizedBase = base.normalized()
    val normalizedTarget = target.normalized()

    val targetReading = ReadingPreferences(
        showSimInfo = normalizedTarget.conversationDetail.showSimInfo,
        inputPlaceholder = normalizedTarget.conversationDetail.inputPlaceholder,
        textScale = normalizedTarget.conversationDetail.textScale,
    ).normalized()
    val withReading = if (targetReading != library.readingPreferences) {
        library.copy(readingPreferences = targetReading)
    } else {
        library
    }

    if (theme.id == BUILTIN_THEME_ID) {
        val baseDetail = normalizedBase.conversationDetail.toDetailVisuals()
        val targetDetail = normalizedTarget.conversationDetail.toDetailVisuals()
        if (baseDetail == targetDetail) {
            return LegacyConfigurationApplication(withReading, theme.id)
        }
        require(
            newThemeId.isNotBlank() &&
                newThemeId != BUILTIN_THEME_ID &&
                withReading.findTheme(newThemeId) == null,
        ) {
            "invalid created theme id"
        }
        val created = InstalledTheme(
            id = newThemeId,
            displayName = LEGACY_CREATED_THEME_DISPLAY_NAME,
            originalDisplayName = LEGACY_CREATED_THEME_DISPLAY_NAME,
            publicInfo = ThemePublicInfo(),
            source = ThemeSource.CREATED,
            installedAt = installedAt,
            revision = 0L,
            original = theme.original.copy(detail = targetDetail),
            overrides = ThemeOverrides(),
        )
        // 只有内置仍是当前活动项时才把首次保存结果应用为活动主题；
        // 外部已切到其他主题时只新增安装项，不覆盖用户的选择。
        val activateCreated = library.activeThemeId == BUILTIN_THEME_ID
        return LegacyConfigurationApplication(
            library = withReading.copy(
                activeThemeId = if (activateCreated) newThemeId else withReading.activeThemeId,
                installedThemes = orderedInstalledThemes(
                    withReading.installedThemes + created,
                ),
            ),
            targetThemeId = newThemeId,
        )
    }

    val updatedDetail = mergeDetailOverrides(
        current = theme.overrides.detail,
        base = normalizedBase.conversationDetail,
        target = normalizedTarget.conversationDetail,
        original = theme.original.detail,
    )
    val updatedOverrides = theme.overrides.copy(detail = updatedDetail)
    val next = if (updatedOverrides == theme.overrides) {
        withReading
    } else {
        withReading.updateThemeOverrides(theme.id) { updatedOverrides }
    }
    return LegacyConfigurationApplication(next, theme.id)
}

private fun ConversationDetailColors.toLegacyAppearance(
    background: ThemeBackground,
): ConversationDetailAppearance = ConversationDetailAppearance(
    receivedTextColor = receivedTextColor,
    sentTextColor = sentTextColor,
    receivedBubbleColor = receivedBubbleColor,
    sentBubbleColor = sentBubbleColor,
    inputBackgroundColor = inputBackgroundColor,
    backgroundImage = background.image
        .takeIf { background.kind == ThemeBackgroundKind.IMAGE },
)

private fun ConversationDetailThemeModule.toDetailVisuals(): ConversationDetailVisuals =
    ConversationDetailVisuals(
        light = light.toDetailColors(),
        dark = dark.toDetailColors(),
        backgrounds = ThemeBackgrounds(
            light = light.backgroundImage.toVisualBackground(),
            dark = dark.backgroundImage.toVisualBackground(),
            useSameBackgroundImage = useSameBackgroundImage,
            sharedBackgroundImageMode = if (useSameBackgroundImage) {
                sharedBackgroundImageMode
            } else {
                ThemeMode.LIGHT
            },
        ),
        tintFromBackgroundImage = generateColorsFromBackgroundImage,
    )

private fun ConversationDetailAppearance.toDetailColors(): ConversationDetailColors =
    ConversationDetailColors(
        receivedTextColor = receivedTextColor,
        sentTextColor = sentTextColor,
        receivedBubbleColor = receivedBubbleColor,
        sentBubbleColor = sentBubbleColor,
        inputBackgroundColor = inputBackgroundColor,
    )

private fun ThemeImageReference?.toVisualBackground(): ThemeBackground =
    if (this == null) {
        ThemeBackground.none()
    } else {
        ThemeBackground.image(this)
    }

private fun mergeDetailOverrides(
    current: ConversationDetailOverrides,
    base: ConversationDetailThemeModule,
    target: ConversationDetailThemeModule,
    original: ConversationDetailVisuals,
): ConversationDetailOverrides {
    fun appearance(
        baseValue: ConversationDetailAppearance,
        targetValue: ConversationDetailAppearance,
        originalColors: ConversationDetailColors,
        originalBackground: ThemeBackground,
    ): ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(
        receivedTextColor = mergeColor(
            current.light.receivedTextColor,
            baseValue.receivedTextColor,
            targetValue.receivedTextColor,
            originalColors.receivedTextColor,
        ),
        sentTextColor = mergeColor(
            current.light.sentTextColor,
            baseValue.sentTextColor,
            targetValue.sentTextColor,
            originalColors.sentTextColor,
        ),
        receivedBubbleColor = mergeColor(
            current.light.receivedBubbleColor,
            baseValue.receivedBubbleColor,
            targetValue.receivedBubbleColor,
            originalColors.receivedBubbleColor,
        ),
        sentBubbleColor = mergeColor(
            current.light.sentBubbleColor,
            baseValue.sentBubbleColor,
            targetValue.sentBubbleColor,
            originalColors.sentBubbleColor,
        ),
        inputBackgroundColor = mergeColor(
            current.light.inputBackgroundColor,
            baseValue.inputBackgroundColor,
            targetValue.inputBackgroundColor,
            originalColors.inputBackgroundColor,
        ),
        background = mergeBackground(
            current.light.background,
            baseValue.backgroundImage,
            targetValue.backgroundImage,
            originalBackground,
        ),
    )

    fun darkAppearance(
        baseValue: ConversationDetailAppearance,
        targetValue: ConversationDetailAppearance,
        originalColors: ConversationDetailColors,
        originalBackground: ThemeBackground,
    ): ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(
        receivedTextColor = mergeColor(
            current.dark.receivedTextColor,
            baseValue.receivedTextColor,
            targetValue.receivedTextColor,
            originalColors.receivedTextColor,
        ),
        sentTextColor = mergeColor(
            current.dark.sentTextColor,
            baseValue.sentTextColor,
            targetValue.sentTextColor,
            originalColors.sentTextColor,
        ),
        receivedBubbleColor = mergeColor(
            current.dark.receivedBubbleColor,
            baseValue.receivedBubbleColor,
            targetValue.receivedBubbleColor,
            originalColors.receivedBubbleColor,
        ),
        sentBubbleColor = mergeColor(
            current.dark.sentBubbleColor,
            baseValue.sentBubbleColor,
            targetValue.sentBubbleColor,
            originalColors.sentBubbleColor,
        ),
        inputBackgroundColor = mergeColor(
            current.dark.inputBackgroundColor,
            baseValue.inputBackgroundColor,
            targetValue.inputBackgroundColor,
            originalColors.inputBackgroundColor,
        ),
        background = mergeBackground(
            current.dark.background,
            baseValue.backgroundImage,
            targetValue.backgroundImage,
            originalBackground,
        ),
    )

    return ConversationDetailOverrides(
        light = appearance(
            base.light,
            target.light,
            original.light,
            original.backgrounds.light,
        ),
        dark = darkAppearance(
            base.dark,
            target.dark,
            original.dark,
            original.backgrounds.dark,
        ),
        backgroundSharing = mergeSharing(
            current.backgroundSharing,
            normalizedPair(base),
            normalizedPair(target),
            normalizedPair(original.backgrounds),
        ),
        tintFromBackgroundImage = mergeTint(
            current.tintFromBackgroundImage,
            base.generateColorsFromBackgroundImage,
            target.generateColorsFromBackgroundImage,
            original.tintFromBackgroundImage,
        ),
    )
}

private fun mergeColor(
    current: ThemeColorSelection?,
    base: ThemeColorReference?,
    target: ThemeColorReference?,
    original: ThemeColorReference?,
): ThemeColorSelection? {
    if (target == base) {
        return current
    }
    return when {
        target == null -> if (original == null) {
            null
        } else {
            ThemeColorSelection.inherit()
        }
        target == original -> null
        else -> ThemeColorSelection.custom(target)
    }
}

private fun mergeBackground(
    current: ThemeBackground?,
    baseImage: ThemeImageReference?,
    targetImage: ThemeImageReference?,
    original: ThemeBackground,
): ThemeBackground? {
    if (targetImage == baseImage) {
        return current
    }
    if (targetImage == null) {
        return if (original.kind == ThemeBackgroundKind.NONE) {
            null
        } else {
            ThemeBackground.none()
        }
    }
    val originalImage = original.image
        .takeIf { original.kind == ThemeBackgroundKind.IMAGE }
    return if (originalImage == targetImage) {
        null
    } else {
        ThemeBackground.image(targetImage)
    }
}

private fun normalizedPair(module: ConversationDetailThemeModule): Pair<Boolean, ThemeMode> =
    module.useSameBackgroundImage to if (module.useSameBackgroundImage) {
        module.sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    }

private fun normalizedPair(backgrounds: ThemeBackgrounds): Pair<Boolean, ThemeMode> =
    backgrounds.useSameBackgroundImage to if (backgrounds.useSameBackgroundImage) {
        backgrounds.sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    }

private fun mergeSharing(
    current: ThemeBackgroundSharingOverride?,
    base: Pair<Boolean, ThemeMode>,
    target: Pair<Boolean, ThemeMode>,
    original: Pair<Boolean, ThemeMode>,
): ThemeBackgroundSharingOverride? {
    if (target == base) {
        return current
    }
    if (target == original) {
        return null
    }
    return ThemeBackgroundSharingOverride(
        useSameBackgroundImage = target.first,
        sharedBackgroundImageMode = target.second,
    )
}

private fun mergeTint(
    current: ThemeToggleOverride,
    base: Boolean,
    target: Boolean,
    original: Boolean,
): ThemeToggleOverride {
    if (target == base) {
        return current
    }
    if (target == original) {
        return ThemeToggleOverride.UNSET
    }
    return if (target) ThemeToggleOverride.ON else ThemeToggleOverride.OFF
}

private fun <T> mergeField(
    field: ThemeConfigurationEditField,
    base: T,
    latest: T,
    draft: T,
    conflicts: MutableSet<ThemeConfigurationEditField>,
): T = when {
    draft == base -> latest
    latest == base -> draft
    draft == latest -> draft
    else -> {
        conflicts += field
        latest
    }
}
