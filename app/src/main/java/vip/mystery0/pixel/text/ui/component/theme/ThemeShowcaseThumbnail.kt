package vip.mystery0.pixel.text.ui.component.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.ui.theme.LoadedThemeBackground
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundAssetLoader
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundRequestKey
import vip.mystery0.pixel.text.ui.theme.calculateBoundedInSampleSize
import vip.mystery0.pixel.text.ui.theme.resolveThemeRenderState
import vip.mystery0.pixel.text.ui.theme.selectLatestBackgroundPayload
import java.io.File

private const val TAG = "ThemeShowcase"
private const val THUMBNAIL_MAX_EDGE_PX = 360
private const val THUMBNAIL_TARGET_WIDTH_DP = 180f
private const val THUMBNAIL_TARGET_HEIGHT_DP = 96f
private const val THUMBNAIL_MAX_BITMAP_BYTES = 6 * 1024 * 1024
private const val THUMBNAIL_MAX_ENTRIES = 48

// 网格缩略图专用受限缓存，避免按全屏尺寸解码挤占正式预览大图缓存。
private val thumbnailBackgroundLoader = ThemeBackgroundAssetLoader<ImageBitmap>(
    maxBitmapBytes = THUMBNAIL_MAX_BITMAP_BYTES,
    maxAssetEntries = THUMBNAIL_MAX_ENTRIES,
    bitmapByteSize = { bitmap ->
        (bitmap.width.toLong() * bitmap.height.toLong() * 4L)
            .coerceIn(1L, Int.MAX_VALUE.toLong())
            .toInt()
    },
)

/**
 * 轻量主题图文缩略图，仅渲染当前模式的配色与列表背景摘要，供主题库网格卡片或确认清单嵌用。
 *
 * 不包含外层卡片边框、选中态、菜单按钮、点击交互或焦点节点，也不解码未显示的模式或详情页背景。
 */
