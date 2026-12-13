package vip.mystery0.pixel.text.data.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Android 生产级主题包图片探针、受限解码与去元数据处理器。
 *
 * 1. 先检查文件字节上限，再用 RIFF/WebP 与 PNG/APNG 流式结构探针及 `BitmapFactory.inJustDecodeBounds` 探测尺寸和动态属性；
 * 2. 在 `ImageDecoder.OnHeaderDecodedListener` 中再次强制校验尺寸与 `!info.isAnimated`，统一转换到 sRGB 后做真实像素解码；
 * 3. 若输入已是干净静态 WebP 且通过真实像素解码，直接原子复用原字节，避免重复有损压缩；
 * 4. 若是无方向风险且已为 sRGB 的静态 WebP（如 Android 自动附带的 `VP8X+ICCP`），仅剥离非视觉元数据块保留原图像/Alpha 载荷；
 * 5. 若携带 EXIF、非 sRGB 色彩配置或来自 PNG/JPEG 等其他静态格式，则先解码转换再通过 `Bitmap.compress(WEBP_LOSSY)` 编码，并剥离 Android 自动附加的 ICCP 后交付干净静态 WebP。
 */
internal class AndroidThemePackageImageProcessor : ThemePackageImageProcessor {

    override fun processImage(
        inputFile: File,
        outputFile: File,
        maxBytes: Long,
        maxEdgePx: Int,
    ): ThemePackageImageResult {
        if (!inputFile.isFile || inputFile.length() <= 0L) {
            return ThemePackageImageResult.InvalidOrUnsupported
        }
        if (inputFile.length() > maxBytes) {
            return ThemePackageImageResult.SizeLimitExceeded
        }

        val pngScan = ThemePackagePngScanner.scan(inputFile)
        if (pngScan.isPng) {
            if (pngScan.isAnimated) {
                return ThemePackageImageResult.AnimatedNotAllowed
            }
            if (!pngScan.isWellFormed || pngScan.width <= 0 || pngScan.height <= 0) {
                return ThemePackageImageResult.InvalidOrUnsupported
            }
            if (pngScan.width > maxEdgePx || pngScan.height > maxEdgePx) {
                return ThemePackageImageResult.DimensionsExceeded(pngScan.width, pngScan.height)
            }
        }

        val webpScan = ThemePackageWebpScanner.scan(inputFile)
        if (webpScan.isWebp) {
            if (webpScan.isAnimated) {
                return ThemePackageImageResult.AnimatedNotAllowed
            }
            if (!webpScan.isWellFormed || webpScan.width <= 0 || webpScan.height <= 0) {
                return ThemePackageImageResult.InvalidOrUnsupported
            }
            if (webpScan.width > maxEdgePx || webpScan.height > maxEdgePx) {
                return ThemePackageImageResult.DimensionsExceeded(webpScan.width, webpScan.height)
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(inputFile.path, bounds)
        val probeW = bounds.outWidth
        val probeH = bounds.outHeight
        if (probeW <= 0 || probeH <= 0) {
            return ThemePackageImageResult.InvalidOrUnsupported
        }
        if (bounds.outMimeType.equals("image/gif", ignoreCase = true)) {
            return ThemePackageImageResult.AnimatedNotAllowed
        }
        if (probeW > maxEdgePx || probeH > maxEdgePx) {
            return ThemePackageImageResult.DimensionsExceeded(probeW, probeH)
        }

        var decodedBitmap: Bitmap? = null
        return try {
            var actualWidth = probeW
            var actualHeight = probeH
            var decodedMimeType: String? = bounds.outMimeType
            var sourceIsSrgb = true
            val source = ImageDecoder.createSource(inputFile)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                if (info.isAnimated) {
                    throw AnimatedAbortException()
                }
                val w = info.size.width
                val h = info.size.height
                if (w !in 1..maxEdgePx || h !in 1..maxEdgePx) {
                    throw DimensionsAbortException(w, h)
                }
                val detectedColorSpace = info.colorSpace
                sourceIsSrgb = detectedColorSpace == null || detectedColorSpace.isSrgb
                actualWidth = w
                actualHeight = h
                decodedMimeType = info.mimeType
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                decoder.setTargetSize(w, h)
            }
            decodedBitmap = bitmap
            if (bitmap.width !in 1..maxEdgePx || bitmap.height !in 1..maxEdgePx) {
                return ThemePackageImageResult.DimensionsExceeded(bitmap.width, bitmap.height)
            }
            actualWidth = bitmap.width
            actualHeight = bitmap.height

            outputFile.parentFile?.mkdirs()
            val canReuseOriginal = webpScan.isWebp &&
                webpScan.isCleanStaticWebp &&
                decodedMimeType.equals("image/webp", ignoreCase = true)
            val canStripDirectly = !canReuseOriginal &&
                webpScan.isWebp &&
                decodedMimeType.equals("image/webp", ignoreCase = true) &&
                sourceIsSrgb &&
                ThemePackageWebpCleaner.hasOnlyStripSafeMetadataChunks(inputFile)

            val temp = File(
                outputFile.parentFile,
                "${outputFile.name}.tmp-${UUID.randomUUID()}",
            )
            try {
                when {
                    canReuseOriginal -> {
                        inputFile.inputStream().use { input ->
                            FileOutputStream(temp).use { out ->
                                input.copyTo(out)
                                out.flush()
                                out.fd.sync()
                            }
                        }
                    }
                    canStripDirectly && ThemePackageWebpCleaner.stripMetadataToCleanWebp(inputFile, temp) -> {
                        if (temp.length() !in 1..maxBytes) {
                            return ThemePackageImageResult.SizeLimitExceeded
                        }
                    }
                    else -> {
                        val rawCompressed = File(
                            outputFile.parentFile,
                            "${outputFile.name}.raw-${UUID.randomUUID()}",
                        )
                        try {
                            FileOutputStream(rawCompressed).use { out ->
                                val compressed = bitmap.compress(
                                    Bitmap.CompressFormat.WEBP_LOSSY,
                                    WEBP_QUALITY,
                                    out,
                                )
                                if (!compressed) {
                                    return ThemePackageImageResult.InvalidOrUnsupported
                                }
                                out.flush()
                                out.fd.sync()
                            }
                            val rawScan = ThemePackageWebpScanner.scan(rawCompressed)
                            if (rawScan.isWebp && rawScan.isWellFormed && rawScan.isCleanStaticWebp) {
                                moveReplacing(rawCompressed, temp)
                            } else if (!ThemePackageWebpCleaner.stripMetadataToCleanWebp(rawCompressed, temp)) {
                                return ThemePackageImageResult.InvalidOrUnsupported
                            }
                        } finally {
                            if (rawCompressed.exists()) {
                                rawCompressed.delete()
                            }
                        }
                        if (temp.length() !in 1..maxBytes) {
                            return ThemePackageImageResult.SizeLimitExceeded
                        }
                    }
                }
                moveReplacing(temp, outputFile)
            } finally {
                if (temp.exists()) {
                    temp.delete()
                }
            }

            ThemePackageImageResult.Valid(
                file = outputFile,
                width = actualWidth,
                height = actualHeight,
                reusedOriginal = canReuseOriginal,
            )
        } catch (_: AnimatedAbortException) {
            ThemePackageImageResult.AnimatedNotAllowed
        } catch (error: DimensionsAbortException) {
            ThemePackageImageResult.DimensionsExceeded(error.width, error.height)
        } catch (error: Throwable) {
            Log.w(TAG, "theme package image decode failed type=${error::class.java.simpleName}")
            ThemePackageImageResult.InvalidOrUnsupported
        } finally {
            decodedBitmap?.recycle()
        }
    }

    private fun moveReplacing(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private class AnimatedAbortException : RuntimeException()

    private class DimensionsAbortException(val width: Int, val height: Int) : RuntimeException()

    private companion object {
        private const val TAG = "AndroidThemePackageImg"
        private const val WEBP_QUALITY = 88
    }
}
