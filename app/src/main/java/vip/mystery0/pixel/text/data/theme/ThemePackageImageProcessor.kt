package vip.mystery0.pixel.text.data.theme

import java.io.File

internal sealed interface ThemePackageImageResult {
    data class Valid(
        val file: File,
        val width: Int,
        val height: Int,
        val reusedOriginal: Boolean,
    ) : ThemePackageImageResult

    data object InvalidOrUnsupported : ThemePackageImageResult

    data class DimensionsExceeded(val width: Int, val height: Int) : ThemePackageImageResult

    data object AnimatedNotAllowed : ThemePackageImageResult

    data object SizeLimitExceeded : ThemePackageImageResult
}

/**
 * 主题包图片探针、受限解码与元数据清理窄边界。
 *
 * Android 实现使用 `ImageDecoder`/`BitmapFactory` 先探尺寸与动态标志再受限解码并去元数据；
 * 纯净静态 WebP 原字节直接复用，不重复有损压缩。JVM 单测注入等价契约的纯 Kotlin 处理器。
 */
internal interface ThemePackageImageProcessor {
    fun processImage(
        inputFile: File,
        outputFile: File,
        maxBytes: Long,
        maxEdgePx: Int,
    ): ThemePackageImageResult
}

/** 存储可用空间检查窄边界，生产检查真实磁盘空间，测试可确定性注入低空间场景。 */
internal fun interface ThemePackageStorageCheck {
    fun ensureAvailableSpace(directory: File, requiredBytes: Long)
}

internal object DefaultThemePackageStorageCheck : ThemePackageStorageCheck {
    private const val SAFETY_MARGIN_BYTES = 4L * 1024 * 1024

    override fun ensureAvailableSpace(directory: File, requiredBytes: Long) {
        val target = if (directory.exists()) directory else directory.parentFile ?: directory
        val usable = target.usableSpace
        if (usable > 0L && usable < requiredBytes + SAFETY_MARGIN_BYTES) {
            throw vip.mystery0.pixel.text.domain.theme.ThemePackageException(
                vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason.INSUFFICIENT_STORAGE,
                "insufficient storage space",
            )
        }
    }
}
