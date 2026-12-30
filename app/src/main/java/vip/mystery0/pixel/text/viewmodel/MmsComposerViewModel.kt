package vip.mystery0.pixel.text.viewmodel

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.app.Application
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.repository.OutgoingMmsRepository
import vip.mystery0.pixel.text.mms.outgoing.*
import vip.mystery0.pixel.text.util.SimInfo
import vip.mystery0.pixel.text.util.SimInfoProvider

/** 页面只编辑持久草稿与接纳命令；平台发送生命周期由 Worker/Receiver 管理。 */
class MmsComposerViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
    private val repository: OutgoingMmsRepository,
    private val preparer: MmsAttachmentPreparer,
    private val coordinator: MmsSendCoordinator,
    private val smsSender: vip.mystery0.pixel.text.sms.SmsSendCoordinator,
) : AndroidViewModel(application) {
    data class State(val draft: MmsDraft? = null, val busy: Boolean = false, val error: String? = null,
        val prepared: MmsSendSnapshot? = null, val pduBytes: Int? = null, val accepted: Boolean = false,
        val sims: List<SimInfo> = emptyList(), val simPermissionGranted: Boolean = false,
        val possibleDuplicateOf: String? = null, val importBlocked: Boolean = false, val unsaved: Boolean = false, val discarded: Boolean = false)
    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()
    private val edits = Mutex()
    private var work: Job? = null
    private var opened = false
    private var editGeneration = 0L
    private var preferredSubId: Int? = null
    private var manualSimSelected = false
    private var explicitDraft = false
    private var refreshJob: Job? = null

    private fun MmsDraft.isBlankDraft(): Boolean =
        body.isBlank() && subject.isBlank() && attachments.isEmpty() &&
            originRequestId == null && possibleDuplicateOf == null

    private fun resolveSubscription(sims: List<SimInfo>): Int {
        preferredSubId?.let { preferred ->
            if (sims.any { it.subscriptionId == preferred }) return preferred
        }
        val default = SimInfoProvider.getDefaultSmsSubscriptionId()
        return sims.firstOrNull { it.subscriptionId == default }?.subscriptionId
            ?: sims.singleOrNull()?.subscriptionId ?: -1
    }

    fun open(recipient: String, body: String = "", subject: String = "", uris: List<Uri> = emptyList(), inputError: String? = null, resendRequestId: String? = null, existingDraftId: String? = null, isExternalInput: Boolean = false, preferredSubId: Int? = null) {
        if (opened) return
        opened = true
        this.preferredSubId = preferredSubId
        explicitDraft = resendRequestId != null || existingDraftId != null
        work = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(busy = true)
            try {
                val restored = savedState.get<String>("mmsDraftId") ?: existingDraftId
                var draft = when {
                    restored != null -> repository.openDraft(recipient, restored)
                    resendRequestId != null -> repository.copyToDraft(resendRequestId)
                    isExternalInput -> repository.createDraft(recipient)
                    else -> repository.openDraft(recipient)
                }
                savedState["mmsDraftId"] = draft.id
                manualSimSelected = savedState.get<String>("manualSimDraftId") == draft.id
                val sims = SimInfoProvider.getActiveSimList(getApplication())
                mutableState.value = mutableState.value.copy(sims = sims, simPermissionGranted = hasSimPermission())
                if (draft.revision == 0L && draft.subscriptionId < 0 && draft.isBlankDraft() && !explicitDraft) {
                    val subId = resolveSubscription(sims)
                    val app = getApplication<Application>()
                    val attachmentErrors = setOf(
                        app.getString(R.string.sys_mms_ext_invalid_input),
                        app.getString(R.string.sys_mms_ext_missing_attachment),
                        app.getString(R.string.sys_mms_ext_too_many_attachments),
                    )
                    draft = repository.saveDraft(draft.copy(body = body, subject = subject, subscriptionId = subId, importError = inputError?.takeIf { it in attachmentErrors }), 0L) ?: draft
                }
                mutableState.value = mutableState.value.copy(draft = draft, busy = false, error = inputError,
                    possibleDuplicateOf = draft.possibleDuplicateOf,
                    importBlocked = draft.importError != null)
                // 打开和首次保存都可能挂起，以最新偏好和卡列表校正已落库的空草稿。
                applySubscriptionDefault()
                // 重建页面不重复导入分享，也不重建发送命令。
                if (restored == null && uris.isNotEmpty()) importAttachments(uris)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutableState.value = mutableState.value.copy(error = safeError(error), busy = false) }
        }
    }
    private fun hasSimPermission() = ContextCompat.checkSelfPermission(
        getApplication(), Manifest.permission.READ_PHONE_STATE,
    ) == PackageManager.PERMISSION_GRANTED

    fun updatePreferredSubscription(subId: Int?) {
        preferredSubId = subId
        applySubscriptionDefault()
    }

    fun selectSim(subId: Int) {
        val current = mutableState.value
        val draft = current.draft ?: return
        if (current.busy || current.accepted || current.sims.none { it.subscriptionId == subId }) return
        manualSimSelected = true
        savedState["manualSimDraftId"] = draft.id
        if (draft.subscriptionId != subId) edit { it.copy(subscriptionId = subId) }
    }

    private fun applySubscriptionDefault(refreshOnly: Boolean = false) {
        val current = mutableState.value
        val draft = current.draft ?: return
        if (current.busy || current.accepted || current.discarded) return
        val automatic = !explicitDraft && !manualSimSelected && draft.isBlankDraft()
        if (refreshOnly) {
            // 授权或卡列表变化时只补齐未选卡，或替换空草稿中已失效的自动选择。
            if (draft.subscriptionId >= 0 &&
                (!automatic || current.sims.any { it.subscriptionId == draft.subscriptionId })) return
        } else if (!automatic) return

        val target = resolveSubscription(current.sims)
        // 与输入法编辑共用串行保存和版本合并，避免异步保存覆盖后续输入。
        if (target != draft.subscriptionId) edit { it.copy(subscriptionId = target) }
    }

    fun refreshSims() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val sims = withContext(Dispatchers.IO) { SimInfoProvider.getActiveSimList(getApplication()) }
            val current = mutableState.value
            mutableState.value = current.copy(sims = sims, simPermissionGranted = hasSimPermission(),
                prepared = current.prepared?.takeIf { sims.any { it.subscriptionId == current.draft?.subscriptionId } })
            applySubscriptionDefault(refreshOnly = true)
        }
    }

    fun edit(transform: (MmsDraft) -> MmsDraft) {
        val state = mutableState.value
        if (state.busy) return
        val before = state.draft ?: return
        val edited = transform(before)
        val generation = ++editGeneration
        // IME 必须在同一帧收到新文字；串行落盘只更新revision，不能覆盖随后输入。
        mutableState.value = state.copy(draft = edited, prepared = null, pduBytes = null, error = null, importBlocked = edited.importError != null, unsaved = true)
        viewModelScope.launch {
            edits.withLock {
                if (generation != editGeneration) return@withLock
                val current = mutableState.value.draft ?: return@withLock
                try {
                    val updated = repository.saveDraft(current, current.revision)
                        ?: throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_draft_updated_elsewhere))
                    val latest = mutableState.value
                    if (latest.draft?.id == updated.id) {
                        mutableState.value = latest.copy(draft = latest.draft.copy(revision = updated.revision, updatedAt = updated.updatedAt), unsaved = generation != editGeneration)
                    }
                } catch (error: Exception) { mutableState.value = mutableState.value.copy(error = safeError(error)) }
            }
        }
    }
    fun importAttachments(uris: List<Uri>, onComplete: () -> Unit = {}) {
        if (uris.isEmpty() || mutableState.value.busy) { onComplete(); return }
        work = viewModelScope.launch {
            try {
            edits.withLock {
                var draft = mutableState.value.draft ?: return@withLock
                if (uris.size + draft.attachments.size > 10) {
                    val error = getApplication<Application>().getString(R.string.sys_mms_vm_max_attachments)
                    val blocked = repository.saveDraft(draft.copy(importError = error), draft.revision) ?: draft
                    mutableState.value = mutableState.value.copy(draft = blocked, error = error, importBlocked = true)
                    return@withLock
                }
                draft = repository.saveDraft(draft.copy(importError = getApplication<Application>().getString(R.string.sys_mms_vm_import_incomplete)), draft.revision)
                    ?: return@withLock
                mutableState.value = mutableState.value.copy(draft = draft, busy = true, prepared = null, pduBytes = null, error = null, importBlocked = true)
                val imported = mutableListOf<MmsAttachment>()
                var saved = false
                try {
                    uris.forEach { uri ->
                        val item = withContext(Dispatchers.IO) { preparer.importAttachment(uri) }
                        imported += item
                        if (draft.attachments.sumOf { it.originalSize } + imported.sumOf { it.originalSize } > 64L * 1024 * 1024) throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_total_size_exceeded))
                    }
                    val next = repository.saveDraft(draft.copy(attachments = draft.attachments + imported, importError = null), draft.revision)
                        ?: throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_draft_updated_reselect))
                    saved = true
                    mutableState.value = mutableState.value.copy(draft = next, importBlocked = false)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { mutableState.value = mutableState.value.copy(error = safeError(error), importBlocked = true) }
                finally {
                    if (!saved) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                        imported.forEach { repository.enqueueCleanup(it.originalPath) }; coordinator.scheduleRecovery()
                    }
                    mutableState.value = mutableState.value.copy(busy = false)
                }
            }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                mutableState.value = mutableState.value.copy(busy = false, importBlocked = true,
                    error = getApplication<Application>().getString(R.string.sys_mms_vm_attachments_not_saved))
            }
        }
        work?.invokeOnCompletion { onComplete() }
    }
    fun removeAttachment(id: String) {
        val old = mutableState.value.draft?.attachments?.firstOrNull { it.id == id } ?: return
        edit { it.copy(attachments = it.attachments.filterNot { item -> item.id == id }) }
        viewModelScope.launch { repository.enqueueCleanup(old.originalPath); old.preparedPath?.let { repository.enqueueCleanup(it) }; coordinator.scheduleRecovery() }
    }
    fun prepare(sendWhenReady: Boolean = false) {
        if (mutableState.value.busy || mutableState.value.importBlocked || mutableState.value.unsaved) return
        work = viewModelScope.launch {
            edits.withLock {
                val draft = mutableState.value.draft ?: return@withLock
                mutableState.value = mutableState.value.copy(busy = true, error = null, prepared = null)
                var preparedResult: MmsSendSnapshot? = null
                var savedResult = false
                try {
                    val snapshot = coordinator.prepare(draft)
                    preparedResult = snapshot
                    val latest = repository.getDraft(draft.id)
                    if (latest?.revision != draft.revision) throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_draft_updated_reprepare))
                    val saved = repository.saveDraft(draft.copy(attachments = snapshot.attachments), draft.revision)
                        ?: throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_draft_updated_reprepare))
                    draft.attachments.mapNotNull { it.preparedPath }.filterNot { path -> snapshot.attachments.any { it.preparedPath == path } }
                        .forEach { repository.enqueueCleanup(it) }
                    mutableState.value = mutableState.value.copy(draft = saved, prepared = snapshot, pduBytes = coordinator.preparedSize(snapshot))
                    savedResult = true
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { mutableState.value = mutableState.value.copy(error = safeError(error)) }
                finally {
                    if (!savedResult) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                        preparedResult?.attachments?.mapNotNull { it.preparedPath }?.forEach { repository.enqueueCleanup(it) }
                        coordinator.scheduleRecovery()
                    }
                    mutableState.value = mutableState.value.copy(busy = false)
                }
            }
            if (sendWhenReady && mutableState.value.prepared != null) send()
        }
    }

    /** 用户只点击一次发送；附件准备仍经过原有版本和接纳栅栏。 */
    fun submit() {
        val current = mutableState.value
        if (current.busy || current.unsaved || current.importBlocked || current.accepted) return
        val draft = current.draft ?: return
        if (draft.attachments.isNotEmpty() || draft.subject.isNotBlank()) {
            prepare(sendWhenReady = true)
            return
        }
        if (draft.body.isBlank()) return
        work = viewModelScope.launch {
            edits.withLock {
                val latest = mutableState.value.draft ?: return@withLock
                if (latest.attachments.isNotEmpty() || latest.subject.isNotBlank() || mutableState.value.accepted) return@withLock
                mutableState.value = mutableState.value.copy(busy = true, error = null)
                try {
                    val recipient = MmsRecipient.normalize(latest.recipientAddress) ?: throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_confirm_valid_phone))
                    val sims = withContext(Dispatchers.IO) { SimInfoProvider.getActiveSimList(getApplication()) }
                    if (sims.none { it.subscriptionId == latest.subscriptionId }) throw MmsSendException(getApplication<Application>().getString(R.string.sys_mms_vm_sim_invalidated))
                    withContext(kotlinx.coroutines.NonCancellable) {
                        smsSender.send(recipient, latest.body.trim(), latest.subscriptionId, draftKey = "${latest.id}:${latest.revision}")
                        // 接纳和草稿清理跨库，通过同版本发送键保证恢复时不重复发信。
                        runCatching { repository.discardDraft(latest.id, latest.revision) }
                        clearSavedDraftIds()
                        mutableState.value = mutableState.value.copy(accepted = true)
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { mutableState.value = mutableState.value.copy(error = (error as? MmsSendException)?.userMessage ?: getApplication<Application>().getString(R.string.sys_mms_vm_sms_submit_failed)) }
                finally { mutableState.value = mutableState.value.copy(busy = false) }
            }
        }
    }

    private fun clearSavedDraftIds() {
        savedState.remove<String>("mmsDraftId")
        savedState.remove<String>("manualSimDraftId")
    }

    fun startNextMessage() {
        val previous = mutableState.value.draft ?: return
        if (!mutableState.value.accepted) return
        opened = false
        mutableState.value = State(sims = mutableState.value.sims, busy = true)
        open(previous.recipientAddress, isExternalInput = true, preferredSubId = previous.subscriptionId)
    }

    fun send() {
        if (mutableState.value.busy) return
        work = viewModelScope.launch {
            edits.withLock {
                val state = mutableState.value; val draft = state.draft ?: return@withLock
                if (state.accepted || state.unsaved || state.importBlocked) return@withLock
                val snapshot = state.prepared ?: return@withLock
                mutableState.value = state.copy(busy = true, error = null)
                try {
                    coordinator.accept(draft.id, draft.revision, snapshot, state.possibleDuplicateOf)
                    clearSavedDraftIds()
                    mutableState.value = mutableState.value.copy(accepted = true)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { mutableState.value = mutableState.value.copy(error = safeError(error), prepared = null) }
                finally { mutableState.value = mutableState.value.copy(busy = false) }
            }
        }
    }
    fun discard() {
        if (mutableState.value.busy) return
        viewModelScope.launch { edits.withLock {
            val draft = mutableState.value.draft ?: return@withLock
            if (repository.discardDraft(draft.id, draft.revision)) {
                clearSavedDraftIds()
                coordinator.scheduleRecovery()
                mutableState.value = mutableState.value.copy(discarded = true)
            }
        } }
    }
    fun close(onClosed: () -> Unit) {
        work?.cancel()
        viewModelScope.launch {
            edits.withLock { }
            if (mutableState.value.unsaved) mutableState.value = mutableState.value.copy(error = getApplication<Application>().getString(R.string.sys_mms_vm_unsaved_close_warning))
            else onClosed()
        }
    }
    fun acknowledgeImportRemoval() { edit { it.copy(importError = null) } }
    private fun safeError(error: Exception) = (error as? MmsSendException)?.userMessage ?: getApplication<Application>().getString(R.string.sys_mms_vm_prepare_failed)
}
