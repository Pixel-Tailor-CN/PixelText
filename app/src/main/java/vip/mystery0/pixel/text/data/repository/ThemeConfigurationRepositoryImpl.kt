package vip.mystery0.pixel.text.data.repository

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.applyLegacyConfiguration
import vip.mystery0.pixel.text.data.theme.mergeLegacyConfigurations
import vip.mystery0.pixel.text.data.theme.toLegacyConfiguration
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_SCHEMA_VERSION
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditSession
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditTarget
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationRepository
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.normalized

/**
 * 旧详情页、捏合缩放与自定义入口的兼容层。
 *
 * 只投影新库指定安装项并从同一权威状态写回，不再持有 SharedPreferences 或第二条写盘路径。
 * 编辑器打开时绑定安装 ID 与修订，保存时按该目标三方合并，活动项切换不会把草稿写到另一主题。
 */
class ThemeConfigurationRepositoryImpl(
    private val libraryRepository: ThemeLibraryRepository,
    private val scope: CoroutineScope,
    private val newThemeId: () -> String = { "custom_${UUID.randomUUID()}" },
    private val installedAt: () -> Long = { System.currentTimeMillis() },
) : ThemeConfigurationRepository {
    private val mutex = Mutex()
    private val _configuration = MutableStateFlow(
        libraryRepository.library.value.toLegacyConfiguration(),
    )
    override val configuration: StateFlow<ThemeConfiguration> = _configuration.asStateFlow()

    init {
        scope.launch {
            libraryRepository.library.collect { library ->
                _configuration.value = library.toLegacyConfiguration()
            }
        }
    }

    override suspend fun ensureLoaded(): Result<Unit> {
        return libraryRepository.ensureLoaded().map { }
    }

    /** 捕获目标投影与正式图快照；失败时保证快照已释放。 */
    private suspend fun captureSession(themeId: String?): Result<CapturedEditSession> {
        val snapshot = try {
            libraryRepository.acquireAssetSnapshot()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return Result.failure(error)
        }
        val library = snapshot.library
        val theme = if (themeId == null) {
            library.activeTheme()
        } else {
            library.findTheme(themeId)
        }
        val configuration = theme?.let { library.toLegacyConfiguration(it.id) }
        if (theme == null || configuration == null) {
            snapshot.release()
            return Result.failure(IllegalStateException("theme target missing"))
        }
        return Result.success(
            CapturedEditSession(
                target = ThemeConfigurationEditTarget(theme.id, theme.revision),
                configuration = configuration,
                snapshot = snapshot,
            ),
        )
    }

    override suspend fun captureEditSession(
        themeId: String?,
    ): Result<ThemeConfigurationEditSession> {
        val captured = captureSession(themeId)
        if (captured.isFailure) {
            return Result.failure(
                captured.exceptionOrNull() ?: IllegalStateException("theme target missing"),
            )
        }
        val next = captured.getOrThrow()
        return Result.success(
            ThemeConfigurationEditSession(
                target = next.target,
                configuration = next.configuration,
                snapshot = next.snapshot,
            ),
        )
    }

    override suspend fun refreshEditSession(
        session: ThemeConfigurationEditSession,
        themeId: String,
        canAdopt: () -> Boolean,
        onAdopted: (ThemeConfiguration) -> Unit,
    ): Result<ThemeConfigurationEditSession> {
        // 整个交接不可取消：新快照要么进入会话，要么在此释放，调用方返回时被取消也不滞留。
        return withContext(NonCancellable) {
            val captured = captureSession(themeId)
            if (captured.isFailure) {
                return@withContext Result.failure(
                    captured.exceptionOrNull() ?: IllegalStateException("theme target missing"),
                )
            }
            val next = captured.getOrThrow()
            val handover = session.adoptOrRelease(
                newTarget = next.target,
                newConfiguration = next.configuration,
                snapshot = next.snapshot,
                canAdopt = canAdopt,
            )
            try {
                // 先让页面展示新投影，再释放旧快照；回调不挂起，用户编辑不会插在两者之间。
                if (handover.adopted) {
                    onAdopted(session.configuration)
                }
            } finally {
                handover.snapshotToRelease?.release()
            }
            if (handover.adopted) {
                Result.success(session)
            } else {
                Result.failure(EditSessionHandoverDeclined())
            }
        }
    }

    override suspend fun releaseEditSession(session: ThemeConfigurationEditSession) {
        withContext(NonCancellable) {
            session.takeSnapshotForRelease()?.release()
        }
    }

    override fun releaseEditSessionAsync(session: ThemeConfigurationEditSession) {
        scope.launch { releaseEditSession(session) }
    }

    override fun observeTheme(themeId: String): Flow<ThemeConfiguration?> =
        libraryRepository.library
            .map { library -> library.toLegacyConfiguration(themeId) }
            .distinctUntilChanged()

    override suspend fun saveForTarget(
        target: ThemeConfigurationEditTarget,
        base: ThemeConfiguration,
        session: ThemeConfigurationEditSession?,
        prepare: suspend (ThemeAssetStaging) -> ThemeConfiguration,
    ): ThemeConfigurationSaveResult {
        val loaded = ensureLoaded()
        if (loaded.isFailure) {
            return ThemeConfigurationSaveResult.Failed(
                loaded.exceptionOrNull() ?: IllegalStateException("theme library load failed"),
            )
        }
        var preparedDraft: ThemeConfiguration? = null
        var savedTargetId: String? = null
        var savedLibrary: ThemeLibrary? = null
        val result = libraryRepository.updateWithAssets(
            prepare = { staging ->
                preparedDraft = prepare(staging)
            },
            transform = { library ->
                val latest = library.toLegacyConfiguration(target.themeId)
                    ?: throw LegacySaveAbort(
                        ThemeConfigurationSaveResult.TargetMissing(target.themeId),
                    )
                val draft = preparedDraft
                    ?: throw IllegalStateException("theme draft was not prepared")
                require(!draft.containsDraftPlaceholder()) {
                    "theme draft placeholder was not resolved"
                }
                val merge = mergeLegacyConfigurations(base, latest, draft)
                if (merge.conflicts.isNotEmpty()) {
                    throw LegacySaveAbort(
                        ThemeConfigurationSaveResult.Conflict(merge.conflicts),
                    )
                }
                val application = applyLegacyConfiguration(
                    library = library,
                    themeId = target.themeId,
                    base = latest,
                    target = merge.configuration,
                    newThemeId = newThemeId(),
                    installedAt = installedAt(),
                ) ?: throw LegacySaveAbort(
                    ThemeConfigurationSaveResult.TargetMissing(target.themeId),
                )
                savedTargetId = application.targetThemeId
                savedLibrary = application.library
                application.library
            },
            onCommitted = { committed ->
                // 索引已提交且仍持有提交锁：此时接管保存目标的正式图，外部删除只能排在后面。
                val targetId = savedTargetId
                if (session != null && targetId != null) {
                    val theme = committed.findTheme(targetId)
                    val configuration = committed.toLegacyConfiguration(targetId)
                    if (theme != null && configuration != null) {
                        val snapshot = libraryRepository.acquireAssetSnapshot()
                        val handover = session.adoptOrRelease(
                            newTarget = ThemeConfigurationEditTarget(theme.id, theme.revision),
                            newConfiguration = configuration,
                            snapshot = snapshot,
                            canAdopt = { true },
                        )
                        handover.snapshotToRelease?.release()
                    }
                }
            },
        )
        if (result.isSuccess) {
            val targetId = savedTargetId ?: target.themeId
            val library = savedLibrary ?: libraryRepository.library.value
            val configuration = library.toLegacyConfiguration(targetId)
                ?: libraryRepository.library.value.toLegacyConfiguration()
            _configuration.value = libraryRepository.library.value.toLegacyConfiguration()
            return ThemeConfigurationSaveResult.Saved(
                target = ThemeConfigurationEditTarget(
                    themeId = targetId,
                    revision = library.findTheme(targetId)?.revision ?: 0L,
                ),
                configuration = configuration,
            )
        }
        val error = result.exceptionOrNull()
        if (error is LegacySaveAbort) {
            return error.result
        }
        return ThemeConfigurationSaveResult.Failed(
            error ?: IllegalStateException("theme save failed"),
        )
    }

    override suspend fun save(configuration: ThemeConfiguration): Result<Unit> {
        return write { _ ->
            requireSupportedSchemaVersion(configuration)
            require(!configuration.containsDraftPlaceholder()) {
                "theme configuration contains draft placeholder"
            }
            configuration.normalized()
        }
    }

    override suspend fun update(
        transform: (ThemeConfiguration) -> ThemeConfiguration,
    ): Result<Unit> {
        return write { base ->
            val target = transform(base)
            requireSupportedSchemaVersion(target)
            require(!target.containsDraftPlaceholder()) {
                "theme configuration contains draft placeholder"
            }
            target.normalized()
        }
    }

    private suspend fun write(
        transform: (ThemeConfiguration) -> ThemeConfiguration,
    ): Result<Unit> {
        return withContext(NonCancellable) {
            mutex.withLock {
                // 读取、用户变换和应用必须在同一仓库提交边界内针对最新库执行一次，
                // 不能先用锁外旧投影生成整份 target 再写回。
                val result = libraryRepository.update { current ->
                    val theme = current.activeTheme()
                    val base = current.toLegacyConfiguration(theme.id)
                        ?: error("active theme missing")
                    val target = transform(base)
                    require(!target.containsDraftPlaceholder()) {
                        "theme configuration contains draft placeholder"
                    }
                    applyLegacyConfiguration(
                        library = current,
                        themeId = theme.id,
                        base = base,
                        target = target,
                        newThemeId = newThemeId(),
                        installedAt = installedAt(),
                    )?.library ?: error("active theme missing")
                }
                if (result.isSuccess) {
                    _configuration.value =
                        libraryRepository.library.value.toLegacyConfiguration()
                }
                result
            }
        }
    }

    private fun requireSupportedSchemaVersion(configuration: ThemeConfiguration) {
        require(configuration.schemaVersion == CURRENT_THEME_SCHEMA_VERSION) {
            "unsupported theme configuration schema version=${configuration.schemaVersion}"
        }
    }

    private fun ThemeConfiguration.containsDraftPlaceholder(): Boolean {
        val module = conversationDetail
        return module.light.backgroundImage?.assetId?.startsWith("draft:") == true ||
            module.dark.backgroundImage?.assetId?.startsWith("draft:") == true
    }

    private class LegacySaveAbort(
        val result: ThemeConfigurationSaveResult,
    ) : IllegalStateException("theme save aborted")

    /** 交接边界内确认草稿已变脏或页面已退出；旧保护保持不变。 */
    private class EditSessionHandoverDeclined : IllegalStateException("theme session handover declined")

    private class CapturedEditSession(
        val target: ThemeConfigurationEditTarget,
        val configuration: ThemeConfiguration,
        val snapshot: ThemeAssetSnapshot,
    )
}
