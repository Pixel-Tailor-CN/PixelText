package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.ui.component.SenderAvatar
import vip.mystery0.pixel.text.ui.message.cards.CardHeader
import vip.mystery0.pixel.text.ui.message.cards.smartCardContainerColor
import vip.mystery0.pixel.text.ui.message.cards.themeSmartCardBorder
import vip.mystery0.pixel.text.ui.message.cards.themeSmartCardShape
import vip.mystery0.pixel.text.ui.theme.LoadedThemeBackground
import vip.mystery0.pixel.text.ui.theme.ResolvedConversationDetailStyle
import vip.mystery0.pixel.text.ui.theme.ResolvedConversationListStyle
import vip.mystery0.pixel.text.ui.theme.ResolvedThemeChrome
import vip.mystery0.pixel.text.ui.theme.ResolvedThemeShapes
import vip.mystery0.pixel.text.ui.theme.ThemeBackgroundLayer

private const val SYNTHETIC_OTP_CODE = "482916"
private const val SYNTHETIC_TIME_10_21 = "10:21"
private const val SYNTHETIC_TIME_10_22 = "10:22"
private const val SYNTHETIC_TIME_10_23 = "10:23"
private const val SYNTHETIC_TIME_10_24 = "10:24"
private val FULL_LIST_CHROME_MIN_HEIGHT = 270.dp
private val COMPACT_LIST_TOP_BAR_THRESHOLD = 180.dp

private data class SyntheticConversationRow(
    val identifier: String,
    val sender: String,
    val snippet: String,
    val timeLabel: String,
    val unread: Boolean,
    val hasMms: Boolean,
    val selected: Boolean,
)

@Composable
internal fun ShowcaseConversationListPage(
    listStyle: ResolvedConversationListStyle,
    background: LoadedThemeBackground,
    mode: ThemeMode = ThemeMode.LIGHT,
    shapes: ResolvedThemeShapes = ResolvedThemeShapes(),
    chrome: ResolvedThemeChrome = ResolvedThemeChrome(),
    highTextContrastEnabled: Boolean,
) {
    val rows = listOf(
        SyntheticConversationRow(
            identifier = "showcase_lin_yu",
            sender = stringResource(R.string.theme_showcase_list_sender_1),
            snippet = stringResource(R.string.theme_showcase_list_snippet_1),
            timeLabel = stringResource(R.string.theme_showcase_list_time_1),
            unread = true,
            hasMms = true,
            selected = false,
        ),
        SyntheticConversationRow(
            identifier = "showcase_cloud_express",
            sender = stringResource(R.string.theme_showcase_list_sender_2),
            snippet = stringResource(R.string.theme_showcase_list_snippet_2),
            timeLabel = stringResource(R.string.theme_showcase_list_time_2),
            unread = false,
            hasMms = false,
            selected = false,
        ),
        SyntheticConversationRow(
            identifier = "showcase_starsea_bank",
            sender = stringResource(R.string.theme_showcase_list_sender_3),
            snippet = stringResource(R.string.theme_showcase_list_snippet_3),
            timeLabel = stringResource(R.string.theme_showcase_list_time_3),
            unread = false,
            hasMms = false,
            selected = true,
        ),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val showFullChrome = maxHeight >= FULL_LIST_CHROME_MIN_HEIGHT
        val showTopBar = maxHeight >= COMPACT_LIST_TOP_BAR_THRESHOLD
        val rowPadding = when (listStyle.density) {
            ThemeDensity.COMPACT -> 3.dp
            ThemeDensity.STANDARD -> if (maxHeight < ThemeShowcaseDefaults.CompactPreviewHeight || showFullChrome) 4.dp else 7.dp
            ThemeDensity.COMFORTABLE -> 10.dp
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showTopBar) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Text(
                        text = stringResource(R.string.theme_showcase_list_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                if (!listStyle.customizationSuppressed && listStyle.hasBackgroundImage) {
                    ThemeBackgroundLayer(
                        backgroundStyle = listStyle.background,
                        loadedImage = background,
                        mode = mode,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                // 为浮动按钮单独留位，按自然行高逐行放置，剩余空间不足时跳过整行。
                Layout(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = if (showFullChrome) 48.dp else 0.dp),
                    content = {
                        rows.forEach { item ->
                            ShowcaseConversationRowItem(
                                item = item,
                                listStyle = listStyle,
                                shapes = shapes,
                                verticalPadding = rowPadding,
                                highTextContrastEnabled = highTextContrastEnabled,
                            )
                        }
                    },
                ) { measurables, constraints ->
                    val rowConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                    val items = measurables.map { it.measure(rowConstraints) }
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        var top = 0
                        for (item in items) {
                            if (top + item.height > constraints.maxHeight) break
                            item.placeRelative(0, top)
                            top += item.height
                        }
                    }
                }

                if (showFullChrome) {
                    val (fabContainer, fabContent) = chrome.fabColors(MaterialTheme.colorScheme)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 10.dp),
                        shape = chrome.fabComposeShape(shapes.buttonCornerDp),
                        color = fabContainer,
                        contentColor = fabContent,
                        shadowElevation = 1.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.conv_start_chat),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (showFullChrome) {
                ShowcaseMiniBottomBar(surfaceBlend = chrome.surfaceBlend)
            }
        }
    }
}

