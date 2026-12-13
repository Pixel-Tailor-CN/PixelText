package vip.mystery0.pixel.text.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.Log
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId

/**
 * Android 图片解码与草稿创建入口；正式图发布、路径解析与回收统一委托纯 JVM 核心，
 * 保证旧详情页与新主题库共享同一图片所有权。
 */
internal class ThemeAssetRepositoryImpl(
    context: Context,
    private val store: ThemeAssetStore,
) : ThemeAssetRepository {
    private val appContext = context.applicationContext

    override suspend fun createDraftBackground(
        mode: ThemeMode,
        sourceUri: String,
    ): Result<ThemeImageDraft> {
        var publishedFile: File? = null
        var publishedDraftId: String? = null
        return try {
            withContext(Dispatchers.IO) {
                try {
                    val draftId = UUID.randomUUID().toString()
                    require(isValidPersistedThemeAssetId(draftId)) {
                        "invalid draft id"
                    }
                    val draftFile = store.draftFileForWrite(draftId)
                        ?: error("invalid draft path")
                    decodeAndCompressToWebp(sourceUri, draftFile)
                    store.registerDraft(draftId)
                    publishedDraftId = draftId
                    publishedFile = draftFile
                    Result.success(ThemeImageDraft(draftId = draftId, mode = mode))
                } catch (error: CancellationException) {
                    publishedDraftId?.let(store::unregisterDraft)
                    publishedDraftId = null
                    publishedFile?.delete()
                    publishedFile = null
                    throw error
                } catch (error: Throwable) {
                    publishedDraftId?.let(store::unregisterDraft)
                    publishedDraftId = null
                    publishedFile?.delete()
                    publishedFile = null
                    Log.w(
                        TAG,
                        "theme image decode failed error=${error::class.java.simpleName}",
                    )
                    Result.failure(error)
                }
            }
        } catch (error: CancellationException) {
            publishedDraftId?.let(store::unregisterDraft)
            cleanupPublishedFile(publishedFile)
            throw error
        }
    }

    override suspend fun commitDraft(
        draft: ThemeImageDraft,
    ): Result<ThemeImageReference> {
        var published: ThemeImageReference? = null
        return try {
            withContext(Dispatchers.IO) {
                store.publishDraft(draft)
                    .onSuccess { published = it }
                    .onFailure {
                        Log.w(TAG, "theme image commit failed draft_id=${draft.draftId}")
                    }
            }
        } catch (error: CancellationException) {
            // 跨 IO 返回时取消：本次正式图尚未进入索引，回收本次发布。
            published?.let { reference ->
                withContext(NonCancellable + Dispatchers.IO) {
                    store.deleteAsset(reference)
                }
            }
            throw error
        }
    }

    override fun discardDraft(draft: ThemeImageDraft) {
        if (!store.discardDraft(draft)) {
            Log.w(TAG, "theme draft delete failed draft_id=${draft.draftId}")
        }
    }

    override fun resolve(reference: ThemeImageReference): File? = store.resolve(reference)

    override fun resolve(draft: ThemeImageDraft): File? = store.resolve(draft)

    override suspend fun cleanStaleDrafts() {
        withContext(Dispatchers.IO) {
            store.cleanStaleDrafts(ThemeAssetStore.STALE_DRAFT_AGE_MILLIS)
        }
    }

    private suspend fun cleanupPublishedFile(file: File?) {
        if (file == null) {
            return
        }
        withContext(NonCancellable + Dispatchers.IO) {
            if (!file.delete() && file.exists()) {
                Log.w(TAG, "theme published file cleanup failed")
            }
        }
    }

    private fun decodeAndCompressToWebp(sourceUri: String, outputFile: File) {
        val uri = sourceUri.toUri()
        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
        var bitmap: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxEdge = maxOf(info.size.width, info.size.height)
                val sample = (maxEdge / MAX_BACKGROUND_EDGE_PX).coerceAtLeast(1)
                decoder.setTargetSampleSize(sample)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            bitmap = decoded
            val limited = limitMaxEdge(decoded)
            if (limited !== decoded) {
                scaled = limited
            }
            val tempOutput = File(
                outputFile.parentFile,
                "${outputFile.name}.tmp-${UUID.randomUUID()}",
            )
            try {
                FileOutputStream(tempOutput).use { stream ->
                    val compressed = limited.compress(
                        Bitmap.CompressFormat.WEBP_LOSSY,
                        WEBP_QUALITY,
                        stream,
                    )
                    if (!compressed) {
                        error("webp compress failed")
                    }
                }
                if (outputFile.exists() && !outputFile.delete()) {
                    error("failed to replace draft output")
                }
                if (!tempOutput.renameTo(outputFile)) {
                    error("failed to publish draft output atomically")
                }
            } catch (error: Throwable) {
                tempOutput.delete()
                throw error
            }
        } finally {
            scaled?.recycle()
            bitmap?.recycle()
        }
    }

    private fun limitMaxEdge(bitmap: Bitmap): Bitmap {
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        if (maxEdge <= MAX_BACKGROUND_EDGE_PX) {
            return bitmap
        }
        val scale = MAX_BACKGROUND_EDGE_PX.toFloat() / maxEdge.toFloat()
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return bitmap.scale(width, height)
    }

    private companion object {
        private const val TAG = "ThemeAssetRepository"
        private const val MAX_BACKGROUND_EDGE_PX = 2160
        private const val WEBP_QUALITY = 88
    }
}
