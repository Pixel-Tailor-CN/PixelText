package vip.mystery0.pixel.text.viewmodel.theme

import java.io.File
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

/** 供 4B 本地化展示的结构化错误原因。 */
enum class ThemeLibraryErrorReason {
    LOAD_CORRUPT,
    LOAD_UNSUPPORTED_VERSION,
    LOAD_IO,
    SWITCH_FAILED,
    THEME_NOT_FOUND,
    BUILTIN_PROTECTED,
    NAME_REQUIRED,
    NAME_TOO_LONG,
    NAME_INVALID_CHARACTERS,
    SAVE_FAILED,
}

/** 每张主题卡片可用的合法操作集合，严格遵守内置保护与定制状态规则。 */
data class ThemeCardActions(
    val canOpenReadingPreferences: Boolean,
    val canCreateFromBuiltin: Boolean,
    val canEdit: Boolean,
    val canViewOriginal: Boolean,
    val canRestoreOriginal: Boolean,
    val canRename: Boolean,
    val canDuplicate: Boolean,
    val canExportOrShare: Boolean,
    val canDelete: Boolean,
)

data class ThemeLibraryItem(
    val id: String,
    val displayName: String,
    val originalDisplayName: String,
    val publicInfo: ThemePublicInfo,
    val source: ThemeSource,
    val installedAt: Long,
    val revision: Long,
    val isBuiltin: Boolean,
    val isSelected: Boolean,
    val hasVisualOverrides: Boolean,
    val effectiveVisuals: ThemeVisuals,
    val originalVisuals: ThemeVisuals,
    val availableActions: ThemeCardActions,
)

/** 只读原版对照状态；不切换活动项，也不清除个人定制。 */
data class ThemeCompareState(
    val themeId: String,
    val displayName: String,
    val originalDisplayName: String,
    val publicInfo: ThemePublicInfo,
    val originalVisuals: ThemeVisuals,
    val effectiveVisuals: ThemeVisuals,
    val overrides: ThemeOverrides,
    val hasVisualOverrides: Boolean,
    val assetFiles: Map<ThemeImageReference, File>,
)

data class ThemeLibrarySwitchError(
    val themeId: String,
    val reason: ThemeLibraryErrorReason,
)

sealed interface ThemeLibraryUiState {
    data object Loading : ThemeLibraryUiState

    data class Failed(
        val failure: ThemeLibraryLoadFailure,
        val isRetrying: Boolean = false,
        val highTextContrastEnabled: Boolean = false,
    ) : ThemeLibraryUiState

    data class Ready(
        val activeThemeId: String,
        val appearanceMode: ThemeModePreference,
        val readingPreferences: ReadingPreferences,
        val previewPage: ThemePreviewPage,
        val previewModeOverride: ThemeMode?,
        val highTextContrastEnabled: Boolean,
        val themes: List<ThemeLibraryItem>,
        val activeTheme: ThemeLibraryItem,
        val showFirstUseGuide: Boolean,
        val pendingSwitchThemeId: String?,
        val switchError: ThemeLibrarySwitchError?,
        val comparingOriginal: ThemeCompareState?,
        val assetFiles: Map<ThemeImageReference, File>,
        val isMutating: Boolean,
    ) : ThemeLibraryUiState
}

sealed interface ThemeLibraryEvent {
    data class Error(
        val reason: ThemeLibraryErrorReason,
        val targetThemeId: String? = null,
    ) : ThemeLibraryEvent

    data class Duplicated(val newThemeId: String) : ThemeLibraryEvent
    data object OriginalRestored : ThemeLibraryEvent
    data class Deleted(
        val deletedThemeId: String,
        val fellBackToBuiltin: Boolean,
    ) : ThemeLibraryEvent

    data object Renamed : ThemeLibraryEvent
}
