package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_EXTENSION
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason

/**
 * 专用只读分享缓存存储，严格与 `theme_packages`、`theme_drafts`、`theme_assets`、`theme_library` 隔离。
 * 不使用主题名称拼接磁盘路径，写入期间受内存登记保护不被清理，分享发起前不删除文件并按过期策略清理。
 */
class ThemePackageShareStore(
    private val cacheRoot: File,
    private val shareDir: File = File(cacheRoot, SHARE_DIR_NAME),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val logger = Logger.getLogger("ThemePackageShareStore")
    private val activeShareDirs: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun prepareShareFile(session: ThemePackageExportSession): Result<File> {
        if (session.isReleased) {
            return Result.failure(ThemePackageException(ThemePackageFailureReason.SESSION_RELEASED))
        }
        return withContext(ioDispatcher) {
            var restrictedRoot: File? = null
            var dir: File? = null
            try {
                restrictedRoot = ensureShareRoot()
                cleanExpiredSharesLocked(restrictedRoot, SHARE_MAX_AGE_MILLIS)
                currentCoroutineContext().ensureActive()

                val randomDir = File(restrictedRoot, UUID.randomUUID().toString()).canonicalFile
                require(randomDir.parentFile == restrictedRoot) { "invalid share directory" }
                Files.createDirectory(randomDir.toPath())
                dir = randomDir
                activeShareDirs += randomDir.path

                val targetFile = File(
                    randomDir,
                    "${UUID.randomUUID()}.$THEME_PACKAGE_EXTENSION",
                ).canonicalFile
                require(targetFile.parentFile == randomDir) { "invalid share file path" }

                val writeResult = session.writeToFile(targetFile)
                if (writeResult.isFailure) {
                    val failure = writeResult.exceptionOrNull()
                        ?: ThemePackageException(ThemePackageFailureReason.IO_ERROR, "share write failed")
                    activeShareDirs -= randomDir.path
                    deleteShareDirectory(randomDir, restrictedRoot)
                    return@withContext Result.failure(failure)
                }

                currentCoroutineContext().ensureActive()
                val stamp = nowMillis()
                targetFile.setLastModified(stamp)
                randomDir.setLastModified(stamp)
                Result.success(targetFile)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    val root = restrictedRoot
                    val created = dir
                    if (root != null && created != null) {
                        activeShareDirs -= created.path
                        deleteShareDirectory(created, root)
                    }
                }
                throw cancelled
            } catch (error: Throwable) {
                val root = restrictedRoot
                val created = dir
                if (root != null && created != null) {
                    activeShareDirs -= created.path
                    deleteShareDirectory(created, root)
                }
                logger.warning("theme share prepare failed type=${error::class.java.simpleName}")
                Result.failure(error)
            } finally {
                dir?.let { activeShareDirs -= it.path }
            }
        }
    }

    suspend fun cleanExpiredShares(maxAgeMillis: Long = SHARE_MAX_AGE_MILLIS) {
        withContext(ioDispatcher) {
            if (!shareDir.isDirectory) return@withContext
            val root = runCatching { ensureShareRoot() }.getOrNull() ?: return@withContext
            cleanExpiredSharesLocked(root, maxAgeMillis)
        }
    }

    private fun ensureShareRoot(): File {
        val canonicalCache = cacheRoot.canonicalFile
        Files.createDirectories(shareDir.toPath())
        val canonicalShare = shareDir.canonicalFile
        if (canonicalShare.parentFile != canonicalCache || !canonicalShare.isDirectory) {
            throw IOException("invalid_theme_share_root")
        }
        return canonicalShare
    }

    private fun cleanExpiredSharesLocked(restrictedRoot: File, maxAgeMillis: Long) {
        val threshold = nowMillis() - maxAgeMillis
        restrictedRoot.listFiles().orEmpty().forEach { entry ->
            val canonical = runCatching { entry.canonicalFile }.getOrNull() ?: return@forEach
            if (canonical.parentFile != restrictedRoot) return@forEach
            if (canonical.path in activeShareDirs) return@forEach
            val effectiveModified = latestModifiedMillis(canonical)
            if (effectiveModified < threshold) {
                if (canonical.isDirectory) {
                    deleteShareDirectory(canonical, restrictedRoot)
                } else {
                    canonical.delete()
                }
            }
        }
    }

    private fun latestModifiedMillis(entry: File): Long {
        if (!entry.isDirectory) return entry.lastModified()
        var latest = entry.lastModified()
        entry.listFiles().orEmpty().forEach { child ->
            val childModified = child.lastModified()
            if (childModified > latest) {
                latest = childModified
            }
        }
        return latest
    }

    private fun deleteShareDirectory(directory: File, restrictedRoot: File) {
        val canonical = runCatching { directory.canonicalFile }.getOrNull() ?: return
        if (canonical.parentFile != restrictedRoot || canonical.path in activeShareDirs) return
        canonical.listFiles().orEmpty().forEach { child ->
            val childCanonical = runCatching { child.canonicalFile }.getOrNull() ?: return@forEach
            if (childCanonical.parentFile == canonical) {
                childCanonical.deleteRecursively()
            }
        }
        canonical.delete()
    }

    companion object {
        const val SHARE_DIR_NAME = "theme_package_share"
        const val SHARE_MAX_AGE_MILLIS = 24L * 60 * 60 * 1000L
    }
}
