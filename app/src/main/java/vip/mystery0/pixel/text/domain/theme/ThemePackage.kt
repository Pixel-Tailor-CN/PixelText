package vip.mystery0.pixel.text.domain.theme

const val THEME_PACKAGE_EXTENSION = "pttheme"
const val THEME_PACKAGE_MIME_TYPE = "application/vnd.pixeltext.theme+zip"
const val THEME_PACKAGE_FORMAT = "pixeltext-theme"
const val CURRENT_THEME_PACKAGE_MANIFEST_VERSION = 1
const val CURRENT_THEME_PACKAGE_THEME_VERSION = 1
const val CURRENT_THEME_PACKAGE_PALETTE_VERSION = 1

const val THEME_PACKAGE_MANIFEST_ENTRY = "manifest.json"
const val THEME_PACKAGE_THEME_ENTRY = "theme.json"
const val THEME_PACKAGE_PREVIEW_ENTRY = "preview.webp"
const val THEME_PACKAGE_ASSETS_DIR = "assets"

const val MAX_THEME_PACKAGE_BYTES = 64L * 1024 * 1024
const val MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES = 64L * 1024 * 1024
const val MAX_THEME_PACKAGE_JSON_BYTES = 256L * 1024
const val MAX_THEME_PACKAGE_BACKGROUND_IMAGES = 8
const val MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES = 16L * 1024 * 1024
const val MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE = 2160
const val MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES = 1L * 1024 * 1024
const val MAX_THEME_PACKAGE_PREVIEW_IMAGE_EDGE = 1024

/** 清单 + 配置 + 可选预览图 + 最多 8 张背景图。 */
const val MAX_THEME_PACKAGE_ENTRIES = 1 + 1 + 1 + MAX_THEME_PACKAGE_BACKGROUND_IMAGES

enum class ThemePackageExportVariant {
    ORIGINAL,
    PERSONAL,
}

enum class ThemePackageAssetSlot {
    GLOBAL_LIGHT,
    GLOBAL_DARK,
    LIST_LIGHT,
    LIST_DARK,
    DETAIL_LIGHT,
    DETAIL_DARK,
}

enum class ThemePackageInstallMode {
    INSTALL_ONLY,
    INSTALL_AND_ACTIVATE,
}

data class ThemePackagePublicMetadata(
    val name: String,
    val publicInfo: ThemePublicInfo,
    val assetCount: Int,
    val packageSizeBytes: Long,
)

data class ThemePackageAssetSummary(
    val logicalId: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val slots: Set<ThemePackageAssetSlot>,
)

data class ThemePackageDuplicateMatch(
    val themeId: String,
    val displayName: String,
    val originalDisplayName: String,
    val hasVisualOverrides: Boolean,
    val isActive: Boolean,
)

sealed interface ThemePackageExportRequest {
    val themeId: String
    val expectedRevision: Long?

    data class Original(
        override val themeId: String,
        override val expectedRevision: Long? = null,
    ) : ThemePackageExportRequest

    data class Personal(
        override val themeId: String,
        override val expectedRevision: Long? = null,
        val name: String,
        val author: String? = null,
        val description: String? = null,
    ) : ThemePackageExportRequest
}

enum class ThemePackageFailureReason {
    /** 无法读取输入或写出输出流 / 文件系统 I/O 错误。 */
    IO_ERROR,

    /** 可用存储空间不足。 */
    INSUFFICIENT_STORAGE,

    /** ZIP 容器损坏、截断或不是合法普通 ZIP。 */
    CORRUPT_ARCHIVE,

    /** 不允许加密 ZIP（包括 ZipCrypto 与 AES）。 */
    ENCRYPTED_ARCHIVE_NOT_SUPPORTED,

    /** 包含非法路径、路径穿越、绝对路径、反斜杠、目录项或符号链接。 */
    DISALLOWED_ENTRY_PATH,

    /** 包含非白名单文件、重复 ZIP 条目或嵌套压缩包。 */
    DISALLOWED_OR_DUPLICATE_ENTRY,

    /** 缺少 manifest.json 或 theme.json。 */
    MANIFEST_OR_THEME_MISSING,

    /** 包格式标识或 manifest/theme 版本不受支持。 */
    UNSUPPORTED_VERSION,

    /** JSON 语法错误、重复键、整数/枚举/类型不合法或必填字段缺失。 */
    INVALID_SCHEMA_OR_JSON,

    /** 公开文本字段为空、含控制字符/孤立代理或超过码点上限。 */
    INVALID_PUBLIC_TEXT,

    /** manifest 清单条目与 ZIP 实际条目或 theme 引用集合不一致。 */
    ENTRIES_MISMATCH,

    /** 文件长度或 SHA-256 摘要校验失败。 */
    INTEGRITY_CHECK_FAILED,

    /** 文件体积、解压总量、JSON 体积或图片尺寸/体积/数量超出上限。 */
    LIMIT_EXCEEDED,

    /** 缺少引用的背景图片（导出缺图或包内缺图）。 */
    MISSING_ASSET,

    /** 图片字节无效、损坏或包含动态图（GIF/动态 WebP 等）。 */
    INVALID_OR_ANIMATED_IMAGE,

    /** 目标主题不存在或不可导出（如内置默认或并发已删除）。 */
    TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,

    /** 目标修订或重复状态在预览后发生并发变化，拒绝静默重定向。 */
    CONCURRENT_STATE_CONFLICT,