@Composable
fun ThemeShowcaseThumbnail(
    visuals: ThemeVisuals,
    mode: ThemeMode,
    highTextContrastEnabled: Boolean,
    assetScope: Any,
    resolveFile: (ThemeImageReference) -> File?,
    modifier: Modifier = Modifier,
    revisionKey: Any? = Unit,
    shape: Shape = ThemeShowcaseDefaults.ThumbnailShape,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val systemColorScheme = remember(context, configuration, mode) {
        when (mode) {
            ThemeMode.LIGHT -> dynamicLightColorScheme(context)
            ThemeMode.DARK -> dynamicDarkColorScheme(context)
        }
    }
    val rawBackgroundRef = remember(visuals, mode, highTextContrastEnabled) {
        if (highTextContrastEnabled) {
            null
        } else {
            visuals.resolveBackground(ThemeBackgroundScope.LIST, mode).image
        }
    }
    val requestResolveFile = remember(assetScope, revisionKey, rawBackgroundRef) { resolveFile }
    val loadedBackground = rememberThumbnailThemeBackground(
        reference = rawBackgroundRef,
        repoScope = assetScope,
        revisionKey = revisionKey,
        resolveFile = requestResolveFile,
    )
    val renderState = remember(
        visuals,
        mode,
        systemColorScheme,
        highTextContrastEnabled,
        loadedBackground,
    ) {
        resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = mode,
            systemColorScheme = systemColorScheme,
            highTextContrastEnabled = highTextContrastEnabled,
            detailBackgroundSeedColor = null,
            isAssetAvailable = { ref -> loadedBackground.isAssetAvailableFor(ref) },
        )
    }

    val globalScheme = renderState.globalColorScheme
    val listStyle = renderState.listStyle
    val detailAppearance = when (mode) {
        ThemeMode.LIGHT -> visuals.detail.light
        ThemeMode.DARK -> visuals.detail.dark
    }
    val hasCustomSentBubble = !highTextContrastEnabled && detailAppearance.sentBubbleColor != null
    val accentPillColor = when {
        highTextContrastEnabled -> globalScheme.surface
        hasCustomSentBubble -> renderState.detailStyle.originalMessage.sentBubbleColor
        else -> globalScheme.primaryContainer
    }
    val accentBarColor = when {
        highTextContrastEnabled -> globalScheme.onSurface
        hasCustomSentBubble -> renderState.detailStyle.originalMessage.sentTextColor.copy(alpha = 0.72f)
        else -> globalScheme.onPrimaryContainer.copy(alpha = 0.72f)
    }
    val surfaceColor = if (highTextContrastEnabled) {
        globalScheme.surface
    } else {
        globalScheme.surfaceContainerHighest
    }
    val pillOutline = if (highTextContrastEnabled) {
        BorderStroke(1.dp, globalScheme.outline)
    } else {
        null
    }

    Surface(
        modifier = modifier
            .defaultMinSize(
                minWidth = 120.dp,
                minHeight = ThemeShowcaseDefaults.ThumbnailMinHeight,
            )
            .focusProperties { canFocus = false }
            .clearAndSetSemantics {},
        shape = shape,
        color = surfaceColor,
        border = pillOutline,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!listStyle.customizationSuppressed && listStyle.hasBackgroundImage) {
                ThemeBackgroundLayer(
                    backgroundStyle = listStyle.background,
                    loadedImage = loadedBackground,
                    mode = mode,
                    modifier = Modifier.matchParentSize(),
                )
            }

            val miniReceivedShape = renderState.shapes.copy(
                bubbleCornerDp = (renderState.shapes.bubbleCornerDp * 0.55f).coerceIn(3.dp, 12.dp),
                bubbleTailCornerDp = (renderState.shapes.bubbleTailCornerDp * 0.5f).coerceIn(1.dp, 6.dp),
            ).bubbleShape(isReceived = true)
            val miniSentShape = renderState.shapes.copy(
                bubbleCornerDp = (renderState.shapes.bubbleCornerDp * 0.55f).coerceIn(3.dp, 12.dp),
                bubbleTailCornerDp = (renderState.shapes.bubbleTailCornerDp * 0.5f).coerceIn(1.dp, 6.dp),
            ).bubbleShape(isReceived = false)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 左侧代表接收气泡 / 列表行与未读标识
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.64f)
                        .height(19.dp),
                    shape = miniReceivedShape,
                    color = listStyle.rowBackgroundColor,
                    border = pillOutline,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(renderState.shapes.avatarComposeShape())
                                .background(
                                    if (highTextContrastEnabled) {
                                        globalScheme.onSurface
                                    } else {
                                        listStyle.unreadIndicatorColor
                                    },
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(listStyle.senderColor.copy(alpha = 0.65f)),
                        )
                    }
                }

                // 右侧代表主题强调色 / 发送气泡造型
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.58f)
                            .height(19.dp),
                        shape = miniSentShape,
                        color = accentPillColor,
                        border = pillOutline,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(accentBarColor),
                            )
                        }
                    }
                }

                // 左下角三色色点展示全局 M3 色系层次
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThumbnailColorDot(
                        color = globalScheme.primary,
                        borderColor = if (highTextContrastEnabled) globalScheme.outline else null,
                    )
                    ThumbnailColorDot(
                        color = globalScheme.secondary,
                        borderColor = if (highTextContrastEnabled) globalScheme.outline else null,
                    )
                    ThumbnailColorDot(
                        color = globalScheme.tertiary,
                        borderColor = if (highTextContrastEnabled) globalScheme.outline else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThumbnailColorDot(
    color: Color,
    borderColor: Color?,
) {
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (borderColor != null) {
                    Modifier.border(1.dp, borderColor, CircleShape)
                } else {
                    Modifier
                },
            ),
    )
}

@Composable
private fun rememberThumbnailThemeBackground(
    reference: ThemeImageReference?,
    repoScope: Any,
    revisionKey: Any?,
    resolveFile: (ThemeImageReference) -> File?,
): LoadedThemeBackground {
    val density = LocalDensity.current.density
    val targetWidthPx = remember(density) {
        (THUMBNAIL_TARGET_WIDTH_DP * density).toInt().coerceIn(1, THUMBNAIL_MAX_EDGE_PX)
    }
    val targetHeightPx = remember(density) {
        (THUMBNAIL_TARGET_HEIGHT_DP * density).toInt().coerceIn(1, THUMBNAIL_MAX_EDGE_PX)
    }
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
        thumbnailBackgroundLoader.peekMemory(requestKey, reference)
    }
    val resolved by produceState(
        initialValue = initialPayload,
        requestKey,
        reference,
    ) {
        val requestResolveFile = resolveFile
        value = thumbnailBackgroundLoader.load(
            requestKey = requestKey,
            reference = reference,
            resolveFile = requestResolveFile,
            decode = ::decodeThumbnailBackground,
        )
    }
    return selectLatestBackgroundPayload(
        currentKey = requestKey,
        candidate = resolved,
        fallback = initialPayload,
    )
}

private fun decodeThumbnailBackground(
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
            Log.w(TAG, "theme showcase thumbnail bounds invalid")
            return null
        }
        val sampleSize = calculateBoundedInSampleSize(
            srcWidth = width,
            srcHeight = height,
            reqWidth = targetWidthPx,
            reqHeight = targetHeightPx,
            maxEdgePx = THUMBNAIL_MAX_EDGE_PX,
        )
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )?.asImageBitmap()
    } catch (error: Exception) {
        Log.w(TAG, "theme showcase thumbnail decode failed type=${error::class.java.simpleName}")
        null
    }
}
