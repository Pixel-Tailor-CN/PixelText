package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CONVERSATION_DETAIL_TEXT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAvatarShape
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundScope
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeChromeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeContrastLevel
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeDetailColorField
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeFabColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeFabShape
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeListColorField
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeOverridesMergeResult
import vip.mystery0.pixel.text.domain.theme.ThemePaletteStyle
import vip.mystery0.pixel.text.domain.theme.ThemePreviewPage
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSaveConflictField
import vip.mystery0.pixel.text.domain.theme.ThemeShapes
import vip.mystery0.pixel.text.domain.theme.ThemeShapesOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.ThemeTextOverride
import vip.mystery0.pixel.text.domain.theme.ThemeToggleOverride
import vip.mystery0.pixel.text.domain.theme.ThemeTypographyOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.allSlotImageReferences
import vip.mystery0.pixel.text.domain.theme.countOverrideChanges
import vip.mystery0.pixel.text.domain.theme.countReadingChanges
import vip.mystery0.pixel.text.domain.theme.countVisualChanges
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.mergeReadingPreferences
import vip.mystery0.pixel.text.domain.theme.normalizeArgbString
import vip.mystery0.pixel.text.domain.theme.normalizeBlurRadiusDp
import vip.mystery0.pixel.text.domain.theme.normalizeGradientAngle
import vip.mystery0.pixel.text.domain.theme.normalizeScrimOpacity
import vip.mystery0.pixel.text.domain.theme.normalizeThemeInputPlaceholder
import vip.mystery0.pixel.text.domain.theme.normalizedOrNull
import vip.mystery0.pixel.text.domain.theme.replacingBackgroundAssets
import vip.mystery0.pixel.text.domain.theme.suggestDuplicateThemeName
import vip.mystery0.pixel.text.domain.theme.takeUnicodeCodePoints
import vip.mystery0.pixel.text.domain.theme.validateThemeMetadata
import vip.mystery0.pixel.text.domain.theme.withSeedVisual
import vip.mystery0.pixel.text.viewmodel.theme.ThemeAssetSnapshotHolder
import vip.mystery0.pixel.text.viewmodel.theme.ThemeCompareState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorConflictState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorCreationPhotoState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorErrorReason
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorEvent
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorMetadataState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorUiState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImageColorExtractionResult
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImageColorExtractor
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickPurpose
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImagePickToken

/**
 * 主题创建与编辑共享草稿状态机。
 *
 * - 创建流（图片/颜色/已有主题）和编辑流共用同一套草稿与预览状态；
 * - 从图片创建默认仅取色，勾选「同时用作背景」才生成草稿，关闭或取消立即回收；
 * - 保存经仓库 `updateWithAssets` 统一发布与原子提交，失败保留草稿可重试，冲突与删目标明确分流；
 * - 磁盘图片解析与草稿删除统一调度到 [ioDispatcher]，状态组装不在主线程执行同步文件探测。
 */
class ThemeEditorViewModel : ViewModel {
    private val libraryRepository: ThemeLibraryRepository
    private val assetRepository: ThemeAssetRepository
    private val colorExtractor: ThemeImageColorExtractor
    private val highTextContrastEnabled: StateFlow<Boolean>
    private val newThemeId: () -> String
    private val clock: () -> Long
    private val cleanupScope: CoroutineScope
    private val ioDispatcher: CoroutineDispatcher

    private val logger = Logger.getLogger("ThemeEditorVM")
    private val snapshotHolder = ThemeAssetSnapshotHolder()
    private val pickSeq = AtomicLong(0L)
    private val draftSeq = AtomicLong(0L)
    private val sessionEpoch = AtomicLong(0L)

    private var observeLibraryJob: Job? = null
    private var sessionSyncJob: Job? = null
    private var sessionSyncRequested = false
    private var resolveAssetsJob: Job? = null
    private var currentLaunchSpec: ThemeEditorLaunchSpec? = null
    private var session: InternalSession? = null

    private val draftLock = Any()
    private val draftImages = linkedMapOf<ThemeImageReference, DraftEntry>()
    private var resolvedFormalAssets: Map<ThemeImageReference, File> = emptyMap()
    private var resolvedFormalKeys: Set<ThemeImageReference> = emptySet()
    private var resolvingFormalKeys: Set<ThemeImageReference> = emptySet()

    private val activePickTokens = mutableMapOf<PickSlotKey, Long>()
    private val pickJobs = mutableMapOf<PickSlotKey, Job>()

    private val _uiState = MutableStateFlow<ThemeEditorUiState>(ThemeEditorUiState.Idle)
    val uiState: StateFlow<ThemeEditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<ThemeEditorEvent>(Channel.BUFFERED)
    val events: Flow<ThemeEditorEvent> = _events.receiveAsFlow()

    constructor(
        libraryRepository: ThemeLibraryRepository,
        assetRepository: ThemeAssetRepository,
        colorExtractor: ThemeImageColorExtractor,
        highTextContrastEnabled: StateFlow<Boolean> = MutableStateFlow(false),
        initialLaunchSpec: ThemeEditorLaunchSpec? = null,
        newThemeId: () -> String = { "custom_${UUID.randomUUID()}" },
        clock: () -> Long = { System.currentTimeMillis() },
    ) : super() {
        this.libraryRepository = libraryRepository
        this.assetRepository = assetRepository
        this.colorExtractor = colorExtractor
        this.highTextContrastEnabled = highTextContrastEnabled
        this.newThemeId = newThemeId
        this.clock = clock
        this.cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        this.ioDispatcher = Dispatchers.IO
        observeHighContrast()
        initialLaunchSpec?.let(::start)
    }

