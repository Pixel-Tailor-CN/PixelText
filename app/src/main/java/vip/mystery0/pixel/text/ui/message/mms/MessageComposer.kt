package vip.mystery0.pixel.text.ui.message.mms

import androidx.compose.animation.animateContentSize
import androidx.core.content.edit
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import android.media.MediaPlayer
import android.media.ThumbnailUtils
import android.net.Uri
import android.telephony.SubscriptionManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.mms.outgoing.MmsRecipient
import vip.mystery0.pixel.text.mms.outgoing.MmsPayloadStore
import vip.mystery0.pixel.text.mms.outgoing.MmsAttachment
import vip.mystery0.pixel.text.viewmodel.MmsComposerViewModel
import java.util.Locale

/** 会话和系统分享共用同一份持久草稿，不再在弹窗间复制正文。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageComposer(
    recipient: String,
    modifier: Modifier = Modifier,
    initialBody: String = "",
    initialSubject: String = "",
    initialUris: List<Uri> = emptyList(),
    inputError: String? = null,
    retryOfRequestId: String? = null,
    existingDraftId: String? = null,
    isExternalInput: Boolean = false,
    preferredSubId: Int? = null,
    showRecipient: Boolean = false,
    sessionKey: String = recipient,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    cornerRadiusDp: Dp = 28.dp,
    borderEnabled: Boolean = false,
    sendButtonColor: Color? = null,
    hasVisualBackdrop: Boolean = false,
    metaBackdropOpacity: Float = 0.78f,
    placeholder: String? = null,
    resetOnSubmission: Boolean = true,
    onSubmitted: () -> Unit = {},
    viewModel: MmsComposerViewModel = koinViewModel(key = "message-composer-$sessionKey"),
) {
    val resolvedPlaceholder = placeholder ?: stringResource(R.string.msg_composer_placeholder_sms)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val owner = LocalLifecycleOwner.current
    val consent = remember(context) { context.getSharedPreferences("mms_send_consent", Context.MODE_PRIVATE) }
    var menu by remember { mutableStateOf(false) }
    var simSheet by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var simPermissionRequested by rememberSaveable { mutableStateOf(false) }
    val simPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshSims()
    }
    fun authorizeSim() {
        var ownerContext: Context = context
        while (ownerContext is ContextWrapper && ownerContext !is Activity) ownerContext = ownerContext.baseContext
        val activity = ownerContext as? Activity
        val permanentlyDenied = simPermissionRequested && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_PHONE_STATE)
        if (permanentlyDenied) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
        } else {
            simPermissionRequested = true
            simPermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
        }
    }
    val latestSubmitted by rememberUpdatedState(onSubmitted)
    val capture = rememberComposerCapture(
        onCaptured = { uri, cleanup -> viewModel.importAttachments(listOf(uri), cleanup) },
        onError = { localError = it },
    )
    val contactPicker = rememberComposerContactPicker(
        onAttachment = { uri, cleanup ->
            if (viewModel.state.value.busy || viewModel.state.value.draft == null) {
                cleanup()
                localError = resources.getString(R.string.msg_composer_draft_busy_contact)
            } else viewModel.importAttachments(listOf(uri), cleanup)
        },
        onError = { localError = it },
    )
    val media = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> viewModel.importAttachments(uris) }
    LaunchedEffect(viewModel) {
        viewModel.open(recipient, initialBody, initialSubject, initialUris, inputError, retryOfRequestId,
            existingDraftId, isExternalInput, preferredSubId)
    }
    LaunchedEffect(viewModel, preferredSubId) {
        viewModel.updatePreferredSubscription(preferredSubId)
    }
    LaunchedEffect(state.accepted) {
        if (state.accepted) {
            if (resetOnSubmission) viewModel.startNextMessage()
            latestSubmitted()
        }
    }
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshSims() }
        owner.lifecycle.addObserver(observer)
        val manager = context.getSystemService(SubscriptionManager::class.java)
        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() = viewModel.refreshSims()
        }
        runCatching { manager?.addOnSubscriptionsChangedListener(context.mainExecutor, listener) }
        onDispose {
            owner.lifecycle.removeObserver(observer)
            runCatching { manager?.removeOnSubscriptionsChangedListener(listener) }
        }
    }
    val draft = state.draft
    val isMms = draft?.let { it.attachments.isNotEmpty() || it.subject.isNotBlank() } == true
    val enabled = draft != null && !state.busy && !state.accepted && !capture.recording && !contactPicker.busy
    val canSend = enabled && !state.unsaved && !state.importBlocked &&
        MmsRecipient.normalize(draft.recipientAddress) != null && draft.subscriptionId in state.sims.map { it.subscriptionId } &&
        (draft.body.isNotBlank() || draft.attachments.isNotEmpty())
    fun submit() {
        localError = null
        if ((isMms && !consent.getBoolean("acknowledged", false)) || state.possibleDuplicateOf != null) {
            confirm = true
        } else viewModel.submit()
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showRecipient) {
            OutlinedTextField(
                value = draft?.recipientAddress ?: recipient,
                onValueChange = { viewModel.edit { draft -> draft.copy(recipientAddress = it) } },
                enabled = enabled,
                label = { Text(stringResource(R.string.msg_composer_recipient_label)) },
                placeholder = { Text(stringResource(R.string.msg_composer_recipient_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Surface(
            shape = RoundedCornerShape(cornerRadiusDp),
            color = containerColor,
            border = if (borderEnabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Column(Modifier.fillMaxWidth().padding(6.dp)) {
                Box(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
                    if (draft != null && draft.attachments.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(draft.attachments, key = { it.id }) { attachment ->
                                ComposerAttachment(attachment, enabled) { viewModel.removeAttachment(attachment.id) }
                            }
                        }
                    }
                }
                // 历史草稿和外部分享可能带主题，必须显示，不能切换界面时无声丢失。
                if (draft?.subject?.isNotBlank() == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            value = draft.subject,
                            onValueChange = { viewModel.edit { draft -> draft.copy(subject = it) } },
                            enabled = enabled,
                            label = { Text(stringResource(R.string.msg_composer_mms_subject_label)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        IconButton(onClick = { viewModel.edit { it.copy(subject = "") } }, enabled = enabled) {
                            Icon(Icons.Default.Close, stringResource(R.string.msg_composer_remove_subject_cd))
                        }
                    }
                }
                if (capture.recording) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = capture::cancelRecording) {
                            Icon(Icons.Default.DeleteOutline, stringResource(R.string.msg_composer_cancel_recording_cd))
                        }
                        Icon(Icons.Default.Mic, null, tint = MaterialTheme.colorScheme.error)
                        val timer = "${capture.seconds / 60}:${(capture.seconds % 60).toString().padStart(2, '0')}"
                        Text(
                            stringResource(R.string.msg_composer_recording_timer, timer),
                            Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        FilledIconButton(onClick = capture::stopRecording) {
                            Icon(Icons.Default.Stop, stringResource(R.string.msg_composer_stop_recording_cd))
                        }
                    }
                } else {
                    val bodyText = draft?.body ?: initialBody
                    var measuredMultiline by remember { mutableStateOf(false) }
                    val isMultiline = bodyText.isNotEmpty() && (bodyText.contains('\n') || measuredMultiline)
                    val inputTextStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None,
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = if (isMultiline) Alignment.Bottom else Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { menu = true },
                            enabled = enabled,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Default.Add, stringResource(R.string.msg_composer_add_attachment_cd))
                        }
                        BasicTextField(
                            value = bodyText,
                            onValueChange = { viewModel.edit { draft -> draft.copy(body = it) } },
                            enabled = enabled,
                            maxLines = 6,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            textStyle = inputTextStyle,
                            onTextLayout = { measuredMultiline = it.lineCount > 1 },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            decorationBox = { field ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (bodyText.isEmpty()) {
                                        Text(
                                            text = if (isMms) stringResource(R.string.msg_composer_placeholder_mms) else resolvedPlaceholder,
                                            style = inputTextStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    field()
                                }
                            },
                        )
                        val sendButtonColors = if (sendButtonColor != null) {
                            IconButtonDefaults.filledIconButtonColors(
                                containerColor = sendButtonColor,
                                contentColor = if (vip.mystery0.pixel.text.ui.theme.contrastRatio(Color.White, sendButtonColor) >= 3.0f) {
                                    Color.White
                                } else {
                                    Color.Black
                                },
                            )
                        } else {
                            IconButtonDefaults.filledIconButtonColors()
                        }
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            FilledIconButton(
                                onClick = ::submit,
                                enabled = canSend,
                                colors = sendButtonColors,
                                modifier = Modifier.size(40.dp),
                            ) {
                                if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    stringResource(if (isMms) R.string.msg_composer_send_mms_cd else R.string.msg_composer_send_sms_cd),
                                    Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        // 只有一张卡时不需要选择，直接显示当前 SIM，避免多点一次。
        val currentSim = state.sims.firstOrNull { it.subscriptionId == draft?.subscriptionId }
        val canChooseSim = state.simPermissionGranted &&
            (state.sims.size > 1 || (currentSim == null && state.sims.isNotEmpty()))
        val metaLabelStyle = MaterialTheme.typography.labelSmall.copy(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
        val badgeColor = if (hasVisualBackdrop) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = metaBackdropOpacity.coerceIn(0.50f, 1f))
        } else {
            Color.Transparent
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeColor,
            ) {
                Text(
                    text = stringResource(if (isMms) R.string.msg_composer_type_mms else R.string.msg_composer_type_sms),
                    style = metaLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = if (hasVisualBackdrop) 8.dp else 2.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            when {
                !state.simPermissionGranted -> Surface(
                    onClick = ::authorizeSim,
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Default.SimCard,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.msg_composer_authorize_sim),
                            style = metaLabelStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                state.sims.isEmpty() -> Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor,
                ) {
                    Text(
                        text = stringResource(R.string.msg_composer_no_sim),
                        style = metaLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                else -> Surface(
                    onClick = { if (enabled && canChooseSim) simSheet = true },
                    enabled = enabled && canChooseSim,
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .padding(start = 8.dp, end = if (canChooseSim) 4.dp else 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val contentTint = if (enabled && canChooseSim) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Icon(
                            Icons.Default.SimCard,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = contentTint,
                        )
                        Text(
                            text = currentSim?.displayName ?: stringResource(R.string.msg_composer_select_sim),
                            style = metaLabelStyle,
                            color = contentTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (canChooseSim) {
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = contentTint,
                            )
                        }
                    }
                }
            }
        }
        if ((state.busy || contactPicker.busy) && !state.accepted) {
            Text(
                stringResource(R.string.msg_composer_processing),
                Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val error = localError ?: state.error
        if (error != null) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ErrorOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Text(error, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        if (state.importBlocked && !state.busy) {
            TextButton(onClick = viewModel::acknowledgeImportRemoval) {
                Text(stringResource(R.string.msg_composer_remove_failed_imports))
            }
        }
    }
    if (menu) {
        ModalBottomSheet(onDismissRequest = { menu = false }) {
            Text(stringResource(R.string.msg_composer_add_to_message), Modifier.padding(start = 24.dp, bottom = 16.dp), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                AttachmentAction(stringResource(R.string.msg_composer_attach_media), Icons.Default.PhotoLibrary) { menu = false; media.launch(arrayOf("image/*", "video/*")) }
                AttachmentAction(stringResource(R.string.msg_composer_attach_camera), Icons.Default.PhotoCamera) { menu = false; localError = null; capture.photo() }
                AttachmentAction(stringResource(R.string.msg_composer_attach_file), Icons.Default.AttachFile) { menu = false; media.launch(arrayOf("*/*")) }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                AttachmentAction(stringResource(R.string.msg_composer_attach_audio), Icons.Default.AudioFile) { menu = false; media.launch(arrayOf("audio/*")) }
                AttachmentAction(stringResource(R.string.msg_composer_attach_record), Icons.Default.Mic) { menu = false; localError = null; capture.record() }
                AttachmentAction(stringResource(R.string.msg_composer_attach_contact), Icons.Default.Person) { menu = false; localError = null; contactPicker.launch() }
            }
        }
    }
    if (simSheet) {
        val currentId = draft?.subscriptionId
        ModalBottomSheet(onDismissRequest = { simSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text(
                    stringResource(R.string.msg_composer_select_sim_title),
                    Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.msg_composer_select_sim_desc),
                    Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.sims.forEach { card ->
                    val selected = card.subscriptionId == currentId
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    simSheet = false
                                    viewModel.selectSim(card.subscriptionId)
                                },
                            )
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                            )
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Icon(
                            Icons.Default.SimCard,
                            null,
                            Modifier.size(20.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(card.displayName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(R.string.msg_sim_slot, card.slotIndex + 1),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Text(stringResource(R.string.msg_composer_sim_in_use), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(if (state.possibleDuplicateOf != null) Icons.Default.WarningAmber else Icons.Default.Info, null) },
            title = {
                Text(
                    stringResource(
                        if (state.possibleDuplicateOf != null) R.string.msg_composer_duplicate_title
                        else R.string.msg_composer_send_mms_title,
                    )
                )
            },
            text = {
                Text(
                    if (state.possibleDuplicateOf != null) {
                        stringResource(R.string.msg_composer_duplicate_desc)
                    } else {
                        val simName = state.sims.firstOrNull { it.subscriptionId == draft?.subscriptionId }?.displayName
                            ?: stringResource(R.string.msg_composer_selected_sim_fallback)
                        stringResource(
                            R.string.msg_composer_send_mms_desc,
                            draft?.recipientAddress.orEmpty(),
                            simName,
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    // 同一 UI 事件内提交，避免等待偏好写盘时又编辑了已确认的收件人或内容。
                    // 若异步保存失败，下次再次提示费用，不放宽发送权限。
                    if (isMms) consent.edit { putBoolean("acknowledged", true) }
                    viewModel.submit()
                }) {
                    Text(
                        stringResource(
                            if (state.possibleDuplicateOf != null) R.string.msg_composer_send_anyway
                            else R.string.msg_composer_confirm_send,
                        )
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.msg_action_cancel)) } },
        )
    }
}

@Composable
private fun AttachmentAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(56.dp)) { Icon(icon, label) }
        Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ComposerAttachment(attachment: MmsAttachment, enabled: Boolean, onRemove: () -> Unit) {
    val store = koinInject<MmsPayloadStore>()
    val file = remember(attachment.originalPath) { runCatching { store.file(attachment.originalPath) }.getOrNull() }
    val visual = attachment.originalMime.startsWith("image/") || attachment.originalMime.startsWith("video/")
    val audio = attachment.originalMime.startsWith("audio/")
    var playing by remember(attachment.id) { mutableStateOf(false) }
    var player by remember(attachment.id) { mutableStateOf<MediaPlayer?>(null) }
    var playbackError by remember(attachment.id) { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    fun stop() { runCatching { player?.release() }; player = null; playing = false }
    DisposableEffect(attachment.id, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) stop() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); stop() }
    }
    LaunchedEffect(enabled) { if (!enabled) stop() }
    val thumbnail by produceState<ImageBitmap?>(null, file, attachment.originalMime) {
        if (file != null && attachment.originalMime.startsWith("video/")) value = withContext(Dispatchers.IO) {
            runCatching { ThumbnailUtils.createVideoThumbnail(file, Size(256, 256), null).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.width(if (visual) 112.dp else 216.dp).height(112.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (visual) {
            if (attachment.originalMime.startsWith("image/")) {
                AsyncImage(file, stringResource(R.string.msg_composer_image_attachment_cd), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                thumbnail?.let { Image(it, stringResource(R.string.msg_composer_video_attachment_cd), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Icon(Icons.Default.PlayCircle, stringResource(R.string.msg_composer_video_attachment_cd), Modifier.align(Alignment.Center).size(36.dp), tint = if (thumbnail != null) Color.White else MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.msg_composer_video_size, attachmentSize(attachment.originalSize)),
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = .9f)).padding(6.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        } else {
            Row(Modifier.align(Alignment.Center).padding(start = 12.dp, end = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                if (audio) IconButton(onClick = {
                    if (player != null) stop() else {
                        playbackError = false
                        runCatching {
                            val next = MediaPlayer()
                            player = next
                            next.setDataSource(file?.absolutePath ?: error("missing audio"))
                            next.setOnCompletionListener { stop() }
                            next.setOnErrorListener { _, _, _ -> playbackError = true; stop(); true }
                            next.setOnPreparedListener { if (player === it) { it.start(); playing = true } }
                            playing = true
                            next.prepareAsync()
                        }.onFailure { playbackError = true; stop() }
                    }
                }, enabled = enabled && file != null) {
                    Icon(
                        if (playing) Icons.Default.StopCircle else Icons.Default.PlayCircle,
                        stringResource(if (playing) R.string.msg_composer_stop_preview_cd else R.string.msg_composer_play_preview_cd),
                    )
                }
                else Icon(if (attachment.originalMime in setOf("text/vcard", "text/x-vcard", "application/vcard", "application/x-vcard")) Icons.Default.ContactPage else Icons.AutoMirrored.Filled.InsertDriveFile,
                    null, Modifier.size(32.dp))
                Column(Modifier.padding(start = 6.dp)) {
                    Text(attachment.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (playbackError) stringResource(R.string.msg_composer_cannot_preview) else attachmentSize(attachment.originalSize),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FilledIconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp), shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .9f))) {
            Icon(Icons.Default.Close, stringResource(R.string.msg_composer_remove_attachment_cd, attachment.displayName), Modifier.size(16.dp))
        }
        attachment.error?.let { Text(it, Modifier.align(Alignment.BottomStart).background(MaterialTheme.colorScheme.errorContainer).padding(4.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.labelSmall, maxLines = 2) }
    }
}

private fun attachmentSize(bytes: Long): String = if (bytes >= 1024 * 1024) String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024)) else "${(bytes + 1023) / 1024} KB"
