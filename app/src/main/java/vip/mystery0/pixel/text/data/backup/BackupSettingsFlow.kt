package vip.mystery0.pixel.text.data.backup

import java.io.File
import vip.mystery0.pixel.text.domain.backup.BackupSection
import vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository

/**
 * 产品与 JVM 测试共用的设置区导出/校验/有条件恢复步骤。
 *
 * 预览只校验；恢复先复验整包与设置载荷，再允许短信、规则或主题写入。
 * 选区不含设置时直接返回 null，不读取也不触碰本机主题库。
 */
internal class BackupSettingsFlow(
    private val payloads: BackupThemeLibraryCodec,
    private val imageValidator: ThemeBackupImageValidator,
) {
    suspend fun export(
        directory: File,
        library: ThemeLibrary,
        preferences: List<PortablePreference>,
        includeNormal: Boolean,
        includeSpam: Boolean,
        includeArchived: Boolean,
        resolve: (ThemeImageReference) -> File?,
    ) {
        payloads.exportAssets(directory, library, resolve)
        payloads.writeSettings(
            directory,
            BackupSettings(
                version = CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS,
                preferences = preferences,
                themeLibrary = library,
                includeNormal = includeNormal,
                includeSpam = includeSpam,
                includeArchived = includeArchived,
            ),
        )
    }

    /** 按选区决定是否导出设置；未勾选设置时不读取也不触碰本机主题库。 */
    suspend fun exportIfSelected(
        directory: File,
        selectedSections: Set<BackupSection>,
        repository: ThemeLibraryRepository,
        preferences: () -> List<PortablePreference>,
        includeNormal: () -> Boolean,
        includeSpam: () -> Boolean,
        includeArchived: () -> Boolean,
        resolve: (ThemeImageReference) -> File?,
    ): Boolean {
        if (BackupSection.SETTINGS !in selectedSections) {
            return false
        }
        exportFromRepository(
            directory = directory,
            repository = repository,
            preferences = preferences(),
            includeNormal = includeNormal(),
            includeSpam = includeSpam(),
            includeArchived = includeArchived(),
            resolve = resolve,
        )
        return true
    }

    /** 产品导出使用的完整设置区流程：同一受保护快照复制资产、写设置并在失败时释放。 */
    suspend fun exportFromRepository(
        directory: File,
        repository: ThemeLibraryRepository,
        preferences: List<PortablePreference>,
        includeNormal: Boolean,
        includeSpam: Boolean,
        includeArchived: Boolean,
        resolve: (ThemeImageReference) -> File?,
    ) {
        val snapshot = repository.acquireAssetSnapshot()
        try {
            export(
                directory = directory,
                library = snapshot.library,
                preferences = preferences,
                includeNormal = includeNormal,
                includeSpam = includeSpam,
                includeArchived = includeArchived,
                resolve = resolve,
            )
        } finally {
            snapshot.release()
        }
    }

    fun validate(directory: File, manifest: BackupManifest): ValidatedBackupSettings {
        return payloads.validate(
            directory = directory,
            expectedVersion = manifest.schemaVersion,
            settingsLimit = backupSettingsLimitFor(manifest.schemaVersion),
            imageValidator = imageValidator,
            themeEntries = manifest.entries.filter { it.name.startsWith("theme/") },
        )
    }

    /** 恢复前复验；未选择设置时不调用 verify，也不读取本机主题库。 */
    suspend fun prepareRestore(
        directory: File,
        selectedSections: Set<BackupSection>,
        manifest: BackupManifest,
        verifyStaged: suspend () -> Unit,
    ): ValidatedBackupSettings? {
        if (BackupSection.SETTINGS !in selectedSections) {
            return null
        }
        verifyStaged()
        return validate(directory, manifest)
    }

    suspend fun commitTheme(
        directory: File,
        validated: ValidatedBackupSettings,
        repository: ThemeLibraryRepository,
    ) {
        when (validated.themeRestoreMode) {
            BackupThemeRestoreMode.REPLACE_LIBRARY ->
                payloads.restoreLibrary(directory, validated, repository, imageValidator).getOrThrow()
            BackupThemeRestoreMode.LEGACY_MIGRATE_THEME,
            BackupThemeRestoreMode.LEGACY_READING_ONLY ->
                payloads.restoreLegacy(directory, validated, repository, imageValidator).getOrThrow()
            BackupThemeRestoreMode.NONE ->
                throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        }
    }
}
