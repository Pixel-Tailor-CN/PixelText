package vip.mystery0.pixel.text.ui.screen.mock

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport
import vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey
import vip.mystery0.pixel.text.domain.model.mms.MmsContentKind
import vip.mystery0.pixel.text.domain.model.mms.MmsContentModel
import vip.mystery0.pixel.text.domain.repository.MmsContentRepository
import vip.mystery0.pixel.text.ui.message.mms.MmsCalendarCard
import vip.mystery0.pixel.text.ui.message.mms.MmsContactCard
import vip.mystery0.pixel.text.ui.message.mms.MmsFileCard
import vip.mystery0.pixel.text.ui.message.mms.MmsHtmlCard
import vip.mystery0.pixel.text.ui.message.mms.MmsHtmlViewer
import vip.mystery0.pixel.text.ui.message.mms.MmsImageContent
import vip.mystery0.pixel.text.ui.message.mms.MmsImageViewer
import vip.mystery0.pixel.text.ui.message.mms.MmsMediaCard
import vip.mystery0.pixel.text.ui.message.mms.MmsMediaViewer

/** 现有 Mock 页的本地消息入口，复用正式组件，不生成或修改消息。 */
@Composable
fun MockMmsContentScreen(onBack: () -> Unit, repository: MmsContentRepository = koinInject()) {
    var input by rememberSaveable { mutableStateOf("") }
    var messageId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedPartId by rememberSaveable { mutableStateOf<Long?>(null) }
    val model by produceState<MmsContentModel?>(null, messageId) {
        value = null
        messageId?.let { id -> repository.observe(SourceMessageKey(MessageTransport.MMS, id)).collect { value = it } }
    }
    val opened = model?.parts?.firstOrNull { it.key.partId == openedPartId }
    val closePart = { openedPartId = null }
    val navigateBack = if (opened == null) onBack else closePart
    BackHandler(onBack = navigateBack)
    if (opened != null) {
        when (opened.kind) {
            MmsContentKind.IMAGE -> return MmsImageViewer(opened, onBack = closePart)
            MmsContentKind.AUDIO, MmsContentKind.VIDEO -> return MmsMediaViewer(opened, onBack = closePart)
            MmsContentKind.HTML -> return MmsHtmlViewer(opened, model?.parts.orEmpty(), onBack = closePart)
            else -> Unit
        }
    }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(stringResource(if (opened == null) R.string.conv_mock_mms_preview_title else R.string.conv_mms_part_title))
            },
            navigationIcon = {
                IconButton(onClick = navigateBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.conv_cd_back))
                }
            },
        )
    }) { padding ->
        if (opened != null) {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(12.dp)) {
                MmsFileCard(opened)
                opened.text?.let { Text(it) }
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    input,
                    onValueChange = { input = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.conv_mock_mms_id_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Button(
                    onClick = { openedPartId = null; messageId = input.toLongOrNull() },
                    enabled = input.toLongOrNull() != null,
                ) { Text(stringResource(R.string.conv_action_load)) }
            }
            Text(
                model?.subject ?: stringResource(
                    if (messageId == null) R.string.conv_mock_mms_enter_id
                    else R.string.conv_mock_mms_not_found_or_loading
                )
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(model?.parts.orEmpty(), key = { it.key.partId }) { part ->
                    when (part.kind) {
                        MmsContentKind.IMAGE -> MmsImageContent(part, onOpen = { openedPartId = part.key.partId })
                        MmsContentKind.AUDIO, MmsContentKind.VIDEO -> MmsMediaCard(part, onOpenPart = { openedPartId = it.partId })
                        MmsContentKind.HTML -> MmsHtmlCard(part, onOpenPart = { openedPartId = it.partId })
                        MmsContentKind.CONTACT -> MmsContactCard(part, parts = model?.parts.orEmpty())
                        MmsContentKind.CALENDAR -> MmsCalendarCard(part)
                        else -> MmsFileCard(part, onOpenPart = { openedPartId = it.partId })
                    }
                }
            }
        }
    }
}
