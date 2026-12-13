package vip.mystery0.pixel.text.data.repository

import java.util.UUID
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

    override suspend fun captureEditSession(): Result<ThemeConfigurationEditSession> {
        val loaded = ensureLoaded()
        if (loaded.isFailure) {
            return Result.failure(
                loaded.exceptionOrNull() ?: IllegalStateException("theme library load failed"),
            )
        }
        val library = libraryRepository.library.value
        val theme = library.activeTheme()
        val configuration = library.toLegacyConfiguration(theme.id)
            ?: return Result.failure(IllegalStateException("active theme missing"))
        return Result.success(
            ThemeConfigurationEditSession(
                target = ThemeConfigurationEditTarget(theme.id, theme.revision),
                configuration = configuration,
            ),
        )
    }

    override fun observeTheme(themeId: String): Flow<ThemeConfiguration?> =
        libraryRepository.library
            .map { library -> library.toLegacyConfiguration(themeId) }
            .distinctUntilChanged()

    override suspend fun saveForTarget(
        target: ThemeConfigurationEditTarget,
        base: ThemeConfiguration,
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
                val loaded = libraryRepository.ensureLoaded()
                if (loaded.isFailure) {
                    return@withLock Result.failure(
                        loaded.exceptionOrNull()
                            ?: IllegalStateException("theme library load failed"),
                    )
                }
                val library = libraryRepository.library.value
                val theme = library.activeTheme()
                val base = library.toLegacyConfiguration(theme.id)
                    ?: return@withLock Result.failure(
                        IllegalStateException("active theme missing"),
                    )
                val result = runCatching {
                    val target = transform(base)
                    require(!target.containsDraftPlaceholder()) {
                        "theme configuration contains draft placeholder"
                    }
                    libraryRepository.update { current ->
                        applyLegacyConfiguration(
                            library = current,
                            themeId = theme.id,
                            base = current.toLegacyConfiguration(theme.id)
                                ?: error("active theme missing"),
                            target = target,
                            newThemeId = newThemeId(),
                            installedAt = installedAt(),
                        )?.library ?: error("active theme missing")
                    }.getOrThrow()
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
}
