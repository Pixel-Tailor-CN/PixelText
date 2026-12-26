package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.mms.*
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.viewmodel.MmsContentViewModel
import vip.mystery0.pixel.text.ui.message.mms.*

/** 路由只保存身份；返回、进程恢复和附件变化都从仓库重新订阅。 */
@Composable
fun MmsPartScreen(key: MmsPartKey, onBack: () -> Unit) {
    val viewModel = koinViewModel<MmsContentViewModel>()
    val model by viewModel.content.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    LaunchedEffect(key.message) { viewModel.load(key.message) }
    val part = model?.parts?.firstOrNull { it.key == key }
    // 媒体刷新准备态继续持有同一查看会话，避免销毁播放器时抹掉换源停止原因。
    if (part != null && (part.issue != "preparing" ||
            part.kind in setOf(MmsContentKind.AUDIO, MmsContentKind.VIDEO))) when (part.kind) {
        MmsContentKind.IMAGE -> { MmsImageViewer(part, onBack); return }
        MmsContentKind.AUDIO, MmsContentKind.VIDEO -> { MmsMediaViewer(part, onBack); return }
        MmsContentKind.HTML -> { MmsHtmlViewer(part, model!!.parts, onBack); return }
        else -> Unit
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.conv_mms_part_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.conv_cd_back))
                }
            },
        )
    }) { padding ->
        if (part == null || part.issue == "preparing") {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (loaded && part == null && model?.preparing != true) {
                    AppEmptyState(stringResource(R.string.conv_mms_part_not_found))
                } else {
                    LoadingIndicator()
                }
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (part.kind) {
                MmsContentKind.CONTACT -> MmsContactCard(part, parts = model!!.parts)
                MmsContentKind.CALENDAR -> MmsCalendarCard(part)
                else -> {
                    MmsFileCard(part)
                    part.text?.let { text -> SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) } }
                }
            }
        }
    }
}
