package vip.mystery0.pixel.text.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Job
import org.junit.Assert.*
import org.junit.Test
import vip.mystery0.pixel.text.domain.model.ServiceDeletionSnapshot
import vip.mystery0.pixel.text.domain.model.ServiceMessageId

class ServiceMessageListDeletionStateMachineTest {
    private val one = ServiceDeletionSnapshot(setOf(ServiceMessageId(8, 40, 15)))
    private val batch = ServiceDeletionSnapshot(one.messages + ServiceMessageId(8, 41, -16) + ServiceMessageId(9, 42, 17))

    private class Fixture(scope: CoroutineScope, var available: ServiceDeletionSnapshot) {
        var count: suspend () -> ServiceDeletionSnapshot = { available }
        var delete: suspend () -> Unit = {}
        var refresh: suspend () -> Unit = {}
        val counted = mutableListOf<Set<Long>>()
        var now = 100L
        val waits = mutableListOf<Long>()
        private var wake = CompletableDeferred<Unit>()

        // 可模拟闹钟提前或延迟唤醒，时钟推进不依赖真实时间。
        fun advance(millis: Long) {
            now += millis
            val previous = wake
            wake = CompletableDeferred()
            previous.complete(Unit)
        }
        val deleted = mutableListOf<ServiceDeletionSnapshot>()
        var refreshes = 0
        var errors = 0
        val machine = ServiceMessageListDeletionStateMachine(
            scope = scope,
            snapshot = { counted += it; count() },
            nowMillis = { now },
            delayMillis = { waits += it; wake.await() },
            deleteThreads = { deleted += it; delete() },
            refresh = { refreshes++; refresh() },
        )
        init {
            scope.launch { machine.errors.collect { errors++ } }
        }
        val state get() = machine.deleteState.value
        val hidden get() = machine.pendingDeleteThreadIds.value
        val undo get() = state as ServiceDeleteState.Undo

        fun assertReleased() {
            assertEquals(ServiceDeleteState.Idle, state)
            assertTrue(hidden.isEmpty())
        }
    }

