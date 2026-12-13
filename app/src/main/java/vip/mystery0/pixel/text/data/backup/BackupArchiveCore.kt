package vip.mystery0.pixel.text.data.backup

import android.annotation.SuppressLint
import com.squareup.moshi.Moshi
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import vip.mystery0.pixel.text.domain.backup.BackupSection

private val THEME_IMAGE_NAME = Regex("theme/[a-zA-Z0-9_-]+\\.webp")

internal fun backupEntryLimitFor(schemaVersion: Int): Int =
    if (schemaVersion >= CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS) {
        MAX_BACKUP_ENTRIES_V2
    } else {
        MAX_BACKUP_ENTRIES_V1
    }

internal fun backupSettingsLimitFor(schemaVersion: Int): Long =
    if (schemaVersion >= CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS) {
        MAX_BACKUP_SETTINGS_BYTES_V2
    } else {
        MAX_BACKUP_SETTINGS_BYTES_V1
    }

internal fun backupLimitForName(name: String, schemaVersion: Int): Long = when {
    name == "settings.json" -> backupSettingsLimitFor(schemaVersion)
    name == "manifest.json" -> MAX_BACKUP_MANIFEST_BYTES
    name.startsWith("theme/") -> MAX_BACKUP_THEME_IMAGE_BYTES
    name.endsWith(".json") -> MAX_BACKUP_MANIFEST_BYTES
    else -> MAX_BACKUP_BYTES
}

internal fun isAllowedBackupName(name: String): Boolean =
    name == "manifest.json" ||
        name == "settings.json" ||
        name in BACKUP_DATABASES.map { "databases/$it" } ||
        THEME_IMAGE_NAME.matches(name)

/**
 * 容器核心，不依赖 Android Context 或资源字符串。
 *
 * 先限制绝对条目数，再解析清单并按清单版本使用对应上限；
 * 每个条目按名称类别限制实际解压字节，不信任 ZIP 头部声明。
 */