@Composable
private fun ShowcaseConversationRowItem(
    item: SyntheticConversationRow,
    listStyle: ResolvedConversationListStyle,
    shapes: ResolvedThemeShapes,
    verticalPadding: Dp,
    highTextContrastEnabled: Boolean,
) {
    val colorSpec = tween<Color>(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS)
    val containerColor by animateColorAsState(
        targetValue = if (item.selected) listStyle.selectedRowBackgroundColor else listStyle.rowBackgroundColor,
        animationSpec = colorSpec,
        label = "listRowContainer",
    )
    val indicatorBorderColor by animateColorAsState(
        targetValue = if (item.selected) listStyle.selectedRowBackgroundColor else listStyle.opaqueRowBackgroundColor,
        animationSpec = colorSpec,
        label = "listRowIndicatorBorder",
    )
    val senderColor by animateColorAsState(
        targetValue = if (item.selected) listStyle.selectedRowContentColor else listStyle.senderColor,
        animationSpec = colorSpec,
        label = "listRowSender",
    )
    val timestampColor by animateColorAsState(
        targetValue = when {
            item.selected -> listStyle.selectedRowContentColor
            item.unread -> listStyle.unreadTimestampColor
            else -> listStyle.readTimestampColor
        },
        animationSpec = colorSpec,
        label = "listRowTimestamp",
    )
    val summaryColor by animateColorAsState(
        targetValue = when {
            item.selected -> listStyle.selectedRowContentColor
            item.unread -> listStyle.unreadSummaryColor
            else -> listStyle.readSummaryColor
        },
        animationSpec = colorSpec,
        label = "listRowSummary",
    )
    val unreadDotColor by animateColorAsState(
        targetValue = listStyle.unreadIndicatorColor,
        animationSpec = colorSpec,
        label = "listRowUnreadDot",
    )

    val cardShape = when (listStyle.layoutStyle) {
        ThemeListLayoutStyle.EDGE_TO_EDGE -> androidx.compose.ui.graphics.RectangleShape
        ThemeListLayoutStyle.FLOATING_CARDS -> RoundedCornerShape(listStyle.cardCornerDp * 0.8f)
        ThemeListLayoutStyle.GROUPED_CARDS -> RoundedCornerShape((listStyle.cardCornerDp * 0.6f).coerceAtMost(12.dp))
    }
    val outerPadding = when (listStyle.layoutStyle) {
        ThemeListLayoutStyle.EDGE_TO_EDGE -> Modifier
        ThemeListLayoutStyle.FLOATING_CARDS -> Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
        ThemeListLayoutStyle.GROUPED_CARDS -> Modifier.padding(horizontal = 8.dp, vertical = 1.dp)
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(outerPadding)
        .clip(cardShape)
        .background(containerColor, cardShape)
        .then(
            when {
                highTextContrastEnabled && item.selected -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, cardShape)
                listStyle.dividerStyle == ThemeListDividerStyle.CARD_BORDER && !item.selected ->
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), cardShape)
                else -> Modifier
            },
        )
        .padding(horizontal = 12.dp, vertical = verticalPadding)

    Column(modifier = Modifier.fillMaxWidth()) {
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(34.dp)) {
            SenderAvatar(
                identifier = item.identifier,
                avatarPath = null,
                avatarSha256 = null,
                selected = item.selected,
                size = 34.dp,
                shape = shapes.avatarComposeShape(),
            )
            if (item.unread) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(unreadDotColor)
                        .align(Alignment.TopEnd)
                        .border(1.5.dp, indicatorBorderColor, CircleShape),
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.sender,
                    style = if (item.unread) {
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = senderColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = timestampColor,
                    softWrap = false,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.hasMms) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.conv_badge_mms),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = item.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = summaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (listStyle.dividerStyle == ThemeListDividerStyle.HAIRLINE &&
        listStyle.layoutStyle == ThemeListLayoutStyle.EDGE_TO_EDGE
    ) {
        androidx.compose.material3.HorizontalDivider(
            modifier = Modifier.padding(start = 56.dp, end = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
    }
    }
}

