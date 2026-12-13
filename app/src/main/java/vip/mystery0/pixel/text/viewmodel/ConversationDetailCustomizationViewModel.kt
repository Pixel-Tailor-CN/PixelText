package vip.mystery0.pixel.text.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditSession
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditTarget
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationRepository
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.appearance
import vip.mystery0.pixel.text.domain.theme.backgroundMode
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.domain.theme.withAppearance
import vip.mystery0.pixel.text.ui.theme.HighTextContrastMonitor

data class ConversationDetailCustomizationUiState(
    val persistedTheme: ThemeConfiguration = ThemeConfiguration(),
    val draftTheme: ThemeConfiguration = ThemeConfiguration(),
    val previewMode: ThemeMode = ThemeMode.LIGHT,
    val highTextContrastEnabled: Boolean = false,
    val isSaving: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    /** 真实库加载并绑定编辑目标后才允许修改和保存。 */
    val isReady: Boolean = false,
    /** 绑定的安装项已被删除；保留草稿，但不得再写回。 */
    val isTargetMissing: Boolean = false,
)

sealed interface ThemeCustomizationEvent {
    data class Message(val text: String) : ThemeCustomizationEvent
    data object Saved : ThemeCustomizationEvent
    data object SavedAndExit : ThemeCustomizationEvent
}