    internal constructor(
        libraryRepository: ThemeLibraryRepository,
        assetRepository: ThemeAssetRepository,
        colorExtractor: ThemeImageColorExtractor,
        highTextContrastEnabled: StateFlow<Boolean> = MutableStateFlow(false),
        initialLaunchSpec: ThemeEditorLaunchSpec? = null,
        newThemeId: () -> String = { "custom_${UUID.randomUUID()}" },
        clock: () -> Long = { System.currentTimeMillis() },
        viewModelScope: CoroutineScope,
        cleanupScope: CoroutineScope = viewModelScope,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : super(viewModelScope) {
        this.libraryRepository = libraryRepository
        this.assetRepository = assetRepository
        this.colorExtractor = colorExtractor
        this.highTextContrastEnabled = highTextContrastEnabled
        this.newThemeId = newThemeId
        this.clock = clock
        this.cleanupScope = cleanupScope
        this.ioDispatcher = ioDispatcher
        observeHighContrast()
        initialLaunchSpec?.let(::start)
    }

    private fun observeHighContrast() {
        viewModelScope.launch {
            highTextContrastEnabled.collect { enabled ->
                if (enabled) {
                    resolveAssetsJob?.cancel()
                    resolvedFormalAssets = emptyMap()
                    resolvedFormalKeys = emptySet()
                    resolvingFormalKeys = emptySet()
                }
                publishReadyState(rebaseIfClean = false)
            }
        }
    }

    fun start(launchSpec: ThemeEditorLaunchSpec) {
        if (snapshotHolder.released) return
        currentLaunchSpec = launchSpec
        val epoch = sessionEpoch.incrementAndGet()
        cancelAllPicks()
        resolveAssetsJob?.cancel()
        resolvedFormalAssets = emptyMap()
        resolvedFormalKeys = emptySet()
        resolvingFormalKeys = emptySet()
        discardUnusedDraftImages(emptySet())
        session = null
        observeLibraryJob?.cancel()
        sessionSyncJob?.cancel()
        sessionSyncRequested = false
        _uiState.value = ThemeEditorUiState.Loading

        viewModelScope.launch {
            withContext(ioDispatcher) {
                assetRepository.cleanStaleDrafts()
            }
            val loaded = libraryRepository.ensureLoaded()
            if (loaded.isFailure) {
                val failure = (libraryRepository.loadState.value as? ThemeLibraryLoadState.Failed)?.failure
                if (sessionEpoch.get() == epoch && !snapshotHolder.released) {
                    _uiState.value = ThemeEditorUiState.LoadFailed(
                        reason = ThemeEditorErrorReason.LIBRARY_LOAD_FAILED,
                        libraryFailure = failure,
                    )
                }
                return@launch
            }
            val snapshot = runCatching { libraryRepository.acquireAssetSnapshot() }.getOrElse {
                val failure = (libraryRepository.loadState.value as? ThemeLibraryLoadState.Failed)?.failure
                if (sessionEpoch.get() == epoch && !snapshotHolder.released) {
                    _uiState.value = ThemeEditorUiState.LoadFailed(
                        reason = ThemeEditorErrorReason.LIBRARY_LOAD_FAILED,
                        libraryFailure = failure,
                    )
                }
                return@launch
            }
            if (snapshotHolder.released || sessionEpoch.get() != epoch) {
                withContext(NonCancellable) { snapshot.release() }
                return@launch
            }

            val createdSession = buildInitialSession(launchSpec, snapshot.library)
            if (createdSession == null) {
                withContext(NonCancellable) { snapshot.release() }
                if (sessionEpoch.get() == epoch && !snapshotHolder.released) {
                    _uiState.value = ThemeEditorUiState.LoadFailed(
                        reason = ThemeEditorErrorReason.SOURCE_THEME_MISSING,
                    )
                }
                return@launch
            }

            val swap = snapshotHolder.adoptOrRelease(snapshot) {
                !snapshotHolder.released && sessionEpoch.get() == epoch
            }
            swap.snapshotToRelease?.let { old ->
                withContext(NonCancellable) { old.release() }
            }
            if (!swap.adopted) {
                return@launch
            }

            session = createdSession
            publishReadyState(rebaseIfClean = false)
            startObservingLibrary(epoch)

            if (launchSpec is ThemeEditorLaunchSpec.CreateFromImage && !launchSpec.initialSourceUri.isNullOrBlank()) {
                pickCreationPhoto(launchSpec.initialSourceUri)
            }
        }
    }

    fun retryLoad() {
        val spec = currentLaunchSpec ?: return
        viewModelScope.launch {
            if (libraryRepository.loadState.value is ThemeLibraryLoadState.Failed) {
                libraryRepository.retryLoad()
            }
            start(spec)
        }
    }

    private fun buildInitialSession(
        spec: ThemeEditorLaunchSpec,
        library: ThemeLibrary,
    ): InternalSession? {
        val existingNames = library.installedThemes.map { it.displayName }
        val baseReading = library.readingPreferences.normalized()
        return when (spec) {
            is ThemeEditorLaunchSpec.CreateFromImage -> InternalSession(
                mode = SessionMode.Creation(
                    source = ThemeSource.CREATED,
                    initialTemplate = ThemeVisuals(),
                    draftVisuals = ThemeVisuals(),
                    photoState = CreationPhotoInternal(
                        hasExtractedOnce = false,
                        sourceUri = null,
                        extractedSeedColor = null,
                        thumbnailBytes = null,
                        useAsBackground = false,
                        backgroundDraftRef = null,
                        isExtractingColor = false,
                        isPreparingBackground = false,
                        photoError = null,
                    ),
                ),
                baseReadingPreferences = baseReading,
                draftReadingPreferences = baseReading,
                latestObservedReadingPreferences = baseReading,
                existingDisplayNames = existingNames,
                section = ThemeEditorSection.GLOBAL,
            )
            is ThemeEditorLaunchSpec.CreateFromColor -> {
                val initial = spec.initialSeedColor?.let { ThemeVisuals().withSeedVisual(it) } ?: ThemeVisuals()
                InternalSession(
                    mode = SessionMode.Creation(
                        source = ThemeSource.CREATED,
                        initialTemplate = ThemeVisuals(),
                        draftVisuals = initial,
                        photoState = null,
                    ),
                    baseReadingPreferences = baseReading,
                    draftReadingPreferences = baseReading,
                    latestObservedReadingPreferences = baseReading,
                    existingDisplayNames = existingNames,
                    section = ThemeEditorSection.GLOBAL,
                )
            }
            is ThemeEditorLaunchSpec.CreateFromExisting -> {
                val sourceTheme = library.findTheme(spec.sourceThemeId) ?: return null
                val template = sourceTheme.effectiveVisuals().toIndependentOriginal()
                InternalSession(
                    mode = SessionMode.Creation(
                        source = ThemeSource.CREATED,
                        initialTemplate = template,
                        draftVisuals = template,
                        photoState = null,
                    ),
                    baseReadingPreferences = baseReading,
                    draftReadingPreferences = baseReading,
                    latestObservedReadingPreferences = baseReading,
                    existingDisplayNames = existingNames,
                    section = ThemeEditorSection.GLOBAL,
                )
            }
            is ThemeEditorLaunchSpec.EditInstalled -> {
                val theme = library.findTheme(spec.themeId) ?: return null
                if (theme.id == BUILTIN_THEME_ID) {
                    InternalSession(
                        mode = SessionMode.EditBuiltin(
                            baseVisuals = theme.original,
                            draftVisuals = theme.original,
                        ),
                        baseReadingPreferences = baseReading,
                        draftReadingPreferences = baseReading,
                        latestObservedReadingPreferences = baseReading,
                        existingDisplayNames = existingNames,
                        section = spec.initialSection,
                        isTargetActive = library.activeThemeId == BUILTIN_THEME_ID,
                    )
                } else {
                    InternalSession(
                        mode = SessionMode.EditExisting(
                            themeId = theme.id,
                            displayName = theme.displayName,
                            originalDisplayName = theme.originalDisplayName,
                            publicInfo = theme.publicInfo,
                            baseRevision = theme.revision,
                            original = theme.original,
                            baseOverrides = theme.overrides,
                            draftOverrides = theme.overrides,
                        ),
                        baseReadingPreferences = baseReading,
                        draftReadingPreferences = baseReading,
                        latestObservedReadingPreferences = baseReading,
                        existingDisplayNames = existingNames,
                        section = spec.initialSection,
                        isTargetActive = library.activeThemeId == theme.id,
                    )
                }
            }
        }
    }

    private fun startObservingLibrary(epoch: Long) {
        observeLibraryJob?.cancel()
        observeLibraryJob = viewModelScope.launch {
            libraryRepository.library.collect { library ->
                if (sessionEpoch.get() != epoch || snapshotHolder.released) return@collect
                val current = session ?: return@collect
                current.existingDisplayNames = library.installedThemes.map { it.displayName }

                // 仅同步尚未在编辑器中改动过的阅读偏好字段，避免覆盖用户本地修改或丢失并发冲突检测。
                rebaseUntouchedReadingPreferences(current, library.readingPreferences)

                when (val mode = current.mode) {
                    is SessionMode.EditBuiltin -> {
                        current.isTargetActive = library.activeThemeId == BUILTIN_THEME_ID
                        publishReadyState(rebaseIfClean = false)
                    }
                    is SessionMode.EditExisting -> {
                        val latest = library.findTheme(mode.themeId)
                        if (latest == null) {
                            current.isTargetMissing = true
                            current.isTargetActive = false
                            publishReadyState(rebaseIfClean = false)
                            return@collect
                        }
                        current.isTargetMissing = false
                        current.isTargetActive = library.activeThemeId == mode.themeId
                        if (mode.displayName != latest.displayName) {
                            mode.displayName = latest.displayName
                        }
                        val cleanVisualDraft = mode.draftOverrides == mode.baseOverrides &&
                            !hasActiveBackgroundPick()
                        if (latest.revision != mode.baseRevision && cleanVisualDraft && !current.isSaving) {
                            requestCleanSessionRebase(epoch, mode.themeId)
                        } else {
                            publishReadyState(rebaseIfClean = false)
                        }
                    }
                    is SessionMode.Creation -> {
                        publishReadyState(rebaseIfClean = false)
                    }
                }
            }
        }
    }

    private fun rebaseUntouchedReadingPreferences(
        current: InternalSession,
        latestRaw: ReadingPreferences,
    ) {
        val latest = latestRaw.normalized()
        current.latestObservedReadingPreferences = latest

        val base = current.baseReadingPreferences
        val draft = current.draftReadingPreferences
        var nextBase = base
        var nextDraft = draft

        if (draft.showSimInfo == base.showSimInfo && base.showSimInfo != latest.showSimInfo) {
            nextBase = nextBase.copy(showSimInfo = latest.showSimInfo)
            nextDraft = nextDraft.copy(showSimInfo = latest.showSimInfo)
        }
        if (draft.inputPlaceholder == base.inputPlaceholder && base.inputPlaceholder != latest.inputPlaceholder) {
            nextBase = nextBase.copy(inputPlaceholder = latest.inputPlaceholder)
            nextDraft = nextDraft.copy(inputPlaceholder = latest.inputPlaceholder)
        }
        if (draft.textScale == base.textScale && base.textScale != latest.textScale) {
            nextBase = nextBase.copy(textScale = latest.textScale)
            nextDraft = nextDraft.copy(textScale = latest.textScale)
        }
        current.baseReadingPreferences = nextBase
        current.draftReadingPreferences = nextDraft
    }

    private fun requestCleanSessionRebase(epoch: Long, themeId: String) {
        sessionSyncRequested = true
        if (sessionSyncJob?.isActive == true) return
        sessionSyncJob = viewModelScope.launch {
            while (sessionSyncRequested && sessionEpoch.get() == epoch && !snapshotHolder.released) {
                sessionSyncRequested = false
                val newSnapshot = runCatching { libraryRepository.acquireAssetSnapshot() }.getOrNull() ?: continue
                val theme = newSnapshot.library.findTheme(themeId)
                if (theme == null) {
                    withContext(NonCancellable) { newSnapshot.release() }
                    val s = session
                    if (s != null && sessionEpoch.get() == epoch) {
                        s.isTargetMissing = true
                        s.isTargetActive = false
                        publishReadyState(rebaseIfClean = false)
                    }
                    continue
                }
                val swap = snapshotHolder.adoptOrRelease(newSnapshot) {
                    val s = session
                    val mode = s?.mode as? SessionMode.EditExisting ?: return@adoptOrRelease false
                    !snapshotHolder.released &&
                        sessionEpoch.get() == epoch &&
                        !s.isSaving &&
                        !s.isTargetMissing &&
                        mode.themeId == themeId &&
                        mode.draftOverrides == mode.baseOverrides &&
                        !hasActiveBackgroundPick()
                }
                if (swap.adopted) {
                    val s = session!!
                    val mode = s.mode as SessionMode.EditExisting
                    mode.displayName = theme.displayName
                    mode.originalDisplayName = theme.originalDisplayName
                    mode.publicInfo = theme.publicInfo
                    mode.baseRevision = theme.revision
                    mode.original = theme.original
                    mode.baseOverrides = theme.overrides
                    mode.draftOverrides = theme.overrides
                    s.isTargetActive = newSnapshot.library.activeThemeId == theme.id
                    discardUnusedDraftImages(emptySet())
                    publishReadyState(rebaseIfClean = false)
                }
                swap.snapshotToRelease?.let { old ->
                    withContext(NonCancellable) { old.release() }
                }
            }
        }
    }

    // region 预览与分区控制

    fun setSection(section: ThemeEditorSection) {
        val current = editableSessionOrNull(allowDuringSave = true, allowWhenTargetMissing = true) ?: return
        if (current.section == section) return
        cancelIncompatiblePicksForSection(section)
        current.section = section
        publishReadyState(rebaseIfClean = false)
    }

    fun setPreviewPage(page: ThemePreviewPage) {
        val current = editableSessionOrNull(allowDuringSave = true, allowWhenTargetMissing = true) ?: return
        if (current.previewPage == page) return
        current.previewPage = page
        publishReadyState(rebaseIfClean = false)
    }

    fun setPreviewMode(mode: ThemeMode) {
        val current = editableSessionOrNull(allowDuringSave = true, allowWhenTargetMissing = true) ?: return
        if (current.previewMode == mode) return
        // 创建向导主取色预览不随预览深浅失效；编辑器内各槽位选图及待处理令牌严格绑定模式，切换即失效。
        cancelModeBoundPicks(newMode = mode)
        current.previewMode = mode
        publishReadyState(rebaseIfClean = false)
    }

    // endregion

    // region 元信息与重名建议

    fun setName(name: String) {
        val current = editableSessionOrNull() ?: return
        current.metadata = current.metadata.copy(
            name = name,
            nameError = null,
        )
        publishReadyState(rebaseIfClean = false)
    }

    fun setAuthor(author: String) {
        val current = editableSessionOrNull() ?: return
        current.metadata = current.metadata.copy(
            author = author,
            authorError = null,
        )
        publishReadyState(rebaseIfClean = false)
    }

    fun setDescription(description: String) {
        val current = editableSessionOrNull() ?: return
        current.metadata = current.metadata.copy(
            description = description,
            descriptionError = null,
        )
        publishReadyState(rebaseIfClean = false)
    }

    fun applySuggestedName() {
        val current = editableSessionOrNull() ?: return
        val suggested = suggestDuplicateThemeName(current.metadata.name, current.existingDisplayNames) ?: return
        current.metadata = current.metadata.copy(
            name = suggested,
            nameError = null,
        )
        publishReadyState(rebaseIfClean = false)
    }

    // endregion

    // region 图片取色与背景草稿选择

    fun beginImagePick(purpose: ThemeImagePickPurpose): ThemeImagePickToken {
        val current = session
        val slot = slotKeyFor(purpose)
        val requestId = pickSeq.incrementAndGet()
        activePickTokens[slot] = requestId
        pickJobs.remove(slot)?.cancel()
        val targetId = (current?.mode as? SessionMode.EditExisting)?.themeId
            ?: if (current?.mode is SessionMode.EditBuiltin) BUILTIN_THEME_ID else null
        return ThemeImagePickToken(
            requestId = requestId,
            sessionEpoch = sessionEpoch.get(),
            targetThemeId = targetId,
            purpose = purpose,
        )
    }

    fun cancelImagePick(token: ThemeImagePickToken) {
        val slot = slotKeyFor(token.purpose)
        if (activePickTokens[slot] == token.requestId) {
            activePickTokens.remove(slot)
            pickJobs.remove(slot)?.cancel()
        }
    }

    fun submitPickedImage(token: ThemeImagePickToken, sourceUri: String) {
        if (!isTokenStillValid(token)) {
            logger.fine("ignore stale picked image token=${token.requestId}")
            return
        }
        when (val purpose = token.purpose) {
            ThemeImagePickPurpose.CreationPhoto -> launchCreationPhotoExtraction(token, sourceUri)
            is ThemeImagePickPurpose.GlobalExtractSeed -> launchSeedExtraction(token, purpose.mode, sourceUri)
            is ThemeImagePickPurpose.Background -> launchBackgroundDraftCreation(token, purpose.scope, purpose.mode, sourceUri)
        }
    }

    fun pickCreationPhoto(sourceUri: String) {
        val token = beginImagePick(ThemeImagePickPurpose.CreationPhoto)
        submitPickedImage(token, sourceUri)
    }

    fun setUseCreationPhotoAsBackground(enabled: Boolean) {
        val current = editableSessionOrNull() ?: return
        val creation = current.mode as? SessionMode.Creation ?: return
        val photo = creation.photoState ?: return

        if (!enabled) {
            cancelPick(PickSlotKey.CreationPhotoBackground)
            photo.useAsBackground = false
            photo.isPreparingBackground = false
            photo.photoError = null
            photo.backgroundDraftRef?.let {
                photo.backgroundDraftRef = null
                creation.draftVisuals = creation.draftVisuals.copy(
                    globalBackground = ThemeBackgrounds.none(),
                )
                discardUnusedDraftImages(current.allReferencedImageRefs())
            }
            publishReadyState()
            return
        }

        val uri = photo.sourceUri
        if (uri.isNullOrBlank()) {
            photo.useAsBackground = false
            val reason = photo.photoError ?: ThemeEditorErrorReason.IMAGE_UNREADABLE
            photo.photoError = reason
            publishReadyState()
            _events.trySend(ThemeEditorEvent.Error(reason))
            return
        }

        val slot = PickSlotKey.CreationPhotoBackground
        val requestId = pickSeq.incrementAndGet()
        activePickTokens[slot] = requestId
        pickJobs.remove(slot)?.cancel()
        val epoch = sessionEpoch.get()

        photo.isPreparingBackground = true
        photo.photoError = null
        publishReadyState()

        var finished = false
        var completedNormally = false
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            var pendingDraft: ThemeImageDraft? = null
            try {
                val (draft, resolvedFile) = withContext(ioDispatcher) {
                    val res = assetRepository.createDraftBackground(ThemeMode.LIGHT, uri)
                    val created = res.getOrNull()
                    pendingDraft = created
                    val file = if (created != null) assetRepository.resolve(created) else null
                    created to file
                }
                val stillValid = isActive &&
                    !snapshotHolder.released &&
                    sessionEpoch.get() == epoch &&
                    !current.isSaving &&
                    activePickTokens[slot] == requestId &&
                    session === current
                if (!stillValid) {
                    return@launch
                }
                completedNormally = true
                if (draft == null) {
                    photo.useAsBackground = false
                    photo.isPreparingBackground = false
                    photo.photoError = ThemeEditorErrorReason.IMAGE_UNREADABLE
                    publishReadyState()
                    _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_UNREADABLE))
                    return@launch
                }
                val draftRef = registerDraft(draft, resolvedFile)
                pendingDraft = null
                photo.useAsBackground = true
                photo.isPreparingBackground = false
                photo.backgroundDraftRef = draftRef
                photo.photoError = null
                creation.draftVisuals = creation.draftVisuals.copy(
                    globalBackground = ThemeBackgrounds(
                        light = ThemeBackground.image(draftRef),
                        dark = ThemeBackground.none(),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                )
                discardUnusedDraftImages(current.allReferencedImageRefs())
                publishReadyState()
            } finally {
                finished = true
                pendingDraft?.let {
                    pendingDraft = null
                    discardDraftsAsync(listOf(it))
                }
                if (activePickTokens[slot] == requestId) {
                    activePickTokens.remove(slot)
                }
                val slotEmptyOrSelf = currentJob != null && (pickJobs[slot] === currentJob || !pickJobs.containsKey(slot))
                if (currentJob != null && pickJobs[slot] === currentJob) {
                    pickJobs.remove(slot)
                }
                if (!completedNormally && slotEmptyOrSelf && photo.isPreparingBackground && session === current && !snapshotHolder.released) {
                    photo.isPreparingBackground = false
                    publishReadyState(rebaseIfClean = false)
                }
            }
        }
        if (!finished && job.isActive) {
            pickJobs[slot] = job
        }
    }

    fun extractSeedFromImage(sourceUri: String) {
        val current = editableSessionOrNull() ?: return
        val mode = current.previewMode
        val token = beginImagePick(ThemeImagePickPurpose.GlobalExtractSeed(mode))
        submitPickedImage(token, sourceUri)
    }

    fun selectBackgroundImage(scope: ThemeBackgroundScope, mode: ThemeMode, sourceUri: String) {
        val current = editableSessionOrNull() ?: return
        if (!canEditBackgroundSlot(current, scope, mode)) return
        val token = beginImagePick(ThemeImagePickPurpose.Background(scope, mode))
        submitPickedImage(token, sourceUri)
    }

    private fun launchCreationPhotoExtraction(token: ThemeImagePickToken, sourceUri: String) {
        val current = editableSessionOrNull() ?: return
        val creation = current.mode as? SessionMode.Creation ?: return
        val photo = creation.photoState ?: return
        val slot = slotKeyFor(token.purpose)

        // 换一张图前先取消可能仍在执行的旧背景生成，并清掉旧图对应的背景草稿；sourceUri 仅在取色成功后提交，避免失败 URI 污染状态。
        cancelPick(PickSlotKey.CreationPhotoBackground)
        photo.isPreparingBackground = false
        photo.isExtractingColor = true
        photo.photoError = null
        if (photo.backgroundDraftRef != null) {
            photo.backgroundDraftRef = null
            creation.draftVisuals = creation.draftVisuals.copy(globalBackground = ThemeBackgrounds.none())
            discardUnusedDraftImages(current.allReferencedImageRefs())
        }
        val shouldRebuildBackground = photo.useAsBackground
        photo.useAsBackground = false
        publishReadyState()

        var finished = false
        var completedNormally = false
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val result = runCatching { colorExtractor.extract(sourceUri) }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        ThemeImageColorExtractionResult.Unreadable
                    }
                if (!isActive || !isTokenStillValid(token)) {
                    return@launch
                }
                completedNormally = true
                photo.isExtractingColor = false
                when (result) {
                    is ThemeImageColorExtractionResult.Success -> {
                        photo.sourceUri = sourceUri
                        photo.hasExtractedOnce = true
                        photo.extractedSeedColor = result.extraction.seedColor
                        photo.thumbnailBytes = result.extraction.thumbnailBytes
                        photo.photoError = null
                        creation.draftVisuals = creation.draftVisuals.withSeedVisual(result.extraction.seedColor)
                        publishReadyState()
                        if (shouldRebuildBackground) {
                            setUseCreationPhotoAsBackground(true)
                        }
                    }
                    ThemeImageColorExtractionResult.Unreadable -> {
                        photo.photoError = ThemeEditorErrorReason.IMAGE_UNREADABLE
                        publishReadyState()
                        _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_UNREADABLE))
                    }
                    ThemeImageColorExtractionResult.NoExtractableColor -> {
                        photo.photoError = ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR
                        publishReadyState()
                        _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR))
                    }
                }
            } finally {
                finished = true
                if (activePickTokens[slot] == token.requestId) {
                    activePickTokens.remove(slot)
                }
                val slotEmptyOrSelf = currentJob != null && (pickJobs[slot] === currentJob || !pickJobs.containsKey(slot))
                if (currentJob != null && pickJobs[slot] === currentJob) {
                    pickJobs.remove(slot)
                }
                if (!completedNormally && slotEmptyOrSelf && photo.isExtractingColor && session === current && !snapshotHolder.released) {
                    photo.isExtractingColor = false
                    publishReadyState(rebaseIfClean = false)
                }
            }
        }
        if (!finished && job.isActive) {
            pickJobs[slot] = job
        }
    }

    private fun launchSeedExtraction(
        token: ThemeImagePickToken,
        mode: ThemeMode,
        sourceUri: String,
    ) {
        val current = editableSessionOrNull() ?: return
        val slot = slotKeyFor(token.purpose)
        var finished = false
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val result = runCatching { colorExtractor.extract(sourceUri) }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        ThemeImageColorExtractionResult.Unreadable
                    }
                if (!isActive || !isTokenStillValid(token)) return@launch
                when (result) {
                    is ThemeImageColorExtractionResult.Success -> {
                        setFixedSeedColor(mode, result.extraction.seedColor)
                    }
                    ThemeImageColorExtractionResult.Unreadable -> {
                        current.lastError = ThemeEditorErrorReason.IMAGE_UNREADABLE
                        publishReadyState()
                        _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_UNREADABLE))
                    }
                    ThemeImageColorExtractionResult.NoExtractableColor -> {
                        current.lastError = ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR
                        publishReadyState()
                        _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_NO_EXTRACTABLE_COLOR))
                    }
                }
            } finally {
                finished = true
                if (activePickTokens[slot] == token.requestId) {
                    activePickTokens.remove(slot)
                }
                if (currentJob != null && pickJobs[slot] === currentJob) {
                    pickJobs.remove(slot)
                }
            }
        }
        if (!finished && job.isActive) {
            pickJobs[slot] = job
        }
    }

    private fun launchBackgroundDraftCreation(
        token: ThemeImagePickToken,
        scope: ThemeBackgroundScope,
        mode: ThemeMode,
        sourceUri: String,
    ) {
        val current = editableSessionOrNull() ?: return
        val slot = slotKeyFor(token.purpose)
        var finished = false
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            var pendingDraft: ThemeImageDraft? = null
            try {
                val (draft, resolvedFile) = withContext(ioDispatcher) {
                    val result = assetRepository.createDraftBackground(mode, sourceUri)
                    val created = result.getOrNull()
                    pendingDraft = created
                    val file = if (created != null) assetRepository.resolve(created) else null
                    created to file
                }
                if (!isActive || !isTokenStillValid(token)) {
                    return@launch
                }
                if (draft == null) {
                    current.lastError = ThemeEditorErrorReason.IMAGE_BACKGROUND_READ_FAILED
                    publishReadyState()
                    _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.IMAGE_BACKGROUND_READ_FAILED))
                    return@launch
                }
                if (!canEditBackgroundSlot(current, scope, mode)) {
                    return@launch
                }
                val draftRef = registerDraft(draft, resolvedFile)
                pendingDraft = null
                applyBackgroundUpdate(current, scope, mode, ThemeBackground.image(draftRef))
                current.lastError = null
                discardUnusedDraftImages(current.allReferencedImageRefs())
                publishReadyState()
            } finally {
                finished = true
                pendingDraft?.let {
                    pendingDraft = null
                    discardDraftsAsync(listOf(it))
                }
                if (activePickTokens[slot] == token.requestId) {
                    activePickTokens.remove(slot)
                }
                if (currentJob != null && pickJobs[slot] === currentJob) {
                    pickJobs.remove(slot)
                }
            }
        }
        if (!finished && job.isActive) {
            pickJobs[slot] = job
        }
    }

    // endregion

    // region 全局配色、背景与分区字段编辑

    fun setColorSourceKind(
        kind: ThemeColorSourceKind,
        defaultSeedColor: Int = DEFAULT_FIXED_SEED_COLOR,
    ) {
        val current = editableSessionOrNull() ?: return
        val existingCs = current.effectiveVisuals().colorSource
        val needsInitialSeed = kind == ThemeColorSourceKind.FIXED_SEED &&
            existingCs.lightSeedColor == null &&
            existingCs.darkSeedColor == null
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val cs = m.draftVisuals.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = cs.copy(
                        kind = kind,
                        lightSeedColor = if (needsInitialSeed) defaultSeedColor else cs.lightSeedColor,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val cs = m.draftVisuals.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = cs.copy(
                        kind = kind,
                        lightSeedColor = if (needsInitialSeed) defaultSeedColor else cs.lightSeedColor,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                val orig = m.original.colorSource
                val cur = m.draftOverrides.colorSource
                val nextKind = if (kind == orig.kind) null else kind
                val nextLightSeed = if (needsInitialSeed) {
                    if (defaultSeedColor == orig.lightSeedColor) null else defaultSeedColor
                } else {
                    cur.lightSeedColor
                }
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = cur.copy(
                        kind = nextKind,
                        lightSeedColor = nextLightSeed,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun setPaletteStyle(style: ThemePaletteStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(paletteStyle = style))
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(paletteStyle = style))
            }
            is SessionMode.EditExisting -> {
                val next = if (style == m.original.colorSource.paletteStyle) null else style
                m.draftOverrides = m.draftOverrides.copy(colorSource = m.draftOverrides.colorSource.copy(paletteStyle = next))
            }
        }
        publishReadyState()
    }

    fun setContrastLevel(level: ThemeContrastLevel) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(contrastLevel = level))
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(contrastLevel = level))
            }
            is SessionMode.EditExisting -> {
                val next = if (level == m.original.colorSource.contrastLevel) null else level
                m.draftOverrides = m.draftOverrides.copy(colorSource = m.draftOverrides.colorSource.copy(contrastLevel = next))
            }
        }
        publishReadyState()
    }

    fun setAmoledDark(enabled: Boolean) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(amoledDark = enabled))
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(colorSource = m.draftVisuals.colorSource.copy(amoledDark = enabled))
            }
            is SessionMode.EditExisting -> {
                val toggle = toggleOverrideFor(enabled, m.original.colorSource.amoledDark)
                m.draftOverrides = m.draftOverrides.copy(colorSource = m.draftOverrides.colorSource.copy(amoledDark = toggle))
            }
        }
        publishReadyState()
    }

    fun setBackgroundGradient(
        scope: ThemeBackgroundScope,
        mode: ThemeMode,
        startColor: ThemeColorReference,
        endColor: ThemeColorReference? = null,
        angle: Int = 135,
    ) {
        val current = editableSessionOrNull() ?: return
        if (!canEditBackgroundSlot(current, scope, mode)) return
        cancelPick(PickSlotKey.Background(scope, mode))
        val existingScrim = currentBackgroundSlot(current, scope, mode).scrimOpacity
        val bg = ThemeBackground.gradient(
            startColor = startColor,
            endColor = endColor,
            angle = normalizeGradientAngle(angle),
            scrimOpacity = existingScrim,
        )
        applyBackgroundUpdate(current, scope, mode, bg)
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun setBackgroundBlurRadius(scope: ThemeBackgroundScope, mode: ThemeMode, blurRadiusDp: Float) {
        val current = editableSessionOrNull() ?: return
        if (!canEditBackgroundSlot(current, scope, mode)) return
        val existing = currentBackgroundSlot(current, scope, mode)
        if (existing.kind != ThemeBackgroundKind.IMAGE) return
        applyBackgroundUpdate(current, scope, mode, existing.copy(blurRadiusDp = normalizeBlurRadiusDp(blurRadiusDp)))
        publishReadyState()
    }

    fun setBackgroundScrimOpacity(scope: ThemeBackgroundScope, mode: ThemeMode, scrimOpacity: Float) {
        val current = editableSessionOrNull() ?: return
        if (!canEditBackgroundSlot(current, scope, mode)) return
        val existing = currentBackgroundSlot(current, scope, mode)
        if (existing.kind != ThemeBackgroundKind.IMAGE && existing.kind != ThemeBackgroundKind.GRADIENT) return
        applyBackgroundUpdate(current, scope, mode, existing.copy(scrimOpacity = normalizeScrimOpacity(scrimOpacity)))
        publishReadyState()
    }

    // region 形状、排版与壳层编辑

    fun applyShapePreset(preset: ThemeShapes) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(shapes = preset)
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(shapes = preset)
            is SessionMode.EditExisting -> {
                val orig = m.original.shapes
                m.draftOverrides = m.draftOverrides.copy(
                    shapes = ThemeShapesOverrides(
                        bubbleCornerDp = if (preset.bubbleCornerDp == orig.bubbleCornerDp) null else preset.bubbleCornerDp,
                        bubbleTailStyle = if (preset.bubbleTailStyle == orig.bubbleTailStyle) null else preset.bubbleTailStyle,
                        bubbleTailCornerDp = if (preset.bubbleTailCornerDp == orig.bubbleTailCornerDp) null else preset.bubbleTailCornerDp,
                        cardCornerDp = if (preset.cardCornerDp == orig.cardCornerDp) null else preset.cardCornerDp,
                        inputCornerDp = if (preset.inputCornerDp == orig.inputCornerDp) null else preset.inputCornerDp,
                        containerCornerDp = if (preset.containerCornerDp == orig.containerCornerDp) null else preset.containerCornerDp,
                        buttonCornerDp = if (preset.buttonCornerDp == orig.buttonCornerDp) null else preset.buttonCornerDp,
                        avatarShape = if (preset.avatarShape == orig.avatarShape) null else preset.avatarShape,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun setBubbleCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_CORNER_DP, MAX_BUBBLE_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(bubbleCornerDp = clamped) },
            override = { orig, cur -> cur.copy(bubbleCornerDp = if (clamped == orig.bubbleCornerDp) null else clamped) },
        )
    }

    fun setBubbleTailStyle(style: ThemeBubbleTailStyle) {
        updateShapesField(
            direct = { it.copy(bubbleTailStyle = style) },
            override = { orig, cur -> cur.copy(bubbleTailStyle = if (style == orig.bubbleTailStyle) null else style) },
        )
    }

    fun setBubbleTailCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_TAIL_CORNER_DP, MAX_BUBBLE_TAIL_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(bubbleTailCornerDp = clamped) },
            override = { orig, cur -> cur.copy(bubbleTailCornerDp = if (clamped == orig.bubbleTailCornerDp) null else clamped) },
        )
    }

    fun setCardCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_CARD_CORNER_DP, MAX_CARD_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(cardCornerDp = clamped) },
            override = { orig, cur -> cur.copy(cardCornerDp = if (clamped == orig.cardCornerDp) null else clamped) },
        )
    }

    fun setInputCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_INPUT_CORNER_DP, MAX_INPUT_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(inputCornerDp = clamped) },
            override = { orig, cur -> cur.copy(inputCornerDp = if (clamped == orig.inputCornerDp) null else clamped) },
        )
    }

    fun setContainerCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_CONTAINER_CORNER_DP, MAX_CONTAINER_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(containerCornerDp = clamped) },
            override = { orig, cur -> cur.copy(containerCornerDp = if (clamped == orig.containerCornerDp) null else clamped) },
        )
    }

    fun setButtonCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_BUTTON_CORNER_DP, MAX_BUTTON_CORNER_DP) ?: return
        updateShapesField(
            direct = { it.copy(buttonCornerDp = clamped) },
            override = { orig, cur -> cur.copy(buttonCornerDp = if (clamped == orig.buttonCornerDp) null else clamped) },
        )
    }

    fun setAvatarShape(shape: ThemeAvatarShape) {
        updateShapesField(
            direct = { it.copy(avatarShape = shape) },
            override = { orig, cur -> cur.copy(avatarShape = if (shape == orig.avatarShape) null else shape) },
        )
    }

    fun setThemeFontScale(scale: Float) {
        val clamped = scale.takeIf { it.isFinite() }?.coerceIn(MIN_THEME_FONT_SCALE, MAX_THEME_FONT_SCALE) ?: return
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(typography = m.draftVisuals.typography.copy(fontScale = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(typography = m.draftVisuals.typography.copy(fontScale = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.typography.fontScale) null else clamped
                m.draftOverrides = m.draftOverrides.copy(typography = m.draftOverrides.typography.copy(fontScale = next))
            }
        }
        publishReadyState()
    }

    fun setThemeLineHeightMultiplier(multiplier: Float) {
        val clamped = multiplier.takeIf { it.isFinite() }?.coerceIn(MIN_THEME_LINE_HEIGHT_MULTIPLIER, MAX_THEME_LINE_HEIGHT_MULTIPLIER) ?: return
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(typography = m.draftVisuals.typography.copy(lineHeightMultiplier = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(typography = m.draftVisuals.typography.copy(lineHeightMultiplier = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.typography.lineHeightMultiplier) null else clamped
                m.draftOverrides = m.draftOverrides.copy(typography = m.draftOverrides.typography.copy(lineHeightMultiplier = next))
            }
        }
        publishReadyState()
    }

    fun setFabShape(shape: ThemeFabShape) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(fabShape = shape))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(fabShape = shape))
            is SessionMode.EditExisting -> {
                val next = if (shape == m.original.chrome.fabShape) null else shape
                m.draftOverrides = m.draftOverrides.copy(chrome = m.draftOverrides.chrome.copy(fabShape = next))
            }
        }
        publishReadyState()
    }

    fun setFabColorRole(role: ThemeFabColorRole) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(fabColorRole = role))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(fabColorRole = role))
            is SessionMode.EditExisting -> {
                val next = if (role == m.original.chrome.fabColorRole) null else role
                m.draftOverrides = m.draftOverrides.copy(chrome = m.draftOverrides.chrome.copy(fabColorRole = next))
            }
        }
        publishReadyState()
    }

    fun setSurfaceBlend(blend: ThemeSurfaceBlend) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(surfaceBlend = blend))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(chrome = m.draftVisuals.chrome.copy(surfaceBlend = blend))
            is SessionMode.EditExisting -> {
                val next = if (blend == m.original.chrome.surfaceBlend) null else blend
                m.draftOverrides = m.draftOverrides.copy(chrome = m.draftOverrides.chrome.copy(surfaceBlend = next))
            }
        }
        publishReadyState()
    }

    fun setListLayoutStyle(style: ThemeListLayoutStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(layoutStyle = style))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(layoutStyle = style))
            is SessionMode.EditExisting -> {
                val next = if (style == m.original.list.layoutStyle) null else style
                m.draftOverrides = m.draftOverrides.copy(list = m.draftOverrides.list.copy(layoutStyle = next))
            }
        }
        publishReadyState()
    }

    fun setListCardCornerDp(value: Float) {
        val clamped = value.takeIf { it.isFinite() }?.coerceIn(MIN_LIST_CARD_CORNER_DP, MAX_LIST_CARD_CORNER_DP) ?: return
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(cardCornerDp = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(cardCornerDp = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.list.cardCornerDp) null else clamped
                m.draftOverrides = m.draftOverrides.copy(list = m.draftOverrides.list.copy(cardCornerDp = next))
            }
        }
        publishReadyState()
    }

    fun setListDensity(density: ThemeDensity) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(density = density))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(density = density))
            is SessionMode.EditExisting -> {
                val next = if (density == m.original.list.density) null else density
                m.draftOverrides = m.draftOverrides.copy(list = m.draftOverrides.list.copy(density = next))
            }
        }
        publishReadyState()
    }

    fun setListDividerStyle(dividerStyle: ThemeListDividerStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(dividerStyle = dividerStyle))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(list = m.draftVisuals.list.copy(dividerStyle = dividerStyle))
            is SessionMode.EditExisting -> {
                val next = if (dividerStyle == m.original.list.dividerStyle) null else dividerStyle
                m.draftOverrides = m.draftOverrides.copy(list = m.draftOverrides.list.copy(dividerStyle = next))
            }
        }
        publishReadyState()
    }

    fun setDetailBubbleStyle(style: ThemeBubbleStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleStyle = style))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleStyle = style))
            is SessionMode.EditExisting -> {
                val next = if (style == m.original.detail.bubbleStyle) null else style
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(bubbleStyle = next))
            }
        }
        publishReadyState()
    }

    fun setDetailBubbleOpacity(opacity: Float) {
        val clamped = opacity.takeIf { it.isFinite() }?.coerceIn(MIN_BUBBLE_OPACITY, MAX_BUBBLE_OPACITY) ?: DEFAULT_BUBBLE_OPACITY
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleOpacity = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleOpacity = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.detail.bubbleOpacity) null else clamped
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(bubbleOpacity = next))
            }
        }
        publishReadyState()
    }

    fun setDetailBubbleDensity(density: ThemeDensity) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleDensity = density))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(bubbleDensity = density))
            is SessionMode.EditExisting -> {
                val next = if (density == m.original.detail.bubbleDensity) null else density
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(bubbleDensity = next))
            }
        }
        publishReadyState()
    }

    fun setDetailInputBorderEnabled(enabled: Boolean) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputBorderEnabled = enabled))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputBorderEnabled = enabled))
            is SessionMode.EditExisting -> {
                val toggle = toggleOverrideFor(enabled, m.original.detail.inputBorderEnabled)
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(inputBorderEnabled = toggle))
            }
        }
        publishReadyState()
    }

    fun setDetailInputBackgroundOpacity(opacity: Float) {
        val clamped = opacity.takeIf { it.isFinite() }?.coerceIn(MIN_INPUT_OPACITY, MAX_INPUT_OPACITY) ?: DEFAULT_INPUT_OPACITY
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputBackgroundOpacity = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputBackgroundOpacity = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.detail.inputBackgroundOpacity) null else clamped
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(inputBackgroundOpacity = next))
            }
        }
        publishReadyState()
    }

    fun setDetailMetaStyle(style: ThemeMetaStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(metaStyle = style))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(metaStyle = style))
            is SessionMode.EditExisting -> {
                val next = if (style == m.original.detail.metaStyle) null else style
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(metaStyle = next))
            }
        }
        publishReadyState()
    }

    fun setDetailMetaBackdropOpacity(opacity: Float) {
        val clamped = opacity.takeIf { it.isFinite() }?.coerceIn(MIN_META_BACKDROP_OPACITY, MAX_META_BACKDROP_OPACITY) ?: DEFAULT_META_BACKDROP_OPACITY
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(metaBackdropOpacity = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(metaBackdropOpacity = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.detail.metaBackdropOpacity) null else clamped
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(metaBackdropOpacity = next))
            }
        }
        publishReadyState()
    }

    fun setDetailSmartCardStyle(style: ThemeSmartCardStyle) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(smartCardStyle = style))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(smartCardStyle = style))
            is SessionMode.EditExisting -> {
                val next = if (style == m.original.detail.smartCardStyle) null else style
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(smartCardStyle = next))
            }
        }
        publishReadyState()
    }

    fun setDetailSmartCardOpacity(opacity: Float) {
        val clamped = opacity.takeIf { it.isFinite() }?.coerceIn(MIN_SMART_CARD_OPACITY, MAX_SMART_CARD_OPACITY) ?: DEFAULT_SMART_CARD_OPACITY
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(smartCardOpacity = clamped))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(smartCardOpacity = clamped))
            is SessionMode.EditExisting -> {
                val next = if (clamped == m.original.detail.smartCardOpacity) null else clamped
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(smartCardOpacity = next))
            }
        }
        publishReadyState()
    }

    fun setDetailThemeInputPlaceholder(raw: String) {
        val current = editableSessionOrNull() ?: return
        val normalized = normalizeThemeInputPlaceholder(raw)
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputPlaceholder = normalized))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputPlaceholder = normalized))
            is SessionMode.EditExisting -> {
                val orig = m.original.detail.inputPlaceholder
                val next = when {
                    normalized == orig -> null
                    normalized == null -> ThemeTextOverride.clear()
                    else -> ThemeTextOverride.custom(normalized)
                }
                m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(inputPlaceholder = next))
            }
        }
        publishReadyState()
    }

    fun restoreDetailThemeInputPlaceholder() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputPlaceholder = m.initialTemplate.detail.inputPlaceholder))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(detail = m.draftVisuals.detail.copy(inputPlaceholder = null))
            is SessionMode.EditExisting -> m.draftOverrides = m.draftOverrides.copy(detail = m.draftOverrides.detail.copy(inputPlaceholder = null))
        }
        publishReadyState()
    }

    fun restoreShapesAndTypography() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(
                    shapes = m.initialTemplate.shapes,
                    typography = m.initialTemplate.typography,
                    chrome = m.initialTemplate.chrome,
                )
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(
                    shapes = m.baseVisuals.shapes,
                    typography = m.baseVisuals.typography,
                    chrome = m.baseVisuals.chrome,
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    shapes = ThemeShapesOverrides(),
                    typography = ThemeTypographyOverrides(),
                    chrome = ThemeChromeOverrides(),
                )
            }
        }
        publishReadyState()
    }

    private fun updateShapesField(
        direct: (ThemeShapes) -> ThemeShapes,
        override: (ThemeShapes, ThemeShapesOverrides) -> ThemeShapesOverrides,
    ) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> m.draftVisuals = m.draftVisuals.copy(shapes = direct(m.draftVisuals.shapes))
            is SessionMode.EditBuiltin -> m.draftVisuals = m.draftVisuals.copy(shapes = direct(m.draftVisuals.shapes))
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(shapes = override(m.original.shapes, m.draftOverrides.shapes))
            }
        }
        publishReadyState()
    }

    private fun currentBackgroundSlot(
        current: InternalSession,
        scope: ThemeBackgroundScope,
        mode: ThemeMode,
    ): ThemeBackground {
        val bgs = when (scope) {
            ThemeBackgroundScope.GLOBAL -> current.effectiveVisuals().globalBackground
            ThemeBackgroundScope.LIST -> current.effectiveVisuals().list.backgrounds
            ThemeBackgroundScope.DETAIL -> current.effectiveVisuals().detail.backgrounds
        }
        return if (mode == ThemeMode.LIGHT) bgs.light else bgs.dark
    }

    private fun toggleOverrideFor(value: Boolean, original: Boolean): ThemeToggleOverride = when {
        value == original -> ThemeToggleOverride.UNSET
        value -> ThemeToggleOverride.ON
        else -> ThemeToggleOverride.OFF
    }

    // endregion

    fun setUseSameSeed(useSame: Boolean) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(useSameSeed = useSame),
                )
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(useSameSeed = useSame),
                )
            }
            is SessionMode.EditExisting -> {
                val toggle = if (useSame == m.original.colorSource.useSameSeed) {
                    ThemeToggleOverride.UNSET
                } else if (useSame) {
                    ThemeToggleOverride.ON
                } else {
                    ThemeToggleOverride.OFF
                }
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = m.draftOverrides.colorSource.copy(useSameSeed = toggle),
                )
            }
        }
        publishReadyState()
    }

    fun setFixedSeedColor(mode: ThemeMode, seedColor: Int) {
        val current = editableSessionOrNull() ?: return
        val effectiveUseSame = current.effectiveVisuals().colorSource.useSameSeed
        val targetSlotMode = if (effectiveUseSame) ThemeMode.LIGHT else mode
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val cs = m.draftVisuals.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = cs.copy(
                        kind = ThemeColorSourceKind.FIXED_SEED,
                        lightSeedColor = if (targetSlotMode == ThemeMode.LIGHT) seedColor else cs.lightSeedColor,
                        darkSeedColor = if (targetSlotMode == ThemeMode.DARK) seedColor else cs.darkSeedColor,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val cs = m.draftVisuals.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = cs.copy(
                        kind = ThemeColorSourceKind.FIXED_SEED,
                        lightSeedColor = if (targetSlotMode == ThemeMode.LIGHT) seedColor else cs.lightSeedColor,
                        darkSeedColor = if (targetSlotMode == ThemeMode.DARK) seedColor else cs.darkSeedColor,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                val orig = m.original.colorSource
                val cur = m.draftOverrides.colorSource
                val nextKind = if (ThemeColorSourceKind.FIXED_SEED == orig.kind) null else ThemeColorSourceKind.FIXED_SEED
                val nextLight = if (targetSlotMode == ThemeMode.LIGHT) {
                    if (seedColor == orig.lightSeedColor) null else seedColor
                } else cur.lightSeedColor
                val nextDark = if (targetSlotMode == ThemeMode.DARK) {
                    if (seedColor == orig.darkSeedColor) null else seedColor
                } else cur.darkSeedColor
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = cur.copy(
                        kind = nextKind,
                        lightSeedColor = nextLight,
                        darkSeedColor = nextDark,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun setBackgroundInheritGlobal(scope: ThemeBackgroundScope, mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        if (scope == ThemeBackgroundScope.GLOBAL) {
            setBackgroundNone(scope, mode)
            return
        }
        if (!canEditBackgroundSlot(current, scope, mode)) return
        cancelPick(PickSlotKey.Background(scope, mode))
        applyBackgroundUpdate(current, scope, mode, ThemeBackground.inherit())
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun setBackgroundNone(scope: ThemeBackgroundScope, mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        if (!canEditBackgroundSlot(current, scope, mode)) return
        cancelPick(PickSlotKey.Background(scope, mode))
        applyBackgroundUpdate(current, scope, mode, ThemeBackground.none())
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun setBackgroundSharing(
        scope: ThemeBackgroundScope,
        useSame: Boolean,
        sharedMode: ThemeMode? = null,
    ) {
        val current = editableSessionOrNull() ?: return
        val resolvedSharedMode = if (useSame) (sharedMode ?: current.previewMode) else ThemeMode.LIGHT
        if (useSame) {
            val hiddenMode = if (resolvedSharedMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
            cancelPick(PickSlotKey.Background(scope, hiddenMode))
        }
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.updateBackgroundSharing(scope, useSame, resolvedSharedMode)
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.updateBackgroundSharing(scope, useSame, resolvedSharedMode)
            }
            is SessionMode.EditExisting -> {
                val origBgs = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> m.original.globalBackground
                    ThemeBackgroundScope.LIST -> m.original.list.backgrounds
                    ThemeBackgroundScope.DETAIL -> m.original.detail.backgrounds
                }
                val origMode = if (origBgs.useSameBackgroundImage) origBgs.sharedBackgroundImageMode else ThemeMode.LIGHT
                val overrideValue = if (origBgs.useSameBackgroundImage == useSame && origMode == resolvedSharedMode) {
                    null
                } else {
                    ThemeBackgroundSharingOverride(
                        useSameBackgroundImage = useSame,
                        sharedBackgroundImageMode = resolvedSharedMode,
                    )
                }
                m.draftOverrides = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> m.draftOverrides.copy(
                        globalBackground = m.draftOverrides.globalBackground.copy(sharing = overrideValue),
                    )
                    ThemeBackgroundScope.LIST -> m.draftOverrides.copy(
                        list = m.draftOverrides.list.copy(backgroundSharing = overrideValue),
                    )
                    ThemeBackgroundScope.DETAIL -> m.draftOverrides.copy(
                        detail = m.draftOverrides.detail.copy(backgroundSharing = overrideValue),
                    )
                }
            }
        }
        publishReadyState()
    }

    fun setListRowBackgroundOpacity(mode: ThemeMode, opacity: Float) {
        val current = editableSessionOrNull() ?: return
        val clamped = if (opacity.isFinite()) opacity.coerceIn(0f, 1f) else DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.updateListAppearance(mode) { it.copy(rowBackgroundOpacity = clamped) }
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.updateListAppearance(mode) { it.copy(rowBackgroundOpacity = clamped) }
            }
            is SessionMode.EditExisting -> {
                val origOpacity = if (mode == ThemeMode.LIGHT) {
                    m.original.list.light.rowBackgroundOpacity
                } else {
                    m.original.list.dark.rowBackgroundOpacity
                }
                val nextOverride = if (clamped == origOpacity) null else clamped
                m.draftOverrides = m.draftOverrides.updateListAppearanceOverride(mode) {
                    it.copy(rowBackgroundOpacity = nextOverride)
                }
            }
        }
        publishReadyState()
    }

    fun setListColor(mode: ThemeMode, field: ThemeListColorField, input: ThemeColorInput) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseApp = if (mode == ThemeMode.LIGHT) m.initialTemplate.list.light else m.initialTemplate.list.dark
                val resolved = resolveDirectColorInput(input, baseApp.getColor(field)) ?: return
                m.draftVisuals = m.draftVisuals.updateListAppearance(mode) { it.withColor(field, resolved.value) }
            }
            is SessionMode.EditBuiltin -> {
                val resolved = resolveDirectColorInput(input, null) ?: return
                m.draftVisuals = m.draftVisuals.updateListAppearance(mode) { it.withColor(field, resolved.value) }
            }
            is SessionMode.EditExisting -> {
                val origApp = if (mode == ThemeMode.LIGHT) m.original.list.light else m.original.list.dark
                val selection = resolveOverrideColorInput(input, origApp.getColor(field)) ?: return
                m.draftOverrides = m.draftOverrides.updateListAppearanceOverride(mode) {
                    it.withSelection(field, selection.value)
                }
            }
        }
        publishReadyState()
    }

    fun setDetailTintFromBackgroundImage(enabled: Boolean) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(tintFromBackgroundImage = enabled),
                )
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(tintFromBackgroundImage = enabled),
                )
            }
            is SessionMode.EditExisting -> {
                val toggle = if (enabled == m.original.detail.tintFromBackgroundImage) {
                    ThemeToggleOverride.UNSET
                } else if (enabled) {
                    ThemeToggleOverride.ON
                } else {
                    ThemeToggleOverride.OFF
                }
                m.draftOverrides = m.draftOverrides.copy(
                    detail = m.draftOverrides.detail.copy(tintFromBackgroundImage = toggle),
                )
            }
        }
        publishReadyState()
    }

    fun setDetailColor(mode: ThemeMode, field: ThemeDetailColorField, input: ThemeColorInput) {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseColors = if (mode == ThemeMode.LIGHT) m.initialTemplate.detail.light else m.initialTemplate.detail.dark
                val resolved = resolveDirectColorInput(input, baseColors.getColor(field)) ?: return
                m.draftVisuals = m.draftVisuals.updateDetailColors(mode) { it.withColor(field, resolved.value) }
            }
            is SessionMode.EditBuiltin -> {
                val resolved = resolveDirectColorInput(input, null) ?: return
                m.draftVisuals = m.draftVisuals.updateDetailColors(mode) { it.withColor(field, resolved.value) }
            }
            is SessionMode.EditExisting -> {
                val origColors = if (mode == ThemeMode.LIGHT) m.original.detail.light else m.original.detail.dark
                val selection = resolveOverrideColorInput(input, origColors.getColor(field)) ?: return
                m.draftOverrides = m.draftOverrides.updateDetailAppearanceOverride(mode) {
                    it.withSelection(field, selection.value)
                }
            }
        }
        publishReadyState()
    }

    // endregion

    // region 个人阅读偏好（所有主题共用）

    fun setShowSimInfo(show: Boolean) {
        val current = editableSessionOrNull() ?: return
        if (current.draftReadingPreferences.showSimInfo == show) return
        current.draftReadingPreferences = current.draftReadingPreferences.copy(showSimInfo = show)
        publishReadyState()
    }

    fun setInputPlaceholder(value: String) {
        val current = editableSessionOrNull() ?: return
        val normalized = value.takeUnicodeCodePoints(MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH)
        if (current.draftReadingPreferences.inputPlaceholder == normalized) return
        current.draftReadingPreferences = current.draftReadingPreferences.copy(inputPlaceholder = normalized)
        publishReadyState()
    }

    fun setTextScale(scale: Float) {
        val current = editableSessionOrNull() ?: return
        val clamped = scale
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_CONVERSATION_DETAIL_TEXT_SCALE, MAX_CONVERSATION_DETAIL_TEXT_SCALE)
            ?: DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE
        if (current.draftReadingPreferences.textScale == clamped) return
        current.draftReadingPreferences = current.draftReadingPreferences.copy(textScale = clamped)
        publishReadyState()
    }

    fun restoreReadingDefaults() {
        val current = editableSessionOrNull() ?: return
        val defaults = ReadingPreferences()
        if (current.draftReadingPreferences == defaults) return
        current.draftReadingPreferences = defaults
        publishReadyState()
    }

    // endregion

    // region 恢复单项 / 分区 / 当前日夜 / 整体与只读对照（仅改草稿，不直接写库）

    fun restoreColorSeed(mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        cancelPick(PickSlotKey.GlobalExtractSeed(mode))
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseCs = m.initialTemplate.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        lightSeedColor = if (mode == ThemeMode.LIGHT) baseCs.lightSeedColor else m.draftVisuals.colorSource.lightSeedColor,
                        darkSeedColor = if (mode == ThemeMode.DARK) baseCs.darkSeedColor else m.draftVisuals.colorSource.darkSeedColor,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val baseCs = m.baseVisuals.colorSource
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        lightSeedColor = if (mode == ThemeMode.LIGHT) baseCs.lightSeedColor else m.draftVisuals.colorSource.lightSeedColor,
                        darkSeedColor = if (mode == ThemeMode.DARK) baseCs.darkSeedColor else m.draftVisuals.colorSource.darkSeedColor,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = when (mode) {
                        ThemeMode.LIGHT -> m.draftOverrides.colorSource.copy(lightSeedColor = null)
                        ThemeMode.DARK -> m.draftOverrides.colorSource.copy(darkSeedColor = null)
                    },
                )
            }
        }
        publishReadyState()
    }

    fun restoreGlobalForMode(mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        cancelPick(PickSlotKey.GlobalExtractSeed(mode))
        cancelPick(PickSlotKey.Background(ThemeBackgroundScope.GLOBAL, mode))
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseCs = m.initialTemplate.colorSource
                val baseBg = m.initialTemplate.globalBackground
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        lightSeedColor = if (mode == ThemeMode.LIGHT) baseCs.lightSeedColor else m.draftVisuals.colorSource.lightSeedColor,
                        darkSeedColor = if (mode == ThemeMode.DARK) baseCs.darkSeedColor else m.draftVisuals.colorSource.darkSeedColor,
                    ),
                    globalBackground = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.globalBackground.copy(light = baseBg.light)
                        ThemeMode.DARK -> m.draftVisuals.globalBackground.copy(dark = baseBg.dark)
                    },
                )
            }
            is SessionMode.EditBuiltin -> {
                val baseCs = m.baseVisuals.colorSource
                val baseBg = m.baseVisuals.globalBackground
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        lightSeedColor = if (mode == ThemeMode.LIGHT) baseCs.lightSeedColor else m.draftVisuals.colorSource.lightSeedColor,
                        darkSeedColor = if (mode == ThemeMode.DARK) baseCs.darkSeedColor else m.draftVisuals.colorSource.darkSeedColor,
                    ),
                    globalBackground = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.globalBackground.copy(light = baseBg.light)
                        ThemeMode.DARK -> m.draftVisuals.globalBackground.copy(dark = baseBg.dark)
                    },
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = when (mode) {
                        ThemeMode.LIGHT -> m.draftOverrides.colorSource.copy(lightSeedColor = null)
                        ThemeMode.DARK -> m.draftOverrides.colorSource.copy(darkSeedColor = null)
                    },
                    globalBackground = when (mode) {
                        ThemeMode.LIGHT -> m.draftOverrides.globalBackground.copy(light = null)
                        ThemeMode.DARK -> m.draftOverrides.globalBackground.copy(dark = null)
                    },
                )
            }
        }
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun restoreGlobalShared() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseCs = m.initialTemplate.colorSource
                val baseBg = m.initialTemplate.globalBackground
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        kind = baseCs.kind,
                        paletteStyle = baseCs.paletteStyle,
                        contrastLevel = baseCs.contrastLevel,
                        amoledDark = baseCs.amoledDark,
                        useSameSeed = baseCs.useSameSeed,
                    ),
                    globalBackground = m.draftVisuals.globalBackground.copy(
                        useSameBackgroundImage = baseBg.useSameBackgroundImage,
                        sharedBackgroundImageMode = baseBg.sharedBackgroundImageMode,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val baseCs = m.baseVisuals.colorSource
                val baseBg = m.baseVisuals.globalBackground
                m.draftVisuals = m.draftVisuals.copy(
                    colorSource = m.draftVisuals.colorSource.copy(
                        kind = baseCs.kind,
                        paletteStyle = baseCs.paletteStyle,
                        contrastLevel = baseCs.contrastLevel,
                        amoledDark = baseCs.amoledDark,
                        useSameSeed = baseCs.useSameSeed,
                    ),
                    globalBackground = m.draftVisuals.globalBackground.copy(
                        useSameBackgroundImage = baseBg.useSameBackgroundImage,
                        sharedBackgroundImageMode = baseBg.sharedBackgroundImageMode,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    colorSource = m.draftOverrides.colorSource.copy(
                        kind = null,
                        paletteStyle = null,
                        contrastLevel = null,
                        amoledDark = ThemeToggleOverride.UNSET,
                        useSameSeed = ThemeToggleOverride.UNSET,
                    ),
                    globalBackground = m.draftOverrides.globalBackground.copy(sharing = null),
                )
            }
        }
        publishReadyState()
    }

    fun restoreListForMode(mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        cancelPick(PickSlotKey.Background(ThemeBackgroundScope.LIST, mode))
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val base = m.initialTemplate.list
                m.draftVisuals = m.draftVisuals.copy(
                    list = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.list.copy(
                            light = base.light,
                            backgrounds = m.draftVisuals.list.backgrounds.copy(light = base.backgrounds.light),
                        )
                        ThemeMode.DARK -> m.draftVisuals.list.copy(
                            dark = base.dark,
                            backgrounds = m.draftVisuals.list.backgrounds.copy(dark = base.backgrounds.dark),
                        )
                    },
                )
            }
            is SessionMode.EditBuiltin -> {
                val base = m.baseVisuals.list
                m.draftVisuals = m.draftVisuals.copy(
                    list = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.list.copy(
                            light = base.light,
                            backgrounds = m.draftVisuals.list.backgrounds.copy(light = base.backgrounds.light),
                        )
                        ThemeMode.DARK -> m.draftVisuals.list.copy(
                            dark = base.dark,
                            backgrounds = m.draftVisuals.list.backgrounds.copy(dark = base.backgrounds.dark),
                        )
                    },
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    list = when (mode) {
                        ThemeMode.LIGHT -> m.draftOverrides.list.copy(light = ConversationListAppearanceOverrides())
                        ThemeMode.DARK -> m.draftOverrides.list.copy(dark = ConversationListAppearanceOverrides())
                    },
                )
            }
        }
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun restoreListShared() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val base = m.initialTemplate.list
                m.draftVisuals = m.draftVisuals.copy(
                    list = m.draftVisuals.list.copy(
                        backgrounds = m.draftVisuals.list.backgrounds.copy(
                            useSameBackgroundImage = base.backgrounds.useSameBackgroundImage,
                            sharedBackgroundImageMode = base.backgrounds.sharedBackgroundImageMode,
                        ),
                        layoutStyle = base.layoutStyle,
                        cardCornerDp = base.cardCornerDp,
                        density = base.density,
                        dividerStyle = base.dividerStyle,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val base = m.baseVisuals.list
                m.draftVisuals = m.draftVisuals.copy(
                    list = m.draftVisuals.list.copy(
                        backgrounds = m.draftVisuals.list.backgrounds.copy(
                            useSameBackgroundImage = base.backgrounds.useSameBackgroundImage,
                            sharedBackgroundImageMode = base.backgrounds.sharedBackgroundImageMode,
                        ),
                        layoutStyle = base.layoutStyle,
                        cardCornerDp = base.cardCornerDp,
                        density = base.density,
                        dividerStyle = base.dividerStyle,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    list = m.draftOverrides.list.copy(
                        backgroundSharing = null,
                        layoutStyle = null,
                        cardCornerDp = null,
                        density = null,
                        dividerStyle = null,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun restoreDetailForMode(mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        cancelPick(PickSlotKey.Background(ThemeBackgroundScope.DETAIL, mode))
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val base = m.initialTemplate.detail
                m.draftVisuals = m.draftVisuals.copy(
                    detail = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.detail.copy(
                            light = base.light,
                            backgrounds = m.draftVisuals.detail.backgrounds.copy(light = base.backgrounds.light),
                        )
                        ThemeMode.DARK -> m.draftVisuals.detail.copy(
                            dark = base.dark,
                            backgrounds = m.draftVisuals.detail.backgrounds.copy(dark = base.backgrounds.dark),
                        )
                    },
                )
            }
            is SessionMode.EditBuiltin -> {
                val base = m.baseVisuals.detail
                m.draftVisuals = m.draftVisuals.copy(
                    detail = when (mode) {
                        ThemeMode.LIGHT -> m.draftVisuals.detail.copy(
                            light = base.light,
                            backgrounds = m.draftVisuals.detail.backgrounds.copy(light = base.backgrounds.light),
                        )
                        ThemeMode.DARK -> m.draftVisuals.detail.copy(
                            dark = base.dark,
                            backgrounds = m.draftVisuals.detail.backgrounds.copy(dark = base.backgrounds.dark),
                        )
                    },
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    detail = when (mode) {
                        ThemeMode.LIGHT -> m.draftOverrides.detail.copy(light = ConversationDetailAppearanceOverrides())
                        ThemeMode.DARK -> m.draftOverrides.detail.copy(dark = ConversationDetailAppearanceOverrides())
                    },
                )
            }
        }
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun restoreDetailShared() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val base = m.initialTemplate.detail
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(
                        backgrounds = m.draftVisuals.detail.backgrounds.copy(
                            useSameBackgroundImage = base.backgrounds.useSameBackgroundImage,
                            sharedBackgroundImageMode = base.backgrounds.sharedBackgroundImageMode,
                        ),
                        tintFromBackgroundImage = base.tintFromBackgroundImage,
                        bubbleStyle = base.bubbleStyle,
                        bubbleOpacity = base.bubbleOpacity,
                        bubbleDensity = base.bubbleDensity,
                        inputBorderEnabled = base.inputBorderEnabled,
                        inputBackgroundOpacity = base.inputBackgroundOpacity,
                        metaStyle = base.metaStyle,
                        metaBackdropOpacity = base.metaBackdropOpacity,
                        smartCardStyle = base.smartCardStyle,
                        smartCardOpacity = base.smartCardOpacity,
                        inputPlaceholder = base.inputPlaceholder,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val base = m.baseVisuals.detail
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(
                        backgrounds = m.draftVisuals.detail.backgrounds.copy(
                            useSameBackgroundImage = base.backgrounds.useSameBackgroundImage,
                            sharedBackgroundImageMode = base.backgrounds.sharedBackgroundImageMode,
                        ),
                        tintFromBackgroundImage = base.tintFromBackgroundImage,
                        bubbleStyle = base.bubbleStyle,
                        bubbleOpacity = base.bubbleOpacity,
                        bubbleDensity = base.bubbleDensity,
                        inputBorderEnabled = base.inputBorderEnabled,
                        inputBackgroundOpacity = base.inputBackgroundOpacity,
                        metaStyle = base.metaStyle,
                        metaBackdropOpacity = base.metaBackdropOpacity,
                        smartCardStyle = base.smartCardStyle,
                        smartCardOpacity = base.smartCardOpacity,
                        inputPlaceholder = base.inputPlaceholder,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    detail = m.draftOverrides.detail.copy(
                        backgroundSharing = null,
                        tintFromBackgroundImage = ThemeToggleOverride.UNSET,
                        bubbleStyle = null,
                        bubbleOpacity = null,
                        bubbleDensity = null,
                        inputBorderEnabled = ThemeToggleOverride.UNSET,
                        inputBackgroundOpacity = null,
                        metaStyle = null,
                        metaBackdropOpacity = null,
                        smartCardStyle = null,
                        smartCardOpacity = null,
                        inputPlaceholder = null,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun restoreSmartCards() {
        val current = editableSessionOrNull() ?: return
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseDetail = m.initialTemplate.detail
                val baseShapes = m.initialTemplate.shapes
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(
                        smartCardStyle = baseDetail.smartCardStyle,
                        smartCardOpacity = baseDetail.smartCardOpacity,
                    ),
                    shapes = m.draftVisuals.shapes.copy(
                        cardCornerDp = baseShapes.cardCornerDp,
                    ),
                )
            }
            is SessionMode.EditBuiltin -> {
                val baseDetail = m.baseVisuals.detail
                val baseShapes = m.baseVisuals.shapes
                m.draftVisuals = m.draftVisuals.copy(
                    detail = m.draftVisuals.detail.copy(
                        smartCardStyle = baseDetail.smartCardStyle,
                        smartCardOpacity = baseDetail.smartCardOpacity,
                    ),
                    shapes = m.draftVisuals.shapes.copy(
                        cardCornerDp = baseShapes.cardCornerDp,
                    ),
                )
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = m.draftOverrides.copy(
                    detail = m.draftOverrides.detail.copy(
                        smartCardStyle = null,
                        smartCardOpacity = null,
                    ),
                    shapes = m.draftOverrides.shapes.copy(
                        cardCornerDp = null,
                    ),
                )
            }
        }
        publishReadyState()
    }

    fun restoreBackground(scope: ThemeBackgroundScope, mode: ThemeMode) {
        val current = editableSessionOrNull() ?: return
        cancelPick(PickSlotKey.Background(scope, mode))
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                val baseBg = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> if (mode == ThemeMode.LIGHT) m.initialTemplate.globalBackground.light else m.initialTemplate.globalBackground.dark
                    ThemeBackgroundScope.LIST -> if (mode == ThemeMode.LIGHT) m.initialTemplate.list.backgrounds.light else m.initialTemplate.list.backgrounds.dark
                    ThemeBackgroundScope.DETAIL -> if (mode == ThemeMode.LIGHT) m.initialTemplate.detail.backgrounds.light else m.initialTemplate.detail.backgrounds.dark
                }
                applyBackgroundUpdate(current, scope, mode, baseBg)
            }
            is SessionMode.EditBuiltin -> {
                val baseBg = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> if (mode == ThemeMode.LIGHT) m.baseVisuals.globalBackground.light else m.baseVisuals.globalBackground.dark
                    ThemeBackgroundScope.LIST -> if (mode == ThemeMode.LIGHT) m.baseVisuals.list.backgrounds.light else m.baseVisuals.list.backgrounds.dark
                    ThemeBackgroundScope.DETAIL -> if (mode == ThemeMode.LIGHT) m.baseVisuals.detail.backgrounds.light else m.baseVisuals.detail.backgrounds.dark
                }
                applyBackgroundUpdate(current, scope, mode, baseBg)
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> m.draftOverrides.copy(
                        globalBackground = when (mode) {
                            ThemeMode.LIGHT -> m.draftOverrides.globalBackground.copy(light = null)
                            ThemeMode.DARK -> m.draftOverrides.globalBackground.copy(dark = null)
                        },
                    )
                    ThemeBackgroundScope.LIST -> m.draftOverrides.updateListAppearanceOverride(mode) {
                        it.copy(background = null)
                    }
                    ThemeBackgroundScope.DETAIL -> m.draftOverrides.updateDetailAppearanceOverride(mode) {
                        it.copy(background = null)
                    }
                }
            }
        }
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    /** 编辑器内恢复整个原版：只清除草稿视觉修改，保留显示别名与阅读偏好，仍需保存提交。 */
    fun restoreAllVisualsToOriginal() {
        val current = editableSessionOrNull() ?: return
        cancelAllPicks()
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.initialTemplate
                m.photoState?.apply {
                    useAsBackground = false
                    backgroundDraftRef = null
                    photoError = null
                }
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.baseVisuals
            }
            is SessionMode.EditExisting -> {
                m.draftOverrides = ThemeOverrides()
            }
        }
        discardUnusedDraftImages(current.allReferencedImageRefs())
        publishReadyState()
    }

    fun openCompareOriginal() {
        val current = session ?: return
        val mode = current.mode as? SessionMode.EditExisting ?: return
        val effective = current.effectiveVisuals()
        current.compareState = ThemeCompareState(
            themeId = mode.themeId,
            displayName = mode.displayName,
            originalDisplayName = mode.originalDisplayName,
            publicInfo = mode.publicInfo,
            originalVisuals = mode.original,
            effectiveVisuals = effective,
            overrides = mode.draftOverrides,
            hasVisualOverrides = !mode.draftOverrides.isEmpty(),
            assetFiles = currentPreviewAssetSnapshot(),
        )
        publishReadyState(rebaseIfClean = false)
    }

    fun closeCompareOriginal() {
        val current = session ?: return
        if (current.compareState == null) return
        current.compareState = null
        publishReadyState(rebaseIfClean = false)
    }

    /** 供 ThemeShowcase / 预览在后台线程按需解析图片（自动兼容草稿与正式图）。 */
    suspend fun resolvePreviewAssetFile(reference: ThemeImageReference): File? {
        val draft = synchronized(draftLock) { draftImages[reference]?.draft }
        return withContext(ioDispatcher) {
            if (draft != null) {
                assetRepository.resolve(draft)
            } else {
                assetRepository.resolve(reference)
            }
        }
    }

    // endregion

    // region 保存、冲突处理与退出保护

    fun saveOnly() {
        save(applyTheme = false, exitAfterSave = false)
    }

    fun saveAndApply() {
        save(applyTheme = true, exitAfterSave = true)
    }

    fun save(applyTheme: Boolean = false, exitAfterSave: Boolean = false) {
        val current = session ?: return
        if (current.isSaving || snapshotHolder.released) return
        if (current.isTargetMissing) {
            current.lastError = ThemeEditorErrorReason.TARGET_MISSING
            publishReadyState(rebaseIfClean = false)
            _events.trySend(ThemeEditorEvent.Error(ThemeEditorErrorReason.TARGET_MISSING))
            return
        }
        creationPhotoSaveBlockReason(current)?.let { reason ->
            current.lastError = reason
            publishReadyState(rebaseIfClean = false)
            _events.trySend(ThemeEditorEvent.Error(reason))
            return
        }

        val requiresNaming = current.requiresCreationNaming()
        val validatedMeta = if (requiresNaming) {
            val validation = validateThemeMetadata(
                name = current.metadata.name,
                author = current.metadata.author,
                description = current.metadata.description,
            )
            if (!validation.isValid) {
                current.metadata = current.metadata.copy(
                    nameError = validation.nameError,
                    authorError = validation.authorError,
                    descriptionError = validation.descriptionError,
                )
                val reason = when {
                    validation.nameError != null -> ThemeEditorErrorReason.INVALID_NAME
                    validation.authorError != null -> ThemeEditorErrorReason.INVALID_AUTHOR
                    else -> ThemeEditorErrorReason.INVALID_DESCRIPTION
                }
                current.lastError = reason
                publishReadyState(rebaseIfClean = false)
                _events.trySend(ThemeEditorEvent.Error(reason))
                return
            }
            validation
        } else {
            null
        }

        cancelAllPicks()
        val hasChanges = current.hasUnsavedChanges()
        if (!hasChanges) {
            if (exitAfterSave) {
                viewModelScope.launch {
                    finishAndClose(current)
                    _events.send(
                        ThemeEditorEvent.SavedAndExit(
                            themeId = (current.mode as? SessionMode.EditExisting)?.themeId
                                ?: if (current.mode is SessionMode.EditBuiltin) BUILTIN_THEME_ID else null,
                            applied = false,
                        ),
                    )
                }
            }
            return
        }

        val epoch = sessionEpoch.get()
        current.isSaving = true
        current.showUnsavedExitPrompt = false
        current.conflict = null
        current.lastError = null
        publishReadyState(rebaseIfClean = false)

        val draftImagesSnapshot = synchronized(draftLock) {
            draftImages.mapValues { it.value.draft }
        }
        val baseReadingSnapshot = current.baseReadingPreferences
        val draftReadingSnapshot = current.draftReadingPreferences
        val modeSnapshot = current.mode.snapshot()

        viewModelScope.launch {
            try {
                executeSaveTransaction(
                    epoch = epoch,
                    current = current,
                    modeSnapshot = modeSnapshot,
                    validatedMeta = validatedMeta,
                    baseReadingSnapshot = baseReadingSnapshot,
                    draftReadingSnapshot = draftReadingSnapshot,
                    draftImagesSnapshot = draftImagesSnapshot,
                    applyTheme = applyTheme,
                    exitAfterSave = exitAfterSave,
                    forceCreateCopy = false,
                )
            } finally {
                if (session === current && current.isSaving) {
                    current.isSaving = false
                    publishReadyState()
                }
            }
        }
    }

    fun saveAsNewTheme(
        name: String = session?.metadata?.name.orEmpty(),
        author: String = session?.metadata?.author.orEmpty(),
        description: String = session?.metadata?.description.orEmpty(),
        applyTheme: Boolean = false,
        exitAfterSave: Boolean = true,
    ) {
        val current = session ?: return
        if (current.isSaving || snapshotHolder.released) return
        creationPhotoSaveBlockReason(current)?.let { reason ->
            current.lastError = reason
            publishReadyState(rebaseIfClean = false)
            _events.trySend(ThemeEditorEvent.Error(reason))
            return
        }

        val validation = validateThemeMetadata(name, author, description)
        if (!validation.isValid) {
            current.metadata = current.metadata.copy(
                name = name,
                author = author,
                description = description,
                nameError = validation.nameError,
                authorError = validation.authorError,
                descriptionError = validation.descriptionError,
            )
            val reason = when {
                validation.nameError != null -> ThemeEditorErrorReason.INVALID_NAME
                validation.authorError != null -> ThemeEditorErrorReason.INVALID_AUTHOR
                else -> ThemeEditorErrorReason.INVALID_DESCRIPTION
            }
            current.lastError = reason
            publishReadyState(rebaseIfClean = false)
            _events.trySend(ThemeEditorEvent.Error(reason))
            return
        }

        cancelAllPicks()
        val epoch = sessionEpoch.get()
        current.isSaving = true
        current.showUnsavedExitPrompt = false
        current.conflict = null
        current.lastError = null
        publishReadyState(rebaseIfClean = false)

        val draftImagesSnapshot = synchronized(draftLock) {
            draftImages.mapValues { it.value.draft }
        }
        val baseReadingSnapshot = current.baseReadingPreferences
        val draftReadingSnapshot = current.draftReadingPreferences
        val modeSnapshot = current.mode.snapshot()

        viewModelScope.launch {
            try {
                executeSaveTransaction(
                    epoch = epoch,
                    current = current,
                    modeSnapshot = modeSnapshot,
                    validatedMeta = validation,
                    baseReadingSnapshot = baseReadingSnapshot,
                    draftReadingSnapshot = draftReadingSnapshot,
                    draftImagesSnapshot = draftImagesSnapshot,
                    applyTheme = applyTheme,
                    exitAfterSave = exitAfterSave,
                    forceCreateCopy = true,
                )
            } finally {
                if (session === current && current.isSaving) {
                    current.isSaving = false
                    publishReadyState()
                }
            }
        }
    }

    fun reloadFromLatest() {
        val current = session ?: return
        if (current.isSaving || snapshotHolder.released) return
        val mode = current.mode as? SessionMode.EditExisting ?: return
        val epoch = sessionEpoch.incrementAndGet()
        cancelAllPicks()
        observeLibraryJob?.cancel()
        sessionSyncJob?.cancel()
        sessionSyncRequested = false
        resolveAssetsJob?.cancel()
        current.conflict = null
        current.lastError = null
        current.showUnsavedExitPrompt = false

        viewModelScope.launch {
            val newSnapshot = runCatching { libraryRepository.acquireAssetSnapshot() }.getOrElse {
                // 重新载入快照失败时为新 epoch 恢复库观测器，避免原本健康的观测器因代次递增永久失明。
                if (!snapshotHolder.released && sessionEpoch.get() == epoch && session === current) {
                    current.lastError = ThemeEditorErrorReason.LIBRARY_LOAD_FAILED
                    startObservingLibrary(epoch)
                    publishReadyState(rebaseIfClean = false)
                }
                _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.LIBRARY_LOAD_FAILED))
                return@launch
            }
            val latest = newSnapshot.library.findTheme(mode.themeId)
            if (latest == null) {
                withContext(NonCancellable) { newSnapshot.release() }
                if (!snapshotHolder.released && sessionEpoch.get() == epoch && session === current) {
                    current.isTargetMissing = true
                    current.lastError = ThemeEditorErrorReason.TARGET_MISSING
                    startObservingLibrary(epoch)
                    publishReadyState(rebaseIfClean = false)
                }
                _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.TARGET_MISSING))
                return@launch
            }
            val swap = snapshotHolder.adoptOrRelease(newSnapshot) {
                !snapshotHolder.released && sessionEpoch.get() == epoch
            }
            swap.snapshotToRelease?.let { old ->
                withContext(NonCancellable) { old.release() }
            }
            if (!swap.adopted) return@launch

            val latestReading = newSnapshot.library.readingPreferences.normalized()
            mode.displayName = latest.displayName
            mode.originalDisplayName = latest.originalDisplayName
            mode.publicInfo = latest.publicInfo
            mode.baseRevision = latest.revision
            mode.original = latest.original
            mode.baseOverrides = latest.overrides
            mode.draftOverrides = latest.overrides
            current.baseReadingPreferences = latestReading
            current.draftReadingPreferences = latestReading
            current.latestObservedReadingPreferences = latestReading
            current.existingDisplayNames = newSnapshot.library.installedThemes.map { it.displayName }
            current.isTargetMissing = false
            current.isTargetActive = newSnapshot.library.activeThemeId == mode.themeId
            resolvedFormalAssets = emptyMap()
            resolvedFormalKeys = emptySet()
            resolvingFormalKeys = emptySet()
            discardUnusedDraftImages(emptySet())
            startObservingLibrary(epoch)
            publishReadyState(rebaseIfClean = false)
        }
    }

    fun dismissConflict() {
        val current = session ?: return
        if (current.conflict == null) return
        current.conflict = null
        publishReadyState(rebaseIfClean = false)
    }

    fun requestExit() {
        val current = session ?: run {
            _events.trySend(ThemeEditorEvent.NavigateBack)
            return
        }
        if (current.isSaving) return
        if (current.hasUnsavedChanges() || current.isTargetMissing) {
            current.showUnsavedExitPrompt = true
            publishReadyState(rebaseIfClean = false)
            return
        }
        viewModelScope.launch {
            finishAndClose(current)
            _events.send(ThemeEditorEvent.NavigateBack)
        }
    }

    fun dismissExitPrompt() {
        val current = session ?: return
        if (!current.showUnsavedExitPrompt) return
        current.showUnsavedExitPrompt = false
        publishReadyState(rebaseIfClean = false)
    }

    fun saveAndExit(applyTheme: Boolean = false) {
        save(applyTheme = applyTheme, exitAfterSave = true)
    }

    fun confirmDiscardAndExit() {
        val current = session
        sessionEpoch.incrementAndGet()
        cancelAllPicks()
        resolveAssetsJob?.cancel()
        current?.let {
            it.showUnsavedExitPrompt = false
            clearCreationTempPhoto(it)
        }
        discardAllDraftImages()
        session = null
        val detached = snapshotHolder.releaseAndClear()
        viewModelScope.launch {
            withContext(NonCancellable) {
                detached?.release()
            }
            _events.send(ThemeEditorEvent.NavigateBack)
        }
    }

    private suspend fun executeSaveTransaction(
        epoch: Long,
        current: InternalSession,
        modeSnapshot: SessionModeSnapshot,
        validatedMeta: vip.mystery0.pixel.text.domain.theme.ThemeMetadataValidationResult?,
        baseReadingSnapshot: ReadingPreferences,
        draftReadingSnapshot: ReadingPreferences,
        draftImagesSnapshot: Map<ThemeImageReference, ThemeImageDraft>,
        applyTheme: Boolean,
        exitAfterSave: Boolean,
        forceCreateCopy: Boolean,
    ) {
        val publishedMapping = linkedMapOf<ThemeImageReference, ThemeImageReference>()
        var savedThemeId: String? = null
        var committedLibraryResult: ThemeLibrary? = null
        var createdAsNewTheme = false

        val result = libraryRepository.updateWithAssets(
            prepare = { staging ->
                publishedMapping.clear()
                val draftRefsToPublish = modeSnapshot.referencedImageRefs()
                    .filter { it in draftImagesSnapshot }
                for (draftRef in draftRefsToPublish) {
                    val draft = draftImagesSnapshot.getValue(draftRef)
                    val draftFile = withContext(ioDispatcher) {
                        assetRepository.resolve(draft)
                    } ?: error("missing theme image draft file draft_id=${draft.draftId}")
                    val formalRef = staging.publish(draftFile).getOrThrow()
                    publishedMapping[draftRef] = formalRef
                }
            },
            transform = { latestLibrary ->
                val readingMerge = mergeReadingPreferences(
                    base = baseReadingSnapshot,
                    latest = latestLibrary.readingPreferences,
                    draft = draftReadingSnapshot,
                )
                val readingConflicts = readingMerge.conflicts
                    .map { ThemeSaveConflictField.Reading(it) }
                    .toSet()

                when {
                    !forceCreateCopy && modeSnapshot is SessionModeSnapshot.EditExisting -> {
                        val resolvedDraftOverrides = modeSnapshot.draftOverrides
                            .replacingBackgroundAssets(publishedMapping)
                        require(resolvedDraftOverrides.allSlotImageReferences().none { it in draftImagesSnapshot }) {
                            "unresolved draft image placeholder in overrides"
                        }
                        when (
                            val merge = latestLibrary.mergeThemeOverrides(
                                themeId = modeSnapshot.themeId,
                                baseRevision = modeSnapshot.baseRevision,
                                baseOverrides = modeSnapshot.baseOverrides,
                                draftOverrides = resolvedDraftOverrides,
                            )
                        ) {
                            ThemeOverridesMergeResult.ThemeMissing -> {
                                throw EditorSaveAbort(AbortKind.TargetMissing)
                            }
                            ThemeOverridesMergeResult.ThemeNotEditable -> {
                                throw EditorSaveAbort(AbortKind.Failed)
                            }
                            is ThemeOverridesMergeResult.Conflict -> {
                                val visualConflicts = merge.conflictingFields
                                    .map { ThemeSaveConflictField.Visual(it) }
                                    .toSet()
                                throw EditorSaveAbort(
                                    AbortKind.Conflict(visualConflicts + readingConflicts),
                                )
                            }
                            is ThemeOverridesMergeResult.Merged -> {
                                if (readingConflicts.isNotEmpty()) {
                                    throw EditorSaveAbort(AbortKind.Conflict(readingConflicts))
                                }
                                savedThemeId = modeSnapshot.themeId
                                val next = if (readingMerge.preferences != merge.library.readingPreferences) {
                                    merge.library.copy(readingPreferences = readingMerge.preferences)
                                } else {
                                    merge.library
                                }
                                committedLibraryResult = next
                                next
                            }
                        }
                    }

                    !forceCreateCopy && modeSnapshot is SessionModeSnapshot.EditBuiltin &&
                        modeSnapshot.draftVisuals == modeSnapshot.baseVisuals -> {
                        if (readingConflicts.isNotEmpty()) {
                            throw EditorSaveAbort(AbortKind.Conflict(readingConflicts))
                        }
                        savedThemeId = BUILTIN_THEME_ID
                        val next = if (readingMerge.preferences != latestLibrary.readingPreferences) {
                            latestLibrary.copy(readingPreferences = readingMerge.preferences)
                        } else {
                            latestLibrary
                        }
                        committedLibraryResult = next
                        next
                    }

                    else -> {
                        // 全局阅读偏好不属于单个主题；仅在普通新建/编辑内置时严格阻断冲突，另存为新主题时冲突字段直接保留最新版并合入未冲突改动。
                        if (!forceCreateCopy && readingConflicts.isNotEmpty()) {
                            throw EditorSaveAbort(AbortKind.Conflict(readingConflicts))
                        }
                        val meta = validatedMeta ?: error("missing metadata for created theme")
                        val rawVisuals = modeSnapshot.effectiveVisuals()
                        val resolvedVisuals = rawVisuals
                            .replacingBackgroundAssets(publishedMapping)
                            .toIndependentOriginal()
                        require(resolvedVisuals.allSlotImageReferences().none { it in draftImagesSnapshot }) {
                            "unresolved draft image placeholder in created theme"
                        }
                        val generatedId = newThemeId()
                        require(
                            generatedId.isNotBlank() &&
                                generatedId != BUILTIN_THEME_ID &&
                                latestLibrary.findTheme(generatedId) == null,
                        ) {
                            "invalid generated theme id"
                        }
                        val displayName = meta.normalizedName!!
                        val createdTheme = InstalledTheme(
                            id = generatedId,
                            displayName = displayName,
                            originalDisplayName = displayName,
                            publicInfo = ThemePublicInfo(
                                author = meta.normalizedAuthor,
                                description = meta.normalizedDescription,
                            ),
                            source = if (forceCreateCopy && modeSnapshot is SessionModeSnapshot.EditExisting) {
                                ThemeSource.CREATED
                            } else {
                                modeSnapshot.creationSource
                            },
                            installedAt = clock(),
                            revision = 0L,
                            original = resolvedVisuals,
                            overrides = ThemeOverrides(),
                        )
                        savedThemeId = generatedId
                        createdAsNewTheme = true
                        val next = latestLibrary.copy(
                            activeThemeId = if (applyTheme) generatedId else latestLibrary.activeThemeId,
                            readingPreferences = readingMerge.preferences,
                            installedThemes = latestLibrary.installedThemes + createdTheme,
                        )
                        committedLibraryResult = next
                        next
                    }
                }
            },
            onCommitted = {
                // 索引已提交且仍持有提交锁：接管目标正式图快照或退出释放旧快照，中间不留空窗。
                if (exitAfterSave) {
                    val old = snapshotHolder.releaseAndClear()
                    old?.release()
                } else {
                    val newSnapshot = libraryRepository.acquireAssetSnapshot()
                    val swap = snapshotHolder.adoptOrRelease(newSnapshot) {
                        !snapshotHolder.released && sessionEpoch.get() == epoch
                    }
                    swap.snapshotToRelease?.release()
                }
            },
        )

        if (result.isSuccess) {
            val committed = committedLibraryResult ?: libraryRepository.library.value
            val committedThemeId = savedThemeId
            val committedDrafts = synchronized(draftLock) {
                val removed = mutableListOf<ThemeImageDraft>()
                draftImagesSnapshot.keys.forEach { key ->
                    draftImages.remove(key)?.let { removed += it.draft }
                }
                removed
            }
            discardDraftsAsync(committedDrafts)

            if (exitAfterSave) {
                sessionEpoch.incrementAndGet()
                clearCreationTempPhoto(current)
                discardAllDraftImages()
                session = null
                _events.send(
                    ThemeEditorEvent.SavedAndExit(
                        themeId = committedThemeId,
                        applied = applyTheme && createdAsNewTheme,
                    ),
                )
            } else {
                val committedReading = committed.readingPreferences.normalized()
                current.baseReadingPreferences = committedReading
                current.draftReadingPreferences = committedReading
                current.latestObservedReadingPreferences = committedReading
                current.isSaving = false
                current.lastError = null
                current.conflict = null
                current.isTargetMissing = false

                if (createdAsNewTheme && committedThemeId != null) {
                    val created = committed.findTheme(committedThemeId)
                    clearCreationTempPhoto(current)
                    if (created != null) {
                        current.mode = SessionMode.EditExisting(
                            themeId = created.id,
                            displayName = created.displayName,
                            originalDisplayName = created.originalDisplayName,
                            publicInfo = created.publicInfo,
                            baseRevision = created.revision,
                            original = created.original,
                            baseOverrides = created.overrides,
                            draftOverrides = created.overrides,
                        )
                        current.isTargetActive = committed.activeThemeId == created.id
                    }
                } else if (current.mode is SessionMode.EditExisting && committedThemeId != null) {
                    val updated = committed.findTheme(committedThemeId)
                    val mode = current.mode as SessionMode.EditExisting
                    if (updated != null) {
                        mode.displayName = updated.displayName
                        mode.originalDisplayName = updated.originalDisplayName
                        mode.publicInfo = updated.publicInfo
                        mode.baseRevision = updated.revision
                        mode.original = updated.original
                        mode.baseOverrides = updated.overrides
                        mode.draftOverrides = updated.overrides
                        current.isTargetActive = committed.activeThemeId == updated.id
                    }
                }
                publishReadyState()
                _events.send(
                    ThemeEditorEvent.Saved(
                        themeId = committedThemeId,
                        applied = applyTheme && createdAsNewTheme,
                    ),
                )
            }
            return
        }

        val error = result.exceptionOrNull()
        if (error is CancellationException) {
            throw error
        }
        current.isSaving = false
        when (error) {
            is EditorSaveAbort -> when (val kind = error.kind) {
                AbortKind.TargetMissing -> {
                    current.isTargetMissing = true
                    current.lastError = ThemeEditorErrorReason.TARGET_MISSING
                    publishReadyState(rebaseIfClean = false)
                    _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.TARGET_MISSING))
                }
                is AbortKind.Conflict -> {
                    val baseName = when (val m = current.mode) {
                        is SessionMode.EditExisting -> m.displayName
                        is SessionMode.EditBuiltin -> BUILTIN_THEME_ID
                        is SessionMode.Creation -> current.metadata.name
                    }
                    val suggested = suggestDuplicateThemeName(baseName, current.existingDisplayNames)
                        ?: "${baseName.takeUnicodeCodePoints(60)} (2)"
                    current.conflict = ThemeEditorConflictState(
                        conflictingFields = kind.fields,
                        suggestedCopyName = suggested,
                    )
                    current.lastError = ThemeEditorErrorReason.SAVE_CONFLICT
                    publishReadyState(rebaseIfClean = false)
                    _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.SAVE_CONFLICT))
                }
                AbortKind.Failed -> {
                    current.lastError = ThemeEditorErrorReason.SAVE_FAILED
                    publishReadyState(rebaseIfClean = false)
                    _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.SAVE_FAILED))
                }
            }
            else -> {
                logger.warning("theme editor save failed type=${error?.javaClass?.simpleName}")
                current.lastError = ThemeEditorErrorReason.SAVE_FAILED
                publishReadyState(rebaseIfClean = false)
                _events.send(ThemeEditorEvent.Error(ThemeEditorErrorReason.SAVE_FAILED))
            }
        }
    }

    // endregion

    override fun onCleared() {
        val detached = snapshotHolder.takeForDestroy()
        sessionEpoch.incrementAndGet()
        observeLibraryJob?.cancel()
        sessionSyncJob?.cancel()
        resolveAssetsJob?.cancel()
        cancelAllPicks()
        session?.let(::clearCreationTempPhoto)
        session = null
        val draftsToDiscard = synchronized(draftLock) {
            draftImages.values.map { it.draft }.also { draftImages.clear() }
        }
        if (detached != null || draftsToDiscard.isNotEmpty()) {
            cleanupScope.launch(NonCancellable) {
                draftsToDiscard.forEach(assetRepository::discardDraft)
                detached?.release()
            }
        }
    }

    private suspend fun finishAndClose(current: InternalSession) {
        sessionEpoch.incrementAndGet()
        cancelAllPicks()
        resolveAssetsJob?.cancel()
        clearCreationTempPhoto(current)
        discardAllDraftImages()
        session = null
        val detached = snapshotHolder.releaseAndClear()
        withContext(NonCancellable) {
            detached?.release()
        }
    }

    private fun creationPhotoSaveBlockReason(current: InternalSession): ThemeEditorErrorReason? {
        val creation = current.mode as? SessionMode.Creation ?: return null
        val photo = creation.photoState ?: return null
        if (photo.isExtractingColor) {
            return photo.photoError ?: ThemeEditorErrorReason.IMAGE_UNREADABLE
        }
        if (photo.isPreparingBackground) {
            return ThemeEditorErrorReason.IMAGE_BACKGROUND_READ_FAILED
        }
        if (!photo.hasExtractedOnce && creation.draftVisuals == creation.initialTemplate) {
            return photo.photoError ?: ThemeEditorErrorReason.IMAGE_UNREADABLE
        }
        return null
    }

    private fun editableSessionOrNull(
        allowDuringSave: Boolean = false,
        allowWhenTargetMissing: Boolean = false,
    ): InternalSession? {
        if (snapshotHolder.released) return null
        val current = session ?: return null
        if (!allowDuringSave && current.isSaving) return null
        if (!allowWhenTargetMissing && current.isTargetMissing) return null
        return current
    }

    private fun isTokenStillValid(token: ThemeImagePickToken): Boolean {
        if (snapshotHolder.released) return false
        if (token.sessionEpoch != sessionEpoch.get()) return false
        val current = session ?: return false
        if (current.isSaving) return false
        val slot = slotKeyFor(token.purpose)
        if (activePickTokens[slot] != token.requestId) return false
        return when (token.purpose) {
            ThemeImagePickPurpose.CreationPhoto -> current.mode is SessionMode.Creation
            is ThemeImagePickPurpose.GlobalExtractSeed,
            is ThemeImagePickPurpose.Background,
            -> true
        }
    }

    private fun cancelPick(slot: PickSlotKey) {
        activePickTokens.remove(slot)
        pickJobs.remove(slot)?.cancel()
    }

    private fun cancelAllPicks() {
        activePickTokens.clear()
        pickJobs.values.forEach { it.cancel() }
        pickJobs.clear()
    }

    private fun cancelModeBoundPicks(newMode: ThemeMode) {
        val slots = (activePickTokens.keys + pickJobs.keys).toSet()
        slots.forEach { key ->
            val shouldCancel = when (key) {
                PickSlotKey.CreationPhoto,
                PickSlotKey.CreationPhotoBackground,
                -> false
                is PickSlotKey.GlobalExtractSeed -> key.mode != newMode
                is PickSlotKey.Background -> key.mode != newMode
            }
            if (shouldCancel) {
                cancelPick(key)
            }
        }
    }

    private fun cancelIncompatiblePicksForSection(section: ThemeEditorSection) {
        val allowedScope = scopeForSection(section)
        val slots = (activePickTokens.keys + pickJobs.keys).toSet()
        slots.forEach { key ->
            val shouldCancel = when (key) {
                PickSlotKey.CreationPhoto,
                PickSlotKey.CreationPhotoBackground,
                -> false
                is PickSlotKey.GlobalExtractSeed -> section != ThemeEditorSection.GLOBAL
                is PickSlotKey.Background -> key.scope != allowedScope
            }
            if (shouldCancel) {
                cancelPick(key)
            }
        }
    }

    private fun scopeForSection(section: ThemeEditorSection): ThemeBackgroundScope = when (section) {
        ThemeEditorSection.GLOBAL,
        ThemeEditorSection.SMART_CARDS,
        -> ThemeBackgroundScope.GLOBAL
        ThemeEditorSection.LIST -> ThemeBackgroundScope.LIST
        ThemeEditorSection.DETAIL -> ThemeBackgroundScope.DETAIL
    }

    private fun hasActiveBackgroundPick(): Boolean =
        pickJobs.keys.any { it is PickSlotKey.Background || it is PickSlotKey.CreationPhotoBackground }

    private fun canEditBackgroundSlot(
        current: InternalSession,
        scope: ThemeBackgroundScope,
        mode: ThemeMode,
    ): Boolean {
        val backgrounds = when (scope) {
            ThemeBackgroundScope.GLOBAL -> current.effectiveVisuals().globalBackground
            ThemeBackgroundScope.LIST -> current.effectiveVisuals().list.backgrounds
            ThemeBackgroundScope.DETAIL -> current.effectiveVisuals().detail.backgrounds
        }
        return !backgrounds.useSameBackgroundImage || mode == backgrounds.sharedBackgroundImageMode
    }

    private fun registerDraft(draft: ThemeImageDraft, file: File?): ThemeImageReference {
        val ref = ThemeImageReference("pt_session_draft_${draftSeq.incrementAndGet()}_${draft.draftId}")
        synchronized(draftLock) {
            draftImages[ref] = DraftEntry(draft = draft, file = file)
        }
        return ref
    }

    private fun discardUnusedDraftImages(stillReferenced: Set<ThemeImageReference>) {
        val removed = synchronized(draftLock) {
            val list = mutableListOf<ThemeImageDraft>()
            val iterator = draftImages.entries.iterator()
            while (iterator.hasNext()) {
                val (ref, entry) = iterator.next()
                if (ref !in stillReferenced) {
                    iterator.remove()
                    list += entry.draft
                }
            }
            list
        }
        discardDraftsAsync(removed)
    }

    private fun discardAllDraftImages() {
        val removed = synchronized(draftLock) {
            if (draftImages.isEmpty()) return
            draftImages.values.map { it.draft }.also { draftImages.clear() }
        }
        discardDraftsAsync(removed)
    }

    private fun discardDraftsAsync(drafts: List<ThemeImageDraft>) {
        if (drafts.isEmpty()) return
        cleanupScope.launch(NonCancellable) {
            drafts.forEach(assetRepository::discardDraft)
        }
    }

    private fun clearCreationTempPhoto(current: InternalSession) {
        val creation = current.mode as? SessionMode.Creation ?: return
        val photo = creation.photoState ?: return
        photo.sourceUri = null
        photo.thumbnailBytes = null
        photo.extractedSeedColor = null
        photo.backgroundDraftRef = null
    }

    private fun currentPreviewAssetSnapshot(): Map<ThemeImageReference, File> {
        if (highTextContrastEnabled.value) {
            return synchronized(draftLock) {
                draftImages.mapNotNull { (ref, entry) -> entry.file?.let { ref to it } }.toMap()
            }
        }
        val combined = linkedMapOf<ThemeImageReference, File>()
        combined.putAll(resolvedFormalAssets)
        synchronized(draftLock) {
            draftImages.forEach { (ref, entry) ->
                entry.file?.let { combined[ref] = it }
            }
        }
        return combined
    }

    private fun scheduleFormalAssetResolutionIfNeeded(current: InternalSession) {
        if (highTextContrastEnabled.value) {
            return
        }
        val needed = current.formalReferencedImageRefs()
        if (needed.isEmpty()) {
            resolveAssetsJob?.cancel()
            resolvedFormalAssets = emptyMap()
            resolvedFormalKeys = emptySet()
            resolvingFormalKeys = emptySet()
            return
        }
        if (needed == resolvedFormalKeys || (needed == resolvingFormalKeys && resolveAssetsJob?.isActive == true)) {
            return
        }
        val epoch = sessionEpoch.get()
        resolveAssetsJob?.cancel()
        resolvingFormalKeys = needed
        resolveAssetsJob = viewModelScope.launch {
            val resolved = withContext(ioDispatcher) {
                needed.mapNotNull { ref -> assetRepository.resolve(ref)?.let { ref to it } }.toMap()
            }
            if (isActive && sessionEpoch.get() == epoch && !snapshotHolder.released && session === current) {
                resolvedFormalAssets = resolved
                resolvedFormalKeys = needed
                resolvingFormalKeys = emptySet()
                publishReadyState(rebaseIfClean = false)
            }
        }
    }

    private fun applyBackgroundUpdate(
        current: InternalSession,
        scope: ThemeBackgroundScope,
        mode: ThemeMode,
        background: ThemeBackground,
    ) {
        when (val m = current.mode) {
            is SessionMode.Creation -> {
                m.draftVisuals = m.draftVisuals.updateBackground(scope, mode, background)
            }
            is SessionMode.EditBuiltin -> {
                m.draftVisuals = m.draftVisuals.updateBackground(scope, mode, background)
            }
            is SessionMode.EditExisting -> {
                val origBg = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> if (mode == ThemeMode.LIGHT) m.original.globalBackground.light else m.original.globalBackground.dark
                    ThemeBackgroundScope.LIST -> if (mode == ThemeMode.LIGHT) m.original.list.backgrounds.light else m.original.list.backgrounds.dark
                    ThemeBackgroundScope.DETAIL -> if (mode == ThemeMode.LIGHT) m.original.detail.backgrounds.light else m.original.detail.backgrounds.dark
                }
                val overrideBg = if (background == origBg) null else background
                m.draftOverrides = when (scope) {
                    ThemeBackgroundScope.GLOBAL -> m.draftOverrides.copy(
                        globalBackground = when (mode) {
                            ThemeMode.LIGHT -> m.draftOverrides.globalBackground.copy(light = overrideBg)
                            ThemeMode.DARK -> m.draftOverrides.globalBackground.copy(dark = overrideBg)
                        },
                    )
                    ThemeBackgroundScope.LIST -> m.draftOverrides.updateListAppearanceOverride(mode) {
                        it.copy(background = overrideBg)
                    }
                    ThemeBackgroundScope.DETAIL -> m.draftOverrides.updateDetailAppearanceOverride(mode) {
                        it.copy(background = overrideBg)
                    }
                }
            }
        }
    }

    private fun publishReadyState(rebaseIfClean: Boolean = true) {
        val current = session ?: return
        if (snapshotHolder.released) return

        // 在每次状态重算前对未修改字段执行最新库同步，防止手动撤回后仍保留过期投影与旧快照。
        if (!current.isSaving && !current.isTargetMissing) {
            val latestLibrary = libraryRepository.library.value
            rebaseUntouchedReadingPreferences(current, latestLibrary.readingPreferences)
            if (rebaseIfClean && current.mode is SessionMode.EditExisting) {
                val mode = current.mode as SessionMode.EditExisting
                val latestTheme = latestLibrary.findTheme(mode.themeId)
                if (latestTheme == null) {
                    current.isTargetMissing = true
                    current.isTargetActive = false
                } else {
                    current.isTargetActive = latestLibrary.activeThemeId == mode.themeId
                    mode.displayName = latestTheme.displayName
                    val cleanVisual = mode.draftOverrides == mode.baseOverrides && !hasActiveBackgroundPick()
                    if (cleanVisual && latestTheme.revision != mode.baseRevision) {
                        requestCleanSessionRebase(sessionEpoch.get(), mode.themeId)
                    }
                }
            }
        }

        // 若在编辑器中替换或清除了创建照片对应的全局背景，同步解除背景开关引用以免回退后误删新背景。
        (current.mode as? SessionMode.Creation)?.let { creation ->
            val photo = creation.photoState
            val bgDraft = photo?.backgroundDraftRef
            if (photo != null && bgDraft != null &&
                creation.draftVisuals.globalBackground.light != ThemeBackground.image(bgDraft)
            ) {
                photo.useAsBackground = false
                photo.backgroundDraftRef = null
            }
        }

        scheduleFormalAssetResolutionIfNeeded(current)

        val preview = current.effectiveVisuals()
        val original = current.originalVisuals()
        val draftOverrides = (current.mode as? SessionMode.EditExisting)?.draftOverrides ?: ThemeOverrides()
        val previewAssets = currentPreviewAssetSnapshot()
        val resolvedAssetKeys = if (highTextContrastEnabled.value) {
            emptySet()
        } else {
            resolvedFormalKeys + synchronized(draftLock) { draftImages.keys.toSet() }
        }
        val suggested = if (current.requiresCreationNaming()) {
            suggestDuplicateThemeName(current.metadata.name, current.existingDisplayNames)
        } else {
            null
        }
        val creationPhotoState = (current.mode as? SessionMode.Creation)?.photoState?.let { p ->
            ThemeEditorCreationPhotoState(
                hasSelectedPhoto = !p.sourceUri.isNullOrBlank(),
                extractedSeedColor = p.extractedSeedColor,
                thumbnailBytes = p.thumbnailBytes,
                useAsBackground = p.useAsBackground,
                isExtractingColor = p.isExtractingColor,
                isPreparingBackground = p.isPreparingBackground,
                photoError = p.photoError,
            )
        }
        val visualChanges = current.hasVisualChanges()
        val readingChanges = current.hasReadingChanges()
        val listBgActive = preview.resolveBackground(ThemeBackgroundScope.LIST, current.previewMode).hasVisualBackdrop

        _uiState.value = ThemeEditorUiState.Ready(
            isCreationFlow = current.mode is SessionMode.Creation,
            requiresCreationNaming = current.requiresCreationNaming(),
            targetThemeId = when (val m = current.mode) {
                is SessionMode.EditExisting -> m.themeId
                is SessionMode.EditBuiltin -> BUILTIN_THEME_ID
                is SessionMode.Creation -> null
            },
            targetDisplayName = when (val m = current.mode) {
                is SessionMode.EditExisting -> m.displayName
                is SessionMode.EditBuiltin -> BUILTIN_THEME_ID
                is SessionMode.Creation -> current.metadata.name
            },
            isTargetActive = current.isTargetActive,
            isTargetMissing = current.isTargetMissing,
            section = current.section,
            previewPage = current.previewPage,
            previewMode = current.previewMode,
            highTextContrastEnabled = highTextContrastEnabled.value,
            previewVisuals = preview,
            originalVisuals = original,
            draftOverrides = draftOverrides,
            readingPreferences = current.draftReadingPreferences,
            previewAssets = previewAssets,
            resolvedAssetKeys = resolvedAssetKeys,
            isListBackgroundActiveForPreviewMode = listBgActive,
            hasVisualChanges = visualChanges,
            hasReadingChanges = readingChanges,
            hasUnsavedChanges = current.hasUnsavedChanges(),
            unsavedChangeCount = current.unsavedChangeCount(),
            isSaving = current.isSaving,
            showUnsavedExitPrompt = current.showUnsavedExitPrompt,
            metadata = current.metadata.copy(suggestedDuplicateName = suggested),
            creationPhoto = creationPhotoState,
            conflict = current.conflict,
            lastError = current.lastError,
            comparingOriginal = current.compareState,
        )
    }

    private fun slotKeyFor(purpose: ThemeImagePickPurpose): PickSlotKey = when (purpose) {
        ThemeImagePickPurpose.CreationPhoto -> PickSlotKey.CreationPhoto
        is ThemeImagePickPurpose.GlobalExtractSeed -> PickSlotKey.GlobalExtractSeed(purpose.mode)
        is ThemeImagePickPurpose.Background -> PickSlotKey.Background(purpose.scope, purpose.mode)
    }

    private sealed interface PickSlotKey {
        data object CreationPhoto : PickSlotKey
        data object CreationPhotoBackground : PickSlotKey
        data class GlobalExtractSeed(val mode: ThemeMode) : PickSlotKey
        data class Background(val scope: ThemeBackgroundScope, val mode: ThemeMode) : PickSlotKey
    }

    private class DraftEntry(
        val draft: ThemeImageDraft,
        val file: File?,
    )

    private inner class InternalSession(
        var mode: SessionMode,
        var baseReadingPreferences: ReadingPreferences,
        var draftReadingPreferences: ReadingPreferences,
        var latestObservedReadingPreferences: ReadingPreferences,
        var existingDisplayNames: List<String>,
        var section: ThemeEditorSection = ThemeEditorSection.GLOBAL,
        var previewPage: ThemePreviewPage = ThemePreviewPage.CONVERSATIONS,
        var previewMode: ThemeMode = ThemeMode.LIGHT,
        var isTargetActive: Boolean = false,
        var isTargetMissing: Boolean = false,
        var isSaving: Boolean = false,
        var showUnsavedExitPrompt: Boolean = false,
        var metadata: ThemeEditorMetadataState = ThemeEditorMetadataState(),
        var conflict: ThemeEditorConflictState? = null,
        var lastError: ThemeEditorErrorReason? = null,
        var compareState: ThemeCompareState? = null,
    ) {
        fun requiresCreationNaming(): Boolean = when (val m = mode) {
            is SessionMode.Creation -> true
            is SessionMode.EditBuiltin -> m.draftVisuals != m.baseVisuals
            is SessionMode.EditExisting -> false
        }

        fun effectiveVisuals(): ThemeVisuals = when (val m = mode) {
            is SessionMode.Creation -> m.draftVisuals
            is SessionMode.EditBuiltin -> m.draftVisuals
            is SessionMode.EditExisting -> InstalledTheme(
                id = m.themeId,
                displayName = m.displayName,
                originalDisplayName = m.originalDisplayName,
                publicInfo = m.publicInfo,
                original = m.original,
                overrides = m.draftOverrides,
            ).effectiveVisuals()
        }

        fun originalVisuals(): ThemeVisuals = when (val m = mode) {
            is SessionMode.Creation -> m.initialTemplate
            is SessionMode.EditBuiltin -> m.baseVisuals
            is SessionMode.EditExisting -> m.original
        }

        fun allReferencedImageRefs(): Set<ThemeImageReference> = when (val m = mode) {
            is SessionMode.Creation -> m.draftVisuals.allSlotImageReferences()
            is SessionMode.EditBuiltin -> m.draftVisuals.allSlotImageReferences()
            is SessionMode.EditExisting -> m.draftOverrides.allSlotImageReferences()
        }

        fun formalReferencedImageRefs(): Set<ThemeImageReference> {
            val all = effectiveVisuals().allSlotImageReferences() +
                originalVisuals().allSlotImageReferences() +
                allReferencedImageRefs()
            return synchronized(draftLock) {
                all.filterNotTo(linkedSetOf()) { it in draftImages }
            }
        }

        fun hasVisualChanges(): Boolean = when (val m = mode) {
            is SessionMode.Creation -> m.draftVisuals != m.initialTemplate || m.photoState?.hasExtractedOnce == true
            is SessionMode.EditBuiltin -> m.draftVisuals != m.baseVisuals
            is SessionMode.EditExisting -> m.draftOverrides != m.baseOverrides
        }

        fun hasReadingChanges(): Boolean = draftReadingPreferences != baseReadingPreferences

        fun hasUnsavedChanges(): Boolean {
            if (hasVisualChanges() || hasReadingChanges()) return true
            if (mode is SessionMode.Creation) {
                return metadata.name.isNotBlank() ||
                    metadata.author.isNotBlank() ||
                    metadata.description.isNotBlank()
            }
            return false
        }

        fun unsavedChangeCount(): Int {
            val visualCount = when (val m = mode) {
                is SessionMode.Creation -> countVisualChanges(m.initialTemplate, m.draftVisuals)
                is SessionMode.EditBuiltin -> countVisualChanges(m.baseVisuals, m.draftVisuals)
                is SessionMode.EditExisting -> countOverrideChanges(m.baseOverrides, m.draftOverrides)
            }
            return visualCount + countReadingChanges(baseReadingPreferences, draftReadingPreferences)
        }
    }

    private sealed interface SessionMode {
        fun snapshot(): SessionModeSnapshot

        class Creation(
            val source: ThemeSource,
            val initialTemplate: ThemeVisuals,
            var draftVisuals: ThemeVisuals,
            val photoState: CreationPhotoInternal?,
        ) : SessionMode {
            override fun snapshot(): SessionModeSnapshot = SessionModeSnapshot.Creation(
                source = source,
                draftVisuals = draftVisuals,
            )
        }

        class EditBuiltin(
            val baseVisuals: ThemeVisuals,
            var draftVisuals: ThemeVisuals,
        ) : SessionMode {
            override fun snapshot(): SessionModeSnapshot = SessionModeSnapshot.EditBuiltin(
                baseVisuals = baseVisuals,
                draftVisuals = draftVisuals,
            )
        }

        class EditExisting(
            val themeId: String,
            var displayName: String,
            var originalDisplayName: String,
            var publicInfo: ThemePublicInfo,
            var baseRevision: Long,
            var original: ThemeVisuals,
            var baseOverrides: ThemeOverrides,
            var draftOverrides: ThemeOverrides,
        ) : SessionMode {
            override fun snapshot(): SessionModeSnapshot = SessionModeSnapshot.EditExisting(
                themeId = themeId,
                baseRevision = baseRevision,
                original = original,
                baseOverrides = baseOverrides,
                draftOverrides = draftOverrides,
            )
        }
    }

    private sealed interface SessionModeSnapshot {
        val creationSource: ThemeSource
        fun referencedImageRefs(): Set<ThemeImageReference>
        fun effectiveVisuals(): ThemeVisuals

        data class Creation(
            val source: ThemeSource,
            val draftVisuals: ThemeVisuals,
        ) : SessionModeSnapshot {
            override val creationSource: ThemeSource get() = source
            override fun referencedImageRefs(): Set<ThemeImageReference> = draftVisuals.allSlotImageReferences()
            override fun effectiveVisuals(): ThemeVisuals = draftVisuals
        }

        data class EditBuiltin(
            val baseVisuals: ThemeVisuals,
            val draftVisuals: ThemeVisuals,
        ) : SessionModeSnapshot {
            override val creationSource: ThemeSource get() = ThemeSource.CREATED
            override fun referencedImageRefs(): Set<ThemeImageReference> = draftVisuals.allSlotImageReferences()
            override fun effectiveVisuals(): ThemeVisuals = draftVisuals
        }

        data class EditExisting(
            val themeId: String,
            val baseRevision: Long,
            val original: ThemeVisuals,
            val baseOverrides: ThemeOverrides,
            val draftOverrides: ThemeOverrides,
        ) : SessionModeSnapshot {
            override val creationSource: ThemeSource get() = ThemeSource.CREATED
            override fun referencedImageRefs(): Set<ThemeImageReference> = draftOverrides.allSlotImageReferences()
            override fun effectiveVisuals(): ThemeVisuals = InstalledTheme(
                id = themeId,
                displayName = themeId,
                original = original,
                overrides = draftOverrides,
            ).effectiveVisuals()
        }
    }

    private class CreationPhotoInternal(
        var hasExtractedOnce: Boolean,
        var sourceUri: String?,
        var extractedSeedColor: Int?,
        var thumbnailBytes: ByteArray?,
        var useAsBackground: Boolean,
        var backgroundDraftRef: ThemeImageReference?,
        var isExtractingColor: Boolean,
        var isPreparingBackground: Boolean,
        var photoError: ThemeEditorErrorReason?,
    )

    private sealed interface AbortKind {
        data object TargetMissing : AbortKind
        data class Conflict(val fields: Set<ThemeSaveConflictField>) : AbortKind
        data object Failed : AbortKind
    }

    private class EditorSaveAbort(val kind: AbortKind) : IllegalStateException("theme editor save aborted")
}

