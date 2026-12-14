package vip.mystery0.pixel.text.viewmodel.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.util.ArrayDeque
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.theme.DefaultThemeFileSystem
import vip.mystery0.pixel.text.data.theme.THEME_LIBRARY_FILE_NAME
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.data.theme.ThemeFileSystem
import vip.mystery0.pixel.text.data.theme.ThemeLegacySource
import vip.mystery0.pixel.text.data.theme.ThemeLibraryStorage
import vip.mystery0.pixel.text.data.theme.createThemeMoshi
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

/**
 * 可控顺序调度器：按显式入队与推进运行协程任务，避免 Thread.sleep 或非确定性并发。
 */
internal class ControlledTestDispatcher : CoroutineDispatcher() {
    private val queue = ArrayDeque<Runnable>()
    private var draining = false

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        synchronized(queue) {
            queue.addLast(block)
        }
    }

    fun runCurrent() {
        if (draining) return
        draining = true
        try {
            while (true) {
                val next = synchronized(queue) {
                    if (queue.isEmpty()) null else queue.removeFirst()
                } ?: break
                next.run()
            }
        } finally {
            draining = false
        }
    }

    fun runNext(): Boolean {
        val next = synchronized(queue) {
            if (queue.isEmpty()) null else queue.removeFirst()
        } ?: return false
        next.run()
        return true
    }

    fun pendingCount(): Int = synchronized(queue) { queue.size }
}

/**
 * 可控文件系统门栓与故障注入，直接包装真实磁盘文件操作。
 */
internal class ControlledThemeFileSystem : ThemeFileSystem {
    private val delegate = DefaultThemeFileSystem

    @Volatile
    var failMoveTarget: String? = null

    @Volatile
    var failNextMove: Boolean = false

    @Volatile
    var failReadTarget: String? = null

    @Volatile
    var onBeforeMove: ((File) -> Unit)? = null

    @Volatile
    var readCount: Int = 0

    override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)

    override fun exists(file: File): Boolean = delegate.exists(file)

    override fun readBytes(file: File): ByteArray {
        readCount++
        if (file.name == failReadTarget) {
            error("injected read failure")
        }
        return delegate.readBytes(file)
    }

    override fun writeBytes(file: File, bytes: ByteArray) = delegate.writeBytes(file, bytes)

    override fun copyFile(source: File, target: File) = delegate.copyFile(source, target)

    override fun moveAtomically(source: File, target: File) {
        onBeforeMove?.invoke(target)
        if (failNextMove) {
            failNextMove = false
            error("injected atomic move failure")
        }
        if (target.name == failMoveTarget) {
            error("injected atomic move failure target=${target.name}")
        }
        delegate.moveAtomically(source, target)
    }

    override fun publishNoReplace(source: File, target: File) =
        delegate.publishNoReplace(source, target)

    override fun delete(file: File): Boolean = delegate.delete(file)

    override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
}

internal class EmptyLegacySource : ThemeLegacySource {
    override fun readLegacyConfigurationJson(): String? = null
    override fun readLegacyTextScale(): Float? = null
    override fun clearLegacyConfiguration() = Unit
    override fun clearLegacyTextScale() = Unit
}

internal class AssetPickGate(
    val nonCancellable: Boolean = false,
) {
    val entered = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
}

/**
 * 使用真实 ThemeAssetStore 落盘草稿与正式图的受控图片仓库。
 * 可按 URI 注入可读字节、失效错误和挂起门栓。
 */
internal class ControlledThemeAssetRepository(
    val store: ThemeAssetStore,
) : ThemeAssetRepository {
    private val nextDraftSeq = AtomicInteger(0)
    private val ioMutex = Any()
    private val uriPayloads = mutableMapOf<String, ByteArray>()
    private val failingUris = mutableMapOf<String, Throwable>()
    private val pendingGates = mutableMapOf<String, AssetPickGate>()

    @Volatile
    var createDraftCalls: Int = 0
        private set

    val createdDrafts = CopyOnWriteArrayList<ThemeImageDraft>()
    val discardedDrafts = CopyOnWriteArrayList<ThemeImageDraft>()

    fun putReadableUri(uri: String, bytes: ByteArray) {
        synchronized(ioMutex) {
            failingUris.remove(uri)
            uriPayloads[uri] = bytes
        }
    }

    fun expireUri(uri: String, error: Throwable = IllegalStateException("uri permission expired")) {
        synchronized(ioMutex) {
            uriPayloads.remove(uri)
            failingUris[uri] = error
        }
    }

    fun gateUri(uri: String, nonCancellable: Boolean = false): AssetPickGate {
        val gate = AssetPickGate(nonCancellable = nonCancellable)
        synchronized(ioMutex) {
            pendingGates[uri] = gate
        }
        return gate
    }

    override suspend fun createDraftBackground(
        mode: ThemeMode,
        sourceUri: String,
    ): Result<ThemeImageDraft> {
        createDraftCalls++
        val gate = synchronized(ioMutex) { pendingGates.remove(sourceUri) }
        gate?.let {
            it.entered.complete(Unit)
            if (it.nonCancellable) {
                withContext(NonCancellable) { it.release.await() }
            } else {
                it.release.await()
            }
        }
        val failure = synchronized(ioMutex) { failingUris[sourceUri] }
        failure?.let { return Result.failure(it) }
        val bytes = synchronized(ioMutex) { uriPayloads[sourceUri] }
            ?: return Result.failure(IllegalArgumentException("unreadable uri"))
        val draftId = "draft_${nextDraftSeq.incrementAndGet()}"
        val draft = ThemeImageDraft(draftId = draftId, mode = mode)
        val file = store.draftFileForWrite(draftId)
            ?: return Result.failure(IllegalStateException("invalid draft path"))
        file.writeBytes(bytes)
        store.registerDraft(draftId)
        createdDrafts += draft
        return Result.success(draft)
    }

    override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> =
        store.publishDraft(draft)

    override fun discardDraft(draft: ThemeImageDraft) {
        store.discardDraft(draft)
        discardedDrafts += draft
    }

    override fun resolve(reference: ThemeImageReference): File? = store.resolve(reference)

    override fun resolve(draft: ThemeImageDraft): File? = store.resolve(draft)

    override suspend fun cleanStaleDrafts() {
        store.cleanStaleDrafts(ThemeAssetStore.STALE_DRAFT_AGE_MILLIS)
    }
}