@Composable
private fun ShowcaseMiniBottomBar(surfaceBlend: ThemeSurfaceBlend = ThemeSurfaceBlend.STANDARD) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (surfaceBlend == ThemeSurfaceBlend.SEAMLESS) {
            MaterialTheme.colorScheme.background
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.conv_tab_conversations),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Password,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.conv_tab_verification_codes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun ShowcaseConversationDetailPage(
    detailStyle: ResolvedConversationDetailStyle,
    background: LoadedThemeBackground,
    mode: ThemeMode = ThemeMode.LIGHT,
    shapes: ResolvedThemeShapes = ResolvedThemeShapes(),
    highTextContrastEnabled: Boolean,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        ShowcaseDetailContent(detailStyle, background, mode, shapes, highTextContrastEnabled, maxHeight)
    }
}

@Composable
private fun ShowcaseDetailContent(
    detailStyle: ResolvedConversationDetailStyle,
    background: LoadedThemeBackground,
    mode: ThemeMode,
    shapes: ResolvedThemeShapes,
    highTextContrastEnabled: Boolean,
    height: Dp,
) {
    val msg1 = stringResource(R.string.settings_preview_msg_1)
    val msg2 = stringResource(R.string.settings_preview_msg_2)
    val msg3 = stringResource(R.string.settings_preview_msg_3)
    val sim1 = stringResource(R.string.settings_preview_sim_1)
    val sim2 = stringResource(R.string.settings_preview_sim_2)

    val inputBackgroundColor by animateColorAsState(
        targetValue = detailStyle.inputArea.backgroundColor,
        animationSpec = tween(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS),
        label = "detailInputBg",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        if (height >= 188.dp) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.theme_showcase_list_sender_1),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (!detailStyle.customizationSuppressed && detailStyle.background.hasVisualBackdrop) {
                ThemeBackgroundLayer(
                    backgroundStyle = detailStyle.background,
                    loadedImage = background,
                    mode = mode,
                    modifier = Modifier.matchParentSize(),
                )
            }

            // 先为收发双方平分空间，只有高预览框才展示第三条消息。
            val msgGap = when (detailStyle.originalMessage.bubbleDensity) {
                ThemeDensity.COMPACT -> 3.dp
                ThemeDensity.STANDARD -> 5.dp
                ThemeDensity.COMFORTABLE -> 8.dp
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(msgGap, Alignment.CenterVertically),
            ) {
                ShowcaseMessageBubble(
                    modifier = Modifier.weight(1f, fill = false),
                    content = msg1,
                    isReceived = true,
                    timeLabel = SYNTHETIC_TIME_10_21,
                    simName = sim1,
                    showSimInfo = detailStyle.showSimInfo,
                    textScale = detailStyle.textScale,
                    bubbleColor = detailStyle.originalMessage.receivedBubbleColor,
                    textColor = detailStyle.originalMessage.receivedTextColor,
                    borderColor = detailStyle.originalMessage.receivedBubbleBorderColor,
                    metaTextColor = detailStyle.originalMessage.metaTextColor,
                    bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                    bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                    bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                    lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                    shapes = shapes,
                    highTextContrastEnabled = highTextContrastEnabled,
                )
                ShowcaseMessageBubble(
                    modifier = Modifier.weight(1f, fill = false),
                    content = msg2,
                    isReceived = false,
                    timeLabel = SYNTHETIC_TIME_10_22,
                    simName = sim2,
                    showSimInfo = detailStyle.showSimInfo,
                    textScale = detailStyle.textScale,
                    bubbleColor = detailStyle.originalMessage.sentBubbleColor,
                    textColor = detailStyle.originalMessage.sentTextColor,
                    borderColor = detailStyle.originalMessage.sentBubbleBorderColor,
                    metaTextColor = detailStyle.originalMessage.metaTextColor,
                    bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                    bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                    bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                    lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                    shapes = shapes,
                    highTextContrastEnabled = highTextContrastEnabled,
                )
                if (height >= 300.dp) {
                    ShowcaseMessageBubble(
                        modifier = Modifier.weight(1f, fill = false),
                        content = msg3,
                        isReceived = true,
                        timeLabel = SYNTHETIC_TIME_10_23,
                        simName = sim1,
                        showSimInfo = detailStyle.showSimInfo,
                        textScale = detailStyle.textScale,
                        bubbleColor = detailStyle.originalMessage.receivedBubbleColor,
                        textColor = detailStyle.originalMessage.receivedTextColor,
                        borderColor = detailStyle.originalMessage.receivedBubbleBorderColor,
                        metaTextColor = detailStyle.originalMessage.metaTextColor,
                        bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                        bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                        bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                        lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                        shapes = shapes,
                        highTextContrastEnabled = highTextContrastEnabled,
                    )
                }
            }
        }

        if (height >= 150.dp) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Surface(
                    color = inputBackgroundColor,
                    shape = RoundedCornerShape(detailStyle.inputArea.cornerDp),
                    border = when {
                        highTextContrastEnabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        detailStyle.inputArea.borderEnabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        else -> null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = detailStyle.inputPlaceholder.ifBlank {
                                stringResource(R.string.settings_input_placeholder_default_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = detailStyle.inputArea.sendButtonColor ?: MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowcaseMessageBubble(
    content: String,
    isReceived: Boolean,
    timeLabel: String,
    simName: String,
    showSimInfo: Boolean,
    textScale: Float,
    bubbleColor: Color,
    textColor: Color,
    borderColor: Color?,
    metaTextColor: Color?,
    bubbleStyle: ThemeBubbleStyle,
    bubbleOpacity: Float,
    bubbleDensity: ThemeDensity,
    lineHeightMultiplier: Float,
    shapes: ResolvedThemeShapes,
    highTextContrastEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val targetBubbleBg = when {
        highTextContrastEnabled -> bubbleColor
        bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT -> bubbleColor.copy(alpha = (bubbleOpacity * 0.55f).coerceIn(0.18f, 0.72f))
        bubbleStyle == ThemeBubbleStyle.FLAT_MINIMAL -> bubbleColor.copy(alpha = (bubbleOpacity * 0.85f).coerceIn(0.60f, 1f))
        else -> bubbleColor.copy(alpha = bubbleOpacity.coerceIn(0.65f, 1f))
    }
    val animatedBubbleColor by animateColorAsState(
        targetValue = targetBubbleBg,
        animationSpec = tween(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS),
        label = "showcaseBubbleBg",
    )
    val animatedTextColor by animateColorAsState(
        targetValue = textColor,
        animationSpec = tween(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS),
        label = "showcaseBubbleText",
    )

    val baseStyle = MaterialTheme.typography.bodyMedium
    val alignment = if (isReceived) Alignment.Start else Alignment.End
    val arrangement = if (isReceived) Arrangement.Start else Arrangement.End
    val bubbleShape = shapes.bubbleShape(isReceived)
    val resolvedBorder = when {
        highTextContrastEnabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        bubbleStyle == ThemeBubbleStyle.FILLED_OUTLINED -> BorderStroke(1.dp, borderColor ?: MaterialTheme.colorScheme.outlineVariant)
        bubbleStyle == ThemeBubbleStyle.OUTLINED_TRANSLUCENT -> BorderStroke(1.25.dp, borderColor ?: MaterialTheme.colorScheme.outline.copy(alpha = 0.75f))
        borderColor != null -> BorderStroke(1.dp, borderColor)
        else -> null
    }
    val hPad = when (bubbleDensity) {
        ThemeDensity.COMPACT -> 8.dp
        ThemeDensity.STANDARD -> 10.dp
        ThemeDensity.COMFORTABLE -> 13.dp
    }
    val vPad = when (bubbleDensity) {
        ThemeDensity.COMPACT -> 3.dp
        ThemeDensity.STANDARD -> 5.dp
        ThemeDensity.COMFORTABLE -> 7.dp
    }
    val tailPadStart = if (shapes.bubbleTailStyle == ThemeBubbleTailStyle.SPEECH_TAIL && isReceived) 5.dp else 0.dp
    val tailPadEnd = if (shapes.bubbleTailStyle == ThemeBubbleTailStyle.SPEECH_TAIL && !isReceived) 5.dp else 0.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Box(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(0.86f),
            contentAlignment = if (isReceived) Alignment.CenterStart else Alignment.CenterEnd,
        ) {
            Surface(
                shape = bubbleShape,
                color = animatedBubbleColor,
                border = resolvedBorder,
                modifier = Modifier.widthIn(max = 280.dp),
            ) {
                BoxWithConstraints(
                    modifier = Modifier.padding(
                        start = hPad + tailPadStart,
                        end = hPad + tailPadEnd,
                        top = vPad,
                        bottom = vPad,
                    ),
                ) {
                    val lineHeight = with(LocalDensity.current) { baseStyle.lineHeight.toPx() }
                    val scale = minOf(textScale, constraints.maxHeight / lineHeight.coerceAtLeast(1f))
                    val scaledLineHeight = baseStyle.lineHeight.scaledBy(scale * lineHeightMultiplier)
                    val linePixels = with(LocalDensity.current) { scaledLineHeight.roundToPx() }
                    Text(
                        text = content,
                        style = baseStyle.copy(
                            color = animatedTextColor,
                            fontSize = baseStyle.fontSize.scaledBy(scale),
                            lineHeight = scaledLineHeight,
                        ),
                        maxLines = (constraints.maxHeight / linePixels.coerceAtLeast(1)).coerceAtLeast(1),
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = arrangement,
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = metaTextColor ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
            )
            if (showSimInfo) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_sim),
                            contentDescription = null,
                            modifier = Modifier.size(10.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = simName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShowcaseVerificationCodePage(
    highTextContrastEnabled: Boolean,
) {
    val baseThemeColor = MaterialTheme.colorScheme.primary
    val containerColor by animateColorAsState(
        targetValue = if (highTextContrastEnabled) {
            MaterialTheme.colorScheme.surface
        } else {
            smartCardContainerColor(baseThemeColor)
        },
        animationSpec = tween(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS),
        label = "otpContainer",
    )
    val onContainerColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(ThemeShowcaseDefaults.COLOR_ANIMATION_MILLIS),
        label = "otpOnContainer",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Text(
                text = stringResource(R.string.conv_verification_codes_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = themeSmartCardShape(),
                color = containerColor,
                border = if (highTextContrastEnabled) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                } else {
                    themeSmartCardBorder(
                        isSelected = false,
                        selectedColor = containerColor,
                        defaultBorderColor = baseThemeColor.copy(alpha = 0.15f),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        CardHeader(
                            icon = Icons.Rounded.Password,
                            iconTint = baseThemeColor,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            title = stringResource(R.string.theme_showcase_otp_signature),
                            titleColor = onContainerColor,
                            dividerColor = onContainerColor.copy(alpha = 0.12f),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = SYNTHETIC_OTP_CODE,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                ),
                                color = onContainerColor,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = baseThemeColor.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = stringResource(R.string.theme_showcase_otp_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = baseThemeColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // 仅作视觉示意的复制图标徽章，不绑定点击或剪贴板动作。
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = onContainerColor.copy(alpha = 0.1f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = onContainerColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = SYNTHETIC_TIME_10_24,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

private fun TextUnit.scaledBy(scale: Float): TextUnit =
    (value * scale).coerceAtLeast(1f).sp