private class DirectColorValue(val value: ThemeColorReference?)
private class OverrideColorValue(val value: ThemeColorSelection?)

private fun resolveDirectColorInput(
    input: ThemeColorInput,
    baseColor: ThemeColorReference?,
): DirectColorValue? = when (input) {
    ThemeColorInput.UseAuthorOriginal -> DirectColorValue(baseColor)
    ThemeColorInput.FollowGlobal -> DirectColorValue(null)
    is ThemeColorInput.MaterialRole -> DirectColorValue(
        ThemeColorReference(ThemeColorType.MATERIAL_ROLE, input.role.storageValue),
    )
    is ThemeColorInput.CustomArgb -> {
        val hex = normalizeArgbString(input.argb) ?: return null
        DirectColorValue(ThemeColorReference(ThemeColorType.CUSTOM_ARGB, hex))
    }
}

private fun resolveOverrideColorInput(
    input: ThemeColorInput,
    authorColor: ThemeColorReference?,
): OverrideColorValue? = when (input) {
    ThemeColorInput.UseAuthorOriginal -> OverrideColorValue(null)
    ThemeColorInput.FollowGlobal -> {
        if (authorColor == null) OverrideColorValue(null)
        else OverrideColorValue(ThemeColorSelection.inherit())
    }
    is ThemeColorInput.MaterialRole -> {
        val ref = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, input.role.storageValue)
        if (ref == authorColor) OverrideColorValue(null)
        else OverrideColorValue(ThemeColorSelection.custom(ref))
    }
    is ThemeColorInput.CustomArgb -> {
        val hex = normalizeArgbString(input.argb) ?: return null
        val ref = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, hex)
        if (ref == authorColor) OverrideColorValue(null)
        else OverrideColorValue(ThemeColorSelection.custom(ref))
    }
}