/**
 * 受控图片取色器，支持返回种子与缩略图、透明图失败、读取失败和挂起门栓。
 */
internal class ControlledThemeImageColorExtractor : ThemeImageColorExtractor {
    private val results = mutableMapOf<String, ThemeImageColorExtractionResult>()
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    var extractCalls: Int = 0
        private set

    fun setResult(uri: String, result: ThemeImageColorExtractionResult) {
        results[uri] = result
    }

    fun gateUri(uri: String): CompletableDeferred<Unit> {
        val gate = CompletableDeferred<Unit>()
        gates[uri] = gate
        return gate
    }

    override suspend fun extract(sourceUri: String): ThemeImageColorExtractionResult {
        extractCalls++
        gates.remove(sourceUri)?.await()
        return results[sourceUri] ?: ThemeImageColorExtractionResult.Unreadable
    }
}

internal class ThemeSessionTestEnv(
    val rootDir: File,
    val fs: ControlledThemeFileSystem = ControlledThemeFileSystem(),
    val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
) {
    val indexDir = File(rootDir, "theme_library").apply { mkdirs() }
    val assetsDir = File(rootDir, "theme_assets").apply { mkdirs() }
    val draftsDir = File(rootDir, "theme_drafts").apply { mkdirs() }

    private val seq = AtomicInteger(0)
    private val assetSeq = AtomicInteger(0)
    private val scopes = mutableListOf<CoroutineScope>()
    private val stores = mutableListOf<ViewModelStore>()

    val assetStore = ThemeAssetStore(
        assetsDir = assetsDir,
        draftsDir = draftsDir,
        fs = fs,
        newAssetId = { "asset_${assetSeq.incrementAndGet()}" },
        nowMillis = { 1_700_000_000_000L },
    )
    val assetRepository = ControlledThemeAssetRepository(assetStore)
    val colorExtractor = ControlledThemeImageColorExtractor()
    val storage = ThemeLibraryStorage(
        rootDir = indexDir,
        moshi = createThemeMoshi(),
        legacySource = EmptyLegacySource(),
        fs = fs,
        newThemeId = { "migrated_${seq.incrementAndGet()}" },
        installedAt = { 1_700_000_000_000L },
    )

    fun newScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher).also { scopes += it }

    fun newRepository(
        ioDispatcher: CoroutineDispatcher = dispatcher,
    ): ThemeLibraryRepositoryImpl = ThemeLibraryRepositoryImpl(
        storage = storage,
        assets = assetStore,
        scope = newScope(),
        ioDispatcher = ioDispatcher,
    )

    fun persistInitial(library: ThemeLibrary) {
        val result = storage.persist(library)
        check(result.isSuccess) { "persist initial failed: ${result.exceptionOrNull()}" }
    }

    fun writeFormalAsset(assetId: String, bytes: ByteArray = "img-$assetId".toByteArray()) {
        File(assetsDir, "$assetId.webp").writeBytes(bytes)
    }

    fun formalAssetFile(assetId: String): File = File(assetsDir, "$assetId.webp")

    fun libraryFile(): File = File(indexDir, THEME_LIBRARY_FILE_NAME)

    fun <T : ViewModel> attachStore(vm: T): ViewModelStore =
        ViewModelStore().apply {
            put(vm::class.java.name, vm)
            stores += this
        }

    fun tearDown() {
        stores.forEach { it.clear() }
        stores.clear()
        scopes.forEach { it.cancel() }
        scopes.clear()
    }
}

internal fun customColor(argb: String): ThemeColorReference =
    ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

internal fun syntheticTheme(
    id: String,
    displayName: String = id,
    originalDisplayName: String = displayName,
    publicInfo: ThemePublicInfo = ThemePublicInfo(),
    source: ThemeSource = ThemeSource.CREATED,
    installedAt: Long = 1_000L,
    revision: Long = 0L,
    original: ThemeVisuals = ThemeVisuals(),
    overrides: ThemeOverrides = ThemeOverrides(),
): InstalledTheme = InstalledTheme(
    id = id,
    displayName = displayName,
    originalDisplayName = originalDisplayName,
    publicInfo = publicInfo,
    source = source,
    installedAt = installedAt,
    revision = revision,
    original = original,
    overrides = overrides,
)

internal fun syntheticLibrary(
    vararg themes: InstalledTheme,
    activeThemeId: String = BUILTIN_THEME_ID,
    appearanceMode: ThemeModePreference = ThemeModePreference.FOLLOW_SYSTEM,
    readingPreferences: ReadingPreferences = ReadingPreferences(),
): ThemeLibrary = ThemeLibrary(
    activeThemeId = activeThemeId,
    appearanceMode = appearanceMode,
    readingPreferences = readingPreferences,
    installedThemes = listOf(InstalledTheme.builtin()) + themes,
)

internal fun bgImage(assetId: String): ThemeBackground =
    ThemeBackground.image(ThemeImageReference(assetId))
