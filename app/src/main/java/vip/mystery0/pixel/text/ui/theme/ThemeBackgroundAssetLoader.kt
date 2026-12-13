package vip.mystery0.pixel.text.ui.theme

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import java.io.File

internal const val MAX_BACKGROUND_EDGE_PX = 2160
private const val DEFAULT_MAX_MEMORY_ENTRIES = 32
private const val DEFAULT_MAX_BITMAP_BYTES = 24 * 1024 * 1024

/** 基于对象引用身份的仓库隔离键，避免跨仓库或测试实例复用相同 assetId 时发生缓存串扰。 */
internal class IdentityScopeKey(
    private val instance: Any,
) {
    override fun equals(other: Any?): Boolean = other is IdentityScopeKey && instance === other.instance

    override fun hashCode(): Int = System.identityHashCode(instance)
}

/** 仅依赖内存字段的背景图请求键，不在主线程触碰磁盘属性。 */
data class ThemeBackgroundRequestKey(
    val repoIdentity: Any,
    val assetId: String?,
    val revisionKey: Any?,
    val targetWidthPx: Int,
    val targetHeightPx: Int,
)

/** 背景图后台校验与解码的统一状态载荷，供视觉层与样式解析层共同消费。 */
data class ThemeBackgroundPayload<T>(
    val requestKey: ThemeBackgroundRequestKey,
    val reference: ThemeImageReference?,
    val file: File?,
    val contentStamp: String?,
    val bitmap: T?,
    val isAvailable: Boolean,
    val isLoading: Boolean,
) {
    fun isAssetAvailableFor(target: ThemeImageReference?): Boolean {
        return isAvailable && target != null && reference == target
    }
}

fun <T> selectLatestBackgroundPayload(
    currentKey: ThemeBackgroundRequestKey,
    candidate: ThemeBackgroundPayload<T>,
    fallback: ThemeBackgroundPayload<T>,
): ThemeBackgroundPayload<T> {
    return if (candidate.requestKey == currentKey) candidate else fallback
}

/**
 * 计算受限采样率：兼顾目标显示尺寸与超长/超宽极端比例图的安全边界与总像素上限。
 */