class ConversationDetailCustomizationViewModel(
    private val themeRepository: ThemeConfigurationRepository,
    private val themeAssetRepository: ThemeAssetRepository,
    private val highTextContrastMonitor: HighTextContrastMonitor,
) : ViewModel() {
    private val imageDrafts = mutableMapOf<ThemeMode, ThemeImageDraft>()
    private val selectionJobs = mutableMapOf<ThemeMode, Job>()
    private var targetJob: Job? = null
    private val sessionMutex = Mutex()

    /** 清除后到达的会话交接必须自行释放新快照，不能把资源保护写回已释放的字段。 */
    @Volatile
    private var sessionReleased = false

    private val initialConfiguration = themeRepository.configuration.value
    // 绑定编辑目标与真实基线；Loading 占位值不能成为起点。
    private var editTarget: ThemeConfigurationEditTarget? = null
    private var editSession: ThemeConfigurationEditSession? = null
    private var baseConfiguration: ThemeConfiguration = initialConfiguration
    private val _uiState = MutableStateFlow(
        ConversationDetailCustomizationUiState(
            persistedTheme = initialConfiguration,
            draftTheme = initialConfiguration,
            highTextContrastEnabled = highTextContrastMonitor.enabled.value,
            hasUnsavedChanges = false,
            isReady = false,
        ),
    )
    val uiState: StateFlow<ConversationDetailCustomizationUiState> = _uiState.asStateFlow()

    private val _events = Channel<ThemeCustomizationEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            themeAssetRepository.cleanStaleDrafts()
        }
        viewModelScope.launch {
            val loaded = themeRepository.ensureLoaded()
            val session = themeRepository.captureEditSession()
            if (loaded.isFailure || session.isFailure) {
                publish(highTextContrastEnabled = highTextContrastMonitor.enabled.value)
                return@launch
            }
            val sessionData = session.getOrThrow()
            editTarget = sessionData.target
            editSession = sessionData
            baseConfiguration = sessionData.configuration
            publish(
                persistedTheme = sessionData.configuration,
                draftTheme = sessionData.configuration,
                highTextContrastEnabled = highTextContrastMonitor.enabled.value,
                isReady = true,
            )
            observeTarget(sessionData.target.themeId)
        }
        viewModelScope.launch {
            highTextContrastMonitor.enabled.collect { enabled ->
                publish(highTextContrastEnabled = enabled)
            }
        }
    }

    private fun observeTarget(themeId: String) {
        targetJob?.cancel()
        targetJob = viewModelScope.launch {
            themeRepository.observeTheme(themeId).collect { configuration ->
                if (editTarget?.themeId != themeId) {
                    return@collect
                }
                if (configuration == null) {
                    publish(isTargetMissing = true)
                    return@collect
                }
                val wasClean =
                    _uiState.value.draftTheme == baseConfiguration && !_uiState.value.isSaving
                publish(persistedTheme = configuration, isTargetMissing = false)
                if (wasClean) {
                    refreshSessionFor(themeId)
                }
            }
        }
    }

    /** 先持有新目标资源，再释放旧会话；外部更新、保存和放弃共用同一交接。 */
    private suspend fun refreshSessionFor(themeId: String) {
        sessionMutex.withLock {
            if (sessionReleased) {
                return
            }
            val current = editSession ?: return
            val refreshed = themeRepository.refreshEditSession(current, themeId)
            if (refreshed.isFailure) {
                return
            }
            val next = refreshed.getOrThrow()
            if (sessionReleased) {
                themeRepository.releaseEditSession(next)
            } else {
                editSession = next
            }
        }
    }

    fun setPreviewMode(mode: ThemeMode) {
        if (_uiState.value.previewMode == mode) {
            return
        }
        publish(previewMode = mode)
    }

    fun setUseSameBackgroundImage(useSame: Boolean) {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        val module = current.draftTheme.conversationDetail
        if (module.useSameBackgroundImage == useSame) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = module.copy(
                    useSameBackgroundImage = useSame,
                    sharedBackgroundImageMode = if (useSame) {
                        current.previewMode
                    } else {
                        module.sharedBackgroundImageMode
                    },
                ),
            ),
        )
    }

    fun setGenerateColorsFromBackgroundImage(generate: Boolean) {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        val module = current.draftTheme.conversationDetail
        if (module.generateColorsFromBackgroundImage == generate) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = module.copy(
                    generateColorsFromBackgroundImage = generate,
                ),
            ),
        )
    }

    fun setReceivedTextColor(reference: ThemeColorReference?) {
        updateCurrentAppearance { it.copy(receivedTextColor = reference) }
    }

    fun setSentTextColor(reference: ThemeColorReference?) {
        updateCurrentAppearance { it.copy(sentTextColor = reference) }
    }

    fun setReceivedBubbleColor(reference: ThemeColorReference?) {
        updateCurrentAppearance { it.copy(receivedBubbleColor = reference) }
    }

    fun setSentBubbleColor(reference: ThemeColorReference?) {
        updateCurrentAppearance { it.copy(sentBubbleColor = reference) }
    }

    fun setInputBackgroundColor(reference: ThemeColorReference?) {
        updateCurrentAppearance { it.copy(inputBackgroundColor = reference) }
    }

    fun setShowSimInfo(show: Boolean) {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        if (current.draftTheme.conversationDetail.showSimInfo == show) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = current.draftTheme.conversationDetail.copy(
                    showSimInfo = show,
                ),
            ),
        )
    }

    fun setInputPlaceholder(value: String) {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        if (current.draftTheme.conversationDetail.inputPlaceholder == value) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = current.draftTheme.conversationDetail.copy(
                    inputPlaceholder = value,
                ),
            ),
        )
    }

    fun setTextScale(value: Float) {
        if (!canEdit()) {
            return
        }
        val scale = value
            .takeIf { it.isFinite() }
            ?.coerceIn(
                MIN_CONVERSATION_DETAIL_TEXT_SCALE,
                MAX_CONVERSATION_DETAIL_TEXT_SCALE,
            )
            ?: DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
        val current = _uiState.value
        if (current.draftTheme.conversationDetail.textScale == scale) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = current.draftTheme.conversationDetail.copy(
                    textScale = scale,
                ),
            ),
        )
    }

    fun removeBackground(mode: ThemeMode) {
        if (!canEdit()) {
            return
        }
        val currentModule = _uiState.value.draftTheme.conversationDetail
        if (currentModule.useSameBackgroundImage &&
            mode != currentModule.sharedBackgroundImageMode
        ) {
            return
        }
        cancelSelection(mode)
        imageDrafts.remove(mode)?.let { draft ->
            themeAssetRepository.discardDraft(draft)
        }
        val current = _uiState.value
        val module = current.draftTheme.conversationDetail
        val appearance = module.appearance(mode)
        if (appearance.backgroundImage == null) {
            // Still publish when a draft file was discarded so preview recomposes.
            publish(draftTheme = current.draftTheme)
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = module.withAppearance(
                    mode,
                    appearance.copy(backgroundImage = null),
                ),
            ),
        )
    }

    fun resetCurrentMode() {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        val mode = current.previewMode
        val module = current.draftTheme.conversationDetail
        val preserveBackground = module.useSameBackgroundImage &&
            mode != module.sharedBackgroundImageMode
        if (!preserveBackground) {
            cancelSelection(mode)
            imageDrafts.remove(mode)?.let { draft ->
                themeAssetRepository.discardDraft(draft)
            }
        }
        val resetAppearance = ConversationDetailAppearance(
            backgroundImage = if (preserveBackground) {
                module.appearance(mode).backgroundImage
            } else {
                null
            },
        )
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = module.withAppearance(mode, resetAppearance),
            ),
        )
    }

    fun resetAll() {
        if (!canEdit()) {
            return
        }
        cancelAllSelections()
        discardAllImageDrafts()
        publish(draftTheme = ThemeConfiguration())
    }

    fun selectBackground(sourceUri: String) {
        if (!canEdit()) {
            return
        }
        // Capture target mode before launch so previewMode switches cannot retarget the request.
        val current = _uiState.value
        val mode = current.previewMode
        val module = current.draftTheme.conversationDetail
        if (module.useSameBackgroundImage && mode != module.sharedBackgroundImageMode) {
            return
        }
        cancelSelection(mode)
        val job = viewModelScope.launch {
            try {
                val result = themeAssetRepository.createDraftBackground(mode, sourceUri)
                if (!isActive) {
                    result.getOrNull()?.let(themeAssetRepository::discardDraft)
                    return@launch
                }
                result
                    .onSuccess { newDraft ->
                        // Main-thread continuation: bail before mutating maps if superseded/saving.
                        if (!isActive || _uiState.value.isSaving) {
                            themeAssetRepository.discardDraft(newDraft)
                            return@onSuccess
                        }
                        imageDrafts.put(mode, newDraft)?.let { previous ->
                            themeAssetRepository.discardDraft(previous)
                        }
                        val current = _uiState.value
                        val module = current.draftTheme.conversationDetail
                        val appearance = module.appearance(mode).copy(
                            backgroundImage = draftImageReference(newDraft),
                        )
                        publish(
                            draftTheme = current.draftTheme.copy(
                                conversationDetail = module.withAppearance(mode, appearance),
                            ),
                        )
                    }
                    .onFailure { error ->
                        if (error is CancellationException || !isActive) {
                            return@onFailure
                        }
                        Log.w(
                            TAG,
                            "theme background draft failed mode=$mode error=${error.message}",
                        )
                        _events.trySend(
                            ThemeCustomizationEvent.Message(AppStrings.get(R.string.sys_theme_image_process_failed)),
                        )
                    }
            } finally {
                val currentJob = coroutineContext[Job]
                if (currentJob != null && selectionJobs[mode] == currentJob) {
                    selectionJobs.remove(mode)
                }
            }
        }
        selectionJobs[mode] = job
    }

    fun resolvePreviewBackground(mode: ThemeMode): File? {
        val module = _uiState.value.draftTheme.conversationDetail
        val backgroundMode = module.backgroundMode(mode)
        imageDrafts[backgroundMode]?.let { draft ->
            themeAssetRepository.resolve(draft)?.let { return it }
        }
        val reference = module.appearance(backgroundMode).backgroundImage ?: return null
        parseDraftId(reference)?.let { draftId ->
            return themeAssetRepository.resolve(
                ThemeImageDraft(draftId = draftId, mode = backgroundMode),
            )
        }
        return themeAssetRepository.resolve(reference)
    }

    /**
     * True when the draft references a background for [mode] but the image file cannot be resolved.
     * Used to prompt re-selection without snackbar spam.
     */
    fun isBackgroundMissing(mode: ThemeMode): Boolean {
        val module = _uiState.value.draftTheme.conversationDetail
        return module.appearance(module.backgroundMode(mode)).backgroundImage != null &&
            resolvePreviewBackground(mode) == null
    }

    fun save(exitAfterSave: Boolean = false) {
        val current = _uiState.value
        if (!canEdit()) {
            return
        }
        val target = editTarget ?: return
        // Drop in-flight picks so they cannot mutate draft after the save snapshot/event.
        cancelAllSelections()
        if (!current.hasUnsavedChanges) {
            if (exitAfterSave) {
                viewModelScope.launch {
                    _events.send(ThemeCustomizationEvent.SavedAndExit)
                }
            }
            return
        }
        // Claim save synchronously before launching to prevent duplicate concurrent saves.
        val draftSnapshot = current.draftTheme
        val baseSnapshot = baseConfiguration
        publish(isSaving = true)
        viewModelScope.launch {
            try {
                val result = themeRepository.saveForTarget(
                    target = target,
                    base = baseSnapshot,
                    prepare = { staging ->
                        commitDraftBackgrounds(draftSnapshot, staging)
                    },
                )
                when (result) {
                    is ThemeConfigurationSaveResult.Saved -> {
                        baseConfiguration = result.configuration
                        editTarget = result.target
                        refreshSessionFor(result.target.themeId)
                        val draftsToDiscard = imageDrafts.values.toList()
                        imageDrafts.clear()
                        draftsToDiscard.forEach(themeAssetRepository::discardDraft)
                        publish(
                            persistedTheme = result.configuration,
                            draftTheme = result.configuration,
                            isSaving = false,
                            isTargetMissing = false,
                        )
                        observeTarget(result.target.themeId)
                        _events.send(
                            if (exitAfterSave) {
                                ThemeCustomizationEvent.SavedAndExit
                            } else {
                                ThemeCustomizationEvent.Saved
                            },
                        )
                    }
                    is ThemeConfigurationSaveResult.Conflict -> {
                        publish(isSaving = false)
                        Log.w(
                            TAG,
                            "theme config save conflict fields=${result.conflictingFields.size}",
                        )
                        _events.send(
                            ThemeCustomizationEvent.Message(
                                AppStrings.get(R.string.sys_theme_save_failed),
                            ),
                        )
                    }
                    is ThemeConfigurationSaveResult.TargetMissing -> {
                        // 目标已删除：保留草稿，不复活、不改活动项。
                        publish(isSaving = false, isTargetMissing = true)
                        _events.send(
                            ThemeCustomizationEvent.Message(
                                AppStrings.get(R.string.sys_theme_save_failed),
                            ),
                        )
                    }
                    is ThemeConfigurationSaveResult.Failed -> {
                        publish(isSaving = false)
                        Log.w(
                            TAG,
                            "theme config save failed type=${result.error::class.java.simpleName}",
                        )
                        _events.send(
                            ThemeCustomizationEvent.Message(
                                AppStrings.get(R.string.sys_theme_save_failed),
                            ),
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                publish(isSaving = false)
                Log.w(
                    TAG,
                    "theme config save failed type=${error::class.java.simpleName}",
                )
                _events.send(
                    ThemeCustomizationEvent.Message(AppStrings.get(R.string.sys_theme_save_failed)),
                )
            } finally {
                if (_uiState.value.isSaving) {
                    publish(isSaving = false)
                }
            }
        }
    }

    fun discardChanges() {
        if (_uiState.value.isSaving) {
            return
        }
        val targetId = editTarget?.themeId
        // Cancel in-flight picks before restoring persisted state so late completions cannot
        // recreate dirty draft/image entries after discard.
        cancelAllSelections()
        discardAllImageDrafts()
        val persisted = _uiState.value.persistedTheme
        baseConfiguration = persisted
        publish(draftTheme = persisted)
        if (targetId != null) {
            viewModelScope.launch { refreshSessionFor(targetId) }
        }
    }

    override fun onCleared() {
        // viewModelScope is already cancelling; clear job tracking and discard private drafts
        // synchronously without launching new scoped work.
        sessionReleased = true
        targetJob?.cancel()
        targetJob = null
        editSession?.let(themeRepository::releaseEditSessionAsync)
        editSession = null
        selectionJobs.clear()
        imageDrafts.values.forEach(themeAssetRepository::discardDraft)
        imageDrafts.clear()
    }

    private fun cancelSelection(mode: ThemeMode) {
        selectionJobs.remove(mode)?.cancel()
    }

    private fun cancelAllSelections() {
        if (selectionJobs.isEmpty()) {
            return
        }
        selectionJobs.values.forEach { job -> job.cancel() }
        selectionJobs.clear()
    }

    private fun updateCurrentAppearance(
        transform: (ConversationDetailAppearance) -> ConversationDetailAppearance,
    ) {
        if (!canEdit()) {
            return
        }
        val current = _uiState.value
        val mode = current.previewMode
        val module = current.draftTheme.conversationDetail
        val updatedAppearance = transform(module.appearance(mode))
        if (updatedAppearance == module.appearance(mode)) {
            return
        }
        publish(
            draftTheme = current.draftTheme.copy(
                conversationDetail = module.withAppearance(mode, updatedAppearance),
            ),
        )
    }

    private suspend fun commitDraftBackgrounds(
        draft: ThemeConfiguration,
        staging: ThemeAssetStaging,
    ): ThemeConfiguration {
        val module = draft.conversationDetail
        val light = commitAppearanceBackground(
            appearance = module.light,
            mode = ThemeMode.LIGHT,
            staging = staging,
        )
        val dark = commitAppearanceBackground(
            appearance = module.dark,
            mode = ThemeMode.DARK,
            staging = staging,
        )
        return draft.copy(
            conversationDetail = module.copy(
                light = light,
                dark = dark,
            ),
        )
    }

    private suspend fun commitAppearanceBackground(
        appearance: ConversationDetailAppearance,
        mode: ThemeMode,
        staging: ThemeAssetStaging,
    ): ConversationDetailAppearance {
        val reference = appearance.backgroundImage ?: return appearance
        val draftId = parseDraftId(reference) ?: return appearance
        val imageDraft = imageDrafts[mode]
            ?: error("missing theme image draft mode=$mode draft_id=$draftId")
        if (imageDraft.draftId != draftId) {
            error(
                "theme image draft mismatch mode=$mode expected=$draftId actual=${imageDraft.draftId}",
            )
        }
        val draftFile = themeAssetRepository.resolve(imageDraft)
            ?: error("missing theme image draft file mode=$mode")
        val formal = staging.publish(draftFile).getOrElse { error ->
            throw error
        }
        return appearance.copy(backgroundImage = formal)
    }

    private fun discardAllImageDrafts() {
        if (imageDrafts.isEmpty()) {
            return
        }
        imageDrafts.values.forEach(themeAssetRepository::discardDraft)
        imageDrafts.clear()
    }

    private fun publish(
        persistedTheme: ThemeConfiguration = _uiState.value.persistedTheme,
        draftTheme: ThemeConfiguration = _uiState.value.draftTheme,
        previewMode: ThemeMode = _uiState.value.previewMode,
        highTextContrastEnabled: Boolean = _uiState.value.highTextContrastEnabled,
        isSaving: Boolean = _uiState.value.isSaving,
        isReady: Boolean = _uiState.value.isReady,
        isTargetMissing: Boolean = _uiState.value.isTargetMissing,
    ) {
        var nextBase = baseConfiguration
        var nextDraft = draftTheme

        // Stale-clean rebase: draft matches the old base while persisted moved on (external
        // update while dirty, then user undid back to base). Do not treat stale base as clean.
        // Skip while saving so in-flight save publication is not disrupted.
        if (isReady && !isSaving && nextDraft == nextBase && nextBase != persistedTheme) {
            if (imageDrafts.isNotEmpty()) {
                discardAllImageDrafts()
            }
            nextBase = persistedTheme
            nextDraft = persistedTheme
            baseConfiguration = nextBase
        }

        _uiState.value = ConversationDetailCustomizationUiState(
            persistedTheme = persistedTheme,
            draftTheme = nextDraft,
            previewMode = previewMode,
            highTextContrastEnabled = highTextContrastEnabled,
            isSaving = isSaving,
            hasUnsavedChanges = nextDraft != baseConfiguration,
            isReady = isReady,
            isTargetMissing = isTargetMissing,
        )
    }

    private fun canEdit(): Boolean {
        val state = _uiState.value
        return state.isReady && !state.isTargetMissing && !state.isSaving
    }

    private companion object {
        private const val TAG = "ThemeCustomizationVM"
        private const val DRAFT_ASSET_PREFIX = "draft:"

        private fun draftImageReference(draft: ThemeImageDraft): ThemeImageReference {
            return ThemeImageReference(assetId = "$DRAFT_ASSET_PREFIX${draft.draftId}")
        }

        private fun parseDraftId(reference: ThemeImageReference): String? {
            val assetId = reference.assetId
            if (!assetId.startsWith(DRAFT_ASSET_PREFIX)) {
                return null
            }
            val draftId = assetId.removePrefix(DRAFT_ASSET_PREFIX)
            return draftId.takeIf { it.isNotEmpty() }
        }
    }
}
