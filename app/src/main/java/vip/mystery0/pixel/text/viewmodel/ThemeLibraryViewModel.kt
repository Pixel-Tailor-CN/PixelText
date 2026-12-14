package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.suggestDuplicateThemeName
import vip.mystery0.pixel.text.domain.theme.validateThemeDisplayName
import vip.mystery0.pixel.text.viewmodel.theme.ThemeCardActions
import vip.mystery0.pixel.text.viewmodel.theme.ThemeCompareState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryErrorReason
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryEvent
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryItem
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibrarySwitchError
import vip.mystery0.pixel.text.viewmodel.theme.ThemeLibraryUiState

/**
 * 主题列表页状态与交互控制器。
 *
 * 所有写操作均要求主题库处于 Ready 状态，并经仓库原子提交；
 * 快速切换按请求顺序串行处理，失败不乐观改写选中项，操作不误伤个人偏好。
 * 磁盘图片解析统一在 [ioDispatcher] 执行，不在状态组装或主线程触发同步磁盘探测。
 */
class ThemeLibraryViewModel : ViewModel {
    private val libraryRepository: ThemeLibraryRepository
    private val assetRepository: ThemeAssetRepository
    private val highTextContrastEnabled: StateFlow<Boolean>
    private val newThemeId: () -> String
    private val clock: () -> Long
    private val cleanupScope: CoroutineScope
    private val ioDispatcher: CoroutineDispatcher

    private val logger = Logger.getLogger("ThemeLibraryVM")
    private val mutationMutex = Mutex()
    private val compareLock = Any()
    private val compareRequestSeq = AtomicLong(0L)
    private var compareSnapshot: ThemeAssetSnapshot? = null
    @Volatile
    private var cleared = false

    private val switchChannel = Channel<String>(Channel.UNLIMITED)
    private val pendingSwitchCount = AtomicInteger(0)

    private val _resolvedAssets = MutableStateFlow<Map<ThemeImageReference, File>>(emptyMap())
    private val _localState = MutableStateFlow(LocalUiState())
    private val _events = Channel<ThemeLibraryEvent>(Channel.BUFFERED)
    val events: Flow<ThemeLibraryEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<ThemeLibraryUiState>

    constructor(
        libraryRepository: ThemeLibraryRepository,
        assetRepository: ThemeAssetRepository,
        highTextContrastEnabled: StateFlow<Boolean> = MutableStateFlow(false),
        newThemeId: () -> String = { "custom_${UUID.randomUUID()}" },
        clock: () -> Long = { System.currentTimeMillis() },
    ) : super() {
        this.libraryRepository = libraryRepository
        this.assetRepository = assetRepository
        this.highTextContrastEnabled = highTextContrastEnabled
        this.newThemeId = newThemeId
        this.clock = clock
        this.cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        this.ioDispatcher = Dispatchers.IO
        this.uiState = createUiStateFlow()
        startSession()
    }