    private fun scenario(
        initial: ServiceDeletionSnapshot,
        test: suspend (Fixture) -> Unit,
    ) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job(coroutineContext[Job]) + Dispatchers.Unconfined)
        try {
            test(Fixture(scope, initial))
        } finally {
            scope.cancel()
        }
    }

    @Test fun clearFreezesCountedMessagesAndRejectsConcurrentRequestsAtEveryStage() = scenario(batch) { f ->
        val countGate = CompletableDeferred<Unit>()
        val deleteGate = CompletableDeferred<Unit>()
        f.count = { countGate.await(); f.available }
        f.delete = { deleteGate.await() }
        val ids = mutableSetOf(8L, 9L)
        fun repeatRequest() = f.machine.prepare(setOf(99L), clear = false, swipe = true)
        f.assertReleased()
        f.machine.prepare(ids, clear = true, swipe = false)
        ids += 99L
        repeatRequest()
        assertEquals(ServiceDeleteState.Counting(false), f.state)
        countGate.complete(Unit)
        repeatRequest()
        assertEquals(ServiceDeleteState.Confirm(batch, clear = true), f.state)
        assertTrue(f.hidden.isEmpty())
        f.machine.confirm()
        val undo = f.undo
        assertTrue(undo.clear)
        assertEquals(5100L, undo.deadlineMillis)
        assertEquals(batch, undo.snapshot)
        assertEquals(setOf(8L, 9L), f.hidden)
        f.available = ServiceDeletionSnapshot(batch.messages + ServiceMessageId(8, 43, 18) + ServiceMessageId(99, 44, 19))
        repeatRequest()
        f.machine.confirm()
        assertTrue(f.deleted.isEmpty())
        f.advance(4999)
        assertEquals(1L, f.machine.remainingMillis(undo))
        assertTrue(f.deleted.isEmpty())
        f.advance(1)
        repeatRequest()
        f.machine.undo(undo.requestId)
        assertEquals(ServiceDeleteState.Deleting, f.state)
        assertEquals(setOf(8L, 9L), f.hidden)
        assertEquals(0, f.refreshes)
        deleteGate.complete(Unit)
        f.assertReleased()
        assertEquals(listOf(setOf(8L, 9L)), f.counted)
        assertEquals(listOf(batch), f.deleted)
        assertEquals(1, f.refreshes)
        assertEquals(0, f.errors)
    }

    @Test fun selectionCanBeCancelledOrUndoneWithoutProviderWrite() = scenario(batch) { f ->
        f.machine.prepare(batch.threadIds, clear = false, swipe = false)
        assertEquals(ServiceDeleteState.Confirm(batch, false), f.state)
        f.machine.cancel()
        f.machine.confirm()
        f.assertReleased()
        f.machine.prepare(batch.threadIds, clear = false, swipe = false)
        f.machine.confirm()
        val undo = f.undo
        assertEquals(3100L, undo.deadlineMillis)
        assertEquals(setOf(8L, 9L), f.hidden)
        f.advance(2999)
        f.machine.undo(undo.requestId)
        f.machine.undo(undo.requestId)
        f.advance(6000)
        assertEquals(0, f.refreshes)
        f.assertReleased()
        assertTrue(f.deleted.isEmpty())
        assertEquals(0, f.errors)
    }

    @Test fun swipeSkipsConfirmationAndStaleCallbacksCannotAffectNextIdenticalSwipe() = scenario(one) { f ->
        val gate = CompletableDeferred<Unit>()
        f.count = { gate.await(); one }
        f.machine.prepare(setOf(8L), clear = false, swipe = true)
        assertEquals(ServiceDeleteState.Counting(true), f.state)
        gate.complete(Unit)
        val first = f.undo
        assertFalse(first.clear)
        assertEquals(3100L, first.deadlineMillis)
        assertEquals(setOf(8L), f.hidden)
        f.machine.undo(first.requestId)
        f.assertReleased()
        assertTrue(f.deleted.isEmpty())
        f.machine.prepare(setOf(8L), clear = false, swipe = true)
        val second = f.undo
        assertNotEquals(first.requestId, second.requestId)
        f.machine.undo(first.requestId)
        assertEquals(second, f.state)
        assertEquals(setOf(8L), f.hidden)
        assertTrue(f.deleted.isEmpty())
        f.advance(3000)
        assertEquals(listOf(one), f.deleted)
        assertEquals(1, f.refreshes)
        f.assertReleased()
    }

    @Test fun failedDeletionStillRefreshesAndEitherFailureReleasesPendingRows() {
        for (failDelete in listOf(true, false)) scenario(one) { f ->
            if (failDelete) f.delete = { error("provider") } else f.refresh = { error("refresh") }
            f.machine.prepare(one.threadIds, clear = false, swipe = true)
            assertEquals(setOf(8L), f.hidden)
            f.advance(3000)
            f.assertReleased()
            assertEquals(listOf(one), f.deleted)
            assertEquals(1, f.refreshes)
            assertEquals(1, f.errors)
        }
    }

    @Test fun emptyFailedAndOutOfScopeCountsNeverArmDeletion() = scenario(ServiceDeletionSnapshot(emptySet())) { f ->
        f.machine.prepare(one.threadIds, clear = true, swipe = false)
        f.assertReleased()
        assertEquals(0, f.errors)
        f.available = batch
        f.machine.prepare(one.threadIds, clear = false, swipe = true)
        f.assertReleased()
        assertEquals(1, f.errors)
        f.count = { error("contacts unavailable") }
        f.machine.prepare(one.threadIds, clear = true, swipe = false)
        f.machine.confirm()
        f.assertReleased()
        assertEquals(2, f.errors)
        assertTrue(f.deleted.isEmpty())
    }

    @Test fun navigationAndResubscriptionOnlySeeTheRemainingWindow() = scenario(batch) { f ->
        f.machine.prepare(batch.threadIds, clear = true, swipe = false)
        f.machine.confirm()
        val first = f.machine.deleteState.first() as ServiceDeleteState.Undo
        assertEquals(5000L, f.machine.remainingMillis(first))
        assertEquals(setOf(8L, 9L), f.machine.pendingDeleteThreadIds.first())
        f.machine.cancel()
        f.now += 2000
        val home = f.machine.deleteState.first() as ServiceDeleteState.Undo
        assertEquals(first.requestId, home.requestId)
        assertEquals(first.deadlineMillis, home.deadlineMillis)
        assertEquals(3000L, f.machine.remainingMillis(home))
        assertEquals(listOf(5000L), f.waits)
        f.advance(3000)
        f.assertReleased()
        assertEquals(listOf(batch), f.deleted)
        assertEquals(1, f.refreshes)
        f.advance(120000)
        assertEquals(ServiceDeleteState.Idle, f.machine.deleteState.first())
        assertTrue(f.machine.pendingDeleteThreadIds.first().isEmpty())
        assertEquals(listOf(batch), f.deleted)
    }

    @Test fun clearCanBeUndoneFromAnotherPageBeforeDeadline() = scenario(batch) { f ->
        f.machine.prepare(batch.threadIds, clear = true, swipe = false)
        f.machine.confirm()
        f.now += 4999
        val visible = f.machine.deleteState.first() as ServiceDeleteState.Undo
        f.machine.undo(visible.requestId)
        f.assertReleased()
        f.advance(60000)
        assertTrue(f.deleted.isEmpty())
        assertEquals(0, f.refreshes)
        assertEquals(0, f.errors)
    }

    @Test fun lateUndoCannotBeatDeadlineEvenIfTimerDispatchIsDelayed() = scenario(one) { f ->
        f.machine.prepare(one.threadIds, clear = false, swipe = true)
        val request = f.undo
        f.now += 3000
        f.machine.undo(request.requestId)
        assertEquals(setOf(8L), f.hidden)
        f.advance(700)
        assertEquals(0L, f.machine.remainingMillis(request))
        assertEquals(listOf(one), f.deleted)
        assertEquals(1, f.refreshes)
        f.assertReleased()
    }

    @Test fun earlyWakeOnlySchedulesRemainingTimeAndNeverRestartsFullTimeout() = scenario(one) { f ->
        f.machine.prepare(one.threadIds, clear = false, swipe = true)
        f.advance(1800)
        f.advance(900)
        assertEquals(listOf(3000L, 1200L, 300L), f.waits)
        assertTrue(f.deleted.isEmpty())
        f.advance(300)
        assertEquals(listOf(one), f.deleted)
        f.assertReleased()
    }

    @Test fun abandonedCountCannotReviveOverAnotherRequest() = scenario(batch) { f ->
        val late = CompletableDeferred<ServiceDeletionSnapshot>()
        f.count = { late.await() }
        f.machine.prepare(batch.threadIds, clear = true, swipe = false)
        f.machine.cancel()
        f.assertReleased()
        f.count = { one }
        f.machine.prepare(one.threadIds, clear = false, swipe = true)
        late.complete(batch)
        assertEquals(setOf(8L), f.hidden)
        f.advance(3000)
        assertEquals(listOf(one), f.deleted)
        f.assertReleased()
    }
}
