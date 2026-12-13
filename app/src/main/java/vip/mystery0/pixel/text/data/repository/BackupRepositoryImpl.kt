package vip.mystery0.pixel.text.data.repository

import android.content.Context
import androidx.core.net.toUri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import vip.mystery0.pixel.text.data.source.requireSmsAccess
import vip.mystery0.pixel.text.data.source.smsAccessState
import vip.mystery0.pixel.text.data.source.SmsAccessState
import vip.mystery0.pixel.text.data.source.SmsAccessException
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.backup.*
import vip.mystery0.pixel.text.data.db.mirror.MirrorSpamLegacyImporter
import vip.mystery0.pixel.text.data.repository.mirror.MessageMirrorSynchronizer
import vip.mystery0.pixel.text.data.repository.mirror.RestoreSyncCoordinator
import vip.mystery0.pixel.text.worker.MessageMirrorScheduler
import vip.mystery0.pixel.text.domain.backup.*
import vip.mystery0.pixel.text.domain.repository.VerificationCodeRepository
import vip.mystery0.pixel.text.domain.spam.KeywordSpamRepository
import java.io.File
import java.util.UUID

internal class BackupRepositoryImpl(
    private val context: Context,
    private val codec: BackupArchiveCodec,
    private val snapshots: AppDatabaseSnapshotter,
    private val reader: BackupDatabaseReader,
    private val settings: BackupSettingsMapper,
    private val rules: BackupRuleStore,
    private val sms: SmsRestoreDataSource,
    private val safety: RestoreSafetyCoordinator,
    private val synchronizer: MessageMirrorSynchronizer,
    private val appSettings: AppSettingsRepositoryImpl,
    private val verification: VerificationCodeRepository,
    private val keywords: KeywordSpamRepository,
    private val initializationGuard: vip.mystery0.pixel.text.data.repository.initialization.DataInitializationGuard,
    private val spamImporter: MirrorSpamLegacyImporter,
    private val restoreSync: RestoreSyncCoordinator,
    private val mirrorScheduler: MessageMirrorScheduler,
) : BackupRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var inspected: ValidatedBackup? = null
    private val root = File(context.noBackupFilesDir, "backup-staging")
    private val initialization = scope.async {
        if (root.exists()) {
            backupRequire(root.deleteRecursively(), context.getString(R.string.domain_backup_error_cleanup_staging))
        }
        backupRequire(root.mkdirs() || root.isDirectory, context.getString(R.string.domain_backup_error_create_staging))
    }
    private val mutable = MutableStateFlow(BackupOperationState(
        phase = if (safety.active) BackupPhase.INTERRUPTED else BackupPhase.IDLE,
        summary = safety.summary(), restoreProtected = safety.active,
        // 中断不是失败，由页面上的保护提示说明，避免同时出现两个相似提示。
        errorMessage = null,
    ))
    override val state: StateFlow<BackupOperationState> = mutable.asStateFlow()

    override fun exportTo(uri: String, sections: Set<BackupSection>, password: CharArray?) {
        val secret = password?.copyOf()
        password?.fill('\u0000')
        if (!start(BackupPhase.EXPORTING, secret, uri) {
            backupRequire(!safety.active, context.getString(R.string.domain_backup_error_active_protection))
            backupRequire(sections.isNotEmpty(), context.getString(R.string.domain_backup_error_empty_sections))
            backupRequire(secret == null || secret.isNotEmpty(), context.getString(R.string.domain_backup_error_empty_password))
            discardPreview()
            val directory = newDirectory()
            val manifestSchemaVersion = if (BackupSection.SETTINGS in sections) {
                CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS
            } else {
                CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS
            }
            var exported = false
            try {
                var syncedAt: Long? = null
                if (BackupSection.SMS in sections) {
                    context.requireSmsAccess()
                    phase(BackupPhase.SYNCING_MIRROR)
                    // 导入器也需要镜像同步锁，必须在快照锁之前完成旧放行状态迁移。
                    spamImporter.ensureImported()
                    synchronizer.withSmsBackupSnapshot { time ->
                        syncedAt = time
                        phase(BackupPhase.SNAPSHOTTING)
                        snapshots.capture(directory, sections)
                    }
                } else {
                    phase(BackupPhase.SNAPSHOTTING)
                    snapshots.capture(directory, sections)
                }
                settings.exportIfSelected(directory, sections)
                val count = smsCount(directory)
                val entries = mutableListOf<BackupEntry>()
                for (file in directory.walkTopDown().filter { it.isFile }.sortedBy { it.path }) {
                    entries += codec.describe(file, file.relativeTo(directory).invariantSeparatorsPath)
                }
                backupRequire(entries.sumOf { it.size } <= MAX_BACKUP_BYTES)
                backupRequire(
                    entries.size + 1 <= backupEntryLimitFor(manifestSchemaVersion),
                    context.getString(R.string.domain_backup_error_too_many_entries),
                )
                val manifest = BackupManifest(
                    schemaVersion = manifestSchemaVersion,
                    appVersion = BuildConfig.VERSION_NAME, createdAt = System.currentTimeMillis(),
                    smsSyncedAt = syncedAt, sections = sections.toList(), smsCount = count, entries = entries,
                )
                if (BackupSection.SETTINGS in sections) settings.validate(directory, manifest)
                reader.validate(ValidatedBackup(directory, manifest))
                phase(BackupPhase.EXPORTING)
                codec.export(directory, manifest, uri, secret)
                exported = true
                mutable.update { it.copy(phase = BackupPhase.COMPLETED, processed = count, total = count) }
            } finally {
                directory.deleteRecursively()
                if (!exported) runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri.toUri()) }
            }
        }) secret?.fill('\u0000')
    }

    override fun inspect(uri: String, password: CharArray?) {
        val secret = password?.copyOf()
        password?.fill('\u0000')
        if (!start(BackupPhase.VALIDATING, secret) {
            discardPreview()
            val directory = newDirectory()
            var keep = false
            try {
                val backup = codec.inspect(uri, secret, directory)
                reader.validate(backup)
                val validatedSettings = if (BackupSection.SETTINGS in backup.manifest.sections) {
                    settings.validate(directory, backup.manifest)
                } else {
                    backupRequire(!File(directory, "settings.json").exists() && !File(directory, "theme").exists())
                    null
                }
                synchronized(this@BackupRepositoryImpl) {
                    inspected = backup
                }
                mutable.update { it.copy(phase = BackupPhase.PREVIEW, preview = BackupPreview(
                    directory.name,
                    backup.manifest.sections.toSet(),
                    backup.manifest.smsCount,
                    backup.manifest.createdAt,
                    validatedSettings?.themeRestoreMode
                        ?: vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode.NONE,
                )) }
                keep = true
            } finally { if (!keep) directory.deleteRecursively() }
        }) secret?.fill('\u0000')
    }

    override fun restore(token: String, sections: Set<BackupSection>) {
        val preview = synchronized(this) { inspected }
        start(
            phase = BackupPhase.RESTORING,
            onFinally = { discardPreviewIfToken(token) },
        ) {
            var paused = false
            var finalReconciliationComplete = BackupSection.SMS !in sections
            try {
                restoreSync.acquireRestore()
                paused = true
                initializationGuard.withInputMutation {
                backupRequire(
                    preview != null && preview.directory.name == token,
                    context.getString(R.string.domain_backup_error_preview_expired),
                )
                val backup = requireNotNull(preview)
                backupRequire(
                    sections.isNotEmpty() && backup.manifest.sections.containsAll(sections),
                    context.getString(R.string.domain_backup_error_invalid_restore_sections),
                )
                // 先复验再允许任何分区写入；未选设置时不读取本机主题库。
                val validatedSettings = settings.prepareRestore(
                    directory = backup.directory,
                    selectedSections = sections,
                    manifest = backup.manifest,
                    verifyStaged = { codec.verifyStaged(backup) },
                )
                if (BackupSection.SMS in sections) sms.requireAccess()
                // 所有包含历史数据/设置的恢复都建立保护，避免应用设置提前开启清理。
                safety.begin()
                var summary =
                    BackupSummary(remaining = if (BackupSection.SMS in sections) backup.manifest.smsCount else 0)
                publishSummary(summary)
                    if (BackupSection.RULES in sections) {
                        rules.restore(backup.directory, smsAccessReady = hasReadPermission())
                        summary =
                            summary.copy(completedSections = summary.completedSections + BackupSection.RULES)
                        publishSummary(summary)
                    }
                    if (BackupSection.SMS in sections) {
                        summary = sms.restore(backup.directory, summary, ::publishSummary)
                        summary =
                            summary.copy(completedSections = summary.completedSections + BackupSection.SMS)
                        publishSummary(summary)
                    }
                    if (BackupSection.SETTINGS in sections) {
                        val settingsToRestore = requireNotNull(validatedSettings)
                        settings.commitTheme(backup.directory, settingsToRestore)
                        settings.restorePreferences(settingsToRestore.settings)
                        summary =
                            summary.copy(completedSections = summary.completedSections + BackupSection.SETTINGS)
                        publishSummary(summary)
                    }
                    if (hasReadPermission()) {
                        phase(BackupPhase.REBUILDING)
                        if (BackupSection.SMS in sections) synchronizer.withSmsBackupSnapshot { Unit }
                        keywords.rebuildAllMatches()
                        verification.rebuildAll()
                    }
                if (BackupSection.SMS in sections) {
                    phase(BackupPhase.REBUILDING)
                    finalReconciliationComplete = mirrorScheduler.reconcileAfterRestore()
                    if (!finalReconciliationComplete) {
                        throw SmsAccessException(SmsAccessState.READ_PERMISSION_REQUIRED)
                    }
                }
                // 恢复和最终对账都成功后自动结束保护；中断或失败时仍保留保护等待用户确认。
                finishProtection()
                mutable.update {
                    it.copy(
                        phase = BackupPhase.COMPLETED,
                        preview = null,
                        restoreProtected = false
                    )
                }
                }
            } finally {
                if (paused) {
                    restoreSync.releaseRestore()
                    if (!finalReconciliationComplete) {
                        mirrorScheduler.schedule(forceReconcile = true, reason = "restore_finished")
                    }
                }
            }
        }
    }

    override fun cancel() {
        synchronized(this) {
            if (job?.isActive == true) job?.cancel()
            else { discardPreview(); mutable.update { it.copy(phase = if (safety.active) BackupPhase.INTERRUPTED else BackupPhase.IDLE, preview = null) } }
        }
    }

    override fun acknowledgeResult() {
        start(BackupPhase.REBUILDING) {
            finishProtection()
            discardPreview()
            mutable.value = BackupOperationState()
        }
    }

    override fun dismissResult() {
        discardPreview()
        mutable.value = BackupOperationState()
    }

    override fun clearError() {
        mutable.update { it.copy(errorMessage = null, authorizationRequired = false) }
    }

    /** 结束保护时总会先暂停验证码自动删除，避免清理刚恢复的历史验证码；需要时可在设置中重新开启。 */
    private suspend fun finishProtection() {
        backupRequire(
            appSettings.restorePortablePreferences(
                listOf(PortablePreference("verification_code_auto_delete_enabled", "boolean", "false")),
            ),
            context.getString(R.string.domain_backup_error_pause_code_cleanup),
        )
        safety.finish()
    }

    @Synchronized private fun start(
        phase: BackupPhase,
        secret: CharArray? = null,
        failedOutputUri: String? = null,
        onFinally: () -> Unit = {},
        action: suspend () -> Unit,
    ): Boolean {
        if (job?.isActive == true) return false
        mutable.update { BackupOperationState(phase = phase, summary = if (safety.active) it.summary else BackupSummary(), restoreProtected = safety.active) }
        job = scope.launch {
            try {
                initialization.await()
                action()
            } catch (_: CancellationException) {
                mutable.update { it.copy(phase = BackupPhase.INTERRUPTED, restoreProtected = safety.active,
                    // 恢复中断由中断对话框说明，避免同时弹出两个提示；导出没有这类状态，需要单独告知。
                    errorMessage = when {
                        safety.active -> null
                        phase == BackupPhase.EXPORTING -> context.getString(R.string.domain_backup_error_export_interrupted)
                        else -> context.getString(R.string.domain_backup_error_operation_stopped)
                    }) }
            } catch (error: Exception) {
                // 不显示底层异常文本，避免数据库/URI/正文进入界面或日志。
                val message = when (error) {
                    is SmsAccessException -> error.state.userMessage
                    is BackupException -> error.message
                    is BackupFailure -> backupFailureMessage(error.reason)
                    is SecurityException -> if (context.smsAccessState() != SmsAccessState.READY) {
                        context.smsAccessState().userMessage
                    } else context.getString(R.string.domain_backup_error_access_selected_file)
                    is net.lingala.zip4j.exception.ZipException ->
                        context.getString(R.string.domain_backup_error_wrong_password_or_corrupt)
                    else -> context.getString(R.string.domain_backup_error_generic_failure, error.javaClass.simpleName)
                }
                mutable.update { it.copy(phase = BackupPhase.FAILED, restoreProtected = safety.active, errorMessage = message,
                    authorizationRequired = error is SmsAccessException ||
                        (error is SecurityException && context.smsAccessState() != SmsAccessState.READY)) }
            } finally {
                secret?.fill('\u0000')
                runCatching { onFinally() }
                if (failedOutputUri != null && mutable.value.phase != BackupPhase.COMPLETED) runCatching {
                    android.provider.DocumentsContract.deleteDocument(context.contentResolver, failedOutputUri.toUri())
                }
            }
        }
        return true
    }
    private fun phase(value: BackupPhase) { mutable.update { it.copy(phase = value, restoreProtected = safety.active) } }
    private fun publishSummary(summary: BackupSummary) {
        mutable.update { it.copy(summary = summary, processed = summary.inserted + summary.existing + summary.failed,
            total = summary.inserted + summary.existing + summary.failed + summary.remaining, restoreProtected = safety.active) }
        safety.record(summary)
    }
    private fun newDirectory(): File = File(root, UUID.randomUUID().toString()).also {
        backupRequire(it.mkdirs(), context.getString(R.string.domain_backup_error_create_temp_dir))
    }
    private fun discardPreview() {
        val current = synchronized(this) {
            val existing = inspected
            inspected = null
            existing
        }
        current?.directory?.deleteRecursively()
    }

    /** 只清理对应预览 token 的暂存目录，避免旧请求失败或取消误删新预览。 */
    private fun discardPreviewIfToken(token: String) {
        val target = synchronized(this) {
            val current = inspected
            if (current?.directory?.name == token) {
                inspected = null
                current
            } else {
                null
            }
        }
        target?.directory?.deleteRecursively()
    }
    private fun hasReadPermission() = context.smsAccessState() == SmsAccessState.READY
    private fun smsCount(directory: File): Long {
        val file = File(directory, "databases/message_mirror.db")
        if (!file.exists()) return 0
        return reader.open(file).use { db -> db.rawQuery("SELECT COUNT(*) FROM mirror_message", null).use { it.moveToFirst(); it.getLong(0) } }
    }

    private fun backupFailureMessage(reason: BackupFailureReason): String = context.getString(
        when (reason) {
            BackupFailureReason.DISALLOWED_FILE -> R.string.domain_backup_error_disallowed_temp_file
            BackupFailureReason.TOO_MANY_ENTRIES -> R.string.domain_backup_error_too_many_entries
            BackupFailureReason.MANIFEST_MISSING -> R.string.domain_backup_error_missing_manifest
            BackupFailureReason.UNSUPPORTED_FORMAT,
            BackupFailureReason.SETTINGS_VERSION_MISMATCH -> R.string.domain_backup_error_unsupported_format
            BackupFailureReason.ENTRIES_MISMATCH,
            BackupFailureReason.THEME_REFERENCE_MISMATCH -> R.string.domain_backup_error_entries_mismatch
            BackupFailureReason.INTEGRITY_FAILED -> R.string.domain_backup_error_integrity_failed
            BackupFailureReason.SIZE_LIMIT -> R.string.domain_backup_error_exceeds_size_limit
            BackupFailureReason.INSUFFICIENT_STAGING_SPACE ->
                R.string.domain_backup_error_insufficient_staging_space
            BackupFailureReason.SETTINGS_INVALID -> R.string.domain_backup_error_invalid_settings_data
            BackupFailureReason.THEME_LIBRARY_UNSUPPORTED ->
                R.string.domain_backup_error_unsupported_theme_library
            BackupFailureReason.THEME_LIBRARY_INVALID -> R.string.domain_backup_error_invalid_theme_library
            BackupFailureReason.THEME_IMAGE_MISSING -> R.string.domain_backup_error_theme_bg_missing
            BackupFailureReason.THEME_IMAGE_INVALID -> R.string.domain_backup_error_theme_image_invalid
            BackupFailureReason.ENCRYPTED_NEEDS_PASSWORD ->
                R.string.domain_backup_error_encrypted_needs_password
            BackupFailureReason.INVALID_OR_UNSUPPORTED ->
                R.string.domain_backup_error_invalid_or_unsupported
        },
    )
}
