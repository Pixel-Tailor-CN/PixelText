package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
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

    fun delete(file: File): Boolean

    fun listFiles(directory: File): List<File>
}

internal object JvmThemeFileSystem : ThemeFileSystem {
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

    override fun moveAtomically(source: File, target: File) {
        target.parentFile?.let(::ensureDirectory)
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            // 同一目录内的普通替换仍保留“先写临时文件再替换”的顺序，不先删旧索引。
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: FileAlreadyExistsException) {
            // 个别文件系统在 ATOMIC_MOVE 与已存在目标组合下仍要求显式替换。
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    override fun delete(file: File): Boolean = !file.exists() || file.delete()

    override fun listFiles(directory: File): List<File> =
        directory.listFiles()?.toList().orEmpty()
}
