package vip.mystery0.pixel.text.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearance
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditBaseline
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

data class PreviewBackgroundTarget(
    val mode: ThemeMode,
    val reference: ThemeImageReference,
    val draft: ThemeImageDraft? = null,
)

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
    private var sessionSyncJob: Job? = null
    private var sessionSyncRequested = false

    /** 清除后到达或仍在进行的会话交接必须自行释放新快照，不能把资源保护写回已清理状态。 */
    @Volatile
    private var sessionReleased = false

    private val initialConfiguration = themeRepository.configuration.value
    // 绑定编辑目标与真实基线；Loading 占位值不能成为起点。
    private var baseline: ThemeConfigurationEditBaseline? = null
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
            // 捕获与接管在不可取消边界内一次完成：返回时取消或页面已清除都不留下快照。
            withContext(NonCancellable) {
                val captured = themeRepository.captureEditSession()
                if (captured.isFailure) {
                    if (!sessionReleased) {
                        publish(highTextContrastEnabled = highTextContrastMonitor.enabled.value)
                    }
                    return@withContext
                }
                val session = captured.getOrThrow()
                if (sessionReleased) {
                    themeRepository.releaseEditSession(session)
                    return@withContext
                }
                val created = ThemeConfigurationEditBaseline(themeRepository, session)
                baseline = created
                publish(
                    persistedTheme = created.configuration,
                    draftTheme = created.configuration,
                    highTextContrastEnabled = highTextContrastMonitor.enabled.value,
                    isReady = true,
                )
                observeTarget(created.target.themeId)
                // 打开页面即锁定一次正式图，后续交接统一走仓库的原子替换。
                requestSessionSync()
            }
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
                if (baseline?.target?.themeId != themeId) {
                    return@collect
                }
                if (configuration == null) {
                    publish(isTargetMissing = true)
                    return@collect
                }
                // 清洁草稿由 publish 触发基线交接；脏草稿只记录库投影，不改绑当前展示。
                publish(persistedTheme = configuration, isTargetMissing = false)
            }
        }
    }

    /** 串行化基线交接；在途交接结束后若又有请求，再按最新库交接一次。 */
    private fun requestSessionSync() {
        if (sessionReleased) {
            return
        }
        sessionSyncRequested = true
        if (sessionSyncJob?.isActive == true) {
            return
        }
        sessionSyncJob = viewModelScope.launch {
            while (sessionSyncRequested && !sessionReleased) {
                sessionSyncRequested = false
                syncEditSession()
            }
        }
    }

    /**
     * 只有草稿仍等于旧基线时才允许改绑；仓库在交接边界内再次确认，
     * 返回的投影与页面展示共用同一份受保护快照。
     */
    private suspend fun syncEditSession() {
        val baseline = baseline ?: return
        baseline.adoptLatest(
            canAdopt = {
                !sessionReleased &&
                    _uiState.value.isReady &&
                    !_uiState.value.isSaving &&
                    !_uiState.value.isTargetMissing &&
                    _uiState.value.draftTheme == baseline.base
            },
            onAdopted = { configuration ->
                // 与资源交接同一临界区展示；旧快照会在之后才释放。
                if (!sessionReleased) {
                    publish(persistedTheme = configuration, draftTheme = configuration)
                }
            },
        )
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

    /**
     * 仅读取主线程内存中的草稿或引用标识，不执行任何磁盘定位或 stat；
     * 具体文件解析与解码可用性交由统一后台加载器在 IO 线程完成。
     */
    fun previewBackgroundTarget(mode: ThemeMode): PreviewBackgroundTarget? {
        val module = _uiState.value.draftTheme.conversationDetail
        val backgroundMode = module.backgroundMode(mode)
        val reference = module.appearance(backgroundMode).backgroundImage
        val activeDraft = imageDrafts[backgroundMode]
        if (activeDraft != null) {
            return PreviewBackgroundTarget(
                mode = backgroundMode,
                reference = reference ?: draftImageReference(activeDraft),
                draft = activeDraft,
            )
        }
        val nonNullRef = reference ?: return null
        val parsedDraft = parseDraftId(nonNullRef)?.let { draftId ->
            ThemeImageDraft(draftId = draftId, mode = backgroundMode)
        }
        return PreviewBackgroundTarget(
            mode = backgroundMode,
            reference = nonNullRef,
            draft = parsedDraft,
        )
    }

    fun save(exitAfterSave: Boolean = false) {
        val current = _uiState.value
        if (!canEdit()) {
            return
        }
        val baseline = baseline ?: return
        val target = baseline.target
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
        val baseSnapshot = baseline.base
        publish(isSaving = true)
        viewModelScope.launch {
            try {
                val result = themeRepository.saveForTarget(
                    target = target,
                    base = baseSnapshot,
                    session = baseline.session,
                    prepare = { staging ->
                        commitDraftBackgrounds(draftSnapshot, staging)
                    },
                )
                when (result) {
                    is ThemeConfigurationSaveResult.Saved -> {
                        // 仓库已在提交锁内把保存目标的正式图移交给本会话；这里只同步页面基线。
                        baseline.acceptLatest()
                        val configuration = baseline.configuration
                        val draftsToDiscard = imageDrafts.values.toList()
                        imageDrafts.clear()
                        draftsToDiscard.forEach(themeAssetRepository::discardDraft)
                        publish(
                            persistedTheme = configuration,
                            draftTheme = configuration,
                            isSaving = false,
                            isTargetMissing = false,
                        )
                        observeTarget(baseline.target.themeId)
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
        val baseline = baseline ?: return
        // Cancel in-flight picks before restoring persisted state so late completions cannot
        // recreate dirty draft/image entries after discard.
        cancelAllSelections()
        discardAllImageDrafts()
        // 先回到受保护的旧基线；若库已有新投影，publish 会触发一次原子交接后再展示。
        publish(draftTheme = baseline.base)
    }

    override fun onCleared() {
        // viewModelScope is already cancelling; clear job tracking and discard private drafts
        // synchronously without launching new scoped work.
        sessionReleased = true
        targetJob?.cancel()
        targetJob = null
        sessionSyncJob?.cancel()
        sessionSyncJob = null
        baseline?.let { themeRepository.releaseEditSessionAsync(it.session) }
        baseline = null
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
        val nextBase = baseline?.base ?: initialConfiguration
        val nextDraft = draftTheme
        val shouldAdopt = baseline?.shouldAdopt(
            draft = nextDraft,
            persisted = persistedTheme,
            isReady = isReady,
            isSaving = isSaving,
        ) == true

        // 先落状态再请求交接：主线程立即调度时，交接结果不会被本次旧快照覆盖。
        _uiState.value = ConversationDetailCustomizationUiState(
            persistedTheme = persistedTheme,
            draftTheme = nextDraft,
            previewMode = previewMode,
            highTextContrastEnabled = highTextContrastEnabled,
            isSaving = isSaving,
            hasUnsavedChanges = nextDraft != nextBase,
            isReady = isReady,
            isTargetMissing = isTargetMissing,
        )

        // Stale-clean rebase: draft matches the old base while persisted moved on (external
        // update while dirty, then user undid back to base). 不在此处改绑：由共享交接在持有
        // 新图后再切换并展示，避免页面短暂引用不受保护的投影。保存期间同样不触发。
        if (shouldAdopt) {
            // 草稿已回到基线，残留草稿图不再被引用，随交接一并清理。
            discardAllImageDrafts()
            requestSessionSync()
        }
    }

    private fun canEdit(): Boolean {
        val state = _uiState.value
        return state.isReady &&
            !state.isTargetMissing &&
            !state.isSaving &&
            !sessionReleased &&
            baseline != null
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
