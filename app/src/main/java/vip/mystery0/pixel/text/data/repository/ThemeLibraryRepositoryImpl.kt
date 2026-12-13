package vip.mystery0.pixel.text.data.repository

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.data.theme.ThemeLibraryStorage
import vip.mystery0.pixel.text.data.theme.ThemeStorageLoadResult
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeAssetStaging
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository

/**
 * 主题库唯一写入来源。
 *
 * 加载、迁移与提交均在 IO 调度器执行；提交进入不可取消边界并在同一互斥区对最新库变换。
 * 索引发布成功后才更新内存状态，随后按全库引用与快照回收图片。
 */
internal class ThemeLibraryRepositoryImpl(
    private val storage: ThemeLibraryStorage,
    private val assets: ThemeAssetStore,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ThemeLibraryRepository {
    private val logger = Logger.getLogger("ThemeLibraryRepository")
    private val loadMutex = Mutex()
    private val updateMutex = Mutex()
    private val snapshotMutex = Mutex()
    private val snapshots = mutableMapOf<Long, Set<ThemeImageReference>>()
    private val activeStaged = mutableSetOf<ThemeImageReference>()
    private var nextSnapshotId = 0L
    private var startJob: Job? = null

    private val _library = MutableStateFlow(ThemeLibrary())
    override val library: StateFlow<ThemeLibrary> = _library.asStateFlow()

    private val _loadState = MutableStateFlow<ThemeLibraryLoadState>(
        ThemeLibraryLoadState.Loading,
    )
    override val loadState: StateFlow<ThemeLibraryLoadState> = _loadState.asStateFlow()

    override fun start() {
        if (startJob != null) {
            return
        }
        startJob = scope.launch {
            ensureLoaded()
        }
    }

    override suspend fun ensureLoaded(): Result<ThemeLibrary> {
        return loadMutex.withLock {
            if (_loadState.value is ThemeLibraryLoadState.Ready) {
                return@withLock Result.success(_library.value)
            }
            loadLocked()
        }
    }

    override suspend fun retryLoad(): Result<ThemeLibrary> = ensureLoaded()

    private suspend fun loadLocked(): Result<ThemeLibrary> {
        val result = withContext(ioDispatcher) { storage.load() }
        return when (result) {
            is ThemeStorageLoadResult.Success -> {
                _library.value = result.library
                _loadState.value = ThemeLibraryLoadState.Ready(result.library)
                withContext(ioDispatcher) {
                    runCatching {
                        assets.cleanStaleDrafts(ThemeAssetStore.STALE_DRAFT_AGE_MILLIS)
                        garbageCollectLocked()
                    }.onFailure {
                        logger.warning("theme library startup cleanup failed")
                    }
                }
                Result.success(result.library)
            }
            is ThemeStorageLoadResult.Failure -> {
                _loadState.value = ThemeLibraryLoadState.Failed(result.failure)
                Result.failure(ThemeLibraryLoadException(result.failure))
            }
        }
    }

    override suspend fun update(
        transform: (ThemeLibrary) -> ThemeLibrary,
    ): Result<Unit> = updateWithAssets(prepare = {}, transform = transform)

    override suspend fun updateWithAssets(
        prepare: suspend (ThemeAssetStaging) -> Unit,
        transform: (ThemeLibrary) -> ThemeLibrary,
    ): Result<Unit> {
        return withContext(ioDispatcher + NonCancellable) {
            updateMutex.withLock {
                if (_loadState.value !is ThemeLibraryLoadState.Ready) {
                    return@withLock Result.failure(
                        IllegalStateException("theme library is not ready"),
                    )
                }
                val staging = AssetStaging()
                var indexCommitted = false
                try {
                    prepare(staging)
                    val current = _library.value
                    val next = transform(current).normalized()
                    if (next == current) {
                        staging.rollback()
                        return@withLock Result.success(Unit)
                    }
                    storage.persist(next).getOrThrow()
                    _library.value = next
                    _loadState.value = ThemeLibraryLoadState.Ready(next)
                    indexCommitted = true
                    staging.markCommitted()
                    assets.confirmReferenced(next.referencedAssets())
                    runCatching { garbageCollectLocked() }
                        .onFailure { logger.warning("theme library cleanup failed") }
                    Result.success(Unit)
                } catch (error: CancellationException) {
                    if (!indexCommitted) {
                        staging.rollback()
                    }
                    throw error
                } catch (error: Throwable) {
                    if (!indexCommitted) {
                        staging.rollback()
                    }
                    logger.warning(
                        "theme library commit failed type=${error::class.java.simpleName}",
                    )
                    Result.failure(error)
                }
            }
        }
    }

    override suspend fun acquireAssetSnapshot(): ThemeAssetSnapshot {
        return snapshotMutex.withLock {
            val id = ++nextSnapshotId
            val current = _library.value
            val references = current.referencedAssets()
            snapshots[id] = references
            Snapshot(id = id, snapshotLibrary = current, snapshotReferences = references)
        }
    }

    override suspend fun <T> withAssetSnapshot(
        block: suspend (ThemeAssetSnapshot) -> T,
    ): T {
        val snapshot = acquireAssetSnapshot()
        return try {
            block(snapshot)
        } finally {
            snapshot.release()
        }
    }

    private suspend fun releaseSnapshot(id: Long) {
        withContext(NonCancellable) {
            val removed = snapshotMutex.withLock { snapshots.remove(id) != null }
            if (removed && _loadState.value is ThemeLibraryLoadState.Ready) {
                withContext(ioDispatcher) {
                    runCatching { garbageCollectLocked() }
                        .onFailure { logger.warning("theme snapshot release cleanup failed") }
                }
            }
        }
    }

    /** 删除与快照获取串行；调用方已处于 IO 与提交边界内。 */
    private suspend fun garbageCollectLocked() {
        snapshotMutex.withLock {
            val protected = buildSet {
                addAll(_library.value.referencedAssets())
                snapshots.values.forEach { addAll(it) }
                addAll(activeStaged)
            }
            assets.collectGarbage(protected)
        }
    }

    private inner class AssetStaging : ThemeAssetStaging {
        private val publishedRefs = linkedSetOf<ThemeImageReference>()

        override val published: Set<ThemeImageReference>
            get() = publishedRefs.toSet()

        override suspend fun publish(sourceFile: File): Result<ThemeImageReference> =
            publishWith { assets.stageFile(sourceFile) }

        override suspend fun publish(bytes: ByteArray): Result<ThemeImageReference> =
            publishWith { assets.stageBytes(bytes) }

        private suspend fun publishWith(
            publish: () -> Result<ThemeImageReference>,
        ): Result<ThemeImageReference> {
            return snapshotMutex.withLock {
                val result = publish()
                result.getOrNull()?.let { reference ->
                    publishedRefs += reference
                    activeStaged += reference
                }
                result
            }
        }

        suspend fun markCommitted() {
            val committedRefs = snapshotMutex.withLock {
                activeStaged -= publishedRefs
                publishedRefs.toSet().also { publishedRefs.clear() }
            }
            // 库引用已接管被采用的图片；未被本次索引引用的发布图交回回收路径。
            assets.releasePending(committedRefs)
        }

        suspend fun rollback() {
            val toDelete = snapshotMutex.withLock {
                val refs = publishedRefs.toSet()
                activeStaged -= refs
                publishedRefs.clear()
                refs
            }
            toDelete.forEach { reference ->
                runCatching { assets.deleteAsset(reference) }
                    .onSuccess { deleted ->
                        if (!deleted) {
                            logger.warning("theme staged asset rollback failed")
                        }
                    }
                    .onFailure {
                        logger.warning("theme staged asset rollback failed")
                    }
            }
        }
    }

    private inner class Snapshot(
        private val id: Long,
        snapshotLibrary: ThemeLibrary,
        snapshotReferences: Set<ThemeImageReference>,
    ) : ThemeAssetSnapshot {
        private val released = AtomicBoolean(false)
        override val library: ThemeLibrary = snapshotLibrary
        override val references: Set<ThemeImageReference> = snapshotReferences

        override suspend fun release() {
            if (released.compareAndSet(false, true)) {
                releaseSnapshot(id)
            }
        }
    }

    private class ThemeLibraryLoadException(
        failure: ThemeLibraryLoadFailure,
    ) : IllegalStateException("theme library load failed failure=$failure")
}
