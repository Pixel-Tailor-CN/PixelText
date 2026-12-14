package vip.mystery0.pixel.text.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "ThemeBackgroundImage"

typealias LoadedThemeBackground = ThemeBackgroundPayload<ImageBitmap>

private val sharedBackgroundLoader = ThemeBackgroundAssetLoader<ImageBitmap>(
    bitmapByteSize = { bitmap ->
        (bitmap.width.toLong() * bitmap.height.toLong() * 4L)
            .coerceIn(1L, Int.MAX_VALUE.toLong())
            .toInt()
    },
)

/**
 * 为指定资产仓库生成纯内存引用隔离键，供多实例与草稿预览调用方复用共享加载器。
 */
@Composable
fun rememberThemeAssetScope(themeAssetRepository: ThemeAssetRepository): Any {
    return remember(themeAssetRepository) { IdentityScopeKey(themeAssetRepository) }
}

/**
 * 统一在 IO 线程完成正式或草稿背景资产的定位、内容戳校验与受限采样解码。
 * 组合阶段仅读取纯内存键，不触发任何 File.isFile / length / lastModified 磁盘调用。
 */
@Composable
fun rememberResolvedThemeBackground(
    reference: ThemeImageReference?,
    repoScope: Any,
    revisionKey: Any? = Unit,
    resolveFile: (ThemeImageReference) -> File?,
): LoadedThemeBackground {
    val displayMetrics = LocalResources.current.displayMetrics
    val targetWidthPx = remember(displayMetrics) {
        displayMetrics.widthPixels.coerceIn(1, MAX_BACKGROUND_EDGE_PX)
    }
    val targetHeightPx = remember(displayMetrics) {
        displayMetrics.heightPixels.coerceIn(1, MAX_BACKGROUND_EDGE_PX)
    }
    val requestResolveFile = resolveFile
    val assetId = reference?.assetId
    val requestKey = remember(repoScope, assetId, revisionKey, targetWidthPx, targetHeightPx) {
        ThemeBackgroundRequestKey(
            repoIdentity = repoScope,
            assetId = assetId,
            revisionKey = revisionKey,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
        )
    }
    val initialPayload = remember(requestKey, reference) {
        sharedBackgroundLoader.peekMemory(requestKey, reference)
    }
    val resolved by produceState(
        initialValue = initialPayload,
        requestKey,
        reference,
    ) {
        value = sharedBackgroundLoader.load(
            requestKey = requestKey,
            reference = reference,
            resolveFile = requestResolveFile,
            decode = ::decodeThemeBackground,
        )
    }
    return selectLatestBackgroundPayload(
        currentKey = requestKey,
        candidate = resolved,
        fallback = initialPayload,
    )
}

/**
 * 统一在 IO 线程完成正式背景资产的定位、内容戳校验与受限采样解码。
 * 组合阶段仅读取纯内存键，不触发任何 File.isFile / length / lastModified 磁盘调用。
 */
@Composable
fun rememberResolvedThemeBackground(
    reference: ThemeImageReference?,
    themeAssetRepository: ThemeAssetRepository,
    revisionKey: Any? = Unit,
): LoadedThemeBackground {
    val repoScope = rememberThemeAssetScope(themeAssetRepository)
    return rememberResolvedThemeBackground(
        reference = reference,
        repoScope = repoScope,
        revisionKey = revisionKey,
        resolveFile = themeAssetRepository::resolve,
    )
}

/**
 * 基于本地预览文件在 IO 线程校验与解码背景图（供旧定制页与独立预览组件共用），
 * 不在主线程组合期间调用任何磁盘 stat。
 */
@Composable
fun rememberResolvedThemeBackground(
    file: File?,
    revisionKey: Any? = Unit,
): LoadedThemeBackground {
    val displayMetrics = LocalResources.current.displayMetrics
    val targetWidthPx = remember(displayMetrics) {
        displayMetrics.widthPixels.coerceIn(1, MAX_BACKGROUND_EDGE_PX)
    }
    val targetHeightPx = remember(displayMetrics) {
        displayMetrics.heightPixels.coerceIn(1, MAX_BACKGROUND_EDGE_PX)
    }
    val filePath = file?.path
    val reference = remember(filePath) {
        filePath?.let(::ThemeImageReference)
    }
    val requestKey = remember(filePath, revisionKey, targetWidthPx, targetHeightPx) {
        ThemeBackgroundRequestKey(
            repoIdentity = "preview-file",
            assetId = filePath,
            revisionKey = revisionKey,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
        )
    }
    val initialPayload = remember(requestKey, reference) {
        sharedBackgroundLoader.peekMemory(requestKey, reference)
    }
    val resolved by produceState(
        initialValue = initialPayload,
        requestKey,
        reference,
        file,
    ) {
        value = sharedBackgroundLoader.load(
            requestKey = requestKey,
            reference = reference,
            resolveFile = { file },
            decode = ::decodeThemeBackground,
        )
    }
    return selectLatestBackgroundPayload(
        currentKey = requestKey,
        candidate = resolved,
        fallback = initialPayload,
    )
}