private fun ThemeVisuals.updateBackground(
    scope: ThemeBackgroundScope,
    mode: ThemeMode,
    background: ThemeBackground,
): ThemeVisuals = when (scope) {
    ThemeBackgroundScope.GLOBAL -> copy(
        globalBackground = when (mode) {
            ThemeMode.LIGHT -> globalBackground.copy(light = background)
            ThemeMode.DARK -> globalBackground.copy(dark = background)
        },
    )
    ThemeBackgroundScope.LIST -> copy(
        list = list.copy(
            backgrounds = when (mode) {
                ThemeMode.LIGHT -> list.backgrounds.copy(light = background)
                ThemeMode.DARK -> list.backgrounds.copy(dark = background)
            },
        ),
    )
    ThemeBackgroundScope.DETAIL -> copy(
        detail = detail.copy(
            backgrounds = when (mode) {
                ThemeMode.LIGHT -> detail.backgrounds.copy(light = background)
                ThemeMode.DARK -> detail.backgrounds.copy(dark = background)
            },
        ),
    )
}

private fun ThemeVisuals.updateBackgroundSharing(
    scope: ThemeBackgroundScope,
    useSame: Boolean,
    sharedMode: ThemeMode,
): ThemeVisuals = when (scope) {
    ThemeBackgroundScope.GLOBAL -> copy(
        globalBackground = globalBackground.copy(
            useSameBackgroundImage = useSame,
            sharedBackgroundImageMode = sharedMode,
        ),
    )
    ThemeBackgroundScope.LIST -> copy(
        list = list.copy(
            backgrounds = list.backgrounds.copy(
                useSameBackgroundImage = useSame,
                sharedBackgroundImageMode = sharedMode,
            ),
        ),
    )
    ThemeBackgroundScope.DETAIL -> copy(
        detail = detail.copy(
            backgrounds = detail.backgrounds.copy(
                useSameBackgroundImage = useSame,
                sharedBackgroundImageMode = sharedMode,
            ),
        ),
    )
}

