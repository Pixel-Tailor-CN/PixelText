package vip.mystery0.pixel.text.di

import java.io.File
import java.util.UUID
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.AndroidThemePackageImageProcessor
import vip.mystery0.pixel.text.data.theme.AndroidThemePackageUriGateway
import vip.mystery0.pixel.text.data.theme.ThemePackageCodec
import vip.mystery0.pixel.text.data.theme.ThemePackageImageProcessor
import vip.mystery0.pixel.text.data.theme.ThemePackageShareStore
import vip.mystery0.pixel.text.data.theme.ThemePackageUriGateway
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemePackageRepository
import vip.mystery0.pixel.text.ui.theme.HighTextContrastMonitor
import vip.mystery0.pixel.text.viewmodel.ThemeExportViewModel
import vip.mystery0.pixel.text.viewmodel.ThemeImportViewModel

private class ThemePackageStartupCleaner(
    packageRepository: ThemePackageRepository,
    shareStore: ThemePackageShareStore,
    scope: CoroutineScope,
) {
    private val logger = Logger.getLogger("ThemePackageStartup")

    init {
        // 仅在主进程 Koin 启动后于 IO 线程异步清理残留包暂存与过期分享缓存（:crash 不启动 Koin）。
        scope.launch(Dispatchers.IO) {
            runCatching { packageRepository.cleanStaleWork() }
                .onFailure { logger.warning("clean stale theme package work failed") }
            runCatching { shareStore.cleanExpiredShares() }
                .onFailure { logger.warning("clean expired theme package shares failed") }
        }
    }
}

val themePackageModule = module {
    single<ThemePackageImageProcessor> { AndroidThemePackageImageProcessor() }
    single { ThemePackageCodec(imageProcessor = get()) }
    single<ThemePackageRepository> {
        ThemePackageRepositoryImpl(
            libraryRepository = get(),
            assetRepository = get(),
            codec = get(),
            imageProcessor = get(),
            workDir = File(androidContext().cacheDir, "theme_packages"),
            newThemeId = { "imported_${UUID.randomUUID()}" },
            nowMillis = { System.currentTimeMillis() },
        )
    }
    single {
        val cacheRoot = androidContext().cacheDir
        ThemePackageShareStore(
            cacheRoot = cacheRoot,
            shareDir = File(cacheRoot, ThemePackageShareStore.SHARE_DIR_NAME),
        )
    }
    single { AndroidThemePackageUriGateway(androidContext()) }
    single<ThemePackageUriGateway> { get<AndroidThemePackageUriGateway>() }
    single(createdAtStart = true) {
        ThemePackageStartupCleaner(
            packageRepository = get(),
            shareStore = get(),
            scope = get(named("themeLibraryScope")),
        )
    }
    viewModel {
        ThemeImportViewModel(
            packageRepository = get(),
            libraryRepository = get(),
            highTextContrast = get<HighTextContrastMonitor>().enabled,
            uriGateway = get(),
            cleanupScope = get(named("themeLibraryScope")),
        )
    }
    viewModel {
        val assetRepository = get<ThemeAssetRepository>()
        ThemeExportViewModel(
            packageRepository = get(),
            libraryRepository = get(),
            highTextContrast = get<HighTextContrastMonitor>().enabled,
            shareStore = get(),
            uriGateway = get(),
            assetExists = { ref -> assetRepository.resolve(ref)?.isFile == true },
            cleanupScope = get(named("themeLibraryScope")),
        )
    }
}
