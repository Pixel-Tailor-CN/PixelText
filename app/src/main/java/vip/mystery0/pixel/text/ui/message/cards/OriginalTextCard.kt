package vip.mystery0.pixel.text.ui.message.cards

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.ui.theme.LocalResolvedThemeRenderState
import vip.mystery0.pixel.text.ui.theme.ResolvedOriginalMessageStyle
import vip.mystery0.pixel.text.ui.theme.ResolvedThemeShapes
import vip.mystery0.pixel.text.ui.theme.readableLinkColor

private const val DefaultOriginalTextScale = 1f

@Composable
fun OriginalTextCard(
    content: String,
    isSelected: Boolean = false,
    isReceived: Boolean = true,
    subject: String? = null,
    textScale: Float = DefaultOriginalTextScale,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    messageStyle: ResolvedOriginalMessageStyle? = null,
    shapesOverride: ResolvedThemeShapes? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shapes = shapesOverride ?: LocalResolvedThemeRenderState.current?.shapes ?: ResolvedThemeShapes()
    val bubbleStyle = messageStyle?.bubbleStyle ?: ThemeBubbleStyle.FILLED
    val bubbleOpacity = (messageStyle?.bubbleOpacity ?: 1f).coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY)
    val bubbleDensity = messageStyle?.bubbleDensity ?: ThemeDensity.STANDARD
    val lineHeightMultiplier = messageStyle?.lineHeightMultiplier ?: 1f

    val effectiveBaseBackground = when {
        isSelected -> colorScheme.secondaryContainer
        bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT -> backgroundColor.copy(alpha = (bubbleOpacity * 0.55f).coerceIn(0.18f, 0.72f))
        bubbleStyle == ThemeBubbleStyle.FLAT_MINIMAL -> backgroundColor.copy(alpha = (bubbleOpacity * 0.85f).coerceIn(0.42f, 1f))
        else -> backgroundColor.copy(alpha = bubbleOpacity)
    }
    val resolvedBackgroundTarget = effectiveBaseBackground
    val resolvedTextTarget =
        if (isSelected) colorScheme.onSecondaryContainer else textColor
    val preferredLink = when {
        isSelected -> colorScheme.primary
        messageStyle?.linkColor != null -> messageStyle.linkColor
        else -> colorScheme.primary
    }
    val resolvedLinkTarget = readableLinkColor(
        preferred = preferredLink,
        textColor = resolvedTextTarget,
        backgroundColor = if (resolvedBackgroundTarget.alpha < 0.7f) colorScheme.surface else resolvedBackgroundTarget,
    )
    val explicitBorder = if (isReceived) messageStyle?.receivedBubbleBorderColor else messageStyle?.sentBubbleBorderColor
    val resolvedBorder: BorderStroke? = when {
        isSelected -> messageSelectionBorder(true)
        bubbleStyle == ThemeBubbleStyle.FILLED_OUTLINED -> BorderStroke(
            width = 1.dp,
            color = explicitBorder ?: colorScheme.outlineVariant,
        )
        bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT -> BorderStroke(
            width = 1.25.dp,
            color = explicitBorder ?: colorScheme.outline.copy(alpha = 0.75f),
        )
        explicitBorder != null -> BorderStroke(1.dp, explicitBorder)
        else -> null
    }
    val bubbleShape: Shape = shapes.bubbleShape(isReceived)
    val horizontalPad = when (bubbleDensity) {
        ThemeDensity.COMPACT -> 10.dp
        ThemeDensity.STANDARD -> 12.dp
        ThemeDensity.COMFORTABLE -> 16.dp
    }
    val verticalPad = when (bubbleDensity) {
        ThemeDensity.COMPACT -> 8.dp
        ThemeDensity.STANDARD -> 11.dp
        ThemeDensity.COMFORTABLE -> 14.dp
    }
    val tailExtraStart = if (shapes.bubbleTailStyle == ThemeBubbleTailStyle.SPEECH_TAIL && isReceived) 6.dp else 0.dp
    val tailExtraEnd = if (shapes.bubbleTailStyle == ThemeBubbleTailStyle.SPEECH_TAIL && !isReceived) 6.dp else 0.dp

    val resolvedBackground by animateColorAsState(
        targetValue = resolvedBackgroundTarget,
        animationSpec = tween(durationMillis = 200),
        label = "bubbleBackground"
    )
    val resolvedText by animateColorAsState(
        targetValue = resolvedTextTarget,
        animationSpec = tween(durationMillis = 200),
        label = "bubbleText"
    )
    val linkColor by animateColorAsState(
        targetValue = resolvedLinkTarget,
        animationSpec = tween(durationMillis = 200),
        label = "linkColor"
    )

    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }
    var pendingUrl by remember { mutableStateOf("") }
    val bodyFontSize = MaterialTheme.typography.bodyLarge.fontSize
    val subjectFontSize = MaterialTheme.typography.titleMedium.fontSize
    val scaledBodyFontSize = remember(bodyFontSize, textScale) {
        bodyFontSize.scaledBy(textScale)
    }
    val scaledSubjectFontSize = remember(subjectFontSize, textScale) {
        subjectFontSize.scaledBy(textScale)
    }

    // URL 正则表达式（支持带 schema 和不带 schema 的链接，避免误匹配纯数字）
    val urlPattern = remember {
        // 匹配三种情况：
        // 1. 带 http:// 或 https:// 的链接
        // 2. 以 www. 开头的链接
        // 3. 域名格式（至少包含字母，顶级域名必须是字母）
        Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+|www\\.[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+|(?<![\\w.])(?=.*[a-zA-Z])(?:[a-zA-Z0-9][a-zA-Z0-9-]*\\.)+[a-zA-Z]{2,}(?:[/?#][\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]*)?(?![\\w.])")
    }

    val linkRanges = remember(content) {
        urlPattern.findAll(content).map { it.range }.toList()
    }
    val selectionMode = LocalMessageSelectionMode.current
    val annotatedString = remember(content, linkColor, selectionMode) {
        if (selectionMode) return@remember AnnotatedString(content)
        buildAnnotatedString {
            var lastIndex = 0
            linkRanges.forEach { range ->
                val url = content.substring(range)
                val startIndex = range.first
                val endIndex = range.last + 1

                // 添加 URL 之前的普通文本
                if (startIndex > lastIndex) {
                    append(content.substring(lastIndex, startIndex))
                }

                // 添加 URL 文本，并使用 LinkAnnotation 处理点击
                val link = LinkAnnotation.Url(
                    url = url,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                ) {
                    pendingUrl = (it as LinkAnnotation.Url).url
                    showDialog = true
                }
                pushLink(link)
                append(url)
                pop()

                lastIndex = endIndex
            }

            // 添加剩余的普通文本
            if (lastIndex < content.length) {
                append(content.substring(lastIndex))
            }
        }
    }

    Surface(
        shape = bubbleShape,
        color = resolvedBackground,
        contentColor = resolvedText,
        border = resolvedBorder,
        modifier = Modifier.widthIn(max = 320.dp)
    ) {
        Column(
            modifier = Modifier.padding(
                start = horizontalPad + tailExtraStart,
                end = horizontalPad + tailExtraEnd,
                top = verticalPad,
                bottom = verticalPad,
            ),
        ) {
            if (!subject.isNullOrBlank()) {
                Text(
                    text = subject,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = resolvedText,
                        fontWeight = FontWeight.Bold,
                        fontSize = scaledSubjectFontSize,
                        lineHeight = MaterialTheme.typography.titleMedium.lineHeight.scaledBy(textScale * lineHeightMultiplier),
                    )
                )
                if (content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
            if (content.isNotBlank()) {
                Text(
                    text = annotatedString,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = resolvedText,
                        fontSize = scaledBodyFontSize,
                        lineHeight = MaterialTheme.typography.bodyLarge.lineHeight.scaledBy(textScale * lineHeightMultiplier),
                    )
                )
            }
        }
    }

    // 确认对话框
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.msg_open_link_title)) },
            text = { Text(stringResource(R.string.msg_open_link_message, pendingUrl)) },
            confirmButton = {
                TextButton(onClick = {
                    showDialog = false
                    try {
                        // 如果 URL 没有 schema，自动添加 https://
                        val finalUrl =
                            if (!pendingUrl.startsWith("http://") && !pendingUrl.startsWith("https://")) {
                                "https://$pendingUrl"
                            } else {
                                pendingUrl
                            }
                        val intent = Intent(Intent.ACTION_VIEW, finalUrl.toUri())
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // 处理打开失败的情况
                    }
                }) {
                    Text(stringResource(R.string.msg_action_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(R.string.msg_action_cancel))
                }
            }
        )
    }
}

private fun TextUnit.scaledBy(scale: Float): TextUnit =
    (value * scale).coerceAtLeast(1f).sp
