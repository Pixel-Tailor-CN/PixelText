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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

    @Synchronized
    override fun start() {
        if (startJob != null) {
            return
        }
        startJob = scope.launch {
            ensureLoaded()
        }
    }

    /**
     * Loading 时等待正在进行的加载；Failed 时直接返回失败，必须显式 [retryLoad]。
     */
    override suspend fun ensureLoaded(): Result<ThemeLibrary> {
        return loadMutex.withLock {
            when (val state = _loadState.value) {
                is ThemeLibraryLoadState.Ready -> Result.success(_library.value)
                is ThemeLibraryLoadState.Failed -> Result.failure(
                    ThemeLibraryLoadException(state.failure),
                )
                ThemeLibraryLoadState.Loading -> loadLocked()
            }
        }
    }

    override suspend fun retryLoad(): Result<ThemeLibrary> {
        return loadMutex.withLock {
            if (_loadState.value is ThemeLibraryLoadState.Ready) {
                Result.success(_library.value)
            } else {
                loadLocked()
            }
        }
    }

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
    ): Result<Unit> {
        // 旧 save/update 的提交时取消保证从调用即生效。
        return withContext(ioDispatcher + NonCancellable) {
            val loaded = ensureLoaded()
            if (loaded.isFailure) {
                return@withContext Result.failure(
                    loaded.exceptionOrNull() ?: IllegalStateException("theme library load failed"),
                )
            }
            updateMutex.withLock {
                commitLocked(transform = transform, staging = null)
            }
        }
    }

    override suspend fun updateWithAssets(
        prepare: suspend (ThemeAssetStaging) -> Unit,
        transform: (ThemeLibrary) -> ThemeLibrary,
        onCommitted: suspend (ThemeLibrary) -> Unit,
    ): Result<Unit> {
        val loaded = ensureLoaded()
        if (loaded.isFailure) {
            return Result.failure(
                loaded.exceptionOrNull() ?: IllegalStateException("theme library load failed"),
            )
        }

        val staging = AssetStaging()
        try {
            prepare(staging)
            // 准备完成到进入不可取消提交之间不能再响应取消，否则回滚本次发布。
            currentCoroutineContext().ensureActive()
        } catch (error: CancellationException) {
            withContext(ioDispatcher + NonCancellable) { staging.rollback(updateLockHeld = false) }
            throw error
        } catch (error: Throwable) {
            withContext(ioDispatcher + NonCancellable) { staging.rollback(updateLockHeld = false) }
            logger.warning("theme library prepare failed type=${error::class.java.simpleName}")
            return Result.failure(error)
        }

        // 等待提交锁期间必须可取消；一旦取得锁并进入原子替换则不可取消。
        var indexCommitted = false
        val result = try {
            updateMutex.withLock {
                currentCoroutineContext().ensureActive()
                withContext(ioDispatcher + NonCancellable) {
                    commitLocked(
                        transform = transform,
                        staging = staging,
                        onIndexCommitted = { indexCommitted = true },
                        onCommitted = onCommitted,
                    )
                }
            }
        } catch (error: CancellationException) {
            if (!indexCommitted) {
                withContext(ioDispatcher + NonCancellable) {
                    staging.rollback(updateLockHeld = false)
                }
            }
            throw error
        } catch (error: Throwable) {
            if (!indexCommitted) {
                withContext(ioDispatcher + NonCancellable) {
                    staging.rollback(updateLockHeld = false)
                }
            }
            logger.warning("theme library prepare failed type=${error::class.java.simpleName}")
            return Result.failure(error)
        }
        return result
    }

    private suspend fun commitLocked(
        transform: (ThemeLibrary) -> ThemeLibrary,
        staging: AssetStaging?,
        onIndexCommitted: () -> Unit = {},
        onCommitted: suspend (ThemeLibrary) -> Unit = {},
    ): Result<Unit> {
        if (_loadState.value !is ThemeLibraryLoadState.Ready) {
            staging?.rollback(updateLockHeld = true)
            return Result.failure(IllegalStateException("theme library is not ready"))
        }
        var indexCommitted = false
        try {
            val current = _library.value
            val next = transform(current).normalized()
            if (next == current) {
                // 等价保存不重写索引、不增加修订，但最终投影仍需在提交锁内交接：
                // 否则编辑会话会继续持有旧修订，并在旧快照释放后引用已失效的图片。
                staging?.rollback(updateLockHeld = true)
                notifyCommitted(current, onCommitted)
                return Result.success(Unit)
            }
            storage.persist(next).getOrThrow()
            _library.value = next
            _loadState.value = ThemeLibraryLoadState.Ready(next)
            indexCommitted = true
            onIndexCommitted()
            // 提交回调失败不应推翻已落盘索引；记录后继续完成本次提交。
            notifyCommitted(next, onCommitted)
            staging?.markCommitted()
            assets.confirmReferenced(next.referencedAssets())
            runCatching { garbageCollectLocked() }
                .onFailure { logger.warning("theme library cleanup failed") }
            return Result.success(Unit)
        } catch (error: CancellationException) {
            if (!indexCommitted) {
                staging?.rollback(updateLockHeld = true)
            }
            throw error
        } catch (error: Throwable) {
            if (!indexCommitted) {
                staging?.rollback(updateLockHeld = true)
            }
            logger.warning(
                "theme library commit failed type=${error::class.java.simpleName}",
            )
            return Result.failure(error)
        }
    }

    /** 提交回调失败不应推翻已落盘索引；记录后继续完成本次提交。 */
    private suspend fun notifyCommitted(
        library: ThemeLibrary,
        onCommitted: suspend (ThemeLibrary) -> Unit,
    ) {
        try {
            onCommitted(library)
        } catch (error: Throwable) {
            logger.warning("theme committed callback failed type=${error::class.java.simpleName}")
        }
    }

    override suspend fun acquireAssetSnapshot(): ThemeAssetSnapshot {
        val loaded = ensureLoaded()
        if (loaded.isFailure) {
            throw loaded.exceptionOrNull()
                ?: IllegalStateException("theme library load failed")
        }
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

    override suspend fun discardUnpublishedAssets(
        references: Set<ThemeImageReference>,
    ): Result<Unit> {
        return withContext(ioDispatcher + NonCancellable) {
            runCatching {
                // 与提交串行，避免另一笔已被采用的发布图在检查后被误删。
                updateMutex.withLock {
                    snapshotMutex.withLock {
                        val protected = buildSet {
                            addAll(_library.value.referencedAssets())
                            snapshots.values.forEach { addAll(it) }
                            addAll(activeStaged)
                        }
                        references
                            .filter { assets.isPendingPublished(it) }
                            .filterNot { it in protected }
                            .forEach { reference -> assets.deleteAsset(reference) }
                    }
                }
            }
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
                currentCoroutineContext().ensureActive()
                val result = withContext(ioDispatcher + NonCancellable) {
                    publish().also { publishedResult ->
                        publishedResult.getOrNull()?.let { reference ->
                            // 登记必须与真实发布处于同一不可取消段，跨调度器返回取消也不能丢引用。
                            publishedRefs += reference
                            activeStaged += reference
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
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

        /**
         * 释放本次登记，但只在最新库、快照和其他 staged 事务都不引用时删盘。
         * 已持有 updateMutex 的提交路径不得再次等待同一把不可重入锁。
         */
        suspend fun rollback(updateLockHeld: Boolean) {
            val cleanup: suspend () -> Unit = {
                snapshotMutex.withLock {
                    val refs = publishedRefs.toSet()
                    activeStaged -= refs
                    publishedRefs.clear()
                    val protected = buildSet {
                        addAll(_library.value.referencedAssets())
                        snapshots.values.forEach { addAll(it) }
                        addAll(activeStaged)
                    }
                    refs.filterNot { it in protected }.forEach { reference ->
                        if (!assets.deleteAsset(reference)) {
                            logger.warning("theme staged asset rollback failed")
                        }
                    }
                }
            }
            if (updateLockHeld) {
                cleanup()
            } else {
                updateMutex.withLock { cleanup() }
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
