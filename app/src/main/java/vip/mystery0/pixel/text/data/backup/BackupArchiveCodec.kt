package vip.mystery0.pixel.text.data.backup

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.net.toUri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.R

/**
 * Android 文件入口，只负责 SAF 流与本地化错误；容器规则、版本与条目限制在 [BackupArchiveCore]。
 */
class BackupArchiveCodec(private val context: Context) {
    private val core = BackupArchiveCore()

    suspend fun describe(file: File, name: String): BackupEntry = core.describe(file, name)

    suspend fun export(
        directory: File,
        manifest: BackupManifest,
        uri: String,
        password: CharArray?,
    ) {
        val archive = File(directory, "output.zip")
        core.export(directory, manifest, archive, password)
        try {
            val output = context.contentResolver.openOutputStream(uri.toUri(), "wt")
                ?: throw BackupException(context.getString(R.string.domain_backup_error_write_selected_file))
            output.use { stream ->
                archive.inputStream().use { input ->
                    core.copyLimited(input, stream, MAX_BACKUP_BYTES)
                }
            }
        } catch (error: Exception) {
            // SAF 不保证能够删除失败文件，页面统一提示检查目标文件。
            runCatching {
                android.provider.DocumentsContract.deleteDocument(
                    context.contentResolver,
                    uri.toUri(),
                )
            }
            throw error
        }
    }

    // 暂存校验需要实际可用空间，不主动回收其他缓存来为恢复腾出空间。
    @SuppressLint("UsableSpace")
    suspend fun inspect(
        uri: String,
        password: CharArray?,
        directory: File,
    ): ValidatedBackup = withContext(Dispatchers.IO) {
        val archive = File(directory, "input.zip")
        val input = context.contentResolver.openInputStream(uri.toUri())
            ?: throw BackupException(context.getString(R.string.domain_backup_error_read_selected_file))
        archive.outputStream().use { output ->
            input.use { stream -> core.copyLimited(stream, output, MAX_BACKUP_BYTES) }
        }
        val manifest = core.inspect(archive, password, directory)
        archive.delete()
        ValidatedBackup(directory, manifest)
    }

    /** 预览到提交之间再次核对实际 ZIP 内容、大小与摘要。 */
    suspend fun verifyStaged(backup: ValidatedBackup) {
        withContext(Dispatchers.IO) {
            core.verifyStaged(backup.directory, backup.manifest)
        }
    }
}