private fun ThemeVisuals.updateListAppearance(
    mode: ThemeMode,
    transform: (ConversationListAppearance) -> ConversationListAppearance,
): ThemeVisuals = copy(
    list = when (mode) {
        ThemeMode.LIGHT -> list.copy(light = transform(list.light))
        ThemeMode.DARK -> list.copy(dark = transform(list.dark))
    },
)

private fun ThemeVisuals.updateDetailColors(
    mode: ThemeMode,
    transform: (ConversationDetailColors) -> ConversationDetailColors,
): ThemeVisuals = copy(
    detail = when (mode) {
        ThemeMode.LIGHT -> detail.copy(light = transform(detail.light))
        ThemeMode.DARK -> detail.copy(dark = transform(detail.dark))
    },
)

private fun ThemeOverrides.updateListAppearanceOverride(
    mode: ThemeMode,
    transform: (ConversationListAppearanceOverrides) -> ConversationListAppearanceOverrides,
): ThemeOverrides = copy(
    list = when (mode) {
        ThemeMode.LIGHT -> list.copy(light = transform(list.light))
        ThemeMode.DARK -> list.copy(dark = transform(list.dark))
    },
)

private fun ThemeOverrides.updateDetailAppearanceOverride(
    mode: ThemeMode,
    transform: (ConversationDetailAppearanceOverrides) -> ConversationDetailAppearanceOverrides,
): ThemeOverrides = copy(
    detail = when (mode) {
        ThemeMode.LIGHT -> detail.copy(light = transform(detail.light))
        ThemeMode.DARK -> detail.copy(dark = transform(detail.dark))
    },
)

