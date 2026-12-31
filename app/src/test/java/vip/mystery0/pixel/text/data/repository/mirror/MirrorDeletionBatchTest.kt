package vip.mystery0.pixel.text.data.repository.mirror

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.*
import org.junit.Test
import vip.mystery0.pixel.text.data.db.mirror.MirrorDeletionCandidate
import vip.mystery0.pixel.text.data.db.mirror.matchingDeletionCandidates
import vip.mystery0.pixel.text.data.source.mirror.SourceRead
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.MMS
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport.SMS
import vip.mystery0.pixel.text.domain.model.mirror.SourceMessageKey

class MirrorDeletionBatchTest {
    private fun row(id: Long) = MirrorDeletionCandidate(localId = 10000 + id, revision = 7, sourceId = id)
    private fun sms(id: Long) = SourceMessageKey(SMS, id)

    private class Fixture {
        val lookups = mutableListOf<Pair<MessageTransport, List<Long>>>()
        val cleanups = mutableListOf<Set<SourceMessageKey>>()
        val writes = mutableListOf<List<MirrorDeletionCandidate>>()
        val commits = mutableListOf<Set<SourceMessageKey>>()
        val committed get() = commits.flatten()
        val retries = mutableListOf<Set<SourceMessageKey>>()
        var lookup: (Collection<Long>) -> SourceRead<Set<Long>> = { SourceRead.Success(emptySet()) }
        var cleanup: () -> Unit = {}
        var atCommit: (List<MirrorDeletionCandidate>) -> List<MirrorDeletionCandidate> = { it }
        val batch = MirrorDeletionBatch(
            existing = { transport, ids ->
                lookups += transport to ids.toList()
                lookup(ids)
            },
            cleanup = { cleanups += it; cleanup() },
            delete = { _, rows ->
                writes += rows
                matchingDeletionCandidates(rows, atCommit(rows))
            },
            committed = { commits += it },
            retry = { retries += it.toSet() },
        )
    }

    @Test fun oneProbeForTwoHundredCandidatesRefreshesOnlyExistingMessages() = runBlocking {
        val f = Fixture()
        val rows = (1L..200L).map(::row)
        f.lookup = { SourceRead.Success(setOf(2L, 199L)) }
        val refreshed = mutableListOf<SourceMessageKey>()
        f.batch.confirm(SMS, rows) { key ->
            refreshed += key
            SourceRead.Success(true)
        }
        assertEquals(listOf(SMS to (1L..200L).toList()), f.lookups)
        assertEquals(listOf(sms(2), sms(199)), refreshed)
        val missing = (1L..200L).filterNot { it == 2L || it == 199L }
        assertEquals(listOf(missing.map(::sms).toSet()), f.cleanups)
        assertEquals(listOf(missing.map(::row)), f.writes)
        assertEquals(missing.map(::sms), f.committed)
        assertTrue(f.retries.isEmpty())
    }

    @Test fun failedExistenceQueryDefersEntireBatchWithoutAnyDestructiveAction() = runBlocking {
        val f = Fixture()
        f.lookup = { SourceRead.Failure("null_cursor") }
        f.batch.confirm(SMS, listOf(row(7), row(8))) { error("unverified query") }
        assertEquals(listOf(setOf(sms(7), sms(8))), f.retries)
        assertTrue(f.cleanups.isEmpty())
        assertTrue(f.writes.isEmpty())
        assertTrue(f.committed.isEmpty())
    }

    @Test fun disappearingDuringRefreshAndUnreadableRowsHaveDifferentOutcomes() = runBlocking {
        val f = Fixture()
        f.lookup = { SourceRead.Success(setOf(5L, 6L)) }
        f.batch.confirm(SMS, listOf(row(4), row(5), row(6))) {
            if (it.sourceId == 5L) SourceRead.Success(false) else SourceRead.Failure("permission_denied")
        }
        assertEquals(listOf(setOf(sms(6))), f.retries)
        assertEquals(listOf(setOf(sms(4), sms(5))), f.cleanups)
        assertEquals(listOf(row(4), row(5)), f.writes.single())
        assertEquals(listOf(sms(4), sms(5)), f.committed)
    }

    @Test fun onlyUnchangedIdentitiesAreCommittedEvenWhenRevisionChangesAfterCleanup() = runBlocking {
        val f = Fixture()
        var current = (1L..5L).map(::row)
        f.cleanup = {
            current = listOf(row(1).copy(revision = 8), row(2).copy(sourceId = 900),
                row(3).copy(localId = 42), row(5))
        }
        f.atCommit = { current }
        f.batch.confirm(MMS, current)
        assertEquals(listOf(SourceMessageKey(MMS, 5)), f.committed)
        assertEquals((1L..4L).map { SourceMessageKey(MMS, it) }.toSet(), f.retries.single())
    }

