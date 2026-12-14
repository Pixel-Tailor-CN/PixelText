package vip.mystery0.pixel.text.data.theme

import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason

/** 仅接收 CreateDocument 返回的本次新建文档，关闭成功后才交付写入结果。 */
internal object ThemeSafDocumentWriter {
    suspend fun writeAndCleanupOnFailure(
        uriString: String,
        ioDispatcher: CoroutineDispatcher,
        openOutput: (String) -> OutputStream?,
        deleteDocument: (String) -> Boolean,
        write: suspend (OutputStream) -> Result<Long>,
    ): Result<Long> = try {
        // 文档在进入 IO 队列前已经创建，等待调度时取消也需要清理。
        val size = withContext(ioDispatcher) {
            val output = openOutput(uriString)
                ?: throw ThemePackageException(ThemePackageFailureReason.IO_ERROR, "unable to open saf output")
            output.use { stream ->
                val bytes = write(stream).getOrThrow()
                currentCoroutineContext().ensureActive()
                stream.flush()
                bytes
            }
        }
        currentCoroutineContext().ensureActive()
        Result.success(size)
    } catch (error: Throwable) {
        cleanupCreatedDocument(uriString, ioDispatcher, deleteDocument)
        if (error is CancellationException) throw error
        Result.failure(error)
    }

    suspend fun cleanupCreatedDocument(
        uriString: String,
        ioDispatcher: CoroutineDispatcher,
        deleteDocument: (String) -> Boolean,
    ) {
        withContext(NonCancellable + ioDispatcher) {
            runCatching { deleteDocument(uriString) }
        }
    }
}