private const val DEFAULT_FIXED_SEED_COLOR = 0xFF3B6090.toInt()

private fun ConversationListAppearance.getColor(field: ThemeListColorField): ThemeColorReference? =
    when (field) {
        ThemeListColorField.ROW_BACKGROUND -> rowBackgroundColor
        ThemeListColorField.SENDER -> senderColor
        ThemeListColorField.SUMMARY -> summaryColor
        ThemeListColorField.TIMESTAMP -> timestampColor
        ThemeListColorField.UNREAD_INDICATOR -> unreadIndicatorColor
        ThemeListColorField.SELECTED_ROW_BACKGROUND -> selectedRowBackgroundColor
    }

private fun ConversationListAppearance.withColor(
    field: ThemeListColorField,
    color: ThemeColorReference?,
): ConversationListAppearance = when (field) {
    ThemeListColorField.ROW_BACKGROUND -> copy(rowBackgroundColor = color)
    ThemeListColorField.SENDER -> copy(senderColor = color)
    ThemeListColorField.SUMMARY -> copy(summaryColor = color)
    ThemeListColorField.TIMESTAMP -> copy(timestampColor = color)
    ThemeListColorField.UNREAD_INDICATOR -> copy(unreadIndicatorColor = color)
    ThemeListColorField.SELECTED_ROW_BACKGROUND -> copy(selectedRowBackgroundColor = color)
}

