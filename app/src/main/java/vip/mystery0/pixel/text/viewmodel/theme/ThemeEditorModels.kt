package vip.mystery0.pixel.text.viewmodel.theme

import java.io.File
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ResolvedThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelectionKind
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeFieldOverrideKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemeSaveConflictField
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

/** 创建或编辑会话启动参数，共用同一个草稿状态机。 */
sealed interface ThemeEditorLaunchSpec {
    data class CreateFromImage(val initialSourceUri: String? = null) : ThemeEditorLaunchSpec
    data class CreateFromColor(val initialSeedColor: Int? = null) : ThemeEditorLaunchSpec
    data class CreateFromExisting(val sourceThemeId: String) : ThemeEditorLaunchSpec
    data class EditInstalled(
        val themeId: String,
        val initialSection: ThemeEditorSection = ThemeEditorSection.GLOBAL,
    ) : ThemeEditorLaunchSpec
}

/** 选图用途：区分只取色与背景图槽位。 */
sealed interface ThemeImagePickPurpose {
    data object CreationPhoto : ThemeImagePickPurpose
    data class GlobalExtractSeed(val mode: ThemeMode) : ThemeImagePickPurpose
    data class Background(val scope: ThemeBackgroundScope, val mode: ThemeMode) : ThemeImagePickPurpose
}

/** 启动系统照片选择器时绑定的会话/页面/模式令牌，用于过滤迟到结果。 */
data class ThemeImagePickToken(
    val requestId: Long,
    val sessionEpoch: Long,
    val targetThemeId: String?,
    val purpose: ThemeImagePickPurpose,
)

enum class ThemeEditorErrorReason {
    LIBRARY_LOAD_FAILED,
    SOURCE_THEME_MISSING,
    IMAGE_UNREADABLE,
    IMAGE_NO_EXTRACTABLE_COLOR,
    IMAGE_BACKGROUND_READ_FAILED,
    INVALID_NAME,
    INVALID_AUTHOR,
    INVALID_DESCRIPTION,
    TARGET_MISSING,
    SAVE_CONFLICT,
    SAVE_FAILED,
}

data class ThemeColorFieldStatus(
    val effective: ThemeColorReference?,
    val author: ThemeColorReference?,
    val overrideKind: ThemeFieldOverrideKind,
) {
    val canUseAuthorOriginal: Boolean
        get() = overrideKind != ThemeFieldOverrideKind.UNCHANGED && author != null
}

data class ThemeBackgroundSlotStatus(
    val selected: ThemeBackground,
    val resolved: ResolvedThemeBackground,
    val author: ThemeBackground,
    val overrideKind: ThemeBackgroundOverrideKind,
    val isMissingAsset: Boolean,
)

data class ThemeEditorMetadataState(
    val name: String = "",
    val author: String = "",
    val description: String = "",
    val nameError: ThemeTextValidationError? = null,
    val authorError: ThemeTextValidationError? = null,
    val descriptionError: ThemeTextValidationError? = null,
    val suggestedDuplicateName: String? = null,
)

