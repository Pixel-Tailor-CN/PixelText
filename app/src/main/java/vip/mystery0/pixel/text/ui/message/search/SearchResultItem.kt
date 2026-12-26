package vip.mystery0.pixel.text.ui.message.search

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.MessageModel
import vip.mystery0.pixel.text.ui.component.SenderAvatar
import vip.mystery0.pixel.text.ui.screen.formatTimeShort

@Composable
fun SearchResultItem(
    message: MessageModel,
    query: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    selectionMode: Boolean,
    selected: Boolean,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .semantics { if (selectionMode) this.selected = selected }
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.msg_search_select_message_cd),
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SenderAvatar(
            identifier = message.sender,
            avatarPath = null,
            avatarSha256 = null,
            selected = selected,
        )
        Spacer(modifier = Modifier.width(16.dp))
        val secondaryText = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message.sender,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatTimeShort(message.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryText
                )
            }
            Spacer(modifier = Modifier.height(2.dp))

            val highlightColor = if (selected) secondaryText else MaterialTheme.colorScheme.primary
            val displayText = message.content.ifBlank { message.mmsSummary.orEmpty() }
            val snippet = remember(displayText, query, highlightColor) {
                getContextSnippet(displayText, query, highlightColor)
            }

            Text(
                text = snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun getContextSnippet(
    content: String,
    query: String,
    highlightColor: Color,
    contextLength: Int = 30
): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(content)

    val firstIndex = content.indexOf(query, ignoreCase = true)
    if (firstIndex == -1) return AnnotatedString(content)

    // 确定显示的起始和结束范围
    val start = (firstIndex - contextLength).coerceAtLeast(0)
    val end = (firstIndex + query.length + contextLength).coerceAtMost(content.length)

    val prefix = if (start > 0) "..." else ""
    val suffix = if (end < content.length) "..." else ""

    return buildAnnotatedString {
        append(prefix)
        var currentPos = start
        while (currentPos < end) {
            val nextIndex = content.indexOf(query, startIndex = currentPos, ignoreCase = true)
            if (nextIndex == -1 || nextIndex + query.length > end) {
                append(content.substring(currentPos, end))
                break
            }
            append(content.substring(currentPos, nextIndex))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = highlightColor)) {
                append(content.substring(nextIndex, nextIndex + query.length))
            }
            currentPos = nextIndex + query.length
        }
        append(suffix)
    }
}
