package vip.mystery0.pixel.text.data.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.ThemePhotoColorQuantizer
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * 仅取色照片读取的内存结果：包含量化后的主色种子与去除了输入元数据的受限内存缩略图。
 */
data class ThemePhotoSample(
    val seedColor: Int,
    val thumbnailBytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ThemePhotoSample) return false
        return seedColor == other.seedColor && thumbnailBytes.contentEquals(other.thumbnailBytes)
    }

    override fun hashCode(): Int {
        var result = seedColor
        result = 31 * result + thumbnailBytes.contentHashCode()
        return result
    }

    override fun toString(): String =
        "ThemePhotoSample(thumbnailSize=${thumbnailBytes.size})"
}

/**
 * 校验并规范化系统照片选择器返回的 content URI：
 * - 仅允许 content scheme 且包含合法非空 authority（支持多用户 `userId@authority`）；
 * - 拒绝 `content:///path`、`content://?x`、`content://#fragment` 等无 authority 输入；
 * - 将大小写混合的 scheme（如 `CONTENT://`）规范化为小写 `content://` 供底层读取使用。
 */
internal fun normalizeSupportedPhotoContentUri(sourceUri: String): String? {
    val trimmed = sourceUri.trim()
    if (!trimmed.startsWith("content://", ignoreCase = true)) {
        return null
    }
    val rest = trimmed.substring("content://".length)
    val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    if (!isValidContentAuthority(authority)) {
        return null
    }
    return "content://$rest"
}

private fun isValidContentAuthority(authority: String): Boolean {
    if (authority.isEmpty() || authority.any { it.isWhitespace() }) {
        return false
    }
    val atIndex = authority.indexOf('@')
    if (atIndex >= 0) {
        if (atIndex == 0 || atIndex == authority.lastIndex || authority.indexOf('@', atIndex + 1) >= 0) {
            return false
        }
        return authority.substring(atIndex + 1).isNotEmpty()
    }
    return true
}

/** 仅接受包含合法 authority 的 content URI。 */
internal fun isSupportedPhotoContentUri(sourceUri: String): Boolean =
    normalizeSupportedPhotoContentUri(sourceUri) != null

/**
 * 照片创建与编辑器选图仅取色读取器：
 * - 仅持有 applicationContext，不持久化 URI 授权，不写入任何临时或正式文件；
 * - 仅接受系统选择器返回的 content URI，所有打开、采样、EXIF 方向校正、量化与缩略图编码均在 Dispatchers.IO 完成；
 * - 错误契约：
 *   - 透明图（全部像素 alpha < 128）、尺寸非法或损坏/无法解码的图片返回 `null`；
 *   - 授权失效或不支持的非 content URI 抛出 `SecurityException`；
 *   - 空白 URI 或无法打开/读取数据源抛出 `IOException`；
 *   - 协程取消按 `CancellationException` 原样传播。
 */
class ThemePhotoReader(context: Context) {
    private val appContext = context.applicationContext

    suspend fun read(sourceUri: String): ThemePhotoSample? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val trimmedUri = sourceUri.trim()
        if (trimmedUri.isEmpty()) {
            throw IOException("empty photo source uri")
        }
        val normalizedUri = normalizeSupportedPhotoContentUri(trimmedUri) ?: run {
            Log.w(TAG, "theme photo rejected reason=unsupported_uri_scheme")
            throw SecurityException("unsupported photo uri scheme")
        }
        val uri = normalizedUri.toUri()
        if (uri.scheme != "content" || uri.authority.isNullOrBlank()) {
            Log.w(TAG, "theme photo rejected reason=unsupported_uri_scheme")
            throw SecurityException("unsupported photo uri scheme")
        }

        val readJob = coroutineContext[Job]
        var decodedBitmap: Bitmap? = null
        try {
            val source = try {
                ImageDecoder.createSource(appContext.contentResolver, uri)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "theme photo open rejected type=IllegalArgumentException")
                throw IOException("failed to open photo source", error)
            }