private fun ConversationListAppearanceOverrides.withSelection(
    field: ThemeListColorField,
    selection: ThemeColorSelection?,
): ConversationListAppearanceOverrides = when (field) {
    ThemeListColorField.ROW_BACKGROUND -> copy(rowBackgroundColor = selection)
    ThemeListColorField.SENDER -> copy(senderColor = selection)
    ThemeListColorField.SUMMARY -> copy(summaryColor = selection)
    ThemeListColorField.TIMESTAMP -> copy(timestampColor = selection)
    ThemeListColorField.UNREAD_INDICATOR -> copy(unreadIndicatorColor = selection)
    ThemeListColorField.SELECTED_ROW_BACKGROUND -> copy(selectedRowBackgroundColor = selection)
}

private fun ConversationDetailColors.getColor(field: ThemeDetailColorField): ThemeColorReference? =
    when (field) {
        ThemeDetailColorField.RECEIVED_TEXT -> receivedTextColor
        ThemeDetailColorField.SENT_TEXT -> sentTextColor
        ThemeDetailColorField.RECEIVED_BUBBLE -> receivedBubbleColor
        ThemeDetailColorField.SENT_BUBBLE -> sentBubbleColor
        ThemeDetailColorField.RECEIVED_BUBBLE_BORDER -> receivedBubbleBorderColor
        ThemeDetailColorField.SENT_BUBBLE_BORDER -> sentBubbleBorderColor
        ThemeDetailColorField.LINK -> linkColor
        ThemeDetailColorField.META_TEXT -> metaTextColor
        ThemeDetailColorField.INPUT_BACKGROUND -> inputBackgroundColor
        ThemeDetailColorField.SEND_BUTTON -> sendButtonColor
    }

