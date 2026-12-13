package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 主题存储的窄文件系统边界。
 *
 * 生产实现直接操作真实文件；测试可包装真实文件并确定性地注入替换或重读故障，
 * 不模拟文件系统本身。
 */
internal interface ThemeFileSystem {
    fun ensureDirectory(directory: File): Boolean

    fun exists(file: File): Boolean

    fun readBytes(file: File): ByteArray

    fun writeBytes(file: File, bytes: ByteArray)

    fun copyFile(source: File, target: File)

    fun moveAtomically(source: File, target: File)

    /** 发布不可变正式图：目标已存在时失败，绝不覆盖竞争者。 */
    fun publishNoReplace(source: File, target: File)

    fun delete(file: File): Boolean

    fun listFiles(directory: File): List<File>
}

internal class JvmThemeFileSystem(
    private val moveOperation: (File, File) -> Unit = { source, target ->
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    },
) : ThemeFileSystem {
    override fun ensureDirectory(directory: File): Boolean =
        directory.isDirectory || directory.mkdirs() || directory.isDirectory

    override fun exists(file: File): Boolean = file.exists()

    override fun readBytes(file: File): ByteArray = file.readBytes()

    override fun writeBytes(file: File, bytes: ByteArray) {
        file.parentFile?.let(::ensureDirectory)
        FileOutputStream(file).use { stream ->
            stream.write(bytes)
            stream.flush()
            stream.fd.sync()
        }
    }

    override fun copyFile(source: File, target: File) {
        target.parentFile?.let(::ensureDirectory)
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
                output.flush()
                output.fd.sync()
            }
        }
    }

    /**
     * 仅接受同目录原子替换。文件系统不支持时明确失败，由调用方保留旧索引并删除临时文件；
     * 不用普通 REPLACE_EXISTING 冒充可靠原子替换。
     */
    override fun moveAtomically(source: File, target: File) {
        target.parentFile?.let(::ensureDirectory)
        moveOperation(source, target)
    }

    override fun publishNoReplace(source: File, target: File) {
        target.parentFile?.let(::ensureDirectory)
        val targetPath = target.toPath()
        // 先在目标目录排他占位，再用同目录原子移动替换本事务持有的占位，避免依赖 Android 受限的硬链接。
        Files.createFile(targetPath)
        try {
            moveOperation(source, target)
        } catch (error: Throwable) {
            try {
                Files.deleteIfExists(targetPath)
            } catch (cleanupError: Throwable) {
                error.addSuppressed(cleanupError)
            }
            throw error
        }
    }

    override fun delete(file: File): Boolean = !file.exists() || file.delete()

    override fun listFiles(directory: File): List<File> =
        directory.listFiles()?.toList().orEmpty()
}

internal val DefaultThemeFileSystem: ThemeFileSystem = JvmThemeFileSystem()
