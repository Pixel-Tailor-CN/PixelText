package vip.mystery0.pixel.text.data.backup

import com.squareup.moshi.JsonClass
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.backup.BackupSection
import vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.util.AppStrings
import java.io.File

@JsonClass(generateAdapter = true)
data class BackupEntry(val name: String, val size: Long, val sha256: String)

@JsonClass(generateAdapter = true)
data class BackupManifest(
    val format: String = BACKUP_FORMAT,
    val schemaVersion: Int = 1,
    val appVersion: String, val createdAt: Long, val smsSyncedAt: Long?,
    val sections: List<BackupSection>, val smsCount: Long,
    val mirrorVersion: Int = 3, val spamVersion: Int = 3, val archiveVersion: Int = 1,
    val entries: List<BackupEntry>,
)

@JsonClass(generateAdapter = true)
data class PortablePreference(val key: String, val type: String, val value: String)

/**
 * 设置载荷，按 [version] 区分两套结构：
 * - 1：旧清单的单个 [theme] 详情配置，缺版本字段时按 1 读取。
 * - 2：完整 [themeLibrary]；恢复时整体替换本机主题库。
 *
 * 未知版本、缺字段或新旧字段混用时由设置校验器明确拒绝，不回落为空库。
 */
@JsonClass(generateAdapter = true)
data class BackupSettings(
    val version: Int = 1,
    val preferences: List<PortablePreference> = emptyList(),
    val theme: ThemeConfiguration? = null,
    val themeLibrary: ThemeLibrary? = null,
    val includeNormal: Boolean = false,
    val includeSpam: Boolean = false,
    val includeArchived: Boolean = false,
)

/** 校验通过后的设置与恢复语义；预览只携带枚举，不暴露载荷内部结构。 */
data class ValidatedBackupSettings(
    val settings: BackupSettings,
    val themeRestoreMode: BackupThemeRestoreMode,
)

data class ValidatedBackup(val directory: File, val manifest: BackupManifest)

internal const val BACKUP_FORMAT = "pixeltext-backup"
internal const val CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS = 2
internal const val CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS = 1
internal const val MAX_BACKUP_BYTES = 4L * 1024 * 1024 * 1024
internal const val MAX_BACKUP_ENTRIES_V1 = 32
internal const val MAX_BACKUP_ENTRIES_V2 = 1024
internal const val MAX_BACKUP_MANIFEST_BYTES = 4L * 1024 * 1024
internal const val MAX_BACKUP_SETTINGS_BYTES_V1 = 4L * 1024 * 1024
internal const val MAX_BACKUP_SETTINGS_BYTES_V2 = 16L * 1024 * 1024
internal const val MAX_BACKUP_THEME_IMAGE_BYTES = 32L * 1024 * 1024
internal const val MAX_BACKUP_THEME_IMAGE_EDGE = 8192
internal const val MAX_SMS_COUNT = 1_000_000L
internal const val MAX_SMS_BYTES = 1024 * 1024
internal val BACKUP_DATABASES = listOf("message_mirror.db", "spam.db", "conversation_archive.db")

/** 备份核心的错误原因，Android 外层再转换为本地化文案。 */
internal enum class BackupFailureReason {
    INVALID_OR_UNSUPPORTED,
    DISALLOWED_FILE,
    TOO_MANY_ENTRIES,
    MANIFEST_MISSING,
    UNSUPPORTED_FORMAT,
    ENTRIES_MISMATCH,
    INTEGRITY_FAILED,
    SIZE_LIMIT,
    INSUFFICIENT_STAGING_SPACE,
    SETTINGS_INVALID,
    SETTINGS_VERSION_MISMATCH,
    THEME_LIBRARY_INVALID,
    THEME_LIBRARY_UNSUPPORTED,
    THEME_REFERENCE_MISMATCH,
    THEME_IMAGE_MISSING,
    THEME_IMAGE_INVALID,
    ENCRYPTED_NEEDS_PASSWORD,
}

internal class BackupFailure(val reason: BackupFailureReason) : Exception(reason.name)

internal fun backupFailureRequire(condition: Boolean, reason: BackupFailureReason) {
    if (!condition) throw BackupFailure(reason)
}

internal fun backupRequire(
    condition: Boolean,
    message: String = defaultBackupErrorMessage(),
) {
    if (!condition) throw BackupException(message)
}

/** JVM 测试不初始化 Android 字符串时仍保持异常类型稳定。 */
private fun defaultBackupErrorMessage(): String =
    runCatching { AppStrings.get(R.string.domain_backup_error_invalid_or_unsupported) }
        .getOrDefault("backup invalid or unsupported")

internal class BackupException(message: String) : Exception(message)
