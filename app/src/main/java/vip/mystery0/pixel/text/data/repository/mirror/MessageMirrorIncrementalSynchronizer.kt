package vip.mystery0.pixel.text.data.repository.mirror

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import vip.mystery0.pixel.text.data.db.mirror.MessageMirrorDatabase
import vip.mystery0.pixel.text.data.db.mirror.MirrorCanonicalAddressEntity
import vip.mystery0.pixel.text.data.db.mirror.MirrorThreadSourceEntity
import vip.mystery0.pixel.text.data.db.mirror.MirrorDirtyEntity
import vip.mystery0.pixel.text.data.db.mirror.MirrorSyncStateEntity
import vip.mystery0.pixel.text.data.source.mirror.SourceRead
import vip.mystery0.pixel.text.data.source.mirror.TelephonyMirrorSource
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport
import vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey
import java.util.UUID

/**
 * Fast-path synchronizer for user-visible refreshes and ordinary provider change events.
 *
 * A completed full reconciliation leaves a contiguous checkpoint for each transport. This
 * synchronizer only reads rows after that checkpoint, then refreshes targeted dirty messages.
 * It deliberately does not perform generation-based deletion detection; the daily/full
 * reconciliation remains responsible for integrity checking and missed generic mutations.
 */
class MessageMirrorIncrementalSynchronizer(
    private val database: MessageMirrorDatabase,
    private val source: TelephonyMirrorSource,
) {
    private val dao get() = database.mirrorDao()
    private val sync get() = database.syncDao()

    data class Result(
        val remaining: Boolean,
        val requiresFullReconcile: Boolean,
    )

    /** Ordinary provider notifications use this as a wake signal without requesting a full scan. */
    suspend fun markWake() {
        sync.markDirty(
            MirrorDirtyEntity(
                key = INCREMENTAL_WAKE_KEY,
                transport = null,
                sourceId = null,
                token = UUID.randomUUID().toString(),
            )
        )
    }

    suspend fun syncRecent(timeBudgetMillis: Long = 10_000): Result = withContext(Dispatchers.IO) {
        var result = Result(remaining = false, requiresFullReconcile = false)
        try {
            MirrorSynchronizationLock.mutex.withLock {
                // 等待正在运行的对账完成后再检查，避免读取 ROUND/SMS 的中间状态。
                val baseReady = listOf("ROUND", MessageTransport.SMS.name, MessageTransport.MMS.name)
                    .all { sync.state(it)?.complete == true }
                if (!baseReady) {
                    result = Result(remaining = true, requiresFullReconcile = true)
                    return@withLock
                }
                // 集合级变更可能包含删除，增量扫描不能确认，必须交给全量对账。
                if (sync.dirty("collection") != null) {
                    result = Result(remaining = true, requiresFullReconcile = true)
                    return@withLock
                }
                // 锁等待不消耗实际扫描预算。
                val deadline = SystemClock.elapsedRealtime() + timeBudgetMillis.coerceAtLeast(1)
                // 只确认扫描开始前已经看到的 wake。扫描期间的新事件会写入新 token，
                // acknowledge 的 token 条件会让它保留下来继续下一轮，避免丢更新。
                val wakeToken = sync.dirty(INCREMENTAL_WAKE_KEY)?.token
                val touched = mutableSetOf<Long>()
                var appendedAll = true
                for (transport in MessageTransport.entries) {
                    if (SystemClock.elapsedRealtime() >= deadline || !appendNewMessages(transport, deadline, touched)) {
                        appendedAll = false
                        break
                    }
                }

                val dirtyResult = refreshTargetedDirty(deadline, touched)
                val metadataComplete = supplementThreadSources(touched)
                if (appendedAll && wakeToken != null) {
                    sync.acknowledge(INCREMENTAL_WAKE_KEY, wakeToken)
                }
                // 增量只追加新消息；应用未运行期间的删除用行数差异发现并交给全量对账。
                val countMismatch = appendedAll && hasCountMismatch()
                result = Result(
                    remaining = !appendedAll || sync.dirtyCount() > 0,
                    requiresFullReconcile = !metadataComplete || dirtyResult.requiresFullReconcile || countMismatch ||
                        sync.dirty("collection") != null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "incremental sync failed category=${error.javaClass.simpleName}")
            result = Result(remaining = true, requiresFullReconcile = false)
        }
        result
    }

    private suspend fun supplementThreadSources(touched: Set<Long>): Boolean {
        var complete = true
        for (batch in touched.chunked(500)) {
            val cached = sync.threadSources(batch).associate { it.sourceId to decodeRecipientIds(it.rawSnapshot) }
            val resolved = supplementRecipients(
                threadIds = batch.toSet(),
                cached = cached,
                fetchThreads = { missing ->
                    val result = source.readThreads(missing)
                    val rows = (result as? SourceRead.Success)?.value.orEmpty().mapNotNull { row ->
                        val id = row.long("_id")?.takeIf { it in missing } ?: return@mapNotNull null
                        MirrorThreadSourceEntity(id, row.encode())
                    }
                    if (rows.isNotEmpty()) sync.putThreads(rows)
                    rows.associate { it.sourceId to decodeRecipientIds(it.rawSnapshot) }
                },
                cachedCanonical = { ids ->
                    ids.chunked(500).flatMap { dao.canonicalAddresses(it) }
                        .filterNot { it.address.isNullOrBlank() }.mapTo(mutableSetOf()) { it.sourceId }
                },
                fetchCanonical = { missing ->
                    val found = mutableSetOf<Long>()
                    for (chunk in missing.chunked(500)) {
                        val ids = chunk.toSet()
                        val result = source.readCanonicalAddresses(ids)
                        val rows = (result as? SourceRead.Success)?.value.orEmpty().mapNotNull { row ->
                            val id = row.long("_id")?.takeIf { it in ids } ?: return@mapNotNull null
                            val address = row.string("address")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            MirrorCanonicalAddressEntity(id, address, row.encode())
                        }
                        if (rows.isNotEmpty()) sync.putCanonical(rows)
                        rows.mapTo(found) { it.sourceId }
                    }
                    found
                },
            )
            if (!resolved) complete = false
        }
        return complete
    }

    private suspend fun appendNewMessages(
        transport: MessageTransport, deadline: Long, touched: MutableSet<Long>,
    ): Boolean {
        var state = sync.state(transport.name) ?: return false
        if (!state.complete) return false
        var checkpoint = state.checkpoint

        while (true) {
            currentCoroutineContext().ensureActive()
            if (SystemClock.elapsedRealtime() >= deadline) return false
            val page = if (transport == MessageTransport.SMS) {
                source.readSmsPage(checkpoint)
            } else {
                source.readMmsPage(checkpoint)
            }
            when (page) {
                is SourceRead.Failure -> return false
                is SourceRead.Success -> {
                    var columns = parseColumns(state.columns) + page.columns
                    if (page.value.isEmpty()) return true

                    val structures = page.value.map { source.toStructure(transport, it, state.generation) }
                    columns = columns + structures.flatMap { it.sourceColumns }
                    var previousId = checkpoint
                    structures.forEach { structure ->
                        check(previousId == null || structure.message.sourceId > previousId) {
                            "unordered_source_page"
                        }
                        previousId = structure.message.sourceId
                    }
                    val nextCheckpoint = structures.last().message.sourceId
                    check(checkpoint == null || nextCheckpoint > checkpoint) {
                        "non_advancing_page"
                    }
                    state = state.copy(
                        checkpoint = nextCheckpoint,
                        processedCount = state.processedCount + structures.size,
                        columns = JSONArray(columns.sorted()).toString(),
                        complete = true,
                        running = false,
                        error = null,
                        lastSuccessTime = System.currentTimeMillis(),
                    )
                    dao.commitBatch(structures, state)
                    structures.mapNotNullTo(touched) { it.message.threadId?.takeIf { id -> id > 0 } }
                    structures.filter { !it.childrenComplete }.forEach { structure ->
                        markDirty(SourceMessageKey(transport, structure.message.sourceId))
                    }
                    checkpoint = nextCheckpoint
                    Log.d(TAG, "append batch collection=${transport.name} count=${structures.size} checkpoint=$checkpoint")
                }
            }
        }
    }

    private suspend fun refreshTargetedDirty(deadline: Long, touched: MutableSet<Long>): DirtyResult {
        var requiresFullReconcile = false
        repeat(MAX_DIRTY_BATCHES) {
            if (SystemClock.elapsedRealtime() >= deadline) {
                return DirtyResult(requiresFullReconcile)
            }
            val batch = sync.dirtyBatch().filter { it.transport != null }
            if (batch.isEmpty()) return DirtyResult(requiresFullReconcile)

            var progressed = false
            for ((dirtyKey, transport, sourceId, token) in batch) {
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() >= deadline) {
                    return DirtyResult(requiresFullReconcile)
                }
                val key = SourceMessageKey(
                    MessageTransport.valueOf(requireNotNull(transport)),
                    requireNotNull(sourceId),
                )
                when (val sourceResult = source.readMessage(key)) {
                    is SourceRead.Failure -> Unit
                    is SourceRead.Success -> {
                        val present = sourceResult.value
                        if (present == null) {
                            // Deletion needs the full synchronizer so its deletion callbacks and
                            // generation safety checks remain authoritative.
                            requiresFullReconcile = true
                            continue
                        }
                        val generation = sync.state(key.transport.name)?.generation ?: 0
                        dao.replaceStructure(
                            present.copy(message = present.message.copy(generation = generation))
                        )
                        present.message.threadId?.takeIf { it > 0 }?.let(touched::add)
                        if (!present.childrenComplete) continue
                        if (dirtyKey.startsWith("attachments:") && key.transport == MessageTransport.MMS) {
                            dao.invalidateAttachmentContent(key.sourceId)
                        }
                        sync.acknowledge(dirtyKey, token)
                        val previous = sync.state("TARGETED") ?: MirrorSyncStateEntity("TARGETED")
                        sync.putState(
                            previous.copy(
                                complete = true,
                                lastSuccessTime = System.currentTimeMillis(),
                                processedCount = previous.processedCount + 1,
                                error = null,
                            )
                        )
                        progressed = true
                    }
                }
            }
            if (!progressed) return DirtyResult(requiresFullReconcile)
        }
        return DirtyResult(requiresFullReconcile)
    }

    private suspend fun hasCountMismatch(): Boolean = MessageTransport.entries.any { transport ->
        when (val source = source.count(transport)) {
            // 统计失败不推断删除，由下一次触发重新核对。
            is SourceRead.Failure -> false
            is SourceRead.Success -> (source.value != dao.transportCount(transport.name)).also { mismatch ->
                if (mismatch) Log.i(TAG, "count mismatch collection=${transport.name}")
            }
        }
    }

    private suspend fun markDirty(key: SourceMessageKey) {
        sync.markDirty(
            MirrorDirtyEntity(
                key = "${key.transport}:${key.sourceId}",
                transport = key.transport.name,
                sourceId = key.sourceId,
                token = UUID.randomUUID().toString(),
            )
        )
    }

    private fun parseColumns(value: String): Set<String> {
        val array = JSONArray(value)
        return (0 until array.length()).map { array.getString(it) }.toSet()
    }

    private data class DirtyResult(val requiresFullReconcile: Boolean)

    private companion object {
        const val TAG = "MessageMirrorFastSync"
        const val INCREMENTAL_WAKE_KEY = "incremental"
        const val MAX_DIRTY_BATCHES = 10
    }
}
