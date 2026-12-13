package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_LIBRARY_SCHEMA_VERSION
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_SCHEMA_VERSION
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.toInitialLibrary

internal const val CURRENT_THEME_LIBRARY_STORAGE_VERSION = 1
internal const val THEME_LIBRARY_FILE_NAME = "library.json"

/** 旧 v1 配置与更早字号偏好的读取/清理边界，生产实现基于 SharedPreferences。 */
internal interface ThemeLegacySource {
    fun readLegacyConfigurationJson(): String?

    fun readLegacyTextScale(): Float?

    fun clearLegacyConfiguration()

    fun clearLegacyTextScale()
}

internal sealed interface ThemeStorageLoadResult {
    data class Success(val library: ThemeLibrary) : ThemeStorageLoadResult

    data class Failure(val failure: ThemeLibraryLoadFailure) : ThemeStorageLoadResult
}

/**
 * 索引与备份共用同一套严格解码结果。
 * [canonical] 表示解码值本身已与规范化结果一致；备份必须要求规范化不改写坏字段。
 */
internal sealed interface ThemeLibraryDecodeResult {
    data class Success(
        val library: ThemeLibrary,
        val canonical: Boolean,
    ) : ThemeLibraryDecodeResult

    data class Failure(val failure: ThemeLibraryLoadFailure) : ThemeLibraryDecodeResult
}

@JsonClass(generateAdapter = true)
internal data class ThemeLibraryDocument(
    val formatVersion: Int = CURRENT_THEME_LIBRARY_STORAGE_VERSION,
    val library: ThemeLibrary = ThemeLibrary(),
)

private fun rawMapAdapter(moshi: Moshi): com.squareup.moshi.JsonAdapter<Map<String, Any?>> =
    moshi.adapter(
        Types.newParameterizedType(
            Map::class.java,
            String::class.java,
            Any::class.java,
        ),
    )

/** 解析带外层格式版本的索引文档，先校验版本再看库内容。 */
internal fun decodeThemeLibraryDocument(
    json: String,
    moshi: Moshi,
): ThemeLibraryDecodeResult {
    val root = try {
        rawMapAdapter(moshi).fromJson(json)
    } catch (_: Throwable) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    } ?: return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)

    val formatVersion = root["formatVersion"].asIntOrNull()
        ?: return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    if (formatVersion != CURRENT_THEME_LIBRARY_STORAGE_VERSION) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.UNSUPPORTED_VERSION)
    }
    val libraryMap = root["library"] as? Map<*, *>
        ?: return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    return decodeThemeLibraryValue(libraryMap, moshi)
}

/**
 * 校验库外层必要字段、版本与规范化稳定性。
 * 备份导入要求 [ThemeLibraryDecodeResult.Success.canonical]，索引恢复仍允许局部规范化。
 */
internal fun decodeThemeLibraryValue(
    libraryMap: Map<*, *>,
    moshi: Moshi,
): ThemeLibraryDecodeResult {
    when (validateLibraryShape(libraryMap)) {
        ShapeCheck.CORRUPT -> return ThemeLibraryDecodeResult.Failure(
            ThemeLibraryLoadFailure.CORRUPT,
        )
        ShapeCheck.UNSUPPORTED -> return ThemeLibraryDecodeResult.Failure(
            ThemeLibraryLoadFailure.UNSUPPORTED_VERSION,
        )
        ShapeCheck.OK -> Unit
    }

    val decoded = try {
        moshi.adapter(ThemeLibrary::class.java).fromJsonValue(libraryMap)
    } catch (_: Throwable) {
        null
    } ?: return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)

    if (decoded.schemaVersion != CURRENT_THEME_LIBRARY_SCHEMA_VERSION) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.UNSUPPORTED_VERSION)
    }
    val normalized = try {
        decoded.normalized()
    } catch (_: Throwable) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    }
    return ThemeLibraryDecodeResult.Success(normalized, canonical = decoded == normalized)
}

