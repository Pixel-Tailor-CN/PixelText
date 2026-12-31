package vip.mystery0.pixel.text.data.repository.mirror

import androidx.room.withTransaction
import vip.mystery0.pixel.text.domain.model.InitializationPhase
import vip.mystery0.pixel.text.domain.model.InitializationStatus
import vip.mystery0.pixel.text.domain.model.InitializationStepResult
import android.util.Log
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import vip.mystery0.pixel.text.data.source.SmsAccessException
import vip.mystery0.pixel.text.data.source.SmsAccessState
import vip.mystery0.pixel.text.data.db.mirror.*
import vip.mystery0.pixel.text.data.source.mirror.*
import vip.mystery0.pixel.text.domain.model.mirror.*
import java.util.UUID

class MessageMirrorSynchronizer(
    private val database: MessageMirrorDatabase,
    private val source: TelephonyMirrorSource,
    private val copier: MirrorAttachmentCopier,
) {
    private val dao get() = database.mirrorDao()
    private val sync get() = database.syncDao()
    var onMessagesDeleted: (suspend (Set<SourceMessageKey>) -> Unit)? = null
    /** 镜像删除事务成功后同步失效，清除删除前回调挂起期间的新派生缓存。 */
    var onMessageDeletionCommitted: ((Set<SourceMessageKey>) -> Unit)? = null

    private val deletion = MirrorDeletionBatch(
        existing = source::existingSourceIds,
        cleanup = { keys -> onMessagesDeleted?.invoke(keys) },
        delete = { transport, records -> dao.deleteConfirmedBatch(transport, records) },
        committed = { keys -> onMessageDeletionCommitted?.invoke(keys) },
        retry = { keys ->
            sync.markDirtyBatch(keys.map { key ->
                MirrorDirtyEntity("${key.transport}:${key.sourceId}", key.transport.name, key.sourceId, UUID.randomUUID().toString())
            })
        },
    )

    /** 在系统删除与镜像确认之间不允许增量或全量对账插入，文件清理由既有队列接管。 */
    suspend fun deleteMessages(
        messageIds: Set<Long>,
        deleteFromProvider: (Set<Long>) -> Int,
    ): Int = withContext(Dispatchers.IO) {
        deletion.deleteMessages(messageIds, MirrorSynchronizationLock.mutex, { ids ->
            source.requireAccess()
            deleteFromProvider(ids)
        }, dao::deletionCandidates)
    }

    /** 不等待扫描锁，确保扫描中的 Provider 事件可以立即持久化。 */
    suspend fun markDirty(key: SourceMessageKey?, verifyAttachments: Boolean = false) {
        sync.markDirty(MirrorDirtyEntity(
            key = key?.let { (if (verifyAttachments) "attachments:" else "") + "${it.transport}:${it.sourceId}" } ?: "collection",
            transport = key?.transport?.name, sourceId = key?.sourceId, token = UUID.randomUUID().toString(),
        ))
    }

    /** 用户明确刷新时请求全文校验；普通前台恢复仍使用定期校验策略。 */
    suspend fun requestAttachmentVerification() {
        var afterId = 0L
        while (true) {
            val batch = dao.mmsVerificationBatch(afterId)
            if (batch.isEmpty()) return
            batch.forEach { markDirty(SourceMessageKey(MessageTransport.MMS, it.sourceId), verifyAttachments = true) }
            afterId = batch.last().localId
        }
    }

    suspend fun reconcile(timeBudgetMillis: Long = 120_000): Boolean = withContext(Dispatchers.IO) {
        val deadline = SystemClock.elapsedRealtime() + timeBudgetMillis.coerceAtLeast(1)
        var remaining = false
        MirrorSynchronizationLock.mutex.withLock {
            remaining = reconcileMetadataLocked(deadline)
        }
        val cleanupRemaining = copier.drainCleanupQueue()
        remaining || cleanupRemaining
    }

    /** 初始化拥有明确轮次；同目标重试不把完成轮次再扫描一遍。 */
    suspend fun reconcileForInitialization(
        targetVersion: Int,
        epoch: Long,
        timeBudgetMillis: Long = 60_000L,
    ): InitializationStepResult = withContext(Dispatchers.IO) {
        MirrorSynchronizationLock.mutex.withLock {
            val initialization = database.initializationDao()
            var state = initialization.read() ?: return@withLock InitializationStepResult.More
            if (state.epoch != epoch || state.targetVersion != targetVersion) return@withLock InitializationStepResult.More
            if (state.nextPhase != InitializationPhase.MIRROR.name) return@withLock InitializationStepResult.Complete
            val previous = sync.state("ROUND")
            if (state.mirrorRound == null || state.mirrorRound != previous?.generation) {
                val fresh = MirrorSyncStateEntity(
                    collection = "ROUND", generation = (previous?.generation ?: 0) + 1,
                    dirtyToken = sync.dirty("collection")?.token,
                )
                database.withTransaction {
                    state = state.copy(
                        mirrorRound = fresh.generation,
                        updatedAt = System.currentTimeMillis()
                    )
                    check(initialization.save(epoch, state)) { "initialization inputs changed" }
                    sync.putState(fresh)
                    // 新目标版本需要新完整轮次，不能继承旧目标的半途检查点。
                    for (transport in MessageTransport.entries) {
                        val old = sync.state(transport.name)
                        sync.putState(
                            MirrorSyncStateEntity(
                                transport.name,
                                generation = old?.generation ?: 0,
                                lastSuccessTime = old?.lastSuccessTime
                            )
                        )
                    }
                }
            } else if (previous.complete) {
                advanceInitializationMirror(previous.generation)
                return@withLock InitializationStepResult.Complete
            }
            // 从真正获得扫描锁开始计算预算，排队时间不消耗扫描片段。
            reconcileMetadataLocked(SystemClock.elapsedRealtime() + timeBudgetMillis.coerceAtLeast(1))
            val latest = initialization.read()
            val complete =
                latest?.epoch == epoch && latest.nextPhase != InitializationPhase.MIRROR.name
            Log.i(
                "DataInitialization",
                "initialization mirror target=$targetVersion epoch=$epoch round=${state.mirrorRound} complete=$complete"
            )
            if (complete) InitializationStepResult.Complete else InitializationStepResult.More
        }
    }

    /** 普通事件任务替初始化完成同一轮时，也在锁内保存证据，避免下一轮覆盖。 */
    private suspend fun advanceInitializationMirror(round: Long) {
        database.withTransaction {
            val initialization = database.initializationDao()
            val state = initialization.read() ?: return@withTransaction
            if (state.nextPhase != InitializationPhase.MIRROR.name || state.mirrorRound != round) return@withTransaction
            initialization.save(
                state.epoch, state.copy(
                    nextPhase = InitializationPhase.MMS_TEXT.name,
                    status = InitializationStatus.RUNNING.name,
                    afterLocalId = 0,
                    upperLocalId = dao.maximumLocalId() ?: 0,
                    errorCategory = null,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    /** 初始化重试不完整子结构，不额外开启全库轮次。 */
    suspend fun refreshInitializationMessage(key: SourceMessageKey): Boolean =
        withContext(Dispatchers.IO) {
            MirrorSynchronizationLock.mutex.withLock { refreshOne(key) }
        }

    /** 调用方已持有镜像锁，避免初始化阶段递归加锁。 */
    private suspend fun reconcileMetadataLocked(deadline: Long): Boolean {
        val previousRound = sync.state("ROUND")
        var round = if (previousRound != null && !previousRound.complete) previousRound
        else MirrorSyncStateEntity(
            "ROUND", generation = (previousRound?.generation ?: 0) + 1,
            dirtyToken = sync.dirty("collection")?.token
        )
        sync.putState(round)
        val completedSources = parseColumns(round.completedSources).toMutableSet()
        // 本轮成功集合单独持久化；预算续跑不能重新扫描已完成的源而饿死另一集合。
        for (transport in MessageTransport.entries) {
            if (transport.name in completedSources) continue
            if (SystemClock.elapsedRealtime() >= deadline) break
            if (scan(transport, deadline)) {
                completedSources += transport.name
                round =
                    round.copy(completedSources = JSONArray(completedSources.sorted()).toString())
                sync.putState(round)
            }
        }
        val smsComplete = "SMS" in completedSources
        val mmsComplete = "MMS" in completedSources
        if (smsComplete && mmsComplete && SystemClock.elapsedRealtime() < deadline) {
            readAncillarySources()
            val ancillaryComplete =
                listOf("THREADS", "CANONICAL").all { sync.state(it)?.complete == true }
            round = round.copy(
                complete = ancillaryComplete,
                lastSuccessTime = if (ancillaryComplete) System.currentTimeMillis() else null
            )
            sync.putState(round)
            if (round.complete) round.dirtyToken?.let { sync.acknowledge("collection", it) }
        }
        // 有限批次防止高频写入让一次 Worker 永不结束；剩余任务持久保留。
        repeat(10) {
            if (SystemClock.elapsedRealtime() >= deadline) return@repeat
            val batch = sync.dirtyBatch().filter { it.transport != null }
            if (batch.isEmpty()) return@repeat
            for ((dirtyKey, transport, sourceId, token) in batch) {
                if (SystemClock.elapsedRealtime() >= deadline) break
                currentCoroutineContext().ensureActive()
                val key = SourceMessageKey(
                    MessageTransport.valueOf(requireNotNull(transport)),
                    requireNotNull(sourceId)
                )
                if (refreshOne(key)) {
                    if (dirtyKey.startsWith("attachments:") && key.transport == MessageTransport.MMS) {
                        dao.invalidateAttachmentContent(key.sourceId)
                    }
                    sync.acknowledge(dirtyKey, token)
                }
            }
        }
        if (round.complete) advanceInitializationMirror(round.generation)
        val remaining = !round.complete || sync.dirtyCount() > 0
        Log.i(
            "MessageMirrorSync",
            "reconcile finished sms_complete=$smsComplete mms_complete=$mmsComplete dirty_count=${sync.dirtyCount()}"
        )
        return remaining
    }

    /** 附件任务与基础元数据扫描分开调度，不触发网络下载。 */
    suspend fun copyPendingAttachments(timeBudgetMillis: Long = 120_000): Boolean = withContext(Dispatchers.IO) {
        val deadline = SystemClock.elapsedRealtime() + timeBudgetMillis.coerceAtLeast(1)
        copier.recover()
        // 避免单次任务被超大库长期占用；持久状态让后续 Worker 接续。
        repeat(10) {
            val pending = dao.pendingAttachments(System.currentTimeMillis())
            if (pending.isEmpty()) {
                val cleanupRemaining = copier.drainCleanupQueue()
                return@withContext dao.unfinishedAttachmentCount() > 0 || cleanupRemaining
            }
            var attempted = false
            pending.forEach { attachment ->
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() >= deadline) return@withContext true
                if (dao.getLocal(attachment.localId)?.message?.structureComplete == true) {
                    attempted = true
                    copier.copyPart(attachment.localId, attachment.revision, attachment.partId)
                }
            }
            if (!attempted) return@withContext true
        }
        val cleanupRemaining = copier.drainCleanupQueue()
        dao.unfinishedAttachmentCount() > 0 || cleanupRemaining
    }

    /** 备份只等待 SMS；同一锁内完成新对账和快照，避免普通同步删除备份源。 */
    suspend fun <T> withSmsBackupSnapshot(snapshot: suspend (Long) -> T): T = withContext(Dispatchers.IO) {
        source.requireAccess()
        MirrorSynchronizationLock.mutex.withLock {
            source.requireAccess()
            val fresh = MirrorSyncStateEntity("SMS", generation = (sync.state("SMS")?.generation ?: 0) + 1, running = true)
            val synchronized = scanPass(MessageTransport.SMS, fresh, canDelete = true, deadline = Long.MAX_VALUE)
            source.requireAccess()
            if (!synchronized && sync.state("SMS")?.error in BACKUP_PERMISSION_FAILURES) {
                throw SmsAccessException(SmsAccessState.READ_PERMISSION_REQUIRED)
            }
            check(synchronized) {
                "sms backup synchronization failed"
            }
            // 精确事件有独立 token，不能确认扫描期间新产生的不同事件。
            var rounds = 0
            while (true) {
                val dirty = sync.smsBackupDirtyBatch()
                if (dirty.isEmpty()) break
                check(++rounds <= 100) { "sms backup source is busy" }
                for ((dirtyKey, _, sourceId, token) in dirty) {
                    currentCoroutineContext().ensureActive()
                    source.requireAccess()
                    val refreshed = refreshOne(SourceMessageKey(MessageTransport.SMS, requireNotNull(sourceId)))
                    source.requireAccess()
                    if (!refreshed && sync.state("TARGETED")?.error in BACKUP_PERMISSION_FAILURES) {
                        throw SmsAccessException(SmsAccessState.READ_PERMISSION_REQUIRED)
                    }
                    check(refreshed) { "sms backup targeted refresh failed" }
                    sync.acknowledge(dirtyKey, token)
                }
            }
            source.requireAccess()
            snapshot(requireNotNull(sync.state("SMS")?.lastSuccessTime))
        }
    }

    private suspend fun scan(transport: MessageTransport, deadline: Long): Boolean {
        if (SystemClock.elapsedRealtime() >= deadline) return false
        val previous = sync.state(transport.name)
        // 主动预算让出与崩溃中断区分；只续接已提交的完整批次。
        if (previous?.error == "budget_yield" && !previous.running) {
            return scanPass(transport, previous, canDelete = true, deadline = deadline)
        }
        // 先续完中断导入以保留进度，再开启独立完整轮次；续扫绝不用于删除。
        if (previous != null && !previous.complete && previous.checkpoint != null) {
            if (!scanPass(transport, previous, canDelete = false, deadline = deadline)) return false
        }
        val current = sync.state(transport.name)
        val fresh = MirrorSyncStateEntity(transport.name, generation = (current?.generation ?: 0) + 1,
            running = true, lastSuccessTime = current?.lastSuccessTime)
        return scanPass(transport, fresh, canDelete = true, deadline = deadline)
    }

    private suspend fun scanPass(transport: MessageTransport, initial: MirrorSyncStateEntity, canDelete: Boolean, deadline: Long): Boolean {
        var state = initial.copy(complete = false, running = true, error = null)
        sync.putState(state)
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() >= deadline) {
                    sync.putState(state.copy(running = false, error = if (canDelete) "budget_yield" else "interrupted_import"))
                    return false
                }
                val page = if (transport == MessageTransport.SMS) source.readSmsPage(state.checkpoint) else source.readMmsPage(state.checkpoint)
                when (page) {
                    is SourceRead.Failure -> {
                        sync.putState(state.copy(running = false, error = page.category))
                        return false
                    }
                    is SourceRead.Success -> {
                        var columns = parseColumns(state.columns) + page.columns
                        if (page.value.isEmpty()) {
                            state = state.copy(columns = JSONArray(columns.sorted()).toString())
                            break
                        }
                        val structures = page.value.map { source.toStructure(transport, it, state.generation) }
                        columns = columns + structures.flatMap { it.sourceColumns }
                        var previousId = state.checkpoint
                        structures.forEach {
                            check(previousId == null || it.message.sourceId > previousId) { "unordered_source_page" }
                            previousId = it.message.sourceId
                        }
                        val checkpoint = structures.last().message.sourceId
                        check(state.checkpoint == null || checkpoint > requireNotNull(state.checkpoint)) { "non_advancing_page" }
                        state = state.copy(checkpoint = checkpoint, processedCount = state.processedCount + structures.size,
                            columns = JSONArray(columns.sorted()).toString())
                        dao.commitBatch(structures, state)
                        structures.filter { !it.childrenComplete }.forEach {
                            markDirty(SourceMessageKey(transport, it.message.sourceId))
                        }
                        Log.d("MessageMirrorSync", "scan batch collection=${transport.name} count=${structures.size} parts=${structures.sumOf { it.parts.size }} attachments=${structures.sumOf { it.attachments.size }} incomplete=${structures.count { !it.childrenComplete }} columns=${columns.size}")
                    }
                }
            }
            if (canDelete && !confirmMissing(transport, state.generation, deadline)) {
                sync.putState(state.copy(running = false, error = "budget_yield"))
                return false
            }
            sync.putState(state.copy(complete = true, running = false, error = null, lastSuccessTime = System.currentTimeMillis()))
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val category = error.javaClass.simpleName
            sync.putState(state.copy(complete = false, running = false, error = category))
            Log.w("MessageMirrorSync", "scan failed collection=${transport.name} category=$category")
            return false
        }
    }

    private suspend fun confirmMissing(transport: MessageTransport, generation: Long, deadline: Long): Boolean {
        var afterLocalId = 0L
        while (true) {
            val candidates = dao.missingCandidates(transport.name, generation, afterLocalId)
            if (candidates.isEmpty()) break
            currentCoroutineContext().ensureActive()
            if (SystemClock.elapsedRealtime() >= deadline) return false
            val completed = deletion.confirm(
                transport, candidates, withinBudget = { SystemClock.elapsedRealtime() < deadline },
            ) { key ->
                when (val result = source.readMessage(key)) {
                    is SourceRead.Failure -> result
                    is SourceRead.Success -> {
                        val present = result.value
                        if (present != null) {
                            dao.replaceStructure(present.copy(message = present.message.copy(generation = generation)))
                        }
                        SourceRead.Success(present != null)
                    }
                }
            }
            if (!completed) return false
            afterLocalId = candidates.last().localId
        }
        return true
    }

    private suspend fun refreshOne(key: SourceMessageKey): Boolean {
        return when (val result = source.readMessage(key)) {
            is SourceRead.Failure -> {
                val previous = sync.state("TARGETED") ?: MirrorSyncStateEntity("TARGETED")
                sync.putState(previous.copy(complete = false, error = result.category))
                false
            }
            is SourceRead.Success -> {
                val present = result.value
                if (present == null) {
                    val old = dao.deletionCandidates(key.transport.name, listOf(key.sourceId))
                    if (old.isNotEmpty() && !deletion.deleteVerified(key.transport, old, setOf(key.sourceId))) return false
                } else {
                    val generation = sync.state(key.transport.name)?.generation ?: 0
                    dao.replaceStructure(present.copy(message = present.message.copy(generation = generation)))
                    if (!present.childrenComplete) return false
                }
                val previous = sync.state("TARGETED") ?: MirrorSyncStateEntity("TARGETED")
                sync.putState(previous.copy(complete = true, lastSuccessTime = System.currentTimeMillis(),
                    processedCount = previous.processedCount + 1, error = null))
                true
            }
        }
    }

    private suspend fun readAncillarySources() {
        val sources = source.readThreadSources()
        when (val threads = sources.threads) {
            is SourceRead.Failure -> sync.putState((sync.state("THREADS") ?: MirrorSyncStateEntity("THREADS")).copy(complete = false, error = threads.category))
            is SourceRead.Success -> {
                if (threads.value.any { it.long("_id") == null }) {
                    sync.putState((sync.state("THREADS") ?: MirrorSyncStateEntity("THREADS")).copy(complete = false, error = "missing_source_id"))
                } else {
                    val rows = threads.value.map { MirrorThreadSourceEntity(requireNotNull(it.long("_id")), it.encode()) }
                    sync.replaceThreads(rows, MirrorSyncStateEntity("THREADS", complete = true,
                        lastSuccessTime = System.currentTimeMillis(), columns = JSONArray(threads.columns.sorted()).toString(), processedCount = rows.size.toLong()))
                }
            }
        }
        when (val canonical = sources.canonicalAddresses) {
            is SourceRead.Failure -> sync.putState((sync.state("CANONICAL") ?: MirrorSyncStateEntity("CANONICAL")).copy(complete = false, error = canonical.category))
            is SourceRead.Success -> {
                if (canonical.value.any { it.long("_id") == null }) {
                    sync.putState((sync.state("CANONICAL") ?: MirrorSyncStateEntity("CANONICAL")).copy(complete = false, error = "missing_source_id"))
                } else {
                    val rows = canonical.value.map { MirrorCanonicalAddressEntity(requireNotNull(it.long("_id")), it.string("address"), it.encode()) }
                    sync.replaceCanonical(rows, MirrorSyncStateEntity("CANONICAL", complete = true,
                        lastSuccessTime = System.currentTimeMillis(), columns = JSONArray(canonical.columns.sorted()).toString(), processedCount = rows.size.toLong()))
                }
            }
        }
    }

    companion object {
        private val BACKUP_PERMISSION_FAILURES = setOf("permission_denied", "read_permission_required", "default_app_required", "SmsAccessException", "SecurityException")
    }

    private fun parseColumns(value: String): Set<String> {
        val array = JSONArray(value)
        return (0 until array.length()).map { array.getString(it) }.toSet()
    }
}
