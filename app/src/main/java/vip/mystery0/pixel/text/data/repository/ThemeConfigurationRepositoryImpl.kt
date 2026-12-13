package vip.mystery0.pixel.text.data.repository

import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.applyLegacyConfiguration
import vip.mystery0.pixel.text.data.theme.toLegacyConfiguration
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_SCHEMA_VERSION
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationRepository
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.normalized

/**
 * 旧详情页、捏合缩放与自定义入口的兼容层。
 *
 * 只投影新库活动主题并从同一权威状态写回，不再持有 SharedPreferences 或第二条写盘路径。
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

    override suspend fun save(configuration: ThemeConfiguration): Result<Unit> {
        return write { _ ->
            requireSupportedSchemaVersion(configuration)
            configuration.normalized()
        }
    }

    override suspend fun update(
        transform: (ThemeConfiguration) -> ThemeConfiguration,
    ): Result<Unit> {
        return write { base ->
            val target = transform(base)
            requireSupportedSchemaVersion(target)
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
                val result = runCatching {
                    libraryRepository.update { library ->
                        val base = library.toLegacyConfiguration()
                        val target = transform(base)
                        applyLegacyConfiguration(
                            library = library,
                            base = base,
                            target = target,
                            newThemeId = newThemeId(),
                            installedAt = installedAt(),
                        )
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
}