@Composable
fun ThemeBackgroundImage(
    background: LoadedThemeBackground,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val image = background.takeIf { it.isAvailable }?.bitmap ?: return
    Image(
        bitmap = image,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/**
 * 统一背景渲染层：同时支持图片背景（含高斯模糊）与纯色/渐变背景，并叠加日夜自适应保护遮罩。
 */
@Composable
fun ThemeBackgroundLayer(
    backgroundStyle: ResolvedConversationBackgroundStyle,
    loadedImage: LoadedThemeBackground,
    modifier: Modifier = Modifier,
    mode: ThemeMode = LocalThemeMode.current,
    contentDescription: String? = null,
) {
    if (!backgroundStyle.hasVisualBackdrop) return
    val scrimColor = if (mode == ThemeMode.DARK) Color.Black else Color.White
    val scrimAlpha = backgroundStyle.scrimOpacity.coerceIn(0f, 0.70f)

    Box(modifier = modifier) {
        when (backgroundStyle.kind) {
            ThemeBackgroundKind.IMAGE -> {
                val image = loadedImage.takeIf { it.isAvailable }?.bitmap
                if (image != null) {
                    val blurDp = backgroundStyle.blurRadiusDp
                    Image(
                        bitmap = image,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier),
                    )
                }
            }
            ThemeBackgroundKind.GRADIENT -> {
                val startColor = backgroundStyle.gradientStartColor
                if (startColor != null) {
                    val endColor = backgroundStyle.gradientEndColor ?: startColor
                    val angleRad = (backgroundStyle.gradientAngle % 360) * (PI / 180.0)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                if (startColor == endColor) {
                                    drawRect(startColor)
                                } else {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = cos(angleRad).toFloat() * size.width * 0.6f
                                    val dy = sin(angleRad).toFloat() * size.height * 0.6f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(startColor, endColor),
                                            start = Offset(cx - dx, cy - dy),
                                            end = Offset(cx + dx, cy + dy),
                                        ),
                                    )
                                }
                            },
                    )
                }
            }
            ThemeBackgroundKind.INHERIT,
            ThemeBackgroundKind.NONE,
            -> Unit
        }

        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = scrimAlpha)),
            )
        }
    }
}

@Composable
fun ThemeBackgroundImage(
    file: File?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    if (file == null) {
        return
    }
    val background = rememberResolvedThemeBackground(file = file)
    ThemeBackgroundImage(
        background = background,
        modifier = modifier,
        contentDescription = contentDescription,
    )
}

/**
 * 当底层真实存在已验证可用背景图时，为加载态、错误态或空状态包裹半透明实底保护背板，确保前景可读。
 */
@Composable
fun ThemedBackdropOverlay(
    hasBackgroundImage: Boolean,
    modifier: Modifier = Modifier,
    fillContainer: Boolean = true,
    content: @Composable () -> Unit,
) {
    val containerModifier = if (fillContainer) modifier.fillMaxSize() else modifier.fillMaxWidth()
    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (hasBackgroundImage) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                Box(modifier = Modifier.padding(24.dp)) {
                    content()
                }
            }
        } else {
            content()
        }
    }
}

private fun decodeThemeBackground(
    file: File,
    targetWidthPx: Int,
    targetHeightPx: Int,
): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) {
            Log.w(TAG, "theme background bounds invalid")
            return null
        }
        val sampleSize = calculateBoundedInSampleSize(
            srcWidth = width,
            srcHeight = height,
            reqWidth = targetWidthPx,
            reqHeight = targetHeightPx,
        )
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )?.asImageBitmap()
    } catch (error: Exception) {
        Log.w(TAG, "theme background decode failed type=${error::class.java.simpleName}")
        null
    }
}
