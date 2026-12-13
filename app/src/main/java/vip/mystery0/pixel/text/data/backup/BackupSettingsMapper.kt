package vip.mystery0.pixel.text.data.backup

import android.content.Context
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.repository.AppSettingsRepositoryImpl
import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.smartspacer.UnreadSmsComplicationSettings
import vip.mystery0.pixel.text.smartspacer.UnreadSmsComplicationSettingsRepository
import java.io.File

/**
 * 设置分区外层：读取 Android 偏好与过滤器，主题库载荷与恢复语义委托纯 JVM 核心。
 */
internal class BackupSettingsMapper(
    private val context: Context,
    private val app: AppSettingsRepositoryImpl,
    private val themeLibrary: ThemeLibraryRepository,
    private val assets: ThemeAssetRepository,
    private val smartspacer: UnreadSmsComplicationSettingsRepository,
    private val imageValidator: ThemeBackupImageValidator = AndroidThemeBackupImageValidator(),
    private val payloads: BackupThemeLibraryCodec = BackupThemeLibraryCodec(),
) {
    suspend fun export(directory: File) {
        val snapshot = acquireSnapshot()
        try {
            val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
            val entries = PORTABLE_PREFERENCE_SPECS.map { spec ->
                val value = when (spec.type) {
                    "boolean" -> prefs.getBoolean(spec.key, spec.value.toBooleanStrict()).toString()
                    "int" -> prefs.getInt(spec.key, spec.value.toInt()).toString()
                    "long" -> prefs.getLong(spec.key, spec.value.toLong()).toString()
                    else -> prefs.getString(spec.key, spec.value) ?: spec.value
                }
                spec.copy(value = value)
            }
            payloads.exportAssets(directory, snapshot.library, assets::resolve)
            val filters = smartspacer.getSettings(null)
            payloads.writeSettings(
                directory,
                BackupSettings(
                    version = CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS,
                    preferences = entries,
                    themeLibrary = snapshot.library,
                    includeNormal = filters.includeNormalMessages,
                    includeSpam = filters.includeSpamMessages,
                    includeArchived = filters.includeArchivedMessages,
                ),
            )
        } finally {
            snapshot.release()
        }
    }

    /** 校验设置版本、完整主题库与图片集合；只读，不触碰本机主题库。 */
    suspend fun validate(directory: File, expectedVersion: Int): ValidatedBackupSettings {
        return payloads.validate(
            directory = directory,
            expectedVersion = expectedVersion,
            settingsLimit = backupSettingsLimitFor(expectedVersion),
            imageValidator = imageValidator,
        )
    }

    /** 主题库先经 updateWithAssets 原子提交，成功后才写入其他便携设置。 */
    suspend fun restore(directory: File, validated: ValidatedBackupSettings) {
        when (validated.themeRestoreMode) {
            vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode.REPLACE_LIBRARY ->
                payloads.restoreLibrary(directory, validated, themeLibrary, imageValidator).getOrThrow()
            vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode.LEGACY_MIGRATE_THEME,
            vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode.LEGACY_READING_ONLY ->
                payloads.restoreLegacy(directory, validated, themeLibrary, imageValidator).getOrThrow()
            vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode.NONE ->
                throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        }
        backupRequire(
            app.restorePortablePreferences(validated.settings.preferences),
            context.getString(R.string.domain_backup_error_save_app_settings_failed),
        )
        backupRequire(
            smartspacer.restoreDefaultSettings(
                UnreadSmsComplicationSettings(
                    validated.settings.includeNormal,
                    validated.settings.includeSpam,
                    validated.settings.includeArchived,
                ),
            ),
            context.getString(R.string.domain_backup_error_save_filter_settings_failed),
        )
    }

    private suspend fun acquireSnapshot(): vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot {
        return try {
            themeLibrary.acquireAssetSnapshot()
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            throw BackupException(
                context.getString(R.string.domain_backup_error_invalid_or_unsupported),
            )
        }
    }
}
