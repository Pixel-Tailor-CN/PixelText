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
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentPreFilterResult
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentRawInput
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentRejectReason
import vip.mystery0.pixel.text.data.theme.ExternalThemeIntentResult
import vip.mystery0.pixel.text.data.theme.ThemePackageUriGateway
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenException
import vip.mystery0.pixel.text.data.theme.ThemeUriOpenFailureReason
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSummary
import vip.mystery0.pixel.text.domain.theme.ThemePackageDuplicateMatch
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportCommitResult
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.domain.theme.ThemePackagePublicMetadata
import vip.mystery0.pixel.text.domain.theme.ThemePackageRepository
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.suggestNonConflictingThemeDisplayName
import vip.mystery0.pixel.text.domain.theme.validateThemePackageName

enum class ThemeImportEntryMode {
    INTERNAL,
    EXTERNAL,
}

enum class ThemeImportErrorReason {
    CORRUPT_OR_INCOMPLETE,
    UNSUPPORTED_FORMAT_OR_SCHEMA,
    UNSUPPORTED_VERSION,
    LIMIT_EXCEEDED,
    MISSING_ASSET,
    INSUFFICIENT_STORAGE,
    PERMISSION_DENIED,
    DISALLOWED_SOURCE,
    IO_UNREADABLE,
    CONCURRENT_CONFLICT,
    TARGET_MISSING,
    SESSION_EXPIRED,
}

enum class ThemeImportNameError {
    REQUIRED,
    TOO_LONG,
    INVALID_CHARACTERS,
}

sealed interface ThemeImportPhase {
    data object Idle : ThemeImportPhase
    data object Validating : ThemeImportPhase
    data class Invalid(val reason: ThemeImportErrorReason) : ThemeImportPhase
    data class Ready(
        val sessionId: String,
        val metadata: ThemePackagePublicMetadata,
        val previewVisuals: ThemeVisuals,
        val assetSummaries: List<ThemePackageAssetSummary>,
        val duplicateMatch: ThemePackageDuplicateMatch?,
        val suggestedDisplayName: String,
        val fingerprint: String,
        val inputDisplayName: String,
        val hasSameNameConflict: Boolean,
        val nameValidationError: ThemeImportNameError?,
        val previewMode: ThemeMode,
        val isSubmitting: Boolean,
        val commitError: ThemeImportErrorReason?,
    ) : ThemeImportPhase
}

data class ThemeImportUiState(
    val entryMode: ThemeImportEntryMode = ThemeImportEntryMode.INTERNAL,
    val phase: ThemeImportPhase = ThemeImportPhase.Idle,
    val highTextContrastEnabled: Boolean = false,
)

sealed interface ThemeImportEvent {
    data object NavigateBack : ThemeImportEvent
    data class Completed(
        val themeId: String,
        val displayName: String,
        val activated: Boolean,
        val switchedExisting: Boolean,
    ) : ThemeImportEvent
}

