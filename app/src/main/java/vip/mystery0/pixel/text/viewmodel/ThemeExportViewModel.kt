package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.ThemePackageShareStore
import vip.mystery0.pixel.text.data.theme.ThemePackageUriGateway
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenException
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenFailureReason
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_AUTHOR_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DESCRIPTION_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSummary
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackagePublicMetadata
import vip.mystery0.pixel.text.domain.theme.ThemePackageRepository
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.buildThemePackageProvenance
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

enum class ThemeExportErrorReason {
    TARGET_UNAVAILABLE,
    CONCURRENT_CONFLICT,
    INSUFFICIENT_STORAGE,
    INTEGRITY_FAILED,
    PERMISSION_DENIED,
    IO_ERROR,
}

enum class ThemeExportTextError {
    NAME_REQUIRED,
    NAME_TOO_LONG,
    AUTHOR_TOO_LONG,
    DESCRIPTION_TOO_LONG,
    INVALID_CHARACTERS,
}

sealed interface ThemeExportFeedback {
    data object SavedToFile : ThemeExportFeedback
    data class Error(val reason: ThemeExportErrorReason) : ThemeExportFeedback
}

sealed interface ThemeExportStep {
    data object Loading : ThemeExportStep

    data class VersionSelection(
        val themeId: String,
        val themeDisplayName: String,
        val originalAuthor: String?,
        val originalAssetCount: Int,
        val personalAssetCount: Int,
        val selectedVariant: ThemePackageExportVariant,
        val personalName: String,
        val personalAuthor: String,
        val personalDescription: String,
        val provenance: String,
        val textErrors: Set<ThemeExportTextError>,
    ) : ThemeExportStep

    data class Preparing(
        val themeId: String,
        val canReturnToSelection: Boolean,
    ) : ThemeExportStep

    data class MissingAssets(
        val themeId: String,
        val variant: ThemePackageExportVariant,
        val missingSlots: Set<ThemePackageAssetSlot>,
        val canFallbackToPersonal: Boolean,
        val canReturnToSelection: Boolean,
    ) : ThemeExportStep

    data class Confirm(
        val themeId: String,
        val sessionId: String,
        val generation: Long,
        val variant: ThemePackageExportVariant,
        val canReturnToSelection: Boolean,
        val metadata: ThemePackagePublicMetadata,
        val assetSummaries: List<ThemePackageAssetSummary>,
        val estimatedPackageSizeBytes: Long,
        val confirmedVisuals: ThemeVisuals,
        val isExporting: Boolean,
        val feedback: ThemeExportFeedback?,
    ) : ThemeExportStep

    data class Failed(
        val themeId: String,
        val reason: ThemeExportErrorReason,
        val canRetry: Boolean,
        val canReturnToSelection: Boolean,
    ) : ThemeExportStep
}

data class ThemeExportUiState(
    val themeId: String? = null,
    val step: ThemeExportStep = ThemeExportStep.Loading,
    val highTextContrastEnabled: Boolean = false,
)

sealed interface ThemeExportEvent {
    data class LaunchSystemShare(
        val shareFile: File,
        val displayLabel: String,
    ) : ThemeExportEvent

    data object StaleSaveRejected : ThemeExportEvent
}

