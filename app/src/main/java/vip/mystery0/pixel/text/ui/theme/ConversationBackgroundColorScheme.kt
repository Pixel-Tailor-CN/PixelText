package vip.mystery0.pixel.text.ui.theme

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.core.graphics.scale
import com.google.android.material.color.utilities.QuantizerCelebi
import com.google.android.material.color.utilities.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import java.io.File

private const val TAG = "ConversationBgColors"
private const val MAX_QUANTIZED_IMAGE_DIMENSION = 128
private const val MAX_QUANTIZED_COLORS = 128
private const val MAX_SEED_CACHE_ENTRIES = 16

private val seedCacheLock = Any()
private val seedColorCache = LinkedHashMap<String, Int>(16, 0.75f, true)

@Immutable
data class BackgroundSeedColorResult(
    val seedColor: Int?,
    val isLoading: Boolean,
)

@Immutable
data class ConversationBackgroundColorSchemeResult(
    val colorScheme: ColorScheme,
    val usesBackgroundImageColors: Boolean,
    val isLoading: Boolean,
)

private sealed interface SeedColorState {
    data object Disabled : SeedColorState
    data object Loading : SeedColorState
    data object Unavailable : SeedColorState
    data class Ready(val color: Int) : SeedColorState
}

private data class KeyedSeedColorState(
    val cacheKey: String?,
    val state: SeedColorState,
)

/**
 * 复用统一背景图加载结果提取主色种子，零主线程磁盘 stat，并在图失效时即时停用局部取色。
 */
@Composable
fun rememberConversationBackgroundSeedColor(
    background: LoadedThemeBackground,
    enabled: Boolean,
): BackgroundSeedColorResult {
    val activeStamp = remember(background, enabled) {
        if (enabled && background.isAvailable) background.contentStamp else null
    }
    val waitingForBackground = enabled && background.isLoading
    val cachedSeed = remember(activeStamp) {
        activeStamp?.let(::peekCachedSeedColor)
    }
    val initialForKey = when {
        !enabled -> SeedColorState.Disabled
        waitingForBackground -> SeedColorState.Loading
        activeStamp == null -> SeedColorState.Unavailable
        cachedSeed != null -> SeedColorState.Ready(cachedSeed)
        else -> SeedColorState.Loading
    }
    val keyedState by produceState(
        initialValue = KeyedSeedColorState(activeStamp, initialForKey),
        enabled,
        activeStamp,
        waitingForBackground,
    ) {
        if (!enabled) {
            value = KeyedSeedColorState(activeStamp, SeedColorState.Disabled)
            return@produceState
        }
        if (waitingForBackground) {
            value = KeyedSeedColorState(activeStamp, SeedColorState.Loading)
            return@produceState
        }
        val stamp = activeStamp
        val file = background.file
        if (stamp == null || file == null) {
            value = KeyedSeedColorState(activeStamp, SeedColorState.Unavailable)
            return@produceState
        }
        val hit = peekCachedSeedColor(stamp)
        if (hit != null) {
            value = KeyedSeedColorState(stamp, SeedColorState.Ready(hit))
            return@produceState
        }
        value = KeyedSeedColorState(stamp, SeedColorState.Loading)
        val extracted = withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            extractSeedColor(file).also {
                coroutineContext.ensureActive()
            }
        }
        value = if (extracted != null) {
            putCachedSeedColor(stamp, extracted)
            KeyedSeedColorState(stamp, SeedColorState.Ready(extracted))
        } else {
            KeyedSeedColorState(stamp, SeedColorState.Unavailable)
        }
    }
    val effectiveState = if (keyedState.cacheKey == activeStamp) {
        keyedState.state
    } else {
        initialForKey
    }
    return BackgroundSeedColorResult(
        seedColor = (effectiveState as? SeedColorState.Ready)?.color,
        isLoading = effectiveState == SeedColorState.Loading,
    )
}

@Composable
fun rememberConversationBackgroundSeedColor(
    file: File?,
    enabled: Boolean,
): BackgroundSeedColorResult {
    val background = rememberResolvedThemeBackground(file = if (enabled) file else null)
    return rememberConversationBackgroundSeedColor(
        background = background,
        enabled = enabled,
    )
}

@Composable
fun rememberConversationBackgroundColorScheme(
    background: LoadedThemeBackground,
    mode: ThemeMode,
    enabled: Boolean,
    fallback: ColorScheme,
): ConversationBackgroundColorSchemeResult {
    val seedResult = rememberConversationBackgroundSeedColor(
        background = background,
        enabled = enabled,
    )
    val seedColor = seedResult.seedColor
    val generated = remember(seedColor, mode, fallback) {
        seedColor?.let { seed -> generateMaterialColorScheme(seed, mode, fallback) }
    }
    return ConversationBackgroundColorSchemeResult(
        colorScheme = generated ?: fallback,
        usesBackgroundImageColors = enabled && generated != null,
        isLoading = seedResult.isLoading,
    )
}

@Composable
fun rememberConversationBackgroundColorScheme(
    file: File?,
    mode: ThemeMode,
    enabled: Boolean,
    fallback: ColorScheme,
): ConversationBackgroundColorSchemeResult {
    val background = rememberResolvedThemeBackground(file = if (enabled) file else null)
    return rememberConversationBackgroundColorScheme(
        background = background,
        mode = mode,
        enabled = enabled,
        fallback = fallback,
    )
}

private fun peekCachedSeedColor(stamp: String): Int? = synchronized(seedCacheLock) {
    seedColorCache[stamp]
}

private fun putCachedSeedColor(stamp: String, color: Int) = synchronized(seedCacheLock) {
    seedColorCache[stamp] = color
    val iterator = seedColorCache.entries.iterator()
    while (seedColorCache.size > MAX_SEED_CACHE_ENTRIES && iterator.hasNext()) {
        iterator.next()
        iterator.remove()
    }
}

@SuppressLint("RestrictedApi")
private fun extractSeedColor(file: File): Int? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        val sampleSize = calculateBoundedInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            reqWidth = MAX_QUANTIZED_IMAGE_DIMENSION * 2,
            reqHeight = MAX_QUANTIZED_IMAGE_DIMENSION * 2,
            maxEdgePx = MAX_QUANTIZED_IMAGE_DIMENSION * 4,
        )
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        val bitmap = scaleForQuantization(decoded)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        if (bitmap !== decoded) {
            bitmap.recycle()
        }
        decoded.recycle()
        val opaquePixels = pixels.filter { color -> color ushr 24 >= 0x80 }.toIntArray()
        if (opaquePixels.isEmpty()) {
            return null
        }
        Score.score(
            QuantizerCelebi.quantize(opaquePixels, MAX_QUANTIZED_COLORS),
        ).firstOrNull()
    } catch (error: Exception) {
        Log.w(TAG, "background color extraction failed type=${error::class.java.simpleName}")
        null
    }
}

private fun scaleForQuantization(bitmap: Bitmap): Bitmap {
    val largestDimension = maxOf(bitmap.width, bitmap.height)
    if (largestDimension <= MAX_QUANTIZED_IMAGE_DIMENSION) {
        return bitmap
    }
    val scale = MAX_QUANTIZED_IMAGE_DIMENSION.toFloat() / largestDimension
    return bitmap.scale(
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}
