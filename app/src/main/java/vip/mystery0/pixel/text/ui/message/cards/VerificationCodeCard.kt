package vip.mystery0.pixel.text.ui.message.cards

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ParsedResult

@Composable
fun VerificationCodeCard(
    content: String,
    result: ParsedResult.VerificationCode,
    isSelected: Boolean = false,
    showOriginal: Boolean = false,
    originalLoading: Boolean = false,
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    val baseThemeColor = MaterialTheme.colorScheme.primary
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.inverseSurface
        } else {
            smartCardContainerColor(baseThemeColor)
        },
        animationSpec = tween(durationMillis = 200),
        label = "containerColor",
    )
    val onContainerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.inverseOnSurface
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 200),
        label = "onContainerColor",
    )
    Surface(
        shape = themeSmartCardShape(),
        color = containerColor,
        border = themeSmartCardBorder(
            isSelected = isSelected,
            selectedColor = containerColor,
            defaultBorderColor = baseThemeColor.copy(alpha = 0.15f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Column(modifier = Modifier.padding(16.dp)) {
                CardHeader(
                    icon = Icons.Rounded.Password,
                    iconTint = if (isSelected) onContainerColor else baseThemeColor,
                    iconBg = if (isSelected) {
                        onContainerColor.copy(alpha = 0.1f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    title = result.signature?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.msg_card_verification_title),
                    dividerColor = onContainerColor.copy(alpha = 0.1f),
                )
            }

            Surface(
                color = containerColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = result.code,
                            style = MaterialTheme.typography.displaySmallEmphasized.copy(
                                letterSpacing = 1.sp,
                            ),
                            color = onContainerColor,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) {
                                onContainerColor.copy(alpha = 0.1f)
                            } else {
                                baseThemeColor.copy(alpha = 0.12f)
                            },
                        ) {
                            DisableSelection {
                                Text(
                                    text = stringResource(R.string.msg_card_verification_title),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) onContainerColor else baseThemeColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))
                    FilledIconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(result.code))
                        },
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = onContainerColor.copy(alpha = 0.1f),
                            contentColor = onContainerColor,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.msg_card_verification_copy_cd),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showOriginal) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = onContainerColor.copy(alpha = 0.1f))
                    if (originalLoading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    } else if (content.isNotBlank()) {
                        Text(
                            text = content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = onContainerColor.copy(alpha = 0.78f),
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    }
}