class ThemeExportViewModel(
    private val packageRepository: ThemePackageRepository,
    private val libraryRepository: ThemeLibraryRepository,
    highTextContrast: StateFlow<Boolean>,
    private val shareStore: ThemePackageShareStore,
    private val uriGateway: ThemePackageUriGateway,
    private val assetExists: (ThemeImageReference) -> Boolean,
    private val cleanupScope: CoroutineScope,
    private val sessionScopeOverride: CoroutineScope? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val logger = Logger.getLogger("ThemeExportViewModel")
    private val _uiState = MutableStateFlow(
        ThemeExportUiState(
            highTextContrastEnabled = highTextContrast.value,
        ),
    )
    val uiState: StateFlow<ThemeExportUiState> = _uiState.asStateFlow()

    private val _events = Channel<ThemeExportEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val activeScope: CoroutineScope
        get() = sessionScopeOverride ?: viewModelScope

    private val requestToken = AtomicLong(0L)
    private val sessionGeneration = AtomicLong(0L)
    private val activeSession = AtomicReference<ThemePackageExportSession?>(null)
    private var boundThemeId: String? = null
    private var lastSelection: ThemeExportStep.VersionSelection? = null
    private var lastVariant: ThemePackageExportVariant = ThemePackageExportVariant.ORIGINAL
    private var lastCanReturnToSelection: Boolean = false
    private var prepareJob: Job? = null
    private var exportJob: Job? = null

    init {
        activeScope.launch {
            highTextContrast.collect { enabled ->
                _uiState.update { it.copy(highTextContrastEnabled = enabled) }
            }
        }
    }

    fun bindTarget(themeId: String) {
        if (boundThemeId == themeId && _uiState.value.step !is ThemeExportStep.Failed) {
            return
        }
        val myToken = requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        boundThemeId = themeId
        lastSelection = null
        _uiState.update {
            it.copy(
                themeId = themeId,
                step = ThemeExportStep.Loading,
            )
        }
        prepareJob = activeScope.launch {
            val library = libraryRepository.ensureLoaded().getOrElse {
                if (myToken != requestToken.get()) return@launch
                _uiState.update {
                    it.copy(
                        step = ThemeExportStep.Failed(
                            themeId = themeId,
                            reason = ThemeExportErrorReason.TARGET_UNAVAILABLE,
                            canRetry = false,
                            canReturnToSelection = false,
                        ),
                    )
                }
                return@launch
            }
            if (myToken != requestToken.get()) return@launch
            val theme = library.findTheme(themeId)
            if (theme == null || theme.id == BUILTIN_THEME_ID) {
                _uiState.update {
                    it.copy(
                        step = ThemeExportStep.Failed(
                            themeId = themeId,
                            reason = ThemeExportErrorReason.TARGET_UNAVAILABLE,
                            canRetry = false,
                            canReturnToSelection = false,
                        ),
                    )
                }
                return@launch
            }
            if (theme.hasVisualOverrides) {
                val origVisuals = theme.original.normalized().toIndependentOriginal()
                val personalVisuals = theme.effectiveVisuals().normalized().toIndependentOriginal()
                val initialAuthor = if (
                    theme.source == ThemeSource.CREATED || theme.source == ThemeSource.COPIED
                ) {
                    theme.publicInfo.author.orEmpty()
                } else {
                    ""
                }
                val initialDescription = if (
                    theme.source == ThemeSource.CREATED || theme.source == ThemeSource.COPIED
                ) {
                    theme.publicInfo.description.orEmpty()
                } else {
                    ""
                }
                val selection = ThemeExportStep.VersionSelection(
                    themeId = theme.id,
                    themeDisplayName = theme.displayName,
                    originalAuthor = theme.publicInfo.author,
                    originalAssetCount = collectDistinctVisibleAssetRefs(origVisuals).size,
                    personalAssetCount = collectDistinctVisibleAssetRefs(personalVisuals).size,
                    selectedVariant = ThemePackageExportVariant.PERSONAL,
                    // 不把本机私有别名带入公开包名称；默认使用原版公开名。
                    personalName = theme.originalDisplayName,
                    personalAuthor = initialAuthor,
                    personalDescription = initialDescription,
                    provenance = buildThemePackageProvenance(theme),
                    textErrors = emptySet(),
                )
                lastSelection = selection
                _uiState.update { it.copy(step = selection) }
            } else {
                lastVariant = ThemePackageExportVariant.ORIGINAL
                lastCanReturnToSelection = false
                launchPrepare(
                    token = myToken,
                    themeId = theme.id,
                    variant = ThemePackageExportVariant.ORIGINAL,
                    personalName = theme.originalDisplayName,
                    personalAuthor = "",
                    personalDescription = "",
                    canReturnToSelection = false,
                )
            }
        }
    }

    fun selectVariant(variant: ThemePackageExportVariant) {
        _uiState.update { state ->
            val selection = state.step as? ThemeExportStep.VersionSelection ?: return@update state
            val updated = selection.copy(
                selectedVariant = variant,
                textErrors = if (variant == ThemePackageExportVariant.ORIGINAL) emptySet() else selection.textErrors,
            )
            lastSelection = updated
            state.copy(step = updated)
        }
    }

    fun onPersonalNameChange(value: String) {
        updateSelectionForm { it.copy(personalName = value) }
    }

    fun onPersonalAuthorChange(value: String) {
        updateSelectionForm { it.copy(personalAuthor = value) }
    }

    fun onPersonalDescriptionChange(value: String) {
        updateSelectionForm { it.copy(personalDescription = value) }
    }

    fun proceedFromSelection() {
        val selection = _uiState.value.step as? ThemeExportStep.VersionSelection ?: return
        if (selection.selectedVariant == ThemePackageExportVariant.PERSONAL) {
            val errors = validateSelectionTexts(
                name = selection.personalName,
                author = selection.personalAuthor,
                description = selection.personalDescription,
            )
            if (errors.isNotEmpty()) {
                val updated = selection.copy(textErrors = errors)
                lastSelection = updated
                _uiState.update { it.copy(step = updated) }
                return
            }
        }
        lastSelection = selection
        lastVariant = selection.selectedVariant
        lastCanReturnToSelection = true
        val myToken = requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        _uiState.update {
            it.copy(
                step = ThemeExportStep.Preparing(
                    themeId = selection.themeId,
                    canReturnToSelection = true,
                ),
            )
        }
        prepareJob = activeScope.launch {
            launchPrepare(
                token = myToken,
                themeId = selection.themeId,
                variant = selection.selectedVariant,
                personalName = selection.personalName,
                personalAuthor = selection.personalAuthor,
                personalDescription = selection.personalDescription,
                canReturnToSelection = true,
            )
        }
    }

    fun backToSelection() {
        val targetId = boundThemeId ?: return
        val savedSelection = lastSelection ?: return
        requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        // 返回选型时同步刷新最新计数与来源展示，但不动用户正在填写的公开信息。
        val latestTheme = libraryRepository.library.value.findTheme(targetId)
        val refreshedSelection = if (latestTheme != null && latestTheme.id != BUILTIN_THEME_ID) {
            savedSelection.copy(
                themeDisplayName = latestTheme.displayName,
                originalAuthor = latestTheme.publicInfo.author,
                originalAssetCount = collectDistinctVisibleAssetRefs(
                    latestTheme.original.normalized().toIndependentOriginal(),
                ).size,
                personalAssetCount = collectDistinctVisibleAssetRefs(
                    latestTheme.effectiveVisuals().normalized().toIndependentOriginal(),
                ).size,
                provenance = buildThemePackageProvenance(latestTheme),
            )
        } else {
            savedSelection
        }
        lastSelection = refreshedSelection
        _uiState.update { it.copy(step = refreshedSelection) }
    }

    fun switchToPersonalAfterMissingOriginal() {
        val saved = lastSelection ?: return
        val updated = saved.copy(
            selectedVariant = ThemePackageExportVariant.PERSONAL,
            textErrors = emptySet(),
        )
        lastSelection = updated
        requestToken.incrementAndGet()
        prepareJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        _uiState.update { it.copy(step = updated) }
    }

    fun retryPrepare() {
        val targetId = boundThemeId ?: return
        val selection = lastSelection
        val myToken = requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        _uiState.update {
            it.copy(
                step = ThemeExportStep.Preparing(
                    themeId = targetId,
                    canReturnToSelection = lastCanReturnToSelection,
                ),
            )
        }
        prepareJob = activeScope.launch {
            launchPrepare(
                token = myToken,
                themeId = targetId,
                variant = lastVariant,
                personalName = selection?.personalName.orEmpty(),
                personalAuthor = selection?.personalAuthor.orEmpty(),
                personalDescription = selection?.personalDescription.orEmpty(),
                canReturnToSelection = lastCanReturnToSelection,
            )
        }
    }

    fun exportToSaf(
        uriString: String,
        expectedThemeId: String? = null,
        expectedSessionId: String? = null,
        expectedGeneration: Long? = null,
    ) {
        val confirm = _uiState.value.step as? ThemeExportStep.Confirm
        val session = activeSession.get()
        val hasBindingConstraint = expectedThemeId != null ||
            expectedSessionId != null ||
            expectedGeneration != null
        if (confirm == null || session == null) {
            if (hasBindingConstraint) {
                cleanupStaleSafDocument(uriString)
            }
            return
        }
        if (hasBindingConstraint && (
                confirm.themeId != expectedThemeId ||
                    confirm.sessionId != expectedSessionId ||
                    confirm.generation != expectedGeneration ||
                    session.sessionId != expectedSessionId
                )
        ) {
            logger.warning("theme package saf callback rejected due to stale session binding")
            cleanupStaleSafDocument(uriString)
            return
        }
        if (confirm.isExporting) return
        val token = requestToken.get()
        _uiState.update {
            it.copy(step = confirm.copy(isExporting = true, feedback = null))
        }
        exportJob = activeScope.launch {
            val result = uriGateway.writeExportToSaf(uriString) { output ->
                session.writeTo(output)
            }
            if (token != requestToken.get()) return@launch
            _uiState.update { state ->
                val current = state.step as? ThemeExportStep.Confirm ?: return@update state
                if (current.sessionId != session.sessionId || current.generation != confirm.generation) {
                    return@update state
                }
                val nextFeedback = result.fold(
                    onSuccess = { ThemeExportFeedback.SavedToFile },
                    onFailure = { error ->
                        val reason = mapExportThrowable(error)
                        logger.warning("theme package saf export failed reason=$reason")
                        ThemeExportFeedback.Error(reason)
                    },
                )
                state.copy(step = current.copy(isExporting = false, feedback = nextFeedback))
            }
        }
    }

    private fun cleanupStaleSafDocument(uriString: String) {
        cleanupScope.launch(NonCancellable + ioDispatcher) {
            uriGateway.deleteCreatedSafDocument(uriString)
        }
        _events.trySend(ThemeExportEvent.StaleSaveRejected)
    }

    fun reportShareLaunchFailed() {
        _uiState.update { state ->
            val current = state.step as? ThemeExportStep.Confirm ?: return@update state
            state.copy(
                step = current.copy(
                    isExporting = false,
                    feedback = ThemeExportFeedback.Error(ThemeExportErrorReason.IO_ERROR),
                ),
            )
        }
    }

    fun prepareShare() {
        val confirm = _uiState.value.step as? ThemeExportStep.Confirm ?: return
        if (confirm.isExporting) return
        val session = activeSession.get() ?: return
        val token = requestToken.get()
        _uiState.update {
            it.copy(step = confirm.copy(isExporting = true, feedback = null))
        }
        exportJob = activeScope.launch {
            val result = shareStore.prepareShareFile(session)
            if (token != requestToken.get()) return@launch
            result.fold(
                onSuccess = { shareFile ->
                    _uiState.update { state ->
                        val current = state.step as? ThemeExportStep.Confirm ?: return@update state
                        state.copy(step = current.copy(isExporting = false))
                    }
                    _events.trySend(
                        ThemeExportEvent.LaunchSystemShare(
                            shareFile = shareFile,
                            displayLabel = confirm.metadata.name,
                        ),
                    )
                },
                onFailure = { error ->
                    val reason = mapExportThrowable(error)
                    logger.warning("theme package share prepare failed reason=$reason")
                    _uiState.update { state ->
                        val current = state.step as? ThemeExportStep.Confirm ?: return@update state
                        state.copy(
                            step = current.copy(
                                isExporting = false,
                                feedback = ThemeExportFeedback.Error(reason),
                            ),
                        )
                    }
                },
            )
        }
    }

    fun resolveConfirmedAsset(logicalId: String): File? =
        activeSession.get()?.resolveAsset(logicalId)

    fun clearFeedback() {
        _uiState.update { state ->
            val confirm = state.step as? ThemeExportStep.Confirm ?: return@update state
            if (confirm.feedback == null) state else state.copy(step = confirm.copy(feedback = null))
        }
    }

    fun closeSession() {
        requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        boundThemeId = null
        lastSelection = null
        _uiState.update {
            it.copy(
                themeId = null,
                step = ThemeExportStep.Loading,
            )
        }
    }

    override fun onCleared() {
        requestToken.incrementAndGet()
        prepareJob?.cancel()
        exportJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
    }

    private suspend fun launchPrepare(
        token: Long,
        themeId: String,
        variant: ThemePackageExportVariant,
        personalName: String,
        personalAuthor: String,
        personalDescription: String,
        canReturnToSelection: Boolean,
    ) {
        val library = libraryRepository.ensureLoaded().getOrElse {
            if (token != requestToken.get()) return
            _uiState.update {
                it.copy(
                    step = ThemeExportStep.Failed(
                        themeId = themeId,
                        reason = ThemeExportErrorReason.TARGET_UNAVAILABLE,
                        canRetry = false,
                        canReturnToSelection = canReturnToSelection,
                    ),
                )
            }
            return
        }
        if (token != requestToken.get()) return
        val theme = library.findTheme(themeId)
        if (theme == null || theme.id == BUILTIN_THEME_ID) {
            _uiState.update {
                it.copy(
                    step = ThemeExportStep.Failed(
                        themeId = themeId,
                        reason = ThemeExportErrorReason.TARGET_UNAVAILABLE,
                        canRetry = false,
                        canReturnToSelection = false,
                    ),
                )
            }
            return
        }

        val request = when (variant) {
            ThemePackageExportVariant.ORIGINAL -> ThemePackageExportRequest.Original(
                themeId = theme.id,
                expectedRevision = theme.revision,
            )
            ThemePackageExportVariant.PERSONAL -> ThemePackageExportRequest.Personal(
                themeId = theme.id,
                expectedRevision = theme.revision,
                name = personalName,
                author = personalAuthor,
                description = personalDescription,
            )
        }
        val confirmedVisuals = when (variant) {
            ThemePackageExportVariant.ORIGINAL -> theme.original.normalized().toIndependentOriginal()
            ThemePackageExportVariant.PERSONAL -> theme.effectiveVisuals().normalized().toIndependentOriginal()
        }

        val result = try {
            packageRepository.prepareExport(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        }

        if (token != requestToken.get()) {
            result.onSuccess { lateSession ->
                releaseSessionAsync(lateSession)
            }
            return
        }

        result.fold(
            onSuccess = { session ->
                if (token != requestToken.get()) {
                    releaseSessionAsync(session)
                    return
                }
                val previous = activeSession.getAndSet(session)
                if (previous != null && previous !== session) {
                    releaseSessionAsync(previous)
                }
                val generation = sessionGeneration.incrementAndGet()
                _uiState.update {
                    it.copy(
                        step = ThemeExportStep.Confirm(
                            themeId = theme.id,
                            sessionId = session.sessionId,
                            generation = generation,
                            variant = session.variant,
                            canReturnToSelection = canReturnToSelection,
                            metadata = session.metadata,
                            assetSummaries = session.assetSummaries,
                            estimatedPackageSizeBytes = session.estimatedPackageSizeBytes,
                            confirmedVisuals = confirmedVisuals,
                            isExporting = false,
                            feedback = null,
                        ),
                    )
                }
            },
            onFailure = { error ->
                if (error is ThemePackageException && error.reason == ThemePackageFailureReason.MISSING_ASSET) {
                    val canFallback = variant == ThemePackageExportVariant.ORIGINAL &&
                        theme.hasVisualOverrides && withContext(ioDispatcher) {
                            val personal = theme.effectiveVisuals().normalized().toIndependentOriginal()
                            collectDistinctVisibleAssetRefs(personal).all(assetExists)
                        }
                    if (token != requestToken.get()) return
                    logger.warning("theme export missing assets variant=$variant canFallback=$canFallback")
                    _uiState.update {
                        it.copy(
                            step = ThemeExportStep.MissingAssets(
                                themeId = theme.id,
                                variant = variant,
                                missingSlots = error.missingSlots,
                                canFallbackToPersonal = canFallback,
                                canReturnToSelection = canReturnToSelection,
                            ),
                        )
                    }
                } else {
                    val reason = mapExportThrowable(error)
                    logger.warning("theme export prepare failed reason=$reason")
                    _uiState.update {
                        it.copy(
                            step = ThemeExportStep.Failed(
                                themeId = theme.id,
                                reason = reason,
                                canRetry = reason != ThemeExportErrorReason.TARGET_UNAVAILABLE,
                                canReturnToSelection = canReturnToSelection,
                            ),
                        )
                    }
                }
            },
        )
    }

    private fun updateSelectionForm(
        transform: (ThemeExportStep.VersionSelection) -> ThemeExportStep.VersionSelection,
    ) {
        _uiState.update { state ->
            val selection = state.step as? ThemeExportStep.VersionSelection ?: return@update state
            val updatedRaw = transform(selection)
            val errors = if (updatedRaw.selectedVariant == ThemePackageExportVariant.PERSONAL) {
                validateSelectionTexts(
                    name = updatedRaw.personalName,
                    author = updatedRaw.personalAuthor,
                    description = updatedRaw.personalDescription,
                )
            } else {
                emptySet()
            }
            val updated = updatedRaw.copy(textErrors = errors)
            lastSelection = updated
            state.copy(step = updated)
        }
    }

    private fun validateSelectionTexts(
        name: String,
        author: String,
        description: String,
    ): Set<ThemeExportTextError> {
        val errors = linkedSetOf<ThemeExportTextError>()
        if (hasInvalidTextChars(name) || hasInvalidTextChars(author) || hasInvalidTextChars(description)) {
            errors += ThemeExportTextError.INVALID_CHARACTERS
        }
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errors += ThemeExportTextError.NAME_REQUIRED
        } else if (cleanName.codePointCount(0, cleanName.length) > MAX_THEME_DISPLAY_NAME_LENGTH) {
            errors += ThemeExportTextError.NAME_TOO_LONG
        }
        val cleanAuthor = author.trim()
        if (cleanAuthor.isNotEmpty() && cleanAuthor.codePointCount(0, cleanAuthor.length) > MAX_THEME_AUTHOR_LENGTH) {
            errors += ThemeExportTextError.AUTHOR_TOO_LONG
        }
        val cleanDesc = description.trim()
        if (cleanDesc.isNotEmpty() && cleanDesc.codePointCount(0, cleanDesc.length) > MAX_THEME_DESCRIPTION_LENGTH) {
            errors += ThemeExportTextError.DESCRIPTION_TOO_LONG
        }
        return errors
    }

    private fun hasInvalidTextChars(raw: String): Boolean {
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            if (ch.isHighSurrogate()) {
                if (index + 1 >= raw.length || !raw[index + 1].isLowSurrogate()) {
                    return true
                }
            } else if (ch.isLowSurrogate()) {
                return true
            }
            val cp = raw.codePointAt(index)
            if (Character.isISOControl(cp)) {
                return true
            }
            index += Character.charCount(cp)
        }
        return false
    }

    private fun collectDistinctVisibleAssetRefs(visuals: ThemeVisuals): Set<ThemeImageReference> {
        val refs = linkedSetOf<ThemeImageReference>()
        fun add(kind: ThemeBackgroundKind, ref: ThemeImageReference?) {
            if (kind == ThemeBackgroundKind.IMAGE && ref != null) {
                refs += ref
            }
        }
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val g = visuals.globalBackground.effectiveBackground(mode)
            add(g.kind, g.image)
            val l = visuals.list.backgrounds.effectiveBackground(mode)
            add(l.kind, l.image)
            val d = visuals.detail.backgrounds.effectiveBackground(mode)
            add(d.kind, d.image)
        }
        return refs
    }

    private fun releaseSessionAsync(session: ThemePackageExportSession?) {
        if (session == null || session.isReleased) return
        cleanupScope.launch(NonCancellable + ioDispatcher) {
            runCatching { session.release() }
        }
    }

    private fun mapExportThrowable(error: Throwable): ThemeExportErrorReason {
        val uriOpen = generateSequence(error) { it.cause }
            .filterIsInstance<ThemeUriOpenException>()
            .firstOrNull()
        if (uriOpen != null) {
            return when (uriOpen.reason) {
                ThemeUriOpenFailureReason.PERMISSION_DENIED -> ThemeExportErrorReason.PERMISSION_DENIED
                ThemeUriOpenFailureReason.DISALLOWED_SOURCE,
                ThemeUriOpenFailureReason.IO_ERROR,
                -> ThemeExportErrorReason.IO_ERROR
            }
        }
        if (error is ThemePackageException) {
            return when (error.reason) {
                ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE ->
                    ThemeExportErrorReason.TARGET_UNAVAILABLE
                ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT ->
                    ThemeExportErrorReason.CONCURRENT_CONFLICT
                ThemePackageFailureReason.INSUFFICIENT_STORAGE ->
                    ThemeExportErrorReason.INSUFFICIENT_STORAGE
                ThemePackageFailureReason.INTEGRITY_CHECK_FAILED ->
                    ThemeExportErrorReason.INTEGRITY_FAILED
                else -> ThemeExportErrorReason.IO_ERROR
            }
        }
        return ThemeExportErrorReason.IO_ERROR
    }
}
