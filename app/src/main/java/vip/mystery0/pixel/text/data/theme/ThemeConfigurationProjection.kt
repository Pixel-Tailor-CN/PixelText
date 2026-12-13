package vip.mystery0.pixel.text.data.theme

import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailThemeModule
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.orderedInstalledThemes

internal const val LEGACY_CREATED_THEME_DISPLAY_NAME = "我的主题"

/**
 * 旧详情自定义页仍以单套 [ThemeConfiguration] 读写。这里把它投影到新库活动主题，
 * 并在写回时只应用阅读偏好与详情字段差异，避免覆盖列表、全局、另一模式与隐藏原图。
 */
internal fun ThemeLibrary.toLegacyConfiguration(): ThemeConfiguration {
    val visuals = activeTheme().effectiveVisuals()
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

internal fun applyLegacyConfiguration(
    library: ThemeLibrary,
    base: ThemeConfiguration,
    target: ThemeConfiguration,
    newThemeId: String,
    installedAt: Long,
): ThemeLibrary {
    val normalizedBase = base.normalized()
    val normalizedTarget = target.normalized()
    if (normalizedBase == normalizedTarget) {
        return library
    }

    val targetReading = ReadingPreferences(
        showSimInfo = normalizedTarget.conversationDetail.showSimInfo,
        inputPlaceholder = normalizedTarget.conversationDetail.inputPlaceholder,
        textScale = normalizedTarget.conversationDetail.textScale,
    ).normalized()
    val readingChanged = targetReading != library.readingPreferences
    val withReading = if (readingChanged) {
        library.copy(readingPreferences = targetReading)
    } else {
        library
    }

    val theme = withReading.activeTheme()
    val originalDetail = theme.original.detail
    val currentDetail = theme.overrides.detail
    val baseDetail = normalizedBase.conversationDetail
    val targetDetail = normalizedTarget.conversationDetail

    val light = mergeDetailAppearance(
        current = currentDetail.light,
        base = baseDetail.light,
        baseBackground = baseDetail.light.backgroundImage,
        target = targetDetail.light,
        targetBackground = targetDetail.light.backgroundImage,
        original = originalDetail.light,
        originalBackground = originalDetail.backgrounds.light,
    )
    val dark = mergeDetailAppearance(
        current = currentDetail.dark,
        base = baseDetail.dark,
        baseBackground = baseDetail.dark.backgroundImage,
        target = targetDetail.dark,
        targetBackground = targetDetail.dark.backgroundImage,
        original = originalDetail.dark,
        originalBackground = originalDetail.backgrounds.dark,
    )
    val sharing = mergeSharing(
        current = currentDetail.backgroundSharing,
        base = normalizedBase.conversationDetail.useSameBackgroundImage to
            normalizedSharedMode(normalizedBase.conversationDetail),
        target = targetDetail,
        original = originalBackgroundPair(originalDetail.backgrounds),
    )
    val tint = mergeTint(
        current = currentDetail.tintFromBackgroundImage,
        base = baseDetail.generateColorsFromBackgroundImage,
        target = targetDetail.generateColorsFromBackgroundImage,
        original = originalDetail.tintFromBackgroundImage,
    )
    val updatedDetail = currentDetail.copy(
        light = light,
        dark = dark,
        backgroundSharing = sharing,
        tintFromBackgroundImage = tint,
    )
    val updatedOverrides = theme.overrides.copy(detail = updatedDetail)

    if (updatedOverrides == theme.overrides) {
        return withReading
    }
    if (theme.id == BUILTIN_THEME_ID) {
        if (updatedOverrides.isEmpty()) {
            return withReading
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
            original = ThemeVisuals(),
            overrides = updatedOverrides,
        )
        return withReading.copy(
            activeThemeId = newThemeId,
            installedThemes = orderedInstalledThemes(
                withReading.installedThemes + created,
            ),
        )
    }
    return withReading.updateThemeOverrides(theme.id) { updatedOverrides }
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

private fun mergeDetailAppearance(
    current: ConversationDetailAppearanceOverrides,
    base: ConversationDetailAppearance,
    baseBackground: ThemeImageReference?,
    target: ConversationDetailAppearance,
    targetBackground: ThemeImageReference?,
    original: ConversationDetailColors,
    originalBackground: ThemeBackground,
): ConversationDetailAppearanceOverrides = ConversationDetailAppearanceOverrides(
    receivedTextColor = mergeColor(
        current.receivedTextColor,
        base.receivedTextColor,
        target.receivedTextColor,
        original.receivedTextColor,
    ),
    sentTextColor = mergeColor(
        current.sentTextColor,
        base.sentTextColor,
        target.sentTextColor,
        original.sentTextColor,
    ),
    receivedBubbleColor = mergeColor(
        current.receivedBubbleColor,
        base.receivedBubbleColor,
        target.receivedBubbleColor,
        original.receivedBubbleColor,
    ),
    sentBubbleColor = mergeColor(
        current.sentBubbleColor,
        base.sentBubbleColor,
        target.sentBubbleColor,
        original.sentBubbleColor,
    ),
    inputBackgroundColor = mergeColor(
        current.inputBackgroundColor,
        base.inputBackgroundColor,
        target.inputBackgroundColor,
        original.inputBackgroundColor,
    ),
    background = mergeBackground(
        current = current.background,
        baseImage = baseBackground,
        targetImage = targetBackground,
        original = originalBackground,
    ),
)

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
        target == null -> null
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

private fun originalBackgroundPair(
    backgrounds: ThemeBackgrounds,
): Pair<Boolean, ThemeMode> = backgrounds.useSameBackgroundImage to
    normalizedSharedMode(backgrounds)

private fun normalizedSharedMode(module: ConversationDetailThemeModule): ThemeMode =
    if (module.useSameBackgroundImage) {
        module.sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    }

private fun normalizedSharedMode(backgrounds: ThemeBackgrounds): ThemeMode =
    if (backgrounds.useSameBackgroundImage) {
        backgrounds.sharedBackgroundImageMode
    } else {
        ThemeMode.LIGHT
    }

private fun mergeSharing(
    current: ThemeBackgroundSharingOverride?,
    base: Pair<Boolean, ThemeMode>,
    target: ConversationDetailThemeModule,
    original: Pair<Boolean, ThemeMode>,
): ThemeBackgroundSharingOverride? {
    val targetPair = target.useSameBackgroundImage to normalizedSharedMode(target)
    if (targetPair == base) {
        return current
    }
    if (targetPair == original) {
        return null
    }
    return ThemeBackgroundSharingOverride(
        useSameBackgroundImage = target.useSameBackgroundImage,
        sharedBackgroundImageMode = normalizedSharedMode(target),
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