            // ImageDecoder 自动应用 EXIF 方向并在解码阶段直接缩放到缩略图边界，避免把巨大原图完整读入内存。
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                if (readJob?.isActive == false) {
                    throw CancellationException("photo read cancelled")
                }
                val srcWidth = info.size.width
                val srcHeight = info.size.height
                if (srcWidth <= 0 || srcHeight <= 0) {
                    throw InvalidPhotoDimensionsException()
                }
                val (targetWidth, targetHeight) = ThemePhotoColorQuantizer.calculateBoundedSize(
                    width = srcWidth,
                    height = srcHeight,
                    maxEdgePx = MAX_THUMBNAIL_EDGE_PX,
                )
                if (targetWidth <= 0 || targetHeight <= 0) {
                    throw InvalidPhotoDimensionsException()
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                decoder.setTargetSize(targetWidth, targetHeight)
            }
            decodedBitmap = bitmap
            coroutineContext.ensureActive()

            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) {
                return@withContext null
            }
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            coroutineContext.ensureActive()

            val seedColor = ThemePhotoColorQuantizer.extractSeedColor(
                pixels = pixels,
                width = width,
                height = height,
            ) ?: return@withContext null
            coroutineContext.ensureActive()

            val thumbnailBytes = encodeThumbnailWebp(bitmap) ?: return@withContext null
            coroutineContext.ensureActive()

            ThemePhotoSample(
                seedColor = seedColor,
                thumbnailBytes = thumbnailBytes,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            Log.w(TAG, "theme photo permission rejected type=SecurityException")
            throw error
        } catch (_: InvalidPhotoDimensionsException) {
            Log.w(TAG, "theme photo invalid dimensions")
            null
        } catch (error: ImageDecoder.DecodeException) {
            if (error.error == ImageDecoder.DecodeException.SOURCE_EXCEPTION) {
                when (val cause = error.cause) {
                    is CancellationException -> throw cause
                    is SecurityException -> {
                        Log.w(TAG, "theme photo permission rejected type=SecurityException")
                        throw cause
                    }
                    is IOException -> {
                        Log.w(TAG, "theme photo source open failed type=${cause::class.java.simpleName}")
                        throw cause
                    }
                    else -> {
                        Log.w(TAG, "theme photo source open failed type=DecodeSourceException")
                        throw IOException("failed to open photo source", error)
                    }
                }
            } else {
                Log.w(TAG, "theme photo decode failed reason=malformed_or_incomplete")
                null
            }
        } catch (error: IOException) {
            Log.w(TAG, "theme photo io failed type=${error::class.java.simpleName}")
            throw error
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "theme photo open rejected type=IllegalArgumentException")
            throw IOException("failed to open photo source", error)
        } catch (error: RuntimeException) {
            Log.w(TAG, "theme photo decode runtime failure type=${error::class.java.simpleName}")
            null
        } finally {
            decodedBitmap?.recycle()
        }
    }

    private fun encodeThumbnailWebp(bitmap: Bitmap): ByteArray? {
        ByteArrayOutputStream().use { stream ->
            for (quality in THUMBNAIL_WEBP_QUALITIES) {
                stream.reset()
                val compressed = bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, stream)
                if (!compressed) {
                    return null
                }
                val bytes = stream.toByteArray()
                if (bytes.isNotEmpty() && bytes.size <= MAX_THUMBNAIL_BYTES) {
                    return bytes
                }
            }
        }
        return null
    }

    private class InvalidPhotoDimensionsException : RuntimeException()

    private companion object {
        private const val TAG = "ThemePhotoReader"
        private const val MAX_THUMBNAIL_EDGE_PX = 512
        private const val MAX_THUMBNAIL_BYTES = 256 * 1024
        private val THUMBNAIL_WEBP_QUALITIES = intArrayOf(82, 68, 52, 36)
    }
}
