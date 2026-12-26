package vip.mystery0.pixel.text.ui.message.mms

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.source.mms.MmsMediaMetadataReader
import vip.mystery0.pixel.text.data.source.mms.MmsMediaPreview
import vip.mystery0.pixel.text.data.source.mms.mediaCacheKey
import vip.mystery0.pixel.text.domain.model.mirror.MirrorAttachmentState
import vip.mystery0.pixel.text.domain.model.mms.MmsContentKind
import vip.mystery0.pixel.text.domain.model.mms.MmsPartContent
import vip.mystery0.pixel.text.domain.model.mms.MmsPartKey

/** 列表仅请求元数据和一张有界缩略图，不创建播放器。 */
@Composable
fun MmsMediaCard(
    part: MmsPartContent,
    onOpenPart: (MmsPartKey) -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    interactionEnabled: Boolean = true,
    onMessageClick: () -> Unit = {},
    reader: MmsMediaMetadataReader = koinInject(),
) {
    val actionable = part.statusInfo().actionable
    val preview by produceState<MmsMediaPreview?>(null, part.mediaCacheKey(), actionable) {
        value = null
        if (actionable) value = reader.read(part)
    }
    Surface(modifier.widthIn(max = 360.dp).clickable(enabled = interactionEnabled && (selectionMode || actionable)) {
        if (selectionMode) onMessageClick() else onOpenPart(part.key)
    }, shape = MaterialTheme.shapes.large,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(12.dp)) {
            preview?.thumbnail?.let { Image(it.asImageBitmap(), stringResource(R.string.msg_mms_video_preview_cd, part.displayName),
                Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (actionable) Icon(Icons.Rounded.PlayCircle, contentDescription = stringResource(R.string.msg_mms_play))
                Text(
                    stringResource(
                        if (part.kind == MmsContentKind.VIDEO) R.string.msg_mms_video_title else R.string.msg_mms_audio_title,
                        part.displayName,
                    ),
                    modifier = Modifier.weight(1f),
                )
                MmsAttachmentActions(part, enabled = interactionEnabled && !selectionMode, menuOnly = true)
            }
            if (part.state != MirrorAttachmentState.READY || part.issue != null || part.inlineTextCopy) {
                MmsPartStatus(part)
            }
            if (actionable) Text(
                preview?.error
                    ?: preview?.durationMillis?.let(::formatMediaTime)
                    ?: stringResource(if (preview == null) R.string.msg_mms_media_loading_preview else R.string.msg_mms_media_preview_unavailable)
            )
        }
    }
}

internal fun formatMediaTime(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