private fun validateLibraryShape(library: Map<*, *>): ShapeCheck {
    val schemaVersion = library["schemaVersion"].asIntOrNull()
        ?: return ShapeCheck.CORRUPT
    if (schemaVersion != CURRENT_THEME_LIBRARY_SCHEMA_VERSION) {
        return ShapeCheck.UNSUPPORTED
    }
    if (library["activeThemeId"] !is String) {
        return ShapeCheck.CORRUPT
    }
    if (library["appearanceMode"] !is String) {
        return ShapeCheck.CORRUPT
    }
    val reading = library["readingPreferences"] as? Map<*, *>
        ?: return ShapeCheck.CORRUPT
    if (reading["showSimInfo"] !is Boolean) {
        return ShapeCheck.CORRUPT
    }
    if (reading["inputPlaceholder"] !is String) {
        return ShapeCheck.CORRUPT
    }
    if (reading["textScale"].asDoubleOrNull() == null) {
        return ShapeCheck.CORRUPT
    }
    val themes = library["installedThemes"] as? List<*>
        ?: return ShapeCheck.CORRUPT
    if (themes.isEmpty()) {
        return ShapeCheck.CORRUPT
    }
    themes.forEach { item ->
        val theme = item as? Map<*, *> ?: return ShapeCheck.CORRUPT
        if (theme["id"] !is String ||
            theme["displayName"] !is String ||
            theme["originalDisplayName"] !is String ||
            theme["publicInfo"] !is Map<*, *> ||
            theme["source"] !is String ||
            theme["installedAt"].asLongOrNull() == null ||
            theme["revision"].asLongOrNull() == null ||
            theme["original"] !is Map<*, *> ||
            theme["overrides"] !is Map<*, *>
        ) {
            return ShapeCheck.CORRUPT
        }
    }
    return ShapeCheck.OK
}

private enum class ShapeCheck { OK, CORRUPT, UNSUPPORTED }

private fun Any?.asIntOrNull(): Int? {
    val value = asLongOrNull() ?: return null
    if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
        return null
    }
    return value.toInt()
}

private fun Any?.asLongOrNull(): Long? {
    val number = this as? Number ?: return null
    val double = number.toDouble()
    if (!double.isFinite() || double % 1.0 != 0.0) {
        return null
    }
    if (double < Long.MIN_VALUE.toDouble() || double > Long.MAX_VALUE.toDouble()) {
        return null
    }
    return double.toLong()
}

private fun Any?.asDoubleOrNull(): Double? {
    val number = this as? Number ?: return null
    val value = number.toDouble()
    return value.takeIf { it.isFinite() }
}

/**
 * 主题库索引的纯 JVM 读写核心。先验证外层格式与必要字段，再解码并规范化领域模型；
 * 不允许把缺字段或旧 v1 配置当作默认库。迁移只有在写入并重读一致后才清理旧键。
 */
