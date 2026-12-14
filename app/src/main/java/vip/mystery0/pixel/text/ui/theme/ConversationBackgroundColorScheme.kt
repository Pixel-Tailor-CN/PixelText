package vip.mystery0.pixel.text.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePhotoColorQuantizer
import java.io.File

private const val TAG = "ConversationBgColors"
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

internal data class SeedColorRequestKey(
    val enabled: Boolean,
    val waitingForBackground: Boolean,
    val contentStamp: String?,
)

internal sealed interface SeedColorState {
    data object Disabled : SeedColorState
    data object Loading : SeedColorState
    data object Unavailable : SeedColorState
    data class Ready(val color: Int) : SeedColorState
}

internal data class KeyedSeedColorState(
    val requestKey: SeedColorRequestKey,
    val state: SeedColorState,
)

internal fun computeInitialSeedColorState(
    requestKey: SeedColorRequestKey,
    cachedSeed: Int?,
): SeedColorState = when {
    !requestKey.enabled -> SeedColorState.Disabled
    requestKey.waitingForBackground -> SeedColorState.Loading
    requestKey.contentStamp == null -> SeedColorState.Unavailable
    cachedSeed != null -> SeedColorState.Ready(cachedSeed)
    else -> SeedColorState.Loading
}

internal fun resolveEffectiveSeedColorResult(
    requestKey: SeedColorRequestKey,
    keyedState: KeyedSeedColorState,
    cachedSeed: Int?,
): BackgroundSeedColorResult {
    val effectiveState = if (keyedState.requestKey == requestKey) {
        keyedState.state
    } else {
        computeInitialSeedColorState(requestKey, cachedSeed)
    }
    return BackgroundSeedColorResult(
        seedColor = (effectiveState as? SeedColorState.Ready)?.color,
        isLoading = effectiveState == SeedColorState.Loading,
    )
}

/**
 * 复用统一背景图加载结果提取主色种子，零主线程磁盘 stat，并在图失效时即时停用局部取色。
 * 将 enabled、waitingForBackground 与 contentStamp 纳入复合键，避免同为 null 切换时残留一帧 loading。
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
    val activeFile = if (activeStamp != null) background.file else null
    val requestKey = remember(enabled, waitingForBackground, activeStamp) {
        SeedColorRequestKey(
            enabled = enabled,
            waitingForBackground = waitingForBackground,
            contentStamp = activeStamp,
        )
    }
    val cachedSeed = remember(activeStamp) {
        activeStamp?.let(::peekCachedSeedColor)
    }
    val initialForKey = remember(requestKey, cachedSeed) {
        computeInitialSeedColorState(requestKey, cachedSeed)
    }
    val keyedState by produceState(
        initialValue = KeyedSeedColorState(requestKey, initialForKey),
        requestKey,
        activeFile,
    ) {
        if (!requestKey.enabled) {
            value = KeyedSeedColorState(requestKey, SeedColorState.Disabled)
            return@produceState
        }
        if (requestKey.waitingForBackground) {
            value = KeyedSeedColorState(requestKey, SeedColorState.Loading)
            return@produceState
        }
        val stamp = requestKey.contentStamp
        val file = activeFile
        if (stamp == null || file == null) {
            value = KeyedSeedColorState(requestKey, SeedColorState.Unavailable)
            return@produceState
        }
        val hit = peekCachedSeedColor(stamp)
        if (hit != null) {
            value = KeyedSeedColorState(requestKey, SeedColorState.Ready(hit))
            return@produceState
        }
        value = KeyedSeedColorState(requestKey, SeedColorState.Loading)
        val extracted = withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            extractSeedColor(file).also {
                coroutineContext.ensureActive()
            }
        }
        value = if (extracted != null) {
            putCachedSeedColor(stamp, extracted)
            KeyedSeedColorState(requestKey, SeedColorState.Ready(extracted))
        } else {
            KeyedSeedColorState(requestKey, SeedColorState.Unavailable)
        }
    }
    return resolveEffectiveSeedColorResult(
        requestKey = requestKey,
        keyedState = keyedState,
        cachedSeed = cachedSeed,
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

private fun extractSeedColor(file: File): Int? {
    var decoded: Bitmap? = null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        val sampleSize = calculateBoundedInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            reqWidth = ThemePhotoColorQuantizer.MAX_QUANTIZED_IMAGE_DIMENSION * 2,
            reqHeight = ThemePhotoColorQuantizer.MAX_QUANTIZED_IMAGE_DIMENSION * 2,
            maxEdgePx = ThemePhotoColorQuantizer.MAX_QUANTIZED_IMAGE_DIMENSION * 4,
        )
        decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null
        val width = decoded.width
        val height = decoded.height
        val pixels = IntArray(width * height)
        decoded.getPixels(pixels, 0, width, 0, 0, width, height)
        ThemePhotoColorQuantizer.extractSeedColor(
            pixels = pixels,
            width = width,
            height = height,
        )
    } catch (error: Exception) {
        Log.w(TAG, "background color extraction failed type=${error::class.java.simpleName}")
        null
    } finally {
        decoded?.recycle()
    }
}