    /** 会话已释放或已消费，不能再继续操作。 */
    SESSION_RELEASED,
}

class ThemePackageException(
    val reason: ThemePackageFailureReason,
    message: String = reason.name,
    val missingSlots: Set<ThemePackageAssetSlot> = emptySet(),
    cause: Throwable? = null,
) : Exception(message, cause)

fun themePackageRequire(
    condition: Boolean,
    reason: ThemePackageFailureReason,
    missingSlots: Set<ThemePackageAssetSlot> = emptySet(),
    lazyMessage: () -> String = { reason.name },
) {
    if (!condition) {
        throw ThemePackageException(
            reason = reason,
            message = lazyMessage(),
            missingSlots = missingSlots,
        )
    }
}

/**
 * 严格校验公开文本字段：拒绝任何控制字符或孤立代理，按 Unicode 码点校验长度上限。
 * [required] 为 true 时拒绝空白；为 false 时空白归一为 null。
 */
fun validateThemePackagePublicText(
    raw: String?,
    maxCodePoints: Int,
    required: Boolean,
    fieldName: String,
): String? {
    if (raw == null) {
        themePackageRequire(!required, ThemePackageFailureReason.INVALID_PUBLIC_TEXT) {
            "$fieldName is required"
        }
        return null
    }
    var index = 0
    while (index < raw.length) {
        val ch = raw[index]
        if (ch.isHighSurrogate()) {
            themePackageRequire(
                index + 1 < raw.length && raw[index + 1].isLowSurrogate(),
                ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            ) { "$fieldName contains lone high surrogate" }
        } else if (ch.isLowSurrogate()) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
                "$fieldName contains lone low surrogate",
            )
        }
        val codePoint = raw.codePointAt(index)
        themePackageRequire(
            !Character.isISOControl(codePoint),
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
        ) { "$fieldName contains control character" }
        index += Character.charCount(codePoint)
    }
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) {
        themePackageRequire(!required, ThemePackageFailureReason.INVALID_PUBLIC_TEXT) {
            "$fieldName must not be blank"
        }
        return null
    }
    val count = trimmed.codePointCount(0, trimmed.length)
    themePackageRequire(
        count <= maxCodePoints,
        ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
    ) { "$fieldName exceeds max code points limit=$maxCodePoints" }
    return trimmed
}

fun validateThemePackageName(raw: String?): String =
    requireNotNull(
        validateThemePackagePublicText(
            raw = raw,
            maxCodePoints = MAX_THEME_DISPLAY_NAME_LENGTH,
            required = true,
            fieldName = "name",
        ),
    )

fun validateThemePackageAuthor(raw: String?): String? =
    validateThemePackagePublicText(
        raw = raw,
        maxCodePoints = MAX_THEME_AUTHOR_LENGTH,
        required = false,
        fieldName = "author",
    )

fun validateThemePackageDescription(raw: String?): String? =
    validateThemePackagePublicText(
        raw = raw,
        maxCodePoints = MAX_THEME_DESCRIPTION_LENGTH,
        required = false,
        fieldName = "description",
    )

fun validateThemePackageSource(raw: String?): String? =
    validateThemePackagePublicText(
        raw = raw,
        maxCodePoints = MAX_THEME_SOURCE_LENGTH,
        required = false,
        fieldName = "source",
    )

/**
 * 为同名主题或另存副本生成不冲突且不超码点上限的建议名称（例如 `<名称> (2)`）。
 * 绝不用于拼接本地文件路径。
 */
fun suggestNonConflictingThemeDisplayName(
    baseName: String,
    existingDisplayNames: Collection<String>,
    forceSuffix: Boolean = false,
): String {
    val cleanBase = validateThemePackageName(baseName)
    val used = existingDisplayNames.map { it.trim() }.toSet()
    if (!forceSuffix && cleanBase !in used) {
        return cleanBase
    }
    var index = 2
    while (true) {
        val suffix = " ($index)"
        val suffixCodePoints = suffix.codePointCount(0, suffix.length)
        val maxBaseCodePoints = (MAX_THEME_DISPLAY_NAME_LENGTH - suffixCodePoints).coerceAtLeast(1)
        val prefix = cleanBase.takeUnicodeCodePoints(maxBaseCodePoints).trimEnd()
        val candidate = "$prefix$suffix"
        if (candidate !in used) {
            return candidate
        }
        index++
    }
}

/** 生成「分享我的版本」时保留的原作来源展示字符串，按来源码点上限截断并清理控制字符。 */
fun buildThemePackageProvenance(theme: InstalledTheme): String {
    val existingSource = theme.publicInfo.source
        ?.let { runCatching { validateThemePackageSource(it) }.getOrNull() }
    if (existingSource != null) {
        return existingSource
    }
    val originalName = theme.originalDisplayName
        .filterNot { it.isISOControl() }
        .trim()
        .takeUnicodeCodePoints(MAX_THEME_DISPLAY_NAME_LENGTH)
        .trim()
        .ifEmpty { theme.displayName.filterNot { it.isISOControl() }.trim() }
    val author = theme.publicInfo.author
        ?.filterNot { it.isISOControl() }
        ?.trim()
        ?.takeUnicodeCodePoints(MAX_THEME_AUTHOR_LENGTH)
        ?.trim()
        ?.ifEmpty { null }
    val combined = if (author != null) "$originalName ($author)" else originalName
    return combined.takeUnicodeCodePoints(MAX_THEME_SOURCE_LENGTH).trim()
}
