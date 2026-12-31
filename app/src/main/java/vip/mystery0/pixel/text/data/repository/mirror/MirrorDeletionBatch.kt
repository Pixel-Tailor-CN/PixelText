package vip.mystery0.pixel.text.data.repository.mirror

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vip.mystery0.pixel.text.data.db.mirror.MirrorDeletionCandidate
import vip.mystery0.pixel.text.data.source.mirror.SourceRead
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport
import vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey

/** 调用者持有同步锁。Provider 查询和派生库操作均在镜像写事务之外。 */
internal class MirrorDeletionBatch(
    private val existing: suspend (MessageTransport, Collection<Long>) -> SourceRead<Set<Long>>,
    private val cleanup: suspend (Set<SourceMessageKey>) -> Unit,
    private val delete: suspend (String, List<MirrorDeletionCandidate>) -> List<MirrorDeletionCandidate>,
    private val committed: (Set<SourceMessageKey>) -> Unit,
    private val retry: suspend (Collection<SourceMessageKey>) -> Unit,
) {
    /**
     * 在系统首次发出删除通知前取得同步锁，避免后台扫描先看到半删的 Provider。
     * 同步锁不占用 Room 写连接，实际写事务每批最多 500 行。
     */
    suspend fun deleteMessages(
        messageIds: Set<Long>,
        mutex: Mutex,
        deleteFromProvider: (Set<Long>) -> Int,
        load: suspend (String, List<Long>) -> List<MirrorDeletionCandidate>,
    ): Int = mutex.withLock {
        val count = deleteFromProvider(messageIds)
        for (transport in MessageTransport.entries) {
            val requested = when (transport) {
                MessageTransport.SMS -> messageIds.filter { it > 0 }
                MessageTransport.MMS -> messageIds.filter { it < 0 && it != Long.MIN_VALUE }.map { -it }
            }
            for (ids in requested.chunked(500)) {
                currentCoroutineContext().ensureActive()
                val records = load(transport.name, ids)
                confirm(transport, records, ids.toSet())
            }
        }
        count
    }

    /** 对账时刷新仍存在的行。应用内删除只清理确认缺失的 ID，保留未删成功的系统消息。 */
    suspend fun confirm(
        transport: MessageTransport,
        candidates: List<MirrorDeletionCandidate>,
        requested: Set<Long> = candidates.mapTo(mutableSetOf()) { it.sourceId },
        withinBudget: () -> Boolean = { true },
        refresh: (suspend (SourceMessageKey) -> SourceRead<Boolean>)? = null,
    ): Boolean {
        if (requested.isEmpty()) return true
        val found = when (val result = existing(transport, requested)) {
            is SourceRead.Failure -> {
                retry(requested.map { SourceMessageKey(transport, it) })
                return true
            }
            is SourceRead.Success -> result.value
        }
        val missing = (requested - found).toMutableSet()
        if (refresh != null) {
            val uncertain = mutableListOf<SourceMessageKey>()
            for (id in found) {
                currentCoroutineContext().ensureActive()
                if (!withinBudget()) return false
                val key = SourceMessageKey(transport, id)
                when (val result = refresh(key)) {
                    is SourceRead.Failure -> uncertain += key
                    is SourceRead.Success -> if (!result.value) missing += id
                }
            }
            if (uncertain.isNotEmpty()) retry(uncertain)
        }
        if (missing.isNotEmpty()) deleteVerified(transport, candidates.filter { it.sourceId in missing }, missing)
        return true
    }

    suspend fun deleteVerified(
        transport: MessageTransport,
        records: List<MirrorDeletionCandidate>,
        missing: Set<Long>,
    ): Boolean {
        val keys = missing.mapTo(linkedSetOf()) { SourceMessageKey(transport, it) }
        try {
            // 未入镜像的短信仍可能已有验证码索引，需要一并清理。
            cleanup(keys)
            currentCoroutineContext().ensureActive()
            return withContext(NonCancellable) {
                val deleted = if (records.isEmpty()) emptyList() else delete(transport.name, records)
                val actual = deleted.mapTo(linkedSetOf()) { SourceMessageKey(transport, it.sourceId) }
                if (actual.isNotEmpty()) committed(actual)
                val pending = records.map { SourceMessageKey(transport, it.sourceId) }.filterNot { it in actual }
                if (pending.isNotEmpty()) retry(pending)
                pending.isEmpty()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            retry(keys)
            return false
        }
    }
}
