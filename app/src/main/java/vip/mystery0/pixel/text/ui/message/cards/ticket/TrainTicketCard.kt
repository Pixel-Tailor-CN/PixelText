package vip.mystery0.pixel.text.ui.message.cards.ticket

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DirectionsRailway
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ParsedResult
import vip.mystery0.pixel.text.ui.message.cards.CardHeader
import vip.mystery0.pixel.text.ui.message.cards.DashedDivider
import vip.mystery0.pixel.text.ui.message.cards.smartCardContainerColor
import vip.mystery0.pixel.text.ui.message.cards.themeSmartCardBorder
import vip.mystery0.pixel.text.ui.message.cards.themeSmartCardShape

@Composable
fun TrainTicketCard(result: ParsedResult.Ticket.TrainTicket, isSelected: Boolean = false) {
    val baseThemeColor = MaterialTheme.colorScheme.primary
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            smartCardContainerColor(baseThemeColor)
        },
        animationSpec = tween(durationMillis = 200),
        label = "containerColor"
    )
    val onContainerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 200),
        label = "onContainerColor"
    )
    val onContainerVariantColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 200),
        label = "onContainerVariantColor"
    )
    val accentColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else baseThemeColor,
        animationSpec = tween(durationMillis = 200),
        label = "accentColor"
    )

    Surface(
        shape = themeSmartCardShape(),
        color = containerColor,
        contentColor = onContainerColor,
        border = themeSmartCardBorder(
            isSelected = isSelected,
            defaultBorderColor = baseThemeColor.copy(alpha = 0.15f),
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            CardHeader(
                icon = Icons.Rounded.DirectionsRailway,
                iconTint = if (isSelected) accentColor else MaterialTheme.colorScheme.onPrimaryContainer,
                iconBg = if (isSelected) onContainerColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primaryContainer,
                title = stringResource(R.string.msg_card_train_title),
                dividerColor = onContainerColor.copy(alpha = 0.1f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.date,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onContainerVariantColor
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) onContainerColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = result.trainNumber,
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = if (isSelected) onContainerColor else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        text = result.departureTime,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(14.sp, 32.sp, 1.sp),
                        style = MaterialTheme.typography.displaySmallEmphasized.copy(
                            fontSize = 32.sp
                        ),
                        color = onContainerColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = result.departureStation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainerVariantColor
                    )
                }

                Column(modifier = Modifier.weight(0.7f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) onContainerColor.copy(alpha = 0.05f) else baseThemeColor.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f))
                    ) {
                        Text(
                            // 解析结果目前统一给出高铁标签，城际列车在展示时单独标注。
                            text = if (result.trainNumber.startsWith("C", ignoreCase = true)) {
                                stringResource(R.string.msg_card_train_intercity)
                            } else result.trainType,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    val missingArrival = result.arrivalTime == "--"
                    Text(
                        text = result.arrivalTime,
                        maxLines = 1,
                        autoSize = if (missingArrival) null else TextAutoSize.StepBased(14.sp, 32.sp, 1.sp),
                        style = if (missingArrival) MaterialTheme.typography.titleLarge
                            else MaterialTheme.typography.displaySmallEmphasized.copy(fontSize = 32.sp),
                        color = if (missingArrival) onContainerVariantColor.copy(alpha = 0.45f) else onContainerColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = result.arrivalStation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainerVariantColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            DashedDivider(color = accentColor.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(16.dp))

            val gateLabel = stringResource(R.string.domain_parser_detail_gate)
            val detailEntries = result.details.entries.toList()
            val chunkedEntries = detailEntries.chunked(2)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                chunkedEntries.forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowEntries.forEach { entry ->
                            val isHighlight = entry.key == gateLabel
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) onContainerColor.copy(alpha = 0.05f) else baseThemeColor.copy(
                                    alpha = 0.08f
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                ) {
                                    Text(
                                        text = entry.key,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = onContainerVariantColor.copy(alpha = 0.8f)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = entry.value,
                                        style = MaterialTheme.typography.bodyMediumEmphasized,
                                        color = if (isHighlight && !isSelected) MaterialTheme.colorScheme.primary else onContainerColor
                                    )
                                }
                            }
                        }
                        if (detailEntries.size > 1 && rowEntries.size < 2) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