data class ThemeEditorCreationPhotoState(
    val hasSelectedPhoto: Boolean = false,
    val extractedSeedColor: Int? = null,
    val thumbnailBytes: ByteArray? = null,
    val useAsBackground: Boolean = false,
    val isExtractingColor: Boolean = false,
    val isPreparingBackground: Boolean = false,
    val photoError: ThemeEditorErrorReason? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ThemeEditorCreationPhotoState) return false
        if (hasSelectedPhoto != other.hasSelectedPhoto) return false
        if (extractedSeedColor != other.extractedSeedColor) return false
        if (useAsBackground != other.useAsBackground) return false
        if (isExtractingColor != other.isExtractingColor) return false
        if (isPreparingBackground != other.isPreparingBackground) return false
        if (photoError != other.photoError) return false
        return when {
            thumbnailBytes == null && other.thumbnailBytes == null -> true
            thumbnailBytes != null && other.thumbnailBytes != null ->
                thumbnailBytes.contentEquals(other.thumbnailBytes)
            else -> false
        }
    }

    override fun hashCode(): Int {
        var result = hasSelectedPhoto.hashCode()
        result = 31 * result + (extractedSeedColor ?: 0)
        result = 31 * result + (thumbnailBytes?.contentHashCode() ?: 0)
        result = 31 * result + useAsBackground.hashCode()
        result = 31 * result + isExtractingColor.hashCode()
        result = 31 * result + isPreparingBackground.hashCode()
        result = 31 * result + (photoError?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "ThemeEditorCreationPhotoState(hasSelectedPhoto=$hasSelectedPhoto, extractedSeedColor=$extractedSeedColor, hasThumbnail=${thumbnailBytes != null}, useAsBackground=$useAsBackground, isExtractingColor=$isExtractingColor, isPreparingBackground=$isPreparingBackground, photoError=$photoError)"
}

data class ThemeEditorConflictState(
    val conflictingFields: Set<ThemeSaveConflictField>,
    val suggestedCopyName: String,
)

sealed interface ThemeEditorUiState {
    data object Idle : ThemeEditorUiState

    data object Loading : ThemeEditorUiState

    data class LoadFailed(
        val reason: ThemeEditorErrorReason,
        val libraryFailure: ThemeLibraryLoadFailure? = null,
    ) : ThemeEditorUiState

    data class Ready(
        val isCreationFlow: Boolean,
        val requiresCreationNaming: Boolean,
        val targetThemeId: String?,
        val targetDisplayName: String,
        val isTargetActive: Boolean,
        val isTargetMissing: Boolean,
        val section: ThemeEditorSection,
        val previewPage: ThemePreviewPage,
        val previewMode: ThemeMode,
        val highTextContrastEnabled: Boolean,
        val previewVisuals: ThemeVisuals,
        val originalVisuals: ThemeVisuals,
        val draftOverrides: ThemeOverrides,
        val readingPreferences: ReadingPreferences,
        val previewAssets: Map<ThemeImageReference, File>,
        val resolvedAssetKeys: Set<ThemeImageReference> = emptySet(),
        val isListBackgroundActiveForPreviewMode: Boolean,
        val hasVisualChanges: Boolean,
        val hasReadingChanges: Boolean,
        val hasUnsavedChanges: Boolean,
        val unsavedChangeCount: Int,
        val isSaving: Boolean,
        val showUnsavedExitPrompt: Boolean,
        val metadata: ThemeEditorMetadataState,
        val creationPhoto: ThemeEditorCreationPhotoState?,
        val conflict: ThemeEditorConflictState?,
        val lastError: ThemeEditorErrorReason?,
        val comparingOriginal: ThemeCompareState?,
    ) : ThemeEditorUiState {
        fun resolvePreviewBackgroundFile(scope: ThemeBackgroundScope, mode: ThemeMode): File? {
            val resolved = previewVisuals.resolveBackground(scope, mode).image ?: return null
            return previewAssets[resolved]
        }

        fun isImageMissing(scope: ThemeBackgroundScope, mode: ThemeMode): Boolean {
            val resolved = previewVisuals.resolveBackground(scope, mode).image
            return isAssetMissingConfirmed(resolved)
        }

        private fun isAssetMissingConfirmed(image: ThemeImageReference?): Boolean {
            if (image == null || highTextContrastEnabled) return false
            if (image !in resolvedAssetKeys) return false
            return previewAssets[image] == null
        }

        fun backgroundStatus(scope: ThemeBackgroundScope, mode: ThemeMode): ThemeBackgroundSlotStatus {
            val selected = when (scope) {
                ThemeBackgroundScope.GLOBAL -> when (mode) {
                    ThemeMode.LIGHT -> previewVisuals.globalBackground.light
                    ThemeMode.DARK -> previewVisuals.globalBackground.dark
                }
                ThemeBackgroundScope.LIST -> when (mode) {
                    ThemeMode.LIGHT -> previewVisuals.list.backgrounds.light
                    ThemeMode.DARK -> previewVisuals.list.backgrounds.dark
                }
                ThemeBackgroundScope.DETAIL -> when (mode) {
                    ThemeMode.LIGHT -> previewVisuals.detail.backgrounds.light
                    ThemeMode.DARK -> previewVisuals.detail.backgrounds.dark
                }
            }
            val author = when (scope) {
                ThemeBackgroundScope.GLOBAL -> when (mode) {
                    ThemeMode.LIGHT -> originalVisuals.globalBackground.light
                    ThemeMode.DARK -> originalVisuals.globalBackground.dark
                }
                ThemeBackgroundScope.LIST -> when (mode) {
                    ThemeMode.LIGHT -> originalVisuals.list.backgrounds.light
                    ThemeMode.DARK -> originalVisuals.list.backgrounds.dark
                }
                ThemeBackgroundScope.DETAIL -> when (mode) {
                    ThemeMode.LIGHT -> originalVisuals.detail.backgrounds.light
                    ThemeMode.DARK -> originalVisuals.detail.backgrounds.dark
                }
            }
            val overrideValue = when (scope) {
                ThemeBackgroundScope.GLOBAL -> when (mode) {
                    ThemeMode.LIGHT -> draftOverrides.globalBackground.light
                    ThemeMode.DARK -> draftOverrides.globalBackground.dark
                }
                ThemeBackgroundScope.LIST -> when (mode) {
                    ThemeMode.LIGHT -> draftOverrides.list.light.background
                    ThemeMode.DARK -> draftOverrides.list.dark.background
                }
                ThemeBackgroundScope.DETAIL -> when (mode) {
                    ThemeMode.LIGHT -> draftOverrides.detail.light.background
                    ThemeMode.DARK -> draftOverrides.detail.dark.background
                }
            }
            val overrideKind = when (overrideValue?.kind) {
                null -> ThemeBackgroundOverrideKind.UNCHANGED
                ThemeBackgroundKind.INHERIT -> ThemeBackgroundOverrideKind.INHERIT_GLOBAL
                ThemeBackgroundKind.NONE -> ThemeBackgroundOverrideKind.NONE
                ThemeBackgroundKind.IMAGE -> ThemeBackgroundOverrideKind.IMAGE
                ThemeBackgroundKind.GRADIENT -> ThemeBackgroundOverrideKind.GRADIENT
            }
            val resolved = previewVisuals.resolveBackground(scope, mode)
            val missing = isAssetMissingConfirmed(resolved.image)
            return ThemeBackgroundSlotStatus(
                selected = selected,
                resolved = resolved,
                author = author,
                overrideKind = overrideKind,
                isMissingAsset = missing,
            )
        }

        fun listColorStatus(mode: ThemeMode, field: ThemeListColorField): ThemeColorFieldStatus {
            val effectiveApp = if (mode == ThemeMode.LIGHT) previewVisuals.list.light else previewVisuals.list.dark
            val authorApp = if (mode == ThemeMode.LIGHT) originalVisuals.list.light else originalVisuals.list.dark
            val overrideApp = if (mode == ThemeMode.LIGHT) draftOverrides.list.light else draftOverrides.list.dark
            return colorStatus(
                effective = effectiveApp.colorFor(field),
                author = authorApp.colorFor(field),
                overrideSelection = overrideApp.selectionFor(field),
            )
        }

        fun detailColorStatus(mode: ThemeMode, field: ThemeDetailColorField): ThemeColorFieldStatus {
            val effectiveApp = if (mode == ThemeMode.LIGHT) previewVisuals.detail.light else previewVisuals.detail.dark
            val authorApp = if (mode == ThemeMode.LIGHT) originalVisuals.detail.light else originalVisuals.detail.dark
            val overrideApp = if (mode == ThemeMode.LIGHT) draftOverrides.detail.light else draftOverrides.detail.dark
            return colorStatus(
                effective = effectiveApp.colorFor(field),
                author = authorApp.colorFor(field),
                overrideSelection = overrideApp.selectionFor(field),
            )
        }
    }
}

sealed interface ThemeEditorEvent {
    data class Saved(
        val themeId: String?,
        val applied: Boolean,
    ) : ThemeEditorEvent

    data class SavedAndExit(
        val themeId: String?,
        val applied: Boolean,
    ) : ThemeEditorEvent

    data object NavigateBack : ThemeEditorEvent

    data class Error(val reason: ThemeEditorErrorReason) : ThemeEditorEvent
}

/** 编辑会话持有的正式图快照容器，保证同步脱离、交接与销毁期间不漏保护、不重复释放。 */
internal class ThemeAssetSnapshotHolder {
    private val lock = Any()

    @Volatile
    var released: Boolean = false
        private set

    private var currentSnapshot: ThemeAssetSnapshot? = null

    fun adoptOrRelease(
        newSnapshot: ThemeAssetSnapshot?,
        canAdopt: () -> Boolean,
    ): ThemeSnapshotSwapResult {
        var adopted = false
        var toRelease: ThemeAssetSnapshot? = null
        synchronized(lock) {
            if (released || !runCatching(canAdopt).getOrDefault(false)) {
                toRelease = newSnapshot
            } else {
                toRelease = currentSnapshot
                currentSnapshot = newSnapshot
                adopted = true
            }
        }
        return ThemeSnapshotSwapResult(adopted = adopted, snapshotToRelease = toRelease)
    }

    fun releaseAndClear(): ThemeAssetSnapshot? {
        synchronized(lock) {
            return currentSnapshot.also { currentSnapshot = null }
        }
    }

    fun takeForDestroy(): ThemeAssetSnapshot? {
        synchronized(lock) {
            if (released) return null
            released = true
            return currentSnapshot.also { currentSnapshot = null }
        }
    }
}

internal class ThemeSnapshotSwapResult(
    val adopted: Boolean,
    val snapshotToRelease: ThemeAssetSnapshot?,
)

private fun colorStatus(
    effective: ThemeColorReference?,
    author: ThemeColorReference?,
    overrideSelection: vip.mystery0.pixel.text.domain.theme.ThemeColorSelection?,
): ThemeColorFieldStatus {
    val kind = when (overrideSelection?.kind) {
        null -> ThemeFieldOverrideKind.UNCHANGED
        ThemeColorSelectionKind.INHERIT -> ThemeFieldOverrideKind.INHERIT_GLOBAL
        ThemeColorSelectionKind.CUSTOM -> ThemeFieldOverrideKind.CUSTOM
    }
    return ThemeColorFieldStatus(
        effective = effective,
        author = author,
        overrideKind = kind,
    )
}

private fun ConversationListAppearance.colorFor(field: ThemeListColorField): ThemeColorReference? =
    when (field) {
        ThemeListColorField.ROW_BACKGROUND -> rowBackgroundColor
        ThemeListColorField.SENDER -> senderColor
        ThemeListColorField.SUMMARY -> summaryColor
        ThemeListColorField.TIMESTAMP -> timestampColor
        ThemeListColorField.UNREAD_INDICATOR -> unreadIndicatorColor
        ThemeListColorField.SELECTED_ROW_BACKGROUND -> selectedRowBackgroundColor
    }

private fun ConversationListAppearanceOverrides.selectionFor(field: ThemeListColorField) =
    when (field) {
        ThemeListColorField.ROW_BACKGROUND -> rowBackgroundColor
        ThemeListColorField.SENDER -> senderColor
        ThemeListColorField.SUMMARY -> summaryColor
        ThemeListColorField.TIMESTAMP -> timestampColor
        ThemeListColorField.UNREAD_INDICATOR -> unreadIndicatorColor
        ThemeListColorField.SELECTED_ROW_BACKGROUND -> selectedRowBackgroundColor
    }

private fun ConversationDetailColors.colorFor(field: ThemeDetailColorField): ThemeColorReference? =
    when (field) {
        ThemeDetailColorField.RECEIVED_TEXT -> receivedTextColor
        ThemeDetailColorField.SENT_TEXT -> sentTextColor
        ThemeDetailColorField.RECEIVED_BUBBLE -> receivedBubbleColor
        ThemeDetailColorField.SENT_BUBBLE -> sentBubbleColor
        ThemeDetailColorField.RECEIVED_BUBBLE_BORDER -> receivedBubbleBorderColor
        ThemeDetailColorField.SENT_BUBBLE_BORDER -> sentBubbleBorderColor
        ThemeDetailColorField.LINK -> linkColor
        ThemeDetailColorField.META_TEXT -> metaTextColor
        ThemeDetailColorField.INPUT_BACKGROUND -> inputBackgroundColor
        ThemeDetailColorField.SEND_BUTTON -> sendButtonColor
    }

private fun ConversationDetailAppearanceOverrides.selectionFor(field: ThemeDetailColorField) =
    when (field) {
        ThemeDetailColorField.RECEIVED_TEXT -> receivedTextColor
        ThemeDetailColorField.SENT_TEXT -> sentTextColor
        ThemeDetailColorField.RECEIVED_BUBBLE -> receivedBubbleColor
        ThemeDetailColorField.SENT_BUBBLE -> sentBubbleColor
        ThemeDetailColorField.RECEIVED_BUBBLE_BORDER -> receivedBubbleBorderColor
        ThemeDetailColorField.SENT_BUBBLE_BORDER -> sentBubbleBorderColor
        ThemeDetailColorField.LINK -> linkColor
        ThemeDetailColorField.META_TEXT -> metaTextColor
        ThemeDetailColorField.INPUT_BACKGROUND -> inputBackgroundColor
        ThemeDetailColorField.SEND_BUTTON -> sendButtonColor
    }
