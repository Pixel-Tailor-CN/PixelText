package vip.mystery0.pixel.text.ui.message

import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.MessageModel
import vip.mystery0.pixel.text.domain.model.ParsedResult
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.ui.message.cards.OriginalTextCard
import vip.mystery0.pixel.text.ui.message.cards.SpamMessageCard
import vip.mystery0.pixel.text.ui.message.cards.SpamMessageIndicator
import vip.mystery0.pixel.text.ui.message.factory.MessageCardFactory
import vip.mystery0.pixel.text.ui.theme.ResolvedOriginalMessageStyle
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.viewmodel.ManualSpamCheckState
import java.text.SimpleDateFormat
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale

@Composable
fun MessageItem(
    message: MessageModel,
    isSelected: Boolean,
    textScale: Float,
    originalMessageStyle: ResolvedOriginalMessageStyle,
    showSimInfo: Boolean = true,
    isHighlighted: Boolean = false,
    manualSpamCheckState: ManualSpamCheckState? = null,
    onCheckSpam: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    interactionEnabled: Boolean = true,
    timeDisplayFormat: MessageTimeDisplayFormat = MessageTimeDisplayFormat.HUMANIZED,
    showSpamContentByDefault: Boolean = false,
    showVerificationCodeContentByDefault: Boolean = true,
    animateEntrance: Boolean = false,
    selectionMode: Boolean = false,
    allowTextSelection: Boolean = false,
    onOpenMmsPart: (vip.mystery0.pixel.text.domain.model.mms.MmsPartKey) -> Unit = {},
) {
    val bubbleColor = if (message.isReceived) {
        originalMessageStyle.receivedBubbleColor
    } else {
        originalMessageStyle.sentBubbleColor
    }
    val textColor = if (message.isReceived) {
        originalMessageStyle.receivedTextColor
    } else {
        originalMessageStyle.sentTextColor
    }
    val highlightAlpha = remember(message.stableKey) { Animatable(0f) }
    val shouldAnimateEntrance = remember(message.stableKey) { animateEntrance }
    val entranceAlpha = remember(message.stableKey) {
        Animatable(if (shouldAnimateEntrance) 0f else 1f)
    }
    val entranceScale = remember(message.stableKey) {
        Animatable(if (shouldAnimateEntrance) MESSAGE_ENTRANCE_START_SCALE else 1f)
    }
    val highlightColor = MaterialTheme.colorScheme.primary
    LaunchedEffect(message.stableKey) {
        if (!shouldAnimateEntrance) {
            entranceAlpha.snapTo(1f)
            entranceScale.snapTo(1f)
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                entranceAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(MESSAGE_ENTRANCE_FADE_MILLIS),
                )
            }
            launch {
                entranceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }
    LaunchedEffect(isHighlighted) {
        if (!isHighlighted) {
            highlightAlpha.snapTo(0f)
            return@LaunchedEffect
        }
        repeat(TARGET_HIGHLIGHT_PULSE_COUNT) {
            highlightAlpha.animateTo(
                targetValue = TARGET_HIGHLIGHT_MAX_ALPHA,
                animationSpec = tween(TARGET_HIGHLIGHT_FADE_IN_MILLIS),
            )
            highlightAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(TARGET_HIGHLIGHT_FADE_OUT_MILLIS),
            )
        }
    }
    val isSpam = message.spamScore >= 0.7f
    val isVerificationCode = !isSpam && message.parsedResult is ParsedResult.VerificationCode
    var showOriginal by remember(
        message.stableKey,
        isSpam,
        showSpamContentByDefault,
        isVerificationCode,
        showVerificationCodeContentByDefault,
    ) {
        mutableStateOf(
            when {
                isSpam -> showSpamContentByDefault
                isVerificationCode -> showVerificationCodeContentByDefault
                else -> false
            }
        )
    }
    var currentTimeDisplayFormat by remember(message.stableKey, timeDisplayFormat) {
        mutableStateOf(timeDisplayFormat)
    }
    val interactionSource = remember { MutableInteractionSource() }

    val arrangement = if (message.isReceived) Arrangement.Start else Arrangement.End
    val cardAlignment = if (message.isReceived) Alignment.Start else Alignment.End

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = entranceAlpha.value
                scaleX = entranceScale.value
                scaleY = entranceScale.value
            }
            .background(
                color = highlightColor.copy(alpha = highlightAlpha.value),
                shape = RoundedCornerShape(16.dp),
            )
            .then(if (message.isMms) Modifier else Modifier.combinedClickable(
                enabled = interactionEnabled,
                onClick = onClick,
                // 单选当前消息时将长按交给 SelectionContainer 自由划选部分文本。
                onLongClick = onLongClick.takeUnless { allowTextSelection },
                // 多选模式下不监听双击，避免单击切换选择被双击判定延迟。
                onDoubleClick = onDoubleClick.takeUnless { selectionMode },
                indication = null,
                interactionSource = interactionSource
            )),
        horizontalAlignment = cardAlignment
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(0.85f),
            contentAlignment = if (message.isReceived) Alignment.CenterStart else Alignment.CenterEnd
        ) {
            if (message.isMms) {
                Column(horizontalAlignment = cardAlignment) {
                    val key = vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey(
                        vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.MMS, -message.id)
                    val contentViewModel = org.koin.androidx.compose.koinViewModel<vip.mystery0.pixel.text.viewmodel.MmsContentViewModel>(key = "mms:${key.sourceId}")
                    val model by contentViewModel.content.collectAsState()
                    androidx.compose.runtime.DisposableEffect(key) {
                        contentViewModel.load(key)
                        onDispose { contentViewModel.stop() }
                    }
                    var contentHeight by rememberSaveable(key) { mutableIntStateOf(0) }
                    val ready = model?.preparing == false
                    val reservedHeight = with(LocalDensity.current) { contentHeight.toDp() }
                    // 返回页面时先保留旧尺寸，避免解析占位内容缩小导致滚动偏移被夹断。
                    Box(Modifier.fillMaxWidth().heightIn(min = if (ready) 0.dp else reservedHeight)
                        .onSizeChanged { if (ready) contentHeight = it.height }) {
                        model?.let {
                            vip.mystery0.pixel.text.ui.message.mms.MmsContent(it, isSelected, interactionEnabled,
                                onOpenMmsPart, selectionMode, onClick, onLongClick, allowTextSelection = allowTextSelection)
                        } ?: Text(stringResource(R.string.msg_mms_loading), color = textColor)
                    }
                }
            } else {
                SelectableMessageContent(enabled = allowTextSelection, isSelected = isSelected) {
                    Column(horizontalAlignment = cardAlignment) {
                        val hasTextContent = message.content.isNotBlank()
                        if (hasTextContent) {
                            when {
                                isSpam && showOriginal -> {
                                    OriginalTextCard(
                                        content = message.content,
                                        isSelected = isSelected,
                                        isReceived = message.isReceived,
                                        textScale = textScale,
                                        backgroundColor = bubbleColor,
                                        textColor = textColor,
                                        messageStyle = originalMessageStyle,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    DisableSelection {
                                        SpamMessageIndicator(isSelected = isSelected)
                                    }
                                }

                                isSpam -> DisableSelection {
                                    SpamMessageCard(isSelected = isSelected)
                                }

                                message.parsedResult is ParsedResult.None -> {
                                    OriginalTextCard(
                                        content = message.content,
                                        isSelected = isSelected,
                                        isReceived = message.isReceived,
                                        textScale = textScale,
                                        backgroundColor = bubbleColor,
                                        textColor = textColor,
                                        messageStyle = originalMessageStyle,
                                    )
                                }

                                isVerificationCode -> {
                                    MessageCardFactory.CreateCard(
                                        content = message.content,
                                        parsedResult = message.parsedResult,
                                        isSelected = isSelected,
                                        showVerificationOriginal = showOriginal,
                                    )
                                }

                                showOriginal -> {
                                    OriginalTextCard(
                                        content = message.content,
                                        isSelected = isSelected,
                                        isReceived = message.isReceived,
                                        textScale = textScale,
                                        backgroundColor = bubbleColor,
                                        textColor = textColor,
                                        messageStyle = originalMessageStyle,
                                    )
                                }

                                else -> {
                                    MessageCardFactory.CreateCard(
                                        content = message.content,
                                        parsedResult = message.parsedResult,
                                        isSelected = isSelected
                                    )
                                }
                            }
                        } else if (message.imageUris.isEmpty() && !message.mmsDownloadPending) {
                            OriginalTextCard(
                                content = stringResource(R.string.msg_unsupported_message),
                                isSelected = isSelected,
                                isReceived = message.isReceived,
                                textScale = textScale,
                                backgroundColor = bubbleColor,
                                textColor = textColor,
                                messageStyle = originalMessageStyle,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = arrangement
        ) {
            Text(
                text = formatMessageTime(message.timestamp, currentTimeDisplayFormat),
                style = MaterialTheme.typography.labelSmall,
                color = originalMessageStyle.metaTextColor
                    ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.clickable(enabled = interactionEnabled) {
                    currentTimeDisplayFormat = currentTimeDisplayFormat.toggled()
                }
            )

            Spacer(modifier = Modifier.width(8.dp))

            if (showSimInfo) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_sim),
                            contentDescription = stringResource(R.string.msg_sim_content_description),
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = message.simName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!message.isMms && (isSpam || message.parsedResult !is ParsedResult.None)) {
                Text(
                    text = stringResource(
                        when {
                            isSpam && showOriginal -> R.string.msg_toggle_hide_content
                            isVerificationCode && showOriginal -> R.string.msg_toggle_collapse_original
                            isVerificationCode -> R.string.msg_toggle_expand_original
                            showOriginal -> R.string.msg_toggle_show_smart_card
                            else -> R.string.msg_toggle_show_original
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(enabled = interactionEnabled) {
                        showOriginal = !showOriginal
                    }
                )
            }
        }

        if (message.content.isNotBlank() && manualSpamCheckState != null) {
            val manualCheckText = when (manualSpamCheckState) {
                ManualSpamCheckState.Checking -> stringResource(R.string.msg_manual_spam_checking)
                is ManualSpamCheckState.Result -> {
                    val percent = (manualSpamCheckState.score * 100).toInt().coerceIn(0, 100)
                    if (manualSpamCheckState.score >= 0.7f) {
                        stringResource(R.string.msg_manual_spam_high, percent)
                    } else {
                        stringResource(R.string.msg_manual_spam_low, percent)
                    }
                }

                is ManualSpamCheckState.Error -> manualSpamCheckState.message
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .padding(top = 4.dp),
                horizontalArrangement = arrangement
            ) {
                Text(
                    text = manualCheckText,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (manualSpamCheckState) {
                        is ManualSpamCheckState.Error -> MaterialTheme.colorScheme.error
                        is ManualSpamCheckState.Result ->
                            if (manualSpamCheckState.score >= 0.7f) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }

                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.clickable(
                        enabled = manualSpamCheckState is ManualSpamCheckState.Error,
                        onClick = onCheckSpam
                    )
                )
            }
        }
    }
}

@Composable
internal fun SelectableMessageContent(
    enabled: Boolean,
    isSelected: Boolean,
    content: @Composable () -> Unit,
) {
    // 复用同一槽位，避免单选进入或退出文本选择时重置卡片动画或彩信状态。
    val slot = remember {
        movableContentOf { inner: @Composable () -> Unit ->
            inner()
        }
    }
    if (enabled) {
        val defaultColors = LocalTextSelectionColors.current
        val selectionColors = if (isSelected) {
            TextSelectionColors(
                handleColor = MaterialTheme.colorScheme.inversePrimary,
                backgroundColor = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.4f),
            )
        } else {
            defaultColors
        }
        CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
            SelectionContainer {
                slot(content)
            }
        }
    } else {
        slot(content)
    }
}

fun formatTimeAgo(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val oneMinute = 1000L * 60
    val oneHour = oneMinute * 60
    val oneDay = oneHour * 24
    val sevenDays = oneDay * 7

    return when {
        diff < oneMinute * 5 -> AppStrings.get(R.string.msg_time_just_now)
        diff < oneHour -> AppStrings.get(R.string.msg_time_minutes_ago, diff / oneMinute)
        diff < oneDay -> AppStrings.get(R.string.msg_time_hours_ago, diff / oneHour)
        diff < sevenDays -> AppStrings.get(R.string.msg_time_days_ago, diff / oneDay)
        else -> formatDetailedTime(timestamp)
    }
}

private const val TARGET_HIGHLIGHT_PULSE_COUNT = 3
private const val TARGET_HIGHLIGHT_MAX_ALPHA = 0.12f
private const val TARGET_HIGHLIGHT_FADE_IN_MILLIS = 120
private const val TARGET_HIGHLIGHT_FADE_OUT_MILLIS = 240
private const val MESSAGE_ENTRANCE_START_SCALE = 0.88f
private const val MESSAGE_ENTRANCE_FADE_MILLIS = 180

fun formatDetailedTime(timestamp: Long): String {
    val formatter = SimpleDateFormat(AppStrings.get(R.string.msg_time_detailed_format), Locale.getDefault())
    return formatter.format(Date(timestamp))
}

internal fun formatMessageTime(timestamp: Long, format: MessageTimeDisplayFormat): String {
    return when (format) {
        MessageTimeDisplayFormat.HUMANIZED -> formatTimeAgo(timestamp)
        MessageTimeDisplayFormat.DETAILED -> formatDetailedTime(timestamp)
    }
}

private fun MessageTimeDisplayFormat.toggled(): MessageTimeDisplayFormat {
    return when (this) {
        MessageTimeDisplayFormat.HUMANIZED -> MessageTimeDisplayFormat.DETAILED
        MessageTimeDisplayFormat.DETAILED -> MessageTimeDisplayFormat.HUMANIZED
    }
}
