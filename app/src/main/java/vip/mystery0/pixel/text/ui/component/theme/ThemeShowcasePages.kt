package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.getKoin
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ParsedResult
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.ui.component.SenderAvatar
import vip.mystery0.pixel.text.ui.message.MessageItem
import vip.mystery0.pixel.text.ui.message.MessageMetaChip
import vip.mystery0.pixel.text.ui.message.MessageSimBadge
import vip.mystery0.pixel.text.ui.message.cards.VerificationCodeCard
import vip.mystery0.pixel.text.ui.screen.mock.MOCK_SMS_SPECS
import vip.mystery0.pixel.text.ui.screen.mock.MockMessageFactory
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
private val FULL_LIST_CHROME_MIN_HEIGHT = 180.dp
private val COMPACT_LIST_TOP_BAR_THRESHOLD = 150.dp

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
                    color = if (chrome.surfaceBlend == ThemeSurfaceBlend.SEAMLESS) {
                        MaterialTheme.colorScheme.background
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_showcase_list_title),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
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

                val scrollState = rememberScrollState()
                val bottomSpace = if (showFullChrome) 52.dp else 4.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // 受限高度下仍可滚动查看完整样张，仅在有未显示的行时淡出底边。
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (scrollState.maxValue - scrollState.value > bottomSpace.roundToPx()) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startY = (size.height - 32.dp.toPx()).coerceAtLeast(0f),
                                        endY = size.height,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                        .verticalScroll(scrollState)
                        .padding(
                            top = if (listStyle.layoutStyle == ThemeListLayoutStyle.EDGE_TO_EDGE) 0.dp else 4.dp,
                            bottom = bottomSpace,
                        ),
                ) {
                    rows.forEach { item ->
                        ShowcaseConversationRowItem(
                            item = item,
                            listStyle = listStyle,
                            shapes = shapes,
                            verticalPadding = rowPadding,
                            highTextContrastEnabled = highTextContrastEnabled,
                        )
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
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Chat,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.conv_start_chat),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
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
    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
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
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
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
                    style = MaterialTheme.typography.labelSmall.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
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
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "detailInputBg",
    )

    val hasBackdrop = !detailStyle.customizationSuppressed && detailStyle.background.hasVisualBackdrop
    Column(modifier = Modifier.fillMaxSize()) {
        if (height >= 188.dp) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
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
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (hasBackdrop) {
                ThemeBackgroundLayer(
                    backgroundStyle = detailStyle.background,
                    loadedImage = background,
                    mode = mode,
                    modifier = Modifier.matchParentSize(),
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // 展示完整示例对话并支持纵向滚动，实时呈现多行字号、行距、气泡与辅助标签样式。
                val msgGap = when (detailStyle.originalMessage.bubbleDensity) {
                    ThemeDensity.COMPACT -> 4.dp
                    ThemeDensity.STANDARD -> 8.dp
                    ThemeDensity.COMFORTABLE -> 12.dp
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(msgGap),
                ) {
                    ShowcaseMessageBubble(
                        content = msg1,
                        isReceived = true,
                        timeLabel = SYNTHETIC_TIME_10_21,
                        simName = sim1,
                        showSimInfo = detailStyle.showSimInfo,
                        toggleLabel = stringResource(R.string.msg_toggle_show_original),
                        textScale = detailStyle.textScale,
                        bubbleColor = detailStyle.originalMessage.receivedBubbleColor,
                        textColor = detailStyle.originalMessage.receivedTextColor,
                        borderColor = detailStyle.originalMessage.receivedBubbleBorderColor,
                        metaTextColor = detailStyle.originalMessage.metaTextColor,
                        metaStyle = detailStyle.originalMessage.metaStyle,
                        metaBackdropOpacity = detailStyle.originalMessage.metaBackdropOpacity,
                        bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                        bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                        bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                        lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                        shapes = shapes,
                        highTextContrastEnabled = highTextContrastEnabled,
                    )
                    ShowcaseMessageBubble(
                        content = msg2,
                        isReceived = false,
                        timeLabel = SYNTHETIC_TIME_10_22,
                        simName = sim2,
                        showSimInfo = detailStyle.showSimInfo,
                        toggleLabel = null,
                        textScale = detailStyle.textScale,
                        bubbleColor = detailStyle.originalMessage.sentBubbleColor,
                        textColor = detailStyle.originalMessage.sentTextColor,
                        borderColor = detailStyle.originalMessage.sentBubbleBorderColor,
                        metaTextColor = detailStyle.originalMessage.metaTextColor,
                        metaStyle = detailStyle.originalMessage.metaStyle,
                        metaBackdropOpacity = detailStyle.originalMessage.metaBackdropOpacity,
                        bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                        bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                        bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                        lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                        shapes = shapes,
                        highTextContrastEnabled = highTextContrastEnabled,
                    )
                    ShowcaseMessageBubble(
                        content = msg3,
                        isReceived = true,
                        timeLabel = SYNTHETIC_TIME_10_23,
                        simName = sim1,
                        showSimInfo = detailStyle.showSimInfo,
                        toggleLabel = null,
                        textScale = detailStyle.textScale,
                        bubbleColor = detailStyle.originalMessage.receivedBubbleColor,
                        textColor = detailStyle.originalMessage.receivedTextColor,
                        borderColor = detailStyle.originalMessage.receivedBubbleBorderColor,
                        metaTextColor = detailStyle.originalMessage.metaTextColor,
                        metaStyle = detailStyle.originalMessage.metaStyle,
                        metaBackdropOpacity = detailStyle.originalMessage.metaBackdropOpacity,
                        bubbleStyle = detailStyle.originalMessage.bubbleStyle,
                        bubbleOpacity = detailStyle.originalMessage.bubbleOpacity,
                        bubbleDensity = detailStyle.originalMessage.bubbleDensity,
                        lineHeightMultiplier = detailStyle.originalMessage.lineHeightMultiplier,
                        shapes = shapes,
                        highTextContrastEnabled = highTextContrastEnabled,
                    )
                }

                if (height >= 150.dp) {
                    val sendBg = detailStyle.inputArea.sendButtonColor ?: MaterialTheme.colorScheme.primary
                    val sendFg = if (vip.mystery0.pixel.text.ui.theme.contrastRatio(Color.White, sendBg) >= 3.0f) {
                        Color.White
                    } else {
                        Color.Black
                    }
                    val metaBadgeBg = if (hasBackdrop) {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                            alpha = detailStyle.originalMessage.metaBackdropOpacity.coerceIn(0.50f, 1f),
                        )
                    } else {
                        Color.Transparent
                    }
                    val miniMetaStyle = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Surface(
                            color = inputBackgroundColor,
                            shape = RoundedCornerShape(detailStyle.inputArea.cornerDp),
                            border = when {
                                highTextContrastEnabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                detailStyle.inputArea.borderEnabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                else -> null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(28.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = detailStyle.inputPlaceholder.ifBlank {
                                        stringResource(R.string.settings_input_placeholder_default_hint)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = sendBg,
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            tint = sendFg,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = metaBadgeBg,
                            ) {
                                Text(
                                    text = stringResource(R.string.msg_composer_type_sms),
                                    style = miniMetaStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = if (hasBackdrop) 6.dp else 2.dp, vertical = 2.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = metaBadgeBg,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = if (hasBackdrop) 6.dp else 2.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SimCard,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = sim1,
                                        style = miniMetaStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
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
    toggleLabel: String?,
    textScale: Float,
    bubbleColor: Color,
    textColor: Color,
    borderColor: Color?,
    metaTextColor: Color?,
    metaStyle: ThemeMetaStyle,
    metaBackdropOpacity: Float,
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
        bubbleStyle == ThemeBubbleStyle.FLAT_MINIMAL -> bubbleColor.copy(alpha = (bubbleOpacity * 0.85f).coerceIn(0.42f, 1f))
        else -> bubbleColor.copy(alpha = bubbleOpacity.coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY))
    }
    val animatedBubbleColor by animateColorAsState(
        targetValue = targetBubbleBg,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "showcaseBubbleBg",
    )
    val animatedTextColor by animateColorAsState(
        targetValue = textColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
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
            modifier = Modifier.fillMaxWidth(0.86f),
            contentAlignment = if (isReceived) Alignment.CenterStart else Alignment.CenterEnd,
        ) {
            Surface(
                shape = bubbleShape,
                color = animatedBubbleColor,
                border = resolvedBorder,
                modifier = Modifier.widthIn(max = 280.dp),
            ) {
                Box(
                    modifier = Modifier.padding(
                        start = hPad + tailPadStart,
                        end = hPad + tailPadEnd,
                        top = vPad,
                        bottom = vPad,
                    ),
                ) {
                    val scaledLineHeight = baseStyle.lineHeight.scaledBy(textScale * lineHeightMultiplier)
                    Text(
                        text = content,
                        style = baseStyle.copy(
                            color = animatedTextColor,
                            fontSize = baseStyle.fontSize.scaledBy(textScale),
                            lineHeight = scaledLineHeight,
                        ),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = arrangement,
        ) {
            val resolvedMetaStyle = if (highTextContrastEnabled) ThemeMetaStyle.PLAIN else metaStyle
            val resolvedTimeColor = metaTextColor
                ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (resolvedMetaStyle == ThemeMetaStyle.PLAIN) 0.78f else 0.92f,
                )
            MessageMetaChip(
                text = timeLabel,
                textColor = resolvedTimeColor,
                metaStyle = resolvedMetaStyle,
                backdropOpacity = metaBackdropOpacity,
                enabled = false,
                onClick = {},
            )
            if (showSimInfo) {
                Spacer(modifier = Modifier.width(5.dp))
                MessageSimBadge(
                    simName = simName,
                    backdropOpacity = metaBackdropOpacity,
                    outlined = resolvedMetaStyle == ThemeMetaStyle.OUTLINED_PILL,
                )
            }
            if (toggleLabel != null) {
                Spacer(modifier = Modifier.width(5.dp))
                MessageMetaChip(
                    text = toggleLabel,
                    textColor = MaterialTheme.colorScheme.primary,
                    metaStyle = resolvedMetaStyle,
                    backdropOpacity = metaBackdropOpacity,
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
internal fun ShowcaseVerificationCodePage(
    detailStyle: ResolvedConversationDetailStyle,
    background: LoadedThemeBackground,
    mode: ThemeMode = ThemeMode.LIGHT,
    highTextContrastEnabled: Boolean,
) {
    val koin = getKoin()
    val messageFactory = remember(koin) {
        runCatching { koin.get<MockMessageFactory>() }.getOrNull()
    }
    val sim2Name = stringResource(R.string.conv_mock_sim_2)
    val mockSmartCards = remember(messageFactory, sim2Name) {
        val factory = messageFactory ?: return@remember emptyList()
        val all = factory.createSpecs(
            MOCK_SMS_SPECS.map { spec ->
                if (!spec.isReceived && spec.simName == null) spec.copy(simName = sim2Name) else spec
            },
        )
        // 优先展示验证码与各类智能卡片，方便实时核对圆角、卡片风格与不透明度效果。
        val cards = all.filter { it.parsedResult !is ParsedResult.None }
        cards.sortedBy {
            when (it.parsedResult) {
                is ParsedResult.VerificationCode -> 0
                is ParsedResult.ExpressDelivery -> 1
                is ParsedResult.BankTransaction -> 2
                is ParsedResult.Ticket -> 3
                is ParsedResult.DataUsage -> 4
                is ParsedResult.MissedCall -> 5
                else -> 6
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Text(
                text = stringResource(R.string.theme_showcase_smart_cards_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (!highTextContrastEnabled && !detailStyle.customizationSuppressed && detailStyle.background.hasVisualBackdrop) {
                ThemeBackgroundLayer(
                    backgroundStyle = detailStyle.background,
                    loadedImage = background,
                    mode = mode,
                    modifier = Modifier.matchParentSize(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mockSmartCards.isEmpty()) {
                    VerificationCodeCard(
                        content = "",
                        result = ParsedResult.VerificationCode(
                            code = SYNTHETIC_OTP_CODE,
                            signature = stringResource(R.string.theme_showcase_otp_signature),
                        ),
                    )
                } else {
                    mockSmartCards.forEach { message ->
                        MessageItem(
                            message = message,
                            isSelected = false,
                            textScale = detailStyle.textScale,
                            originalMessageStyle = detailStyle.originalMessage,
                            showSimInfo = detailStyle.showSimInfo,
                            interactionEnabled = false,
                            timeDisplayFormat = MessageTimeDisplayFormat.HUMANIZED,
                            onClick = {},
                            onLongClick = {},
                        )
                    }
                }
            }
        }
    }
}

private fun TextUnit.scaledBy(scale: Float): TextUnit =
    (value * scale).coerceAtLeast(1f).sp
