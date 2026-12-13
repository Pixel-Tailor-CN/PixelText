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
    payloads: BackupThemeLibraryCodec = BackupThemeLibraryCodec(),
) {
    private val flow = BackupSettingsFlow(payloads, imageValidator)

    suspend fun exportIfSelected(
        directory: File,
        sections: Set<vip.mystery0.pixel.text.domain.backup.BackupSection>,
    ): Boolean {
        if (vip.mystery0.pixel.text.domain.backup.BackupSection.SETTINGS !in sections) {
            return false
        }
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
        val filters = smartspacer.getSettings(null)
        return try {
            flow.exportIfSelected(
                directory = directory,
                selectedSections = sections,
                repository = themeLibrary,
                preferences = { entries },
                includeNormal = { filters.includeNormalMessages },
                includeSpam = { filters.includeSpamMessages },
                includeArchived = { filters.includeArchivedMessages },
                resolve = assets::resolve,
            )
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: BackupFailure) {
            throw error
        } catch (error: BackupException) {
            throw error
        } catch (_: Exception) {
            throw BackupException(
                context.getString(R.string.domain_backup_error_invalid_or_unsupported),
            )
        }
    }

    /** 校验设置版本、完整主题库与图片集合；只读，不触碰本机主题库。 */
    fun validate(directory: File, manifest: BackupManifest): ValidatedBackupSettings =
        flow.validate(directory, manifest)

    /** 恢复前按选区复验；不含设置时直接跳过，不触发本机主题库读取。 */
    suspend fun prepareRestore(
        directory: File,
        selectedSections: Set<vip.mystery0.pixel.text.domain.backup.BackupSection>,
        manifest: BackupManifest,
        verifyStaged: suspend () -> Unit,
    ): ValidatedBackupSettings? = flow.prepareRestore(
        directory = directory,
        selectedSections = selectedSections,
        manifest = manifest,
        verifyStaged = verifyStaged,
    )

    suspend fun commitTheme(directory: File, validated: ValidatedBackupSettings) {
        flow.commitTheme(directory, validated, themeLibrary)
    }

    /** 主题库提交成功后才写入其他便携设置。 */
    suspend fun restorePreferences(settings: BackupSettings) {
        backupRequire(
            app.restorePortablePreferences(settings.preferences),
            context.getString(R.string.domain_backup_error_save_app_settings_failed),
        )
        backupRequire(
            smartspacer.restoreDefaultSettings(
                UnreadSmsComplicationSettings(
                    settings.includeNormal,
                    settings.includeSpam,
                    settings.includeArchived,
                ),
            ),
            context.getString(R.string.domain_backup_error_save_filter_settings_failed),
        )
    }

}
