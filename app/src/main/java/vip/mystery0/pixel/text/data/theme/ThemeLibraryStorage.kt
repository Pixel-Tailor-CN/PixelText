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
        parseJsonObjectPreservingLongs(json)
    } catch (_: Throwable) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    }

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
 * [strictStructure] 只供备份校验使用；本机索引保持 2A 的局部容错。
 */
internal fun decodeThemeLibraryValue(
    libraryMap: Map<*, *>,
    moshi: Moshi,
    strictStructure: Boolean = false,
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
    if (strictStructure && !hasCompleteBackupLibraryStructure(libraryMap)) {
        return ThemeLibraryDecodeResult.Failure(ThemeLibraryLoadFailure.CORRUPT)
    }

    val decoded = try {
        // 用保留 Long 的 JSON 文本重新解码，避免 Map -> fromJsonValue 把整数变成 Double。
        moshi.adapter(ThemeLibrary::class.java)
            .fromJson(rawMapAdapter(moshi).toJson(libraryMap.toJsonCompatibleMap()))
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

/**
 * 备份 v2 必须包含真实写出格式的关键对象；空 original 或缺失分区不能靠默认值通过。
 * 仅检查结构，不拒绝未知扩展字段。
 */
private fun hasCompleteBackupLibraryStructure(library: Map<*, *>): Boolean {
    val themes = library["installedThemes"] as? List<*> ?: return false
    return themes.all { item ->
        val theme = item as? Map<*, *> ?: return@all false
        val publicInfo = theme["publicInfo"] as? Map<*, *> ?: return@all false
        val original = theme["original"] as? Map<*, *> ?: return@all false
        val overrides = theme["overrides"] as? Map<*, *> ?: return@all false
        hasCompletePublicInfo(publicInfo) &&
            hasCompleteVisuals(original) &&
            hasCompleteOverrides(overrides)
    }
}

private fun hasCompletePublicInfo(publicInfo: Map<*, *>): Boolean =
    publicInfo["author"].isNullOrString() &&
        publicInfo["description"].isNullOrString() &&
        publicInfo["source"].isNullOrString()

private fun hasCompleteVisuals(visuals: Map<*, *>): Boolean {
    val colorSource = visuals["colorSource"] as? Map<*, *> ?: return false
    if (!hasCompleteColorSource(colorSource)) return false
    if (!hasCompleteBackgrounds(visuals["globalBackground"], requireGlobal = true)) return false
    if (!hasCompleteListVisuals(visuals["list"])) return false
    if (!hasCompleteDetailVisuals(visuals["detail"])) return false
    return true
}

private fun hasCompleteOverrides(overrides: Map<*, *>): Boolean {
    val colorSource = overrides["colorSource"] as? Map<*, *> ?: return false
    val list = overrides["list"] as? Map<*, *> ?: return false
    val detail = overrides["detail"] as? Map<*, *> ?: return false
    if (!hasCompleteColorSourceOverrides(colorSource)) return false
    if (!hasCompleteBackgroundOverrides(overrides["globalBackground"])) return false
    if (!hasCompleteListOverrides(list)) return false
    if (!hasCompleteDetailOverrides(detail)) return false
    return true
}

private fun hasCompleteColorSource(source: Map<*, *>): Boolean =
    source["kind"] is String &&
        source["paletteVersion"].asIntOrNull() != null &&
        source["useSameSeed"] is Boolean &&
        source["lightSeedColor"].isNullableIntOrNull() &&
        source["darkSeedColor"].isNullableIntOrNull()

private fun hasCompleteColorSourceOverrides(source: Map<*, *>): Boolean =
    source["kind"].isNullOrString() &&
        source["useSameSeed"] is String &&
        source["lightSeedColor"].isNullableIntOrNull() &&
        source["darkSeedColor"].isNullableIntOrNull()

private fun hasCompleteListVisuals(value: Any?): Boolean {
    val list = value as? Map<*, *> ?: return false
    val light = list["light"] as? Map<*, *> ?: return false
    val dark = list["dark"] as? Map<*, *> ?: return false
    return light["rowBackgroundOpacity"].asDoubleOrNull() != null &&
        dark["rowBackgroundOpacity"].asDoubleOrNull() != null &&
        hasCompleteBackgrounds(list["backgrounds"], requireGlobal = false)
}

private fun hasCompleteDetailVisuals(value: Any?): Boolean {
    val detail = value as? Map<*, *> ?: return false
    return detail["light"] is Map<*, *> &&
        detail["dark"] is Map<*, *> &&
        hasCompleteBackgrounds(detail["backgrounds"], requireGlobal = false) &&
        detail["tintFromBackgroundImage"] is Boolean
}

private fun hasCompleteBackgrounds(value: Any?, requireGlobal: Boolean): Boolean {
    val backgrounds = value as? Map<*, *> ?: return false
    val light = backgrounds["light"] as? Map<*, *> ?: return false
    val dark = backgrounds["dark"] as? Map<*, *> ?: return false
    if (!hasCompleteBackground(light, requireGlobal)) return false
    if (!hasCompleteBackground(dark, requireGlobal)) return false
    return backgrounds["useSameBackgroundImage"] is Boolean &&
        backgrounds["sharedBackgroundImageMode"] is String
}

private fun hasCompleteBackground(background: Map<*, *>, requireGlobal: Boolean): Boolean {
    val kind = background["kind"] as? String ?: return false
    if (requireGlobal && kind == "INHERIT") return false
    val image = background["image"]
    if (kind == "IMAGE" && image !is Map<*, *>) return false
    return true
}

private fun hasCompleteBackgroundOverrides(value: Any?): Boolean {
    val overrides = value as? Map<*, *> ?: return false
    overrides["light"]?.let { light ->
        val map = light as? Map<*, *> ?: return false
        if (!hasCompleteBackground(map, requireGlobal = true)) return false
    }
    overrides["dark"]?.let { dark ->
        val map = dark as? Map<*, *> ?: return false
        if (!hasCompleteBackground(map, requireGlobal = true)) return false
    }
    if (overrides["sharing"] != null) {
        val sharing = overrides["sharing"] as? Map<*, *> ?: return false
        if (sharing["useSameBackgroundImage"] !is Boolean) return false
        if (sharing["sharedBackgroundImageMode"] !is String) return false
    }
    return true
}

private fun hasCompleteListOverrides(list: Map<*, *>): Boolean {
    val light = list["light"] as? Map<*, *> ?: return false
    val dark = list["dark"] as? Map<*, *> ?: return false
    if (!hasCompleteAppearanceOverride(light, LIST_COLOR_OVERRIDE_KEYS) ||
        !hasCompleteAppearanceOverride(dark, LIST_COLOR_OVERRIDE_KEYS)
    ) {
        return false
    }
    val sharing = list["backgroundSharing"]
    if (sharing != null) {
        val map = sharing as? Map<*, *> ?: return false
        if (map["useSameBackgroundImage"] !is Boolean) return false
        if (map["sharedBackgroundImageMode"] !is String) return false
    }
    return true
}

private fun hasCompleteDetailOverrides(detail: Map<*, *>): Boolean {
    val light = detail["light"] as? Map<*, *> ?: return false
    val dark = detail["dark"] as? Map<*, *> ?: return false
    if (!hasCompleteAppearanceOverride(light, DETAIL_COLOR_OVERRIDE_KEYS) ||
        !hasCompleteAppearanceOverride(dark, DETAIL_COLOR_OVERRIDE_KEYS)
    ) {
        return false
    }
    if (detail["tintFromBackgroundImage"] !is String) return false
    val sharing = detail["backgroundSharing"]
    if (sharing != null) {
        val map = sharing as? Map<*, *> ?: return false
        if (map["useSameBackgroundImage"] !is Boolean) return false
        if (map["sharedBackgroundImageMode"] !is String) return false
    }
    return true
}

private val LIST_COLOR_OVERRIDE_KEYS = listOf(
    "rowBackgroundColor",
    "senderColor",
    "summaryColor",
    "timestampColor",
    "unreadIndicatorColor",
)

private val DETAIL_COLOR_OVERRIDE_KEYS = listOf(
    "receivedTextColor",
    "sentTextColor",
    "receivedBubbleColor",
    "sentBubbleColor",
    "inputBackgroundColor",
)

private fun hasCompleteAppearanceOverride(
    value: Map<*, *>,
    colorKeys: List<String>,
): Boolean {
    value["background"]?.let { background ->
        val map = background as? Map<*, *> ?: return false
        if (!hasCompleteBackground(map, requireGlobal = false)) return false
    }
    if (!value["rowBackgroundOpacity"].isNullableFiniteNumber()) return false
    return colorKeys.all { key ->
        val selection = value[key] ?: return@all true
        val map = selection as? Map<*, *> ?: return@all false
        val kind = map["kind"] as? String ?: return@all false
        kind != "CUSTOM" || map["reference"] is Map<*, *>
    }
}

private fun Any?.isNullableIntOrNull(): Boolean =
    this == null || asIntOrNull() != null

private fun Any?.isNullableFiniteNumber(): Boolean {
    if (this == null) return true
    val number = this as? Number ?: return false
    return number.toDouble().isFinite()
}

private fun Any?.isNullOrString(): Boolean = this == null || this is String

private enum class ShapeCheck { OK, CORRUPT, UNSUPPORTED }

private fun Any?.asIntOrNull(): Int? {
    val value = asLongOrNull() ?: return null
    if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
        return null
    }
    return value.toInt()
}

private fun Any?.asLongOrNull(): Long? = when (this) {
    is Long -> this
    is Int -> toLong()
    is Short -> toLong()
    is Byte -> toLong()
    else -> null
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
            parseJsonObjectPreservingLongs(json)
        } catch (_: Throwable) {
            return LegacyDecode.Failure(ThemeLibraryLoadFailure.CORRUPT)
        }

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