private fun ConversationDetailColors.withColor(
    field: ThemeDetailColorField,
    color: ThemeColorReference?,
): ConversationDetailColors = when (field) {
    ThemeDetailColorField.RECEIVED_TEXT -> copy(receivedTextColor = color)
    ThemeDetailColorField.SENT_TEXT -> copy(sentTextColor = color)
    ThemeDetailColorField.RECEIVED_BUBBLE -> copy(receivedBubbleColor = color)
    ThemeDetailColorField.SENT_BUBBLE -> copy(sentBubbleColor = color)
    ThemeDetailColorField.RECEIVED_BUBBLE_BORDER -> copy(receivedBubbleBorderColor = color)
    ThemeDetailColorField.SENT_BUBBLE_BORDER -> copy(sentBubbleBorderColor = color)
    ThemeDetailColorField.LINK -> copy(linkColor = color)
    ThemeDetailColorField.META_TEXT -> copy(metaTextColor = color)
    ThemeDetailColorField.INPUT_BACKGROUND -> copy(inputBackgroundColor = color)
    ThemeDetailColorField.SEND_BUTTON -> copy(sendButtonColor = color)
}

private fun ConversationDetailAppearanceOverrides.withSelection(
    field: ThemeDetailColorField,
    selection: ThemeColorSelection?,
): ConversationDetailAppearanceOverrides = when (field) {
    ThemeDetailColorField.RECEIVED_TEXT -> copy(receivedTextColor = selection)
    ThemeDetailColorField.SENT_TEXT -> copy(sentTextColor = selection)
    ThemeDetailColorField.RECEIVED_BUBBLE -> copy(receivedBubbleColor = selection)
    ThemeDetailColorField.SENT_BUBBLE -> copy(sentBubbleColor = selection)
    ThemeDetailColorField.RECEIVED_BUBBLE_BORDER -> copy(receivedBubbleBorderColor = selection)
    ThemeDetailColorField.SENT_BUBBLE_BORDER -> copy(sentBubbleBorderColor = selection)
    ThemeDetailColorField.LINK -> copy(linkColor = selection)
    ThemeDetailColorField.META_TEXT -> copy(metaTextColor = selection)
    ThemeDetailColorField.INPUT_BACKGROUND -> copy(inputBackgroundColor = selection)
    ThemeDetailColorField.SEND_BUTTON -> copy(sendButtonColor = selection)
}