fun calculateBoundedInSampleSize(
    srcWidth: Int,
    srcHeight: Int,
    reqWidth: Int,
    reqHeight: Int,
    maxEdgePx: Int = MAX_BACKGROUND_EDGE_PX,
): Int {
    if (srcWidth <= 0 || srcHeight <= 0) {
        return 1
    }
    val boundedReqWidth = reqWidth.coerceIn(1, maxEdgePx)
    val boundedReqHeight = reqHeight.coerceIn(1, maxEdgePx)
    var inSampleSize = 1
    val halfHeight = srcHeight / 2
    val halfWidth = srcWidth / 2
    while (
        (halfHeight / inSampleSize) >= boundedReqHeight &&
        (halfWidth / inSampleSize) >= boundedReqWidth
    ) {
        inSampleSize *= 2
    }
    val maxPixels = maxEdgePx.toLong() * maxEdgePx.toLong()
    while (
        (srcWidth / inSampleSize) > maxEdgePx ||
        (srcHeight / inSampleSize) > maxEdgePx ||
        ((srcWidth / inSampleSize).toLong() * (srcHeight / inSampleSize).toLong()) > maxPixels
    ) {
        inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
}

class ThemeBackgroundAssetLoader<T : Any>(
    private val maxBitmapBytes: Int = DEFAULT_MAX_BITMAP_BYTES,
    private val maxAssetEntries: Int = DEFAULT_MAX_MEMORY_ENTRIES,
    private val bitmapByteSize: (T) -> Int,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private data class RequestMemoryEntry(
        val file: File,
        val contentStamp: String,
        val bitmapCacheKey: String,
    )

    private data class CachedBitmapEntry<T>(
        val bitmap: T,
        val byteSize: Int,
    )

    private val lock = Any()
    private val requestMemoryCache = LinkedHashMap<ThemeBackgroundRequestKey, RequestMemoryEntry>(16, 0.75f, true)
    private val bitmapCache = LinkedHashMap<String, CachedBitmapEntry<T>>(16, 0.75f, true)
    private var currentBitmapBytes: Int = 0

    /**
     * 仅从内存缓存读取已知有效结果，绝不触发 File.isFile / length / lastModified。
     */
    fun peekMemory(
        requestKey: ThemeBackgroundRequestKey,
        reference: ThemeImageReference?,
    ): ThemeBackgroundPayload<T> {
        if (reference == null || requestKey.assetId.isNullOrBlank()) {
            return unavailablePayload(requestKey, reference, isLoading = false)
        }
        synchronized(lock) {
            val entry = requestMemoryCache[requestKey]
                ?: return unavailablePayload(requestKey, reference, isLoading = true)
            val cached = bitmapCache[entry.bitmapCacheKey]
            if (cached == null) {
                requestMemoryCache.remove(requestKey)
                return unavailablePayload(requestKey, reference, isLoading = true)
            }
            return ThemeBackgroundPayload(
                requestKey = requestKey,
                reference = reference,
                file = entry.file,
                contentStamp = entry.contentStamp,
                bitmap = cached.bitmap,
                isAvailable = true,
                isLoading = false,
            )
        }
    }

    /**
     * 在后台调度器上完成文件有效性、时间戳内容戳采集、缓存复用与真实解码校验。
     * 若文件缺失、损坏或截断导致解码返回 null，则统一清理旧缓存并返回不可用态。
     */
    suspend fun load(
        requestKey: ThemeBackgroundRequestKey,
        reference: ThemeImageReference?,
        resolveFile: (ThemeImageReference) -> File?,
        decode: suspend (File, Int, Int) -> T?,
    ): ThemeBackgroundPayload<T> = withContext(ioDispatcher) {
        coroutineContext.ensureActive()
        if (reference == null || requestKey.assetId.isNullOrBlank()) {
            return@withContext unavailablePayload(requestKey, reference, isLoading = false)
        }
        val file = resolveFile(reference)
        val contentStamp = probeFileContentStamp(file)
        if (file == null || contentStamp == null) {
            evictRequest(requestKey)
            return@withContext unavailablePayload(requestKey, reference, isLoading = false)
        }

        val bitmapCacheKey = "$contentStamp:${requestKey.targetWidthPx}:${requestKey.targetHeightPx}"
        synchronized(lock) {
            val cached = bitmapCache[bitmapCacheKey]
            if (cached != null) {
                putRequestEntryLocked(
                    requestKey,
                    RequestMemoryEntry(
                        file = file,
                        contentStamp = contentStamp,
                        bitmapCacheKey = bitmapCacheKey,
                    ),
                )
                return@withContext ThemeBackgroundPayload(
                    requestKey = requestKey,
                    reference = reference,
                    file = file,
                    contentStamp = contentStamp,
                    bitmap = cached.bitmap,
                    isAvailable = true,
                    isLoading = false,
                )
            }
        }

        coroutineContext.ensureActive()
        val decoded = try {
            decode(file, requestKey.targetWidthPx, requestKey.targetHeightPx)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        coroutineContext.ensureActive()

        if (decoded == null) {
            evictRequestAndBitmap(requestKey, bitmapCacheKey)
            return@withContext unavailablePayload(requestKey, reference, isLoading = false)
        }

        synchronized(lock) {
            putBitmapEntryLocked(bitmapCacheKey, decoded)
            putRequestEntryLocked(
                requestKey,
                RequestMemoryEntry(
                    file = file,
                    contentStamp = contentStamp,
                    bitmapCacheKey = bitmapCacheKey,
                ),
            )
        }
        ThemeBackgroundPayload(
            requestKey = requestKey,
            reference = reference,
            file = file,
            contentStamp = contentStamp,
            bitmap = decoded,
            isAvailable = true,
            isLoading = false,
        )
    }

    private fun probeFileContentStamp(file: File?): String? {
        if (file == null || !file.isFile) {
            return null
        }
        val length = file.length()
        if (length <= 0L) {
            return null
        }
        return "${file.absolutePath}:$length:${file.lastModified()}"
    }

    private fun evictRequest(requestKey: ThemeBackgroundRequestKey) {
        synchronized(lock) {
            requestMemoryCache.remove(requestKey)
        }
    }

    private fun evictRequestAndBitmap(
        requestKey: ThemeBackgroundRequestKey,
        bitmapCacheKey: String,
    ) {
        synchronized(lock) {
            requestMemoryCache.remove(requestKey)
            bitmapCache.remove(bitmapCacheKey)?.let { removed ->
                currentBitmapBytes -= removed.byteSize
            }
        }
    }

    private fun putRequestEntryLocked(
        requestKey: ThemeBackgroundRequestKey,
        entry: RequestMemoryEntry,
    ) {
        requestMemoryCache[requestKey] = entry
        val iterator = requestMemoryCache.entries.iterator()
        while (requestMemoryCache.size > maxAssetEntries && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }

    private fun putBitmapEntryLocked(
        bitmapCacheKey: String,
        bitmap: T,
    ) {
        val bytes = bitmapByteSize(bitmap).coerceIn(1, Int.MAX_VALUE)
        bitmapCache.remove(bitmapCacheKey)?.let { old ->
            currentBitmapBytes -= old.byteSize
        }
        bitmapCache[bitmapCacheKey] = CachedBitmapEntry(bitmap = bitmap, byteSize = bytes)
        currentBitmapBytes += bytes
        val iterator = bitmapCache.entries.iterator()
        while (currentBitmapBytes > maxBitmapBytes && bitmapCache.size > 1 && iterator.hasNext()) {
            val eldest = iterator.next()
            currentBitmapBytes -= eldest.value.byteSize
            iterator.remove()
        }
    }

    private fun unavailablePayload(
        requestKey: ThemeBackgroundRequestKey,
        reference: ThemeImageReference?,
        isLoading: Boolean,
    ): ThemeBackgroundPayload<T> = ThemeBackgroundPayload(
        requestKey = requestKey,
        reference = reference,
        file = null,
        contentStamp = null,
        bitmap = null,
        isAvailable = false,
        isLoading = isLoading,
    )
}