internal class ThemeLibraryStorage(
    rootDir: File,
    private val moshi: Moshi,
    private val legacySource: ThemeLegacySource?,
    private val fs: ThemeFileSystem = DefaultThemeFileSystem,
    private val newThemeId: () -> String = { "theme_migrated" },
    private val installedAt: () -> Long = { System.currentTimeMillis() },
) {
    val rootDir: File = rootDir
    val libraryFile: File = File(rootDir, THEME_LIBRARY_FILE_NAME)

    private val legacyAdapter = moshi.adapter(ThemeConfiguration::class.java)
    private val documentAdapter = moshi.adapter(ThemeLibraryDocument::class.java)
    private val rawMapAdapter = rawMapAdapter(moshi)

    fun load(): ThemeStorageLoadResult {
        return try {
            if (fs.exists(libraryFile)) {
                val result = readLibraryFile()
                if (result is ThemeStorageLoadResult.Success) {
                    clearLegacyBestEffort()
                    cleanStaleIndexTemps()
                }
                result
            } else {
                migrate()
            }
        } catch (_: Throwable) {
            ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.IO)
        }
    }

    fun persist(library: ThemeLibrary): Result<Unit> {
        return try {
            val normalized = library.normalized()
            writeDocument(normalized)
            cleanStaleIndexTemps()
            Result.success(Unit)
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private fun readLibraryFile(): ThemeStorageLoadResult {
        val bytes = try {
            fs.readBytes(libraryFile)
        } catch (_: Throwable) {
            return ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.IO)
        }
        return decodeDocument(bytes.toString(StandardCharsets.UTF_8))
    }

    private fun decodeDocument(json: String): ThemeStorageLoadResult {
        return when (val result = decodeThemeLibraryDocument(json, moshi)) {
            is ThemeLibraryDecodeResult.Success -> ThemeStorageLoadResult.Success(result.library)
            is ThemeLibraryDecodeResult.Failure -> ThemeStorageLoadResult.Failure(result.failure)
        }
    }

    private fun migrate(): ThemeStorageLoadResult {
        val legacyJson = try {
            legacySource?.readLegacyConfigurationJson()
        } catch (_: Throwable) {
            return ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.IO)
        }

        if (legacyJson != null) {
            return when (val decoded = decodeLegacyConfiguration(legacyJson)) {
                is LegacyDecode.Failure -> ThemeStorageLoadResult.Failure(decoded.failure)
                is LegacyDecode.Success -> {
                    val library = try {
                        decoded.configuration.toInitialLibrary(
                            id = newThemeId(),
                            installedAt = installedAt(),
                        )
                    } catch (_: Throwable) {
                        return ThemeStorageLoadResult.Failure(
                            ThemeLibraryLoadFailure.CORRUPT,
                        )
                    }
                    writeVerifyAndCleanup(library)
                }
            }
        }

        val legacyScale = try {
            legacySource?.readLegacyTextScale()
        } catch (_: Throwable) {
            // 读取更早字号失败不能静默落默认值；保留旧键供显式重试。
            return ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.IO)
        }
        val library = ThemeLibrary(
            readingPreferences = ReadingPreferences(
                textScale = legacyScale ?: DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE,
            ).normalized(),
        ).normalized()
        return writeVerifyAndCleanup(library)
    }

    private fun decodeLegacyConfiguration(json: String): LegacyDecode {
        val root = try {
            rawMapAdapter.fromJson(json)
        } catch (_: Throwable) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        } ?: return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)

        val schemaVersion = root["schemaVersion"].asIntOrNull()
            ?: return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        if (schemaVersion != CURRENT_THEME_SCHEMA_VERSION) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.UNSUPPORTED_VERSION)
        }
        if (root["conversationDetail"] !is Map<*, *>) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        }
        val decoded = try {
            legacyAdapter.fromJson(json)
        } catch (_: Throwable) {
            null
        } ?: return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        if (decoded.schemaVersion != CURRENT_THEME_SCHEMA_VERSION) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.UNSUPPORTED_VERSION)
        }
        val normalized = try {
            decoded.normalized()
        } catch (_: Throwable) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        }
        return LegacyDecode.Success(normalized)
    }

    /** 迁移写入必须重读一致才确认成功并清理旧键；失败删除新索引以便下次重试。 */
    private fun writeVerifyAndCleanup(library: ThemeLibrary): ThemeStorageLoadResult {
        return try {
            val normalized = library.normalized()
            writeDocument(normalized)
            when (val readBack = readLibraryFile()) {
                is ThemeStorageLoadResult.Failure -> {
                    deleteIndexBestEffort()
                    ThemeStorageLoadResult.Failure(readBack.failure)
                }
                is ThemeStorageLoadResult.Success -> {
                    if (readBack.library != normalized) {
                        deleteIndexBestEffort()
                        ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
                    } else {
                        clearLegacyBestEffort()
                        cleanStaleIndexTemps()
                        ThemeStorageLoadResult.Success(normalized)
                    }
                }
            }
        } catch (_: Throwable) {
            deleteIndexBestEffort()
            ThemeStorageLoadResult.Failure(ThemeLibraryLoadFailure.IO)
        }
    }

    private fun writeDocument(library: ThemeLibrary) {
        fs.ensureDirectory(rootDir)
        val bytes = documentAdapter.toJson(
            ThemeLibraryDocument(library = library),
        ).toByteArray(StandardCharsets.UTF_8)
        val temp = File(
            rootDir,
            "$THEME_LIBRARY_FILE_NAME.tmp-${UUID.randomUUID()}",
        )
        try {
            fs.writeBytes(temp, bytes)
            fs.moveAtomically(temp, libraryFile)
        } catch (error: Throwable) {
            fs.delete(temp)
            throw error
        }
    }

    private fun clearLegacyBestEffort() {
        val source = legacySource ?: return
        runCatching { source.clearLegacyConfiguration() }
        runCatching { source.clearLegacyTextScale() }
    }

    private fun deleteIndexBestEffort() {
        runCatching { fs.delete(libraryFile) }
        cleanStaleIndexTemps()
    }

    private fun cleanStaleIndexTemps() {
        runCatching {
            fs.listFiles(rootDir).forEach { file ->
                if (file.isFile && file.name.startsWith("$THEME_LIBRARY_FILE_NAME.tmp-")) {
                    fs.delete(file)
                }
            }
        }
    }

    private sealed interface LegacyDecode {
        data class Success(val configuration: ThemeConfiguration) : LegacyDecode

        data class Failure(val failure: ThemeLibraryLoadFailure) : LegacyDecode
    }
}