    @Test fun partialProviderDeletionKeepsSurvivorsAndCleansAnUnmirroredIndex() = runBlocking {
        val f = Fixture()
        f.lookup = { SourceRead.Success(setOf(2L)) }
        f.batch.deleteMessages(setOf(1L, 2L, 3L), Mutex(), { 2 }) { _, _ -> listOf(row(1), row(2)) }
        assertEquals(setOf(sms(1), sms(3)), f.cleanups.single())
        assertEquals(listOf(row(1)), f.writes.single())
        assertEquals(listOf(sms(1)), f.committed)
        assertTrue(f.retries.isEmpty())
    }

    @Test fun identicalSmsAndMmsProviderIdsStayIndependent() = runBlocking {
        val f = Fixture()
        val mutex = Mutex()
        f.lookup = { SourceRead.Success(if (f.lookups.last().first == SMS) setOf(12L) else emptySet()) }
        val count = f.batch.deleteMessages(setOf(12L, -12L), mutex, { 1 }) { transport, _ ->
            if (transport == "SMS") listOf(row(12)) else listOf(row(12).copy(localId = 77))
        }
        assertEquals(1, count)
        assertEquals(listOf(SMS to listOf(12L), MMS to listOf(12L)), f.lookups)
        assertEquals(listOf(setOf(SourceMessageKey(MMS, 12))), f.cleanups)
        assertEquals(listOf(SourceMessageKey(MMS, 12)), f.committed)
    }

    @Test fun largeClearBoundsProviderProbesTransactionsAndCallbacks() = runBlocking {
        val f = Fixture()
        val ids = (1L..7490L).toList()
        val mutex = Mutex()
        f.batch.deleteMessages(ids.toSet(), mutex, { it.size }) { _, batch -> batch.map(::row) }
        val sizes = List(14) { 500 } + 490
        assertEquals(sizes, f.lookups.map { it.second.size })
        assertEquals(sizes, f.cleanups.map { it.size })
        assertEquals(sizes, f.writes.map { it.size })
        assertEquals(sizes, f.commits.map { it.size })
        assertEquals(ids.map(::sms), f.committed)
        assertTrue(f.retries.isEmpty())
        assertFalse(mutex.isLocked)
    }

    @Test fun scanTriggeredByFirstProviderNotificationSeesOnlyTheCompletedDeletion() = runBlocking {
        val f = Fixture()
        val mutex = Mutex()
        val ids = (1L..501L).toSet()
        val observed = mutableListOf<Int>()
        val count = f.batch.deleteMessages(ids, mutex, { requested ->
            launch(Dispatchers.Unconfined) {
                mutex.withLock { observed += f.committed.size }
            }
            requested.size
        }) { _, batch -> batch.map(::row) }
        assertEquals(501, count)
        assertEquals(listOf(501), observed)
        assertEquals(listOf(500, 1), f.writes.map { it.size })
    }

    @Test fun cleanupOrTransactionFailureNeverPublishesACommitAndRetainsRetryKeys() = runBlocking {
        for (cleanupFails in listOf(true, false)) {
            val f = Fixture()
            if (cleanupFails) f.cleanup = { error("derived index") } else f.atCommit = { error("rollback") }
            f.batch.confirm(SMS, listOf(row(1), row(2)))
            assertEquals(if (cleanupFails) 0 else 1, f.writes.size)
            assertTrue(f.committed.isEmpty())
            assertEquals(listOf(setOf(sms(1), sms(2))), f.retries)
        }
    }

    @Test fun expiredScanBudgetYieldsBeforeRefreshingAndNeverDropsUnprocessedCandidates() = runBlocking {
        val f = Fixture()
        f.lookup = { SourceRead.Success(setOf(1L, 2L)) }
        var refreshed = 0
        val completed = f.batch.confirm(SMS, listOf(row(1), row(2), row(3)), withinBudget = { refreshed == 0 }) {
            refreshed++
            SourceRead.Success(true)
        }
        assertFalse(completed)
        assertEquals(1, refreshed)
        assertTrue(f.cleanups.isEmpty())
        assertTrue(f.writes.isEmpty())
    }

    @Test fun cancellationBeforeCommitPropagatesAndReleasesSynchronizationLock() {
        val f = Fixture()
        val mutex = Mutex()
        f.cleanup = { throw CancellationException("cancelled") }
        assertThrows(CancellationException::class.java) {
            runBlocking {
                f.batch.deleteMessages(setOf(1L), mutex, { 1 }) { _, _ -> listOf(row(1)) }
            }
        }
        assertFalse(mutex.isLocked)
        assertTrue(f.writes.isEmpty())
        assertTrue(f.committed.isEmpty())
    }
}