    internal constructor(
        libraryRepository: ThemeLibraryRepository,
        assetRepository: ThemeAssetRepository,
        highTextContrastEnabled: StateFlow<Boolean> = MutableStateFlow(false),
        newThemeId: () -> String = { "custom_${UUID.randomUUID()}" },
        clock: () -> Long = { System.currentTimeMillis() },
        viewModelScope: CoroutineScope,
        cleanupScope: CoroutineScope = viewModelScope,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : super(viewModelScope) {
        this.libraryRepository = libraryRepository
        this.assetRepository = assetRepository
        this.highTextContrastEnabled = highTextContrastEnabled
        this.newThemeId = newThemeId
        this.clock = clock
        this.cleanupScope = cleanupScope
        this.ioDispatcher = ioDispatcher
        this.uiState = createUiStateFlow()
        startSession()
    }

    private fun createUiStateFlow(): StateFlow<ThemeLibraryUiState> {
        val initial = buildUiState(
            loadState = libraryRepository.loadState.value,
            library = libraryRepository.library.value,
            highContrast = highTextContrastEnabled.value,
            resolvedAssets = _resolvedAssets.value,
            local = _localState.value,
        )
        return combine(
            libraryRepository.loadState,
            libraryRepository.library,
            highTextContrastEnabled,
            _resolvedAssets,
            _localState,
        ) { loadState, library, highContrast, resolvedAssets, local ->
            buildUiState(loadState, library, highContrast, resolvedAssets, local)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = initial,
        )
    }

    private fun startSession() {
        libraryRepository.start()
        viewModelScope.launch {
            processSwitchQueue()
        }
        viewModelScope.launch {
            observeAndResolveAssets()
        }
    }

    private suspend fun observeAndResolveAssets() {
        combine(
            libraryRepository.loadState,
            libraryRepository.library,
            highTextContrastEnabled,
        ) { loadState, library, highContrast ->
            if (loadState is ThemeLibraryLoadState.Ready && !highContrast) {
                library.referencedAssets()
            } else {
                emptySet()
            }
        }
            .distinctUntilChanged()
            .collectLatest { refs ->
                if (refs.isEmpty()) {
                    _resolvedAssets.value = emptyMap()
                } else {
                    val resolved = withContext(ioDispatcher) {
                        refs.mapNotNull { ref -> assetRepository.resolve(ref)?.let { ref to it } }.toMap()
                    }
                    _resolvedAssets.value = resolved
                }
            }
    }

    fun retryLoad() {
        val currentLoadState = libraryRepository.loadState.value
        if (currentLoadState is ThemeLibraryLoadState.Ready || _localState.value.isRetryingLoad) {
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isRetryingLoad = true) }
            try {
                libraryRepository.retryLoad()
            } finally {
                _localState.update { it.copy(isRetryingLoad = false) }
            }
        }
    }

    fun selectTheme(themeId: String) {
        val readyLibrary = readyLibraryOrNull() ?: return
        if (readyLibrary.findTheme(themeId) == null) {
            _localState.update {
                it.copy(
                    switchError = ThemeLibrarySwitchError(themeId, ThemeLibraryErrorReason.THEME_NOT_FOUND),
                )
            }
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
            return
        }
        // 只有在当前无待处理切换时点中已启用项，才跳过重复写盘；A->B->A 末次 A 不得丢弃。
        if (pendingSwitchCount.get() == 0 && readyLibrary.activeThemeId == themeId) {
            return
        }
        pendingSwitchCount.incrementAndGet()
        _localState.update { it.copy(pendingSwitchThemeId = themeId, switchError = null) }
        switchChannel.trySend(themeId)
    }

    fun retrySwitch() {
        val targetId = _localState.value.switchError?.themeId ?: return
        selectTheme(targetId)
    }

    fun clearSwitchError() {
        _localState.update { it.copy(switchError = null) }
    }

    fun setAppearanceMode(mode: ThemeModePreference) {
        if (readyLibraryOrNull() == null) return
        launchMutation {
            // 在同一把变更锁内检查最新已提交外观模式，既避免空闲重复写盘，又不丢排队后的回切请求。
            if (libraryRepository.library.value.appearanceMode == mode) {
                return@launchMutation
            }
            val result = libraryRepository.update { current ->
                if (current.appearanceMode == mode) current else current.copy(appearanceMode = mode)
            }
            if (result.isFailure) {
                logger.warning("appearance mode update failed")
                _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SAVE_FAILED))
            }
        }
    }

    fun setPreviewPage(page: ThemePreviewPage) {
        _localState.update { it.copy(previewPage = page) }
    }

    fun setPreviewModeOverride(mode: ThemeMode?) {
        _localState.update { it.copy(previewModeOverride = mode) }
    }

    fun renameTheme(themeId: String, newName: String) {
        if (readyLibraryOrNull() == null) return
        if (themeId == BUILTIN_THEME_ID) {
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.BUILTIN_PROTECTED, themeId))
            return
        }
        val validation = validateThemeDisplayName(newName)
        if (!validation.isValid) {
            val reason = when (validation.error) {
                ThemeTextValidationError.REQUIRED -> ThemeLibraryErrorReason.NAME_REQUIRED
                ThemeTextValidationError.TOO_LONG -> ThemeLibraryErrorReason.NAME_TOO_LONG
                ThemeTextValidationError.CONTROL_CHARACTERS -> ThemeLibraryErrorReason.NAME_INVALID_CHARACTERS
                null -> ThemeLibraryErrorReason.NAME_REQUIRED
            }
            _events.trySend(ThemeLibraryEvent.Error(reason, themeId))
            return
        }
        val alias = validation.normalizedName!!
        launchMutation {
            var missing = false
            val result = libraryRepository.update { current ->
                if (current.findTheme(themeId) == null) {
                    missing = true
                    current
                } else {
                    current.renameTheme(themeId, alias)
                }
            }
            when {
                missing -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
                result.isFailure -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SAVE_FAILED, themeId))
                else -> _events.send(ThemeLibraryEvent.Renamed)
            }
        }
    }

    fun duplicateTheme(themeId: String, newName: String? = null) {
        val readyLibrary = readyLibraryOrNull() ?: return
        if (themeId == BUILTIN_THEME_ID) {
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.BUILTIN_PROTECTED, themeId))
            return
        }
        val source = readyLibrary.findTheme(themeId)
        if (source == null) {
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
            return
        }
        val resolvedName = if (newName != null) {
            val validation = validateThemeDisplayName(newName)
            if (!validation.isValid) {
                val reason = when (validation.error) {
                    ThemeTextValidationError.REQUIRED -> ThemeLibraryErrorReason.NAME_REQUIRED
                    ThemeTextValidationError.TOO_LONG -> ThemeLibraryErrorReason.NAME_TOO_LONG
                    ThemeTextValidationError.CONTROL_CHARACTERS -> ThemeLibraryErrorReason.NAME_INVALID_CHARACTERS
                    null -> ThemeLibraryErrorReason.NAME_REQUIRED
                }
                _events.trySend(ThemeLibraryEvent.Error(reason, themeId))
                return
            }
            validation.normalizedName!!
        } else {
            val existing = readyLibrary.installedThemes.map { it.displayName }
            suggestDuplicateThemeName(source.displayName, existing) ?: source.displayName
        }

        launchMutation {
            var missing = false
            val generatedId = newThemeId()
            val timestamp = clock()
            val result = libraryRepository.update { current ->
                if (current.findTheme(themeId) == null) {
                    missing = true
                    current
                } else {
                    current.duplicateTheme(
                        themeId = themeId,
                        newThemeId = generatedId,
                        installedAt = timestamp,
                        displayName = resolvedName,
                    )
                }
            }
            when {
                missing -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
                result.isFailure -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SAVE_FAILED, themeId))
                else -> _events.send(ThemeLibraryEvent.Duplicated(generatedId))
            }
        }
    }

    fun restoreOriginal(themeId: String) {
        if (readyLibraryOrNull() == null) return
        if (themeId == BUILTIN_THEME_ID) {
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.BUILTIN_PROTECTED, themeId))
            return
        }
        launchMutation {
            var missing = false
            val result = libraryRepository.update { current ->
                if (current.findTheme(themeId) == null) {
                    missing = true
                    current
                } else {
                    current.restoreOriginal(themeId)
                }
            }
            when {
                missing -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
                result.isFailure -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SAVE_FAILED, themeId))
                else -> _events.send(ThemeLibraryEvent.OriginalRestored)
            }
        }
    }

    fun deleteTheme(themeId: String) {
        if (readyLibraryOrNull() == null) return
        if (themeId == BUILTIN_THEME_ID) {
            _events.trySend(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.BUILTIN_PROTECTED, themeId))
            return
        }
        launchMutation {
            var missing = false
            var fellBackToBuiltin = false
            val result = libraryRepository.update { current ->
                if (current.findTheme(themeId) == null) {
                    missing = true
                    current
                } else {
                    fellBackToBuiltin = current.activeThemeId == themeId
                    current.deleteTheme(themeId)
                }
            }
            when {
                missing -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
                result.isFailure -> _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SAVE_FAILED, themeId))
                else -> _events.send(ThemeLibraryEvent.Deleted(themeId, fellBackToBuiltin))
            }
        }
    }

    fun openCompareOriginal(themeId: String) {
        if (readyLibraryOrNull() == null) return
        val requestId = compareRequestSeq.incrementAndGet()
        viewModelScope.launch {
            val snapshot = runCatching { libraryRepository.acquireAssetSnapshot() }.getOrNull()
                ?: return@launch
            val theme = snapshot.library.findTheme(themeId)
            val (accepted, previous) = synchronized(compareLock) {
                if (cleared || compareRequestSeq.get() != requestId || theme == null) {
                    false to null
                } else {
                    true to compareSnapshot.also { compareSnapshot = snapshot }
                }
            }
            if (!accepted || theme == null) {
                withContext(NonCancellable) { snapshot.release() }
                if (theme == null && !cleared && compareRequestSeq.get() == requestId) {
                    _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, themeId))
                }
                return@launch
            }
            previous?.let { withContext(NonCancellable) { it.release() } }

            val effective = theme.effectiveVisuals()
            val needed = theme.original.referencedAssets() + effective.referencedAssets()
            val highContrast = highTextContrastEnabled.value
            val cachedAssets = if (highContrast) {
                emptyMap()
            } else {
                _resolvedAssets.value.filterKeys { it in needed }
            }
            val stillValidBeforeResolve = synchronized(compareLock) {
                !cleared && compareRequestSeq.get() == requestId && compareSnapshot === snapshot
            }
            if (!stillValidBeforeResolve) return@launch

            val initialCompareState = ThemeCompareState(
                themeId = theme.id,
                displayName = theme.displayName,
                originalDisplayName = theme.originalDisplayName,
                publicInfo = theme.publicInfo,
                originalVisuals = theme.original,
                effectiveVisuals = effective,
                overrides = theme.overrides,
                hasVisualOverrides = theme.hasVisualOverrides,
                assetFiles = cachedAssets,
            )
            _localState.update { it.copy(comparingOriginal = initialCompareState) }

            if (!highContrast) {
                val missing = needed.filterNot { it in cachedAssets }
                if (missing.isNotEmpty()) {
                    val extraAssets = withContext(ioDispatcher) {
                        missing.mapNotNull { ref -> assetRepository.resolve(ref)?.let { ref to it } }.toMap()
                    }
                    val stillValidAfterResolve = synchronized(compareLock) {
                        !cleared && compareRequestSeq.get() == requestId && compareSnapshot === snapshot
                    }
                    if (!stillValidAfterResolve) return@launch
                    if (extraAssets.isNotEmpty()) {
                        _localState.update { local ->
                            val existing = local.comparingOriginal ?: return@update local
                            if (existing.themeId != theme.id) return@update local
                            local.copy(
                                comparingOriginal = existing.copy(
                                    assetFiles = existing.assetFiles + extraAssets,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun closeCompareOriginal() {
        val detached = synchronized(compareLock) {
            compareRequestSeq.incrementAndGet()
            compareSnapshot.also { compareSnapshot = null }
        }
        _localState.update { it.copy(comparingOriginal = null) }
        if (detached != null) {
            cleanupScope.launch(NonCancellable) {
                detached.release()
            }
        }
    }

    /** 供 ThemeShowcase / 预览在后台线程按需解析正式背景图文件。 */
    suspend fun resolveAssetFile(reference: ThemeImageReference): File? =
        withContext(ioDispatcher) {
            assetRepository.resolve(reference)
        }

    override fun onCleared() {
        val detached = synchronized(compareLock) {
            cleared = true
            compareRequestSeq.incrementAndGet()
            compareSnapshot.also { compareSnapshot = null }
        }
        switchChannel.close()
        if (detached != null) {
            cleanupScope.launch(NonCancellable) {
                detached.release()
            }
        }
    }

    private suspend fun processSwitchQueue() {
        for (targetId in switchChannel) {
            var targetMissing = false
            val result = libraryRepository.update { current ->
                if (current.findTheme(targetId) == null) {
                    targetMissing = true
                    current
                } else {
                    current.withActiveTheme(targetId)
                }
            }
            val remaining = pendingSwitchCount.decrementAndGet().coerceAtLeast(0)
            when {
                targetMissing -> {
                    _localState.update {
                        it.copy(
                            pendingSwitchThemeId = if (remaining == 0) null else it.pendingSwitchThemeId,
                            switchError = ThemeLibrarySwitchError(
                                themeId = targetId,
                                reason = ThemeLibraryErrorReason.THEME_NOT_FOUND,
                            ),
                        )
                    }
                    _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.THEME_NOT_FOUND, targetId))
                }
                result.isFailure -> {
                    logger.warning("theme switch failed theme_id=$targetId")
                    _localState.update {
                        it.copy(
                            pendingSwitchThemeId = if (remaining == 0) null else it.pendingSwitchThemeId,
                            switchError = ThemeLibrarySwitchError(
                                themeId = targetId,
                                reason = ThemeLibraryErrorReason.SWITCH_FAILED,
                            ),
                        )
                    }
                    _events.send(ThemeLibraryEvent.Error(ThemeLibraryErrorReason.SWITCH_FAILED, targetId))
                }
                else -> {
                    _localState.update {
                        it.copy(
                            pendingSwitchThemeId = if (remaining == 0) null else it.pendingSwitchThemeId,
                            switchError = null,
                        )
                    }
                }
            }
        }
    }

    private fun launchMutation(block: suspend () -> Unit) {
        viewModelScope.launch {
            mutationMutex.withLock {
                _localState.update { it.copy(isMutating = true) }
                try {
                    block()
                } finally {
                    _localState.update { it.copy(isMutating = false) }
                }
            }
        }
    }

    private fun readyLibraryOrNull(): ThemeLibrary? {
        val state = libraryRepository.loadState.value
        return (state as? ThemeLibraryLoadState.Ready)?.library
    }

    private fun buildUiState(
        loadState: ThemeLibraryLoadState,
        library: ThemeLibrary,
        highContrast: Boolean,
        resolvedAssets: Map<ThemeImageReference, File>,
        local: LocalUiState,
    ): ThemeLibraryUiState {
        return when (loadState) {
            ThemeLibraryLoadState.Loading -> ThemeLibraryUiState.Loading
            is ThemeLibraryLoadState.Failed -> ThemeLibraryUiState.Failed(
                failure = loadState.failure,
                isRetrying = local.isRetryingLoad,
                highTextContrastEnabled = highContrast,
            )
            is ThemeLibraryLoadState.Ready -> {
                val activeId = library.activeTheme().id
                val items = library.installedThemes.map { theme ->
                    theme.toLibraryItem(isSelected = theme.id == activeId)
                }
                val activeItem = items.firstOrNull { it.id == activeId } ?: items.first()
                ThemeLibraryUiState.Ready(
                    activeThemeId = activeId,
                    appearanceMode = library.appearanceMode,
                    readingPreferences = library.readingPreferences,
                    previewPage = local.previewPage,
                    previewModeOverride = local.previewModeOverride,
                    highTextContrastEnabled = highContrast,
                    themes = items,
                    activeTheme = activeItem,
                    showFirstUseGuide = items.size == 1 && items.first().isBuiltin,
                    pendingSwitchThemeId = local.pendingSwitchThemeId,
                    switchError = local.switchError,
                    comparingOriginal = local.comparingOriginal,
                    assetFiles = if (highContrast) emptyMap() else resolvedAssets,
                    isMutating = local.isMutating,
                )
            }
        }
    }

    private fun InstalledTheme.toLibraryItem(isSelected: Boolean): ThemeLibraryItem {
        val isBuiltin = id == BUILTIN_THEME_ID
        val effective = effectiveVisuals()
        return ThemeLibraryItem(
            id = id,
            displayName = displayName,
            originalDisplayName = originalDisplayName,
            publicInfo = publicInfo,
            source = source,
            installedAt = installedAt,
            revision = revision,
            isBuiltin = isBuiltin,
            isSelected = isSelected,
            hasVisualOverrides = hasVisualOverrides,
            effectiveVisuals = effective,
            originalVisuals = original,
            availableActions = ThemeCardActions(
                canOpenReadingPreferences = isBuiltin,
                canCreateFromBuiltin = isBuiltin,
                canEdit = !isBuiltin,
                canViewOriginal = !isBuiltin && hasVisualOverrides,
                canRestoreOriginal = !isBuiltin && hasVisualOverrides,
                canRename = !isBuiltin,
                canDuplicate = !isBuiltin,
                canExportOrShare = !isBuiltin,
                canDelete = !isBuiltin,
            ),
        )
    }

    private data class LocalUiState(
        val previewPage: ThemePreviewPage = ThemePreviewPage.CONVERSATIONS,
        val previewModeOverride: ThemeMode? = null,
        val pendingSwitchThemeId: String? = null,
        val switchError: ThemeLibrarySwitchError? = null,
        val comparingOriginal: ThemeCompareState? = null,
        val isMutating: Boolean = false,
        val isRetryingLoad: Boolean = false,
    )
}