class ThemeImportViewModel(
    private val packageRepository: ThemePackageRepository,
    private val libraryRepository: ThemeLibraryRepository,
    highTextContrast: StateFlow<Boolean>,
    private val uriGateway: ThemePackageUriGateway,
    private val cleanupScope: CoroutineScope,
    private val sessionScopeOverride: CoroutineScope? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val logger = Logger.getLogger("ThemeImportViewModel")
    private val _uiState = MutableStateFlow(
        ThemeImportUiState(
            highTextContrastEnabled = highTextContrast.value,
        ),
    )
    val uiState: StateFlow<ThemeImportUiState> = _uiState.asStateFlow()

    private val _events = Channel<ThemeImportEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val activeScope: CoroutineScope
        get() = sessionScopeOverride ?: viewModelScope

    private val requestToken = AtomicLong(0L)
    private val activeSession = AtomicReference<ThemePackageImportSession?>(null)
    @Volatile
    private var hasExternalLaunchStarted = false
    private var inspectionJob: Job? = null
    private var commitJob: Job? = null

    init {
        activeScope.launch {
            highTextContrast.collect { enabled ->
                _uiState.update { it.copy(highTextContrastEnabled = enabled) }
            }
        }
        activeScope.launch {
            libraryRepository.library.collect { library ->
                syncLibrarySnapshot(library)
            }
        }
    }

    fun ensureExternalImport(extractRaw: () -> ExternalThemeIntentPreFilterResult) {
        if (hasExternalLaunchStarted) return
        startExternalImport(extractRaw())
    }

    fun startExternalImport(preFiltered: ExternalThemeIntentPreFilterResult) {
        hasExternalLaunchStarted = true
        _uiState.update { it.copy(entryMode = ThemeImportEntryMode.EXTERNAL) }
        when (preFiltered) {
            is ExternalThemeIntentPreFilterResult.Rejected -> {
                invalidateAndReleaseCurrent()
                logger.warning("external theme import rejected reason=${preFiltered.reason}")
                _uiState.update {
                    it.copy(
                        entryMode = ThemeImportEntryMode.EXTERNAL,
                        phase = ThemeImportPhase.Invalid(mapExternalRejectReason(preFiltered.reason)),
                    )
                }
            }
            is ExternalThemeIntentPreFilterResult.NeedsProviderCheck -> {
                beginExternalInspection(preFiltered.raw)
            }
        }
    }

    fun startExternalImport(intentResult: ExternalThemeIntentResult) {
        hasExternalLaunchStarted = true
        _uiState.update { it.copy(entryMode = ThemeImportEntryMode.EXTERNAL) }
        when (intentResult) {
            is ExternalThemeIntentResult.Rejected -> {
                invalidateAndReleaseCurrent()
                logger.warning("external theme import rejected reason=${intentResult.reason}")
                _uiState.update {
                    it.copy(
                        entryMode = ThemeImportEntryMode.EXTERNAL,
                        phase = ThemeImportPhase.Invalid(mapExternalRejectReason(intentResult.reason)),
                    )
                }
            }
            is ExternalThemeIntentResult.Accepted -> {
                beginInspection(intentResult.uriString, ThemeImportEntryMode.EXTERNAL)
            }
        }
    }

    fun onDocumentPicked(uriString: String?, isInitialPick: Boolean) {
        if (uriString == null) {
            if (isInitialPick && _uiState.value.phase is ThemeImportPhase.Idle) {
                _events.trySend(ThemeImportEvent.NavigateBack)
            }
            return
        }
        beginInspection(uriString, ThemeImportEntryMode.INTERNAL)
    }

    fun onPreviewModeChange(mode: ThemeMode) {
        _uiState.update { state ->
            val ready = state.phase as? ThemeImportPhase.Ready ?: return@update state
            if (ready.previewMode == mode) state else state.copy(phase = ready.copy(previewMode = mode))
        }
    }

    fun onDisplayNameChange(name: String) {
        _uiState.update { state ->
            val ready = state.phase as? ThemeImportPhase.Ready ?: return@update state
            if (ready.isSubmitting) return@update state
            val nameError = validateDisplayNameError(name)
            state.copy(
                phase = ready.copy(
                    inputDisplayName = name,
                    nameValidationError = nameError,
                    commitError = null,
                ),
            )
        }
    }

    fun install(mode: ThemePackageInstallMode) {
        val ready = _uiState.value.phase as? ThemeImportPhase.Ready ?: return
        if (ready.isSubmitting) return
        val session = activeSession.get() ?: run {
            _uiState.update {
                it.copy(phase = ready.copy(commitError = ThemeImportErrorReason.SESSION_EXPIRED))
            }
            return
        }

        val nameError = validateDisplayNameError(ready.inputDisplayName)
        if (nameError != null) {
            _uiState.update {
                it.copy(phase = ready.copy(nameValidationError = nameError))
            }
            return
        }
        val cleanName = try {
            validateThemePackageName(ready.inputDisplayName)
        } catch (_: ThemePackageException) {
            _uiState.update {
                it.copy(phase = ready.copy(nameValidationError = ThemeImportNameError.INVALID_CHARACTERS))
            }
            return
        }

        val token = requestToken.get()
        _uiState.update {
            it.copy(phase = ready.copy(isSubmitting = true, commitError = null))
        }
        commitJob?.cancel()
        commitJob = activeScope.launch {
            val result = packageRepository.install(
                session = session,
                displayName = cleanName,
                mode = mode,
                allowDuplicateCopy = session.duplicateMatch != null,
            )
            if (token != requestToken.get()) return@launch
            when (result) {
                is ThemePackageImportCommitResult.Installed -> {
                    activeSession.compareAndSet(session, null)
                    _events.trySend(
                        ThemeImportEvent.Completed(
                            themeId = result.themeId,
                            displayName = result.displayName,
                            activated = result.activated,
                            switchedExisting = false,
                        ),
                    )
                }
                is ThemePackageImportCommitResult.SwitchedExisting -> {
                    activeSession.compareAndSet(session, null)
                    _events.trySend(
                        ThemeImportEvent.Completed(
                            themeId = result.themeId,
                            displayName = result.displayName,
                            activated = true,
                            switchedExisting = true,
                        ),
                    )
                }
                is ThemePackageImportCommitResult.Failed -> {
                    val mapped = mapPackageFailureReason(result.reason, result.exception)
                    logger.warning("theme package install failed reason=$mapped")
                    _uiState.update { state ->
                        val current = state.phase as? ThemeImportPhase.Ready ?: return@update state
                        state.copy(phase = current.copy(isSubmitting = false, commitError = mapped))
                    }
                }
            }
        }
    }

    fun switchToExisting() {
        val ready = _uiState.value.phase as? ThemeImportPhase.Ready ?: return
        if (ready.isSubmitting || ready.duplicateMatch == null) return
        val session = activeSession.get() ?: run {
            _uiState.update {
                it.copy(phase = ready.copy(commitError = ThemeImportErrorReason.SESSION_EXPIRED))
            }
            return
        }
        val token = requestToken.get()
        _uiState.update {
            it.copy(phase = ready.copy(isSubmitting = true, commitError = null))
        }
        commitJob?.cancel()
        commitJob = activeScope.launch {
            val result = packageRepository.switchToExisting(session)
            if (token != requestToken.get()) return@launch
            when (result) {
                is ThemePackageImportCommitResult.SwitchedExisting -> {
                    activeSession.compareAndSet(session, null)
                    _events.trySend(
                        ThemeImportEvent.Completed(
                            themeId = result.themeId,
                            displayName = result.displayName,
                            activated = true,
                            switchedExisting = true,
                        ),
                    )
                }
                is ThemePackageImportCommitResult.Installed -> {
                    activeSession.compareAndSet(session, null)
                    _events.trySend(
                        ThemeImportEvent.Completed(
                            themeId = result.themeId,
                            displayName = result.displayName,
                            activated = result.activated,
                            switchedExisting = false,
                        ),
                    )
                }
                is ThemePackageImportCommitResult.Failed -> {
                    val mapped = mapPackageFailureReason(result.reason, result.exception)
                    logger.warning("theme package switch failed reason=$mapped")
                    _uiState.update { state ->
                        val current = state.phase as? ThemeImportPhase.Ready ?: return@update state
                        state.copy(phase = current.copy(isSubmitting = false, commitError = mapped))
                    }
                }
            }
        }
    }

    fun cancelValidation() {
        invalidateAndReleaseCurrent()
        _events.trySend(ThemeImportEvent.NavigateBack)
    }

    fun dismissAndRelease() {
        val ready = _uiState.value.phase as? ThemeImportPhase.Ready
        if (ready?.isSubmitting == true) {
            return
        }
        invalidateAndReleaseCurrent()
        _events.trySend(ThemeImportEvent.NavigateBack)
    }

    /** 页面退出清理（非配置变更），不发送导航返回事件避免重复出栈。 */
    fun releaseOnExit() {
        invalidateAndReleaseCurrent()
    }

    fun resolvePreviewAsset(reference: ThemeImageReference): File? =
        activeSession.get()?.resolveAsset(reference)

    override fun onCleared() {
        invalidateAndReleaseCurrent()
    }

    private fun beginExternalInspection(raw: ExternalThemeIntentRawInput) {
        val myToken = requestToken.incrementAndGet()
        inspectionJob?.cancel()
        commitJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        _uiState.update {
            it.copy(
                entryMode = ThemeImportEntryMode.EXTERNAL,
                phase = ThemeImportPhase.Validating,
            )
        }
        inspectionJob = activeScope.launch {
            val resolved = uriGateway.resolveExternalIntent(raw)
            if (myToken != requestToken.get()) {
                return@launch
            }
            when (resolved) {
                is ExternalThemeIntentResult.Rejected -> {
                    logger.warning("external theme intent provider check rejected reason=${resolved.reason}")
                    _uiState.update { state ->
                        state.copy(
                            entryMode = ThemeImportEntryMode.EXTERNAL,
                            phase = ThemeImportPhase.Invalid(mapExternalRejectReason(resolved.reason)),
                        )
                    }
                }
                is ExternalThemeIntentResult.Accepted -> {
                    executeInspectAndBind(
                        myToken = myToken,
                        uriString = resolved.uriString,
                        entryMode = ThemeImportEntryMode.EXTERNAL,
                    )
                }
            }
        }
    }

    private fun beginInspection(uriString: String, entryMode: ThemeImportEntryMode) {
        val myToken = requestToken.incrementAndGet()
        inspectionJob?.cancel()
        commitJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
        _uiState.update {
            it.copy(
                entryMode = entryMode,
                phase = ThemeImportPhase.Validating,
            )
        }
        inspectionJob = activeScope.launch {
            executeInspectAndBind(myToken = myToken, uriString = uriString, entryMode = entryMode)
        }
    }

    private suspend fun executeInspectAndBind(
        myToken: Long,
        uriString: String,
        entryMode: ThemeImportEntryMode,
    ) {
        val result = try {
            packageRepository.prepareImport {
                uriGateway.openImportInputStream(uriString)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        }
        if (myToken != requestToken.get()) {
            result.onSuccess { lateSession ->
                releaseSessionAsync(lateSession)
            }
            return
        }
        result.fold(
            onSuccess = { session ->
                if (myToken != requestToken.get()) {
                    releaseSessionAsync(session)
                    return
                }
                val previous = activeSession.getAndSet(session)
                if (previous != null && previous !== session) {
                    releaseSessionAsync(previous)
                }
                val library = libraryRepository.library.value
                val existingNames = library.installedThemes.map { it.displayName }
                val trimmedExisting = existingNames.map { it.trim() }.toSet()
                val duplicateMatch = session.duplicateMatch
                val hasSameNameConflict = duplicateMatch == null &&
                    session.metadata.name.trim() in trimmedExisting
                val initialInputName = if (duplicateMatch == null) {
                    session.suggestedDisplayName
                } else {
                    suggestNonConflictingThemeDisplayName(
                        baseName = session.metadata.name,
                        existingDisplayNames = existingNames,
                        forceSuffix = true,
                    )
                }
                val initialMode = if (library.appearanceMode == ThemeModePreference.DARK) {
                    ThemeMode.DARK
                } else {
                    ThemeMode.LIGHT
                }
                _uiState.update { state ->
                    state.copy(
                        entryMode = entryMode,
                        phase = ThemeImportPhase.Ready(
                            sessionId = session.sessionId,
                            metadata = session.metadata,
                            previewVisuals = session.previewVisuals,
                            assetSummaries = session.assetSummaries,
                            duplicateMatch = duplicateMatch,
                            suggestedDisplayName = session.suggestedDisplayName,
                            fingerprint = session.fingerprint,
                            inputDisplayName = initialInputName,
                            hasSameNameConflict = hasSameNameConflict,
                            nameValidationError = validateDisplayNameError(initialInputName),
                            previewMode = initialMode,
                            isSubmitting = false,
                            commitError = null,
                        ),
                    )
                }
            },
            onFailure = { error ->
                val reason = mapImportThrowable(error)
                logger.warning("theme package inspect failed reason=$reason")
                _uiState.update { state ->
                    state.copy(
                        entryMode = entryMode,
                        phase = ThemeImportPhase.Invalid(reason),
                    )
                }
            },
        )
    }

    private fun invalidateAndReleaseCurrent() {
        requestToken.incrementAndGet()
        inspectionJob?.cancel()
        commitJob?.cancel()
        releaseSessionAsync(activeSession.getAndSet(null))
    }

    private fun releaseSessionAsync(session: ThemePackageImportSession?) {
        if (session == null || session.isReleased) return
        cleanupScope.launch(NonCancellable + ioDispatcher) {
            runCatching { session.release() }
        }
    }

    private fun syncLibrarySnapshot(library: ThemeLibrary) {
        _uiState.update { state ->
            val ready = state.phase as? ThemeImportPhase.Ready ?: return@update state
            val match = ready.duplicateMatch ?: return@update state
            val installed = library.findTheme(match.themeId) ?: return@update state
            val updatedMatch = match.copy(
                displayName = installed.displayName,
                hasVisualOverrides = installed.hasVisualOverrides,
                isActive = library.activeThemeId == installed.id,
            )
            if (updatedMatch == match) state else state.copy(phase = ready.copy(duplicateMatch = updatedMatch))
        }
    }

    private fun validateDisplayNameError(raw: String): ThemeImportNameError? {
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            if (ch.isHighSurrogate()) {
                if (index + 1 >= raw.length || !raw[index + 1].isLowSurrogate()) {
                    return ThemeImportNameError.INVALID_CHARACTERS
                }
            } else if (ch.isLowSurrogate()) {
                return ThemeImportNameError.INVALID_CHARACTERS
            }
            val cp = raw.codePointAt(index)
            if (Character.isISOControl(cp)) {
                return ThemeImportNameError.INVALID_CHARACTERS
            }
            index += Character.charCount(cp)
        }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ThemeImportNameError.REQUIRED
        }
        if (trimmed.codePointCount(0, trimmed.length) > MAX_THEME_DISPLAY_NAME_LENGTH) {
            return ThemeImportNameError.TOO_LONG
        }
        return null
    }

    private fun mapImportThrowable(error: Throwable): ThemeImportErrorReason {
        val uriOpen = generateSequence(error) { it.cause }
            .filterIsInstance<ThemeUriOpenException>()
            .firstOrNull()
        if (uriOpen != null) {
            return when (uriOpen.reason) {
                ThemeUriOpenFailureReason.PERMISSION_DENIED -> ThemeImportErrorReason.PERMISSION_DENIED
                ThemeUriOpenFailureReason.DISALLOWED_SOURCE -> ThemeImportErrorReason.DISALLOWED_SOURCE
                ThemeUriOpenFailureReason.IO_ERROR -> ThemeImportErrorReason.IO_UNREADABLE
            }
        }
        if (error is ThemePackageException) {
            return mapPackageFailureReason(error.reason, error)
        }
        return ThemeImportErrorReason.CORRUPT_OR_INCOMPLETE
    }

    private fun mapPackageFailureReason(
        reason: ThemePackageFailureReason,
        exception: Throwable? = null,
    ): ThemeImportErrorReason {
        val uriOpen = exception?.let { err ->
            generateSequence(err) { it.cause }
                .filterIsInstance<ThemeUriOpenException>()
                .firstOrNull()
        }
        if (uriOpen != null) {
            return when (uriOpen.reason) {
                ThemeUriOpenFailureReason.PERMISSION_DENIED -> ThemeImportErrorReason.PERMISSION_DENIED
                ThemeUriOpenFailureReason.DISALLOWED_SOURCE -> ThemeImportErrorReason.DISALLOWED_SOURCE
                ThemeUriOpenFailureReason.IO_ERROR -> ThemeImportErrorReason.IO_UNREADABLE
            }
        }
        return when (reason) {
            ThemePackageFailureReason.IO_ERROR -> ThemeImportErrorReason.IO_UNREADABLE
            ThemePackageFailureReason.INSUFFICIENT_STORAGE -> ThemeImportErrorReason.INSUFFICIENT_STORAGE
            ThemePackageFailureReason.CORRUPT_ARCHIVE,
            ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            -> ThemeImportErrorReason.CORRUPT_OR_INCOMPLETE
            ThemePackageFailureReason.ENCRYPTED_ARCHIVE_NOT_SUPPORTED,
            ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
            ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY,
            ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING,
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            ThemePackageFailureReason.INVALID_PUBLIC_TEXT,
            ThemePackageFailureReason.ENTRIES_MISMATCH,
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            -> ThemeImportErrorReason.UNSUPPORTED_FORMAT_OR_SCHEMA
            ThemePackageFailureReason.UNSUPPORTED_VERSION -> ThemeImportErrorReason.UNSUPPORTED_VERSION
            ThemePackageFailureReason.LIMIT_EXCEEDED -> ThemeImportErrorReason.LIMIT_EXCEEDED
            ThemePackageFailureReason.MISSING_ASSET -> ThemeImportErrorReason.MISSING_ASSET
            ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE -> ThemeImportErrorReason.TARGET_MISSING
            ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT -> ThemeImportErrorReason.CONCURRENT_CONFLICT
            ThemePackageFailureReason.SESSION_RELEASED -> ThemeImportErrorReason.SESSION_EXPIRED
        }
    }
}

internal fun mapExternalRejectReason(reason: ExternalThemeIntentRejectReason): ThemeImportErrorReason =
    when (reason) {
        ExternalThemeIntentRejectReason.PERMISSION_DENIED -> ThemeImportErrorReason.PERMISSION_DENIED
        ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION,
        ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM,
        ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME,
        ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER,
        ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE,
        ExternalThemeIntentRejectReason.MISSING_URI,
        -> ThemeImportErrorReason.DISALLOWED_SOURCE
    }