internal class BackupArchiveCore(
    private val moshi: Moshi = Moshi.Builder().build(),
) {
    private val manifestAdapter = moshi.adapter(BackupManifest::class.java)

    suspend fun describe(file: File, name: String): BackupEntry {
        backupFailureRequire(isAllowedBackupName(name), BackupFailureReason.DISALLOWED_FILE)
        backupFailureRequire(file.isFile, BackupFailureReason.INVALID_OR_UNSUPPORTED)
        return BackupEntry(name, file.length(), digest(file))
    }

    suspend fun export(
        directory: File,
        manifest: BackupManifest,
        archive: File,
        password: CharArray?,
    ) {
        validateManifest(manifest)
        backupFailureRequire(
            manifest.schemaVersion == (
                if (BackupSection.SETTINGS in manifest.sections) {
                    CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS
                } else {
                    CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS
                }
            ),
            BackupFailureReason.UNSUPPORTED_FORMAT,
        )
        val hasSettings = BackupSection.SETTINGS in manifest.sections
        val settingsFile = File(directory, "settings.json")
        backupFailureRequire(
            hasSettings == settingsFile.isFile,
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        if (hasSettings) {
            backupFailureRequire(
                settingsFile.length() <= backupSettingsLimitFor(manifest.schemaVersion),
                BackupFailureReason.SIZE_LIMIT,
            )
        }
        val actual = directory.walkTopDown()
            .filter { it.isFile && it != archive }
            .map { it.relativeTo(directory).invariantSeparatorsPath }
            .filterNot { it == "manifest.json" }
            .toSet()
        backupFailureRequire(
            actual == manifest.entries.map { it.name }.toSet(),
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        if (!hasSettings) {
            backupFailureRequire(
                File(directory, "theme").listFiles().isNullOrEmpty(),
                BackupFailureReason.ENTRIES_MISMATCH,
            )
        }
        var total = 0L
        manifest.entries.forEach { entry ->
            val file = File(directory, entry.name)
            val limit = backupLimitForName(entry.name, manifest.schemaVersion)
            backupFailureRequire(
                file.isFile && file.length() <= limit,
                BackupFailureReason.SIZE_LIMIT,
            )
            backupFailureRequire(
                file.length() == entry.size,
                BackupFailureReason.ENTRIES_MISMATCH,
            )
            total += file.length()
            backupFailureRequire(
                total <= MAX_BACKUP_BYTES,
                BackupFailureReason.SIZE_LIMIT,
            )
        }
        val manifestFile = File(directory, "manifest.json")
        val manifestText = manifestAdapter.toJson(manifest)
        backupFailureRequire(
            manifestText.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_MANIFEST_BYTES,
            BackupFailureReason.SIZE_LIMIT,
        )
        manifestFile.writeText(manifestText)
        total += manifestFile.length()
        backupFailureRequire(total <= MAX_BACKUP_BYTES, BackupFailureReason.SIZE_LIMIT)
        backupFailureRequire(
            password == null || password.isNotEmpty(),
            BackupFailureReason.INVALID_OR_UNSUPPORTED,
        )
        ZipFile(archive, password).use { zip ->
            (manifest.entries.map { it.name } + "manifest.json").forEach { name ->
                currentCoroutineContext().ensureActive()
                backupFailureRequire(
                    isAllowedBackupName(name),
                    BackupFailureReason.DISALLOWED_FILE,
                )
                val parameters = ZipParameters().apply {
                    fileNameInZip = name
                    isEncryptFiles = password != null
                    if (password != null) {
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }
                zip.addFile(File(directory, name), parameters)
            }
        }
        backupFailureRequire(archive.length() <= MAX_BACKUP_BYTES, BackupFailureReason.SIZE_LIMIT)
    }

    suspend fun inspect(
        archive: File,
        password: CharArray?,
        directory: File,
    ): BackupManifest {
        ZipFile(archive, password).use { zip ->
            val headers = zip.fileHeaders
            backupFailureRequire(
                headers.size in 1..MAX_BACKUP_ENTRIES_V2,
                BackupFailureReason.TOO_MANY_ENTRIES,
            )
            backupFailureRequire(
                headers.map { it.fileName }.toSet().size == headers.size,
                BackupFailureReason.ENTRIES_MISMATCH,
            )
            val encryption = headers.map { it.isEncrypted }.toSet()
            backupFailureRequire(
                encryption.size == 1,
                BackupFailureReason.INVALID_OR_UNSUPPORTED,
            )
            // 加密备份必须先拿到密码，否则 zip4j 只会报解压失败，用户无法知道是开关没打开。
            if (encryption == setOf(true) && (password == null || password.isEmpty())) {
                throw BackupFailure(BackupFailureReason.ENCRYPTED_NEEDS_PASSWORD)
            }
            headers.forEach { header ->
                backupFailureRequire(!header.isDirectory, BackupFailureReason.DISALLOWED_FILE)
                backupFailureRequire(
                    isAllowedBackupName(header.fileName),
                    BackupFailureReason.DISALLOWED_FILE,
                )
                if (header.isEncrypted) {
                    backupFailureRequire(
                        header.encryptionMethod == EncryptionMethod.AES &&
                            header.aesExtraDataRecord?.aesKeyStrength == AesKeyStrength.KEY_STRENGTH_256,
                        BackupFailureReason.INVALID_OR_UNSUPPORTED,
                    )
                }
            }
            val manifestHeader = headers.singleOrNull { it.fileName == "manifest.json" }
                ?: throw BackupFailure(BackupFailureReason.MANIFEST_MISSING)
            backupFailureRequire(
                manifestHeader.uncompressedSize in 0..MAX_BACKUP_MANIFEST_BYTES,
                BackupFailureReason.SIZE_LIMIT,
            )
            checkStagingSpace(directory, manifestHeader.uncompressedSize)
            var total = extract(zip, manifestHeader, directory, MAX_BACKUP_MANIFEST_BYTES)
            val manifest = try {
                manifestAdapter.fromJson(File(directory, "manifest.json").readText())
            } catch (_: Exception) {
                null
            } ?: throw BackupFailure(BackupFailureReason.INVALID_OR_UNSUPPORTED)
            validateManifest(manifest)
            backupFailureRequire(
                headers.size <= backupEntryLimitFor(manifest.schemaVersion),
                BackupFailureReason.TOO_MANY_ENTRIES,
            )

            val hasSettings = BackupSection.SETTINGS in manifest.sections
            val settingsHeaders = headers.filter { it.fileName == "settings.json" }
            backupFailureRequire(
                hasSettings == settingsHeaders.isNotEmpty(),
                BackupFailureReason.ENTRIES_MISMATCH,
            )
            val themeHeaders = headers.filter { it.fileName.startsWith("theme/") }
            if (!hasSettings) {
                backupFailureRequire(
                    settingsHeaders.isEmpty() && themeHeaders.isEmpty(),
                    BackupFailureReason.ENTRIES_MISMATCH,
                )
            }

            headers.filter { it != manifestHeader }.forEach { header ->
                currentCoroutineContext().ensureActive()
                val limit = backupLimitForName(header.fileName, manifest.schemaVersion)
                backupFailureRequire(
                    header.uncompressedSize in 0..minOf(limit, MAX_BACKUP_BYTES - total),
                    BackupFailureReason.SIZE_LIMIT,
                )
                checkStagingSpace(directory, header.uncompressedSize)
                total += extract(zip, header, directory, minOf(limit, MAX_BACKUP_BYTES - total))
            }
            backupFailureRequire(total <= MAX_BACKUP_BYTES, BackupFailureReason.SIZE_LIMIT)
        }

        val manifestFile = File(directory, "manifest.json")
        backupFailureRequire(manifestFile.isFile, BackupFailureReason.MANIFEST_MISSING)
        val manifest = try {
            manifestAdapter.fromJson(manifestFile.readText())
        } catch (_: Exception) {
            null
        } ?: throw BackupFailure(BackupFailureReason.MANIFEST_MISSING)
        verifyStaged(directory, manifest, ignored = setOf(archive.name))
        return manifest
    }

    // 暂存需要保留 16 MiB 余量，不主动清理其他应用缓存来换取可用空间。
    @SuppressLint("UsableSpace")
    private fun checkStagingSpace(directory: File, requiredBytes: Long) {
        backupFailureRequire(
            directory.usableSpace > requiredBytes + 16L * 1024 * 1024,
            BackupFailureReason.INSUFFICIENT_STAGING_SPACE,
        )
    }

    /** 预览到提交之间重新核对暂存文件，防止解析后文件被替换或损坏。 */
    suspend fun verifyStaged(
        directory: File,
        manifest: BackupManifest,
        ignored: Set<String> = emptySet(),
    ) {
        validateManifest(manifest)
        val listed = manifest.entries.map { it.name }
        backupFailureRequire(
            listed.size == listed.toSet().size && "manifest.json" !in listed,
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        val actual = directory.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(directory).invariantSeparatorsPath }
            .filterNot { it == "manifest.json" || it in ignored }
            .toSet()
        backupFailureRequire(
            actual == listed.toSet(),
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        for ((name, size, sha256) in manifest.entries) {
            currentCoroutineContext().ensureActive()
            val file = File(directory, name)
            backupFailureRequire(
                file.isFile && file.length() == size && digest(file) == sha256,
                BackupFailureReason.INTEGRITY_FAILED,
            )
        }
    }

    private fun validateManifest(manifest: BackupManifest) {
        backupFailureRequire(
            manifest.format == BACKUP_FORMAT &&
                manifest.schemaVersion in CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS..
                    CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS,
            BackupFailureReason.UNSUPPORTED_FORMAT,
        )
        backupFailureRequire(
            manifest.sections.isNotEmpty() &&
                manifest.sections.distinct().size == manifest.sections.size,
            BackupFailureReason.INVALID_OR_UNSUPPORTED,
        )
        backupFailureRequire(
            manifest.smsCount in 0..MAX_SMS_COUNT,
            BackupFailureReason.INVALID_OR_UNSUPPORTED,
        )
        val listed = manifest.entries.map { it.name }
        backupFailureRequire(
            listed.size == listed.toSet().size && "manifest.json" !in listed,
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        backupFailureRequire(
            (listed.size + 1) <= backupEntryLimitFor(manifest.schemaVersion),
            BackupFailureReason.TOO_MANY_ENTRIES,
        )
        manifest.entries.forEach { entry ->
            backupFailureRequire(
                isAllowedBackupName(entry.name),
                BackupFailureReason.DISALLOWED_FILE,
            )
        }
        val expectedSettings = BackupSection.SETTINGS in manifest.sections
        backupFailureRequire(
            expectedSettings == ("settings.json" in listed),
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        if (!expectedSettings) {
            backupFailureRequire(
                listed.none { it.startsWith("theme/") },
                BackupFailureReason.ENTRIES_MISMATCH,
            )
        }
    }

    private suspend fun extract(
        zip: ZipFile,
        header: FileHeader,
        directory: File,
        limit: Long,
    ): Long {
        val target = File(directory, header.fileName)
        backupFailureRequire(
            target.canonicalFile.toPath().startsWith(directory.canonicalFile.toPath()),
            BackupFailureReason.DISALLOWED_FILE,
        )
        target.parentFile?.mkdirs()
        return zip.getInputStream(header).use { input ->
            target.outputStream().use { output -> copyLimited(input, output, limit) }
        }
    }

    suspend fun copyLimited(
        input: InputStream,
        output: OutputStream,
        limit: Long,
    ): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            backupFailureRequire(total <= limit, BackupFailureReason.SIZE_LIMIT)
            output.write(buffer, 0, count)
        }
        return total
    }

    suspend fun digest(file: File): String {
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                hash.update(buffer, 0, read)
            }
        }
        return hash.digest().joinToString("") { "%02x".format(it) }
    }
}
