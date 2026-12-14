package vip.mystery0.pixel.text.viewmodel.theme

/**
 * 会话内图片取色窄接口。
 *
 * 输入为系统照片选择器临时 URI 字符串，4B 用 Android 压缩采样与共用量化实现并绑定 Koin。
 * 结果仅保留在当前会话内存中，绝不持久化源 URI。
 */
interface ThemeImageColorExtractor {
    suspend fun extract(sourceUri: String): ThemeImageColorExtractionResult
}

data class ThemeImageColorExtraction(
    val seedColor: Int,
    val thumbnailBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ThemeImageColorExtraction) return false
        if (seedColor != other.seedColor) return false
        return when {
            thumbnailBytes == null && other.thumbnailBytes == null -> true
            thumbnailBytes != null && other.thumbnailBytes != null ->
                thumbnailBytes.contentEquals(other.thumbnailBytes)
            else -> false
        }
    }

    override fun hashCode(): Int {
        var result = seedColor
        result = 31 * result + (thumbnailBytes?.contentHashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "ThemeImageColorExtraction(seedColor=$seedColor, hasThumbnail=${thumbnailBytes != null})"
}

sealed interface ThemeImageColorExtractionResult {
    data class Success(val extraction: ThemeImageColorExtraction) : ThemeImageColorExtractionResult

    /** 临时读取权限过期、文件不存在或 IO 打开失败。 */
    data object Unreadable : ThemeImageColorExtractionResult

    /** 图片纯透明或无法解码出可用种子色。 */
    data object NoExtractableColor : ThemeImageColorExtractionResult
}
