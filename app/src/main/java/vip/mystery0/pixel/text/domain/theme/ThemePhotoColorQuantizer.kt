package vip.mystery0.pixel.text.domain.theme

import android.annotation.SuppressLint
import com.google.android.material.color.utilities.QuantizerCelebi
import com.google.android.material.color.utilities.Score

/**
 * 照片取色与详情背景共用的纯 JVM 像素降采样和 Material 种子色量化核心。
 *
 * 约定：最长边压缩至 128px 分析，仅保留 alpha >= 128 的像素参与最多 128 色的量化与评分；
 * 透明区域不参与量化且不覆盖可见区域颜色，全透明或非法像素输入返回 null。
 */
object ThemePhotoColorQuantizer {
    const val MAX_QUANTIZED_IMAGE_DIMENSION = 128
    const val MAX_QUANTIZED_COLORS = 128
    const val MIN_OPAQUE_ALPHA = 0x80
    private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()

    /**
     * 等比计算长边受限于 [maxEdgePx] 的目标宽高，保证合法正输入结果至少为 1x1 且不放大原尺寸。
     */
    fun calculateBoundedSize(
        width: Int,
        height: Int,
        maxEdgePx: Int,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0 || maxEdgePx <= 0) {
            return 0 to 0
        }
        val largestDimension = maxOf(width, height)
        if (largestDimension <= maxEdgePx) {
            return width to height
        }
        val targetWidth = (width.toDouble() * maxEdgePx / largestDimension)
            .toInt()
            .coerceIn(1, maxEdgePx)
        val targetHeight = (height.toDouble() * maxEdgePx / largestDimension)
            .toInt()
            .coerceIn(1, maxEdgePx)
        return targetWidth to targetHeight
    }

    /**
     * 对 ARGB_8888 像素缓冲做受限降采样、透明度阈值过滤与 Material 量化评分，返回主色 ARGB。
     */
    @SuppressLint("RestrictedApi")
    fun extractSeedColor(
        pixels: IntArray,
        width: Int,
        height: Int,
    ): Int? {
        if (width <= 0 || height <= 0) {
            return null
        }
        val totalPixelsLong = width.toLong() * height.toLong()
        if (totalPixelsLong <= 0L || totalPixelsLong > Int.MAX_VALUE.toLong()) {
            return null
        }
        val totalPixels = totalPixelsLong.toInt()
        if (pixels.size < totalPixels) {
            return null
        }

        val opaquePixels = collectOpaqueSampledPixels(
            pixels = pixels,
            width = width,
            height = height,
            totalPixels = totalPixels,
        )
        if (opaquePixels.isEmpty()) {
            return null
        }
        return Score.score(
            QuantizerCelebi.quantize(opaquePixels, MAX_QUANTIZED_COLORS),
        ).firstOrNull()
    }

    private fun collectOpaqueSampledPixels(
        pixels: IntArray,
        width: Int,
        height: Int,
        totalPixels: Int,
    ): IntArray {
        val largestDimension = maxOf(width, height)
        if (largestDimension <= MAX_QUANTIZED_IMAGE_DIMENSION) {
            var count = 0
            for (i in 0 until totalPixels) {
                if ((pixels[i] ushr 24) >= MIN_OPAQUE_ALPHA) {
                    count++
                }
            }
            if (count == 0) {
                return IntArray(0)
            }
            val result = IntArray(count)
            var outIndex = 0
            for (i in 0 until totalPixels) {
                val pixel = pixels[i]
                if ((pixel ushr 24) >= MIN_OPAQUE_ALPHA) {
                    result[outIndex++] = pixel or OPAQUE_ALPHA_MASK
                }
            }
            return result
        }

        val (targetWidth, targetHeight) = calculateBoundedSize(
            width = width,
            height = height,
            maxEdgePx = MAX_QUANTIZED_IMAGE_DIMENSION,
        )
        if (targetWidth <= 0 || targetHeight <= 0) {
            return IntArray(0)
        }
        val sampled = IntArray(targetWidth * targetHeight)
        var outCount = 0
        for (ty in 0 until targetHeight) {
            val yStart = ((ty.toLong() * height) / targetHeight).toInt()
            val yEnd = (((ty + 1).toLong() * height) / targetHeight)
                .toInt()
                .coerceIn(yStart + 1, height)
            val yCenter = (yStart + yEnd - 1) ushr 1
            for (tx in 0 until targetWidth) {
                val xStart = ((tx.toLong() * width) / targetWidth).toInt()
                val xEnd = (((tx + 1).toLong() * width) / targetWidth)
                    .toInt()
                    .coerceIn(xStart + 1, width)
                val xCenter = (xStart + xEnd - 1) ushr 1
                // 优先取单元中心有效像素，仅当中心透明时退化扫描单元内的可见像素，防止稀疏可见区被跳过或被透明边界冲淡。
                val centerPixel = pixels[yCenter * width + xCenter]
                val accepted = if ((centerPixel ushr 24) >= MIN_OPAQUE_ALPHA) {
                    centerPixel
                } else {
                    findOpaqueInCell(pixels, width, xStart, xEnd, yStart, yEnd)
                }
                if (accepted != 0) {
                    sampled[outCount++] = accepted or OPAQUE_ALPHA_MASK
                }
            }
        }
        return if (outCount == sampled.size) sampled else sampled.copyOf(outCount)
    }

    private fun findOpaqueInCell(
        pixels: IntArray,
        width: Int,
        xStart: Int,
        xEnd: Int,
        yStart: Int,
        yEnd: Int,
    ): Int {
        for (sy in yStart until yEnd) {
            val rowOffset = sy * width
            for (sx in xStart until xEnd) {
                val pixel = pixels[rowOffset + sx]
                if ((pixel ushr 24) >= MIN_OPAQUE_ALPHA) {
                    return pixel
                }
            }
        }
        return 0
    }
}
