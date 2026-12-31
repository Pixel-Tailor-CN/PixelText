package vip.mystery0.pixel.text.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.domain.model.ServiceDeletionSnapshot

sealed interface ServiceDeleteState {
    data object Idle : ServiceDeleteState
    data class Counting(val swipe: Boolean) : ServiceDeleteState
    data class Confirm(val snapshot: ServiceDeletionSnapshot, val clear: Boolean) : ServiceDeleteState
    data class Undo(
        val requestId: Long,
        val snapshot: ServiceDeletionSnapshot,
        val clear: Boolean,
        val deadlineMillis: Long,
    ) : ServiceDeleteState
    data object Deleting : ServiceDeleteState
}

/** 所有入口都由页面主线程调用。快照固定后，任何后续列表变化均不能扩大删除范围。 */
class ServiceMessageListDeletionStateMachine(
    private val scope: CoroutineScope,
    private val snapshot: suspend (Set<Long>) -> ServiceDeletionSnapshot,
    private val nowMillis: () -> Long,
    private val delayMillis: suspend (Long) -> Unit,
    private val deleteThreads: suspend (ServiceDeletionSnapshot) -> Unit,
    private val refresh: suspend () -> Unit,
) {
    private val current = MutableStateFlow<ServiceDeleteState>(ServiceDeleteState.Idle)
    val deleteState = current.asStateFlow()
    private val pending = MutableStateFlow<Set<Long>>(emptySet())
    val pendingDeleteThreadIds = pending.asStateFlow()
    private val failures = Channel<Unit>(Channel.BUFFERED)
    val errors = failures.receiveAsFlow()
    private var sequence = 0L
    private var timer: Job? = null

    fun remainingMillis(request: ServiceDeleteState.Undo): Long =
        (request.deadlineMillis - nowMillis()).coerceAtLeast(0L)

    fun prepare(ids: Set<Long>, clear: Boolean, swipe: Boolean) {
        if (current.value != ServiceDeleteState.Idle || ids.isEmpty()) return
        if (swipe && (clear || ids.size != 1)) return
        val targets = ids.toSet()
        val counting = ServiceDeleteState.Counting(swipe)
        current.value = counting
        scope.launch {
            try {
                val result = snapshot(targets)
                if (current.value !== counting) return@launch
                check(targets.containsAll(result.threadIds))
                when {
                    result.messages.isEmpty() -> current.value = ServiceDeleteState.Idle
                    swipe -> beginUndo(result, clear = false)
                    else -> current.value = ServiceDeleteState.Confirm(result, clear)
                }
            } catch (cancelled: CancellationException) {
                if (current.value === counting) current.value = ServiceDeleteState.Idle
                throw cancelled
            } catch (_: Exception) {
                if (current.value !== counting) return@launch
                current.value = ServiceDeleteState.Idle
                failures.trySend(Unit)
            }
        }
    }

    fun cancel() {
        // 页面出栈只放弃尚未确认的请求，已确认删除及左滑不受页面生命周期影响。
        val state = current.value
        if (state is ServiceDeleteState.Confirm || (state is ServiceDeleteState.Counting && !state.swipe)) {
            current.value = ServiceDeleteState.Idle
        }
    }

    fun confirm() {
        val request = current.value as? ServiceDeleteState.Confirm ?: return
        beginUndo(request.snapshot, request.clear)
    }

    private fun beginUndo(snapshot: ServiceDeletionSnapshot, clear: Boolean) {
        val deadline = nowMillis() + if (clear) 5000L else 3000L
        val request = ServiceDeleteState.Undo(++sequence, snapshot, clear, deadline)
        pending.value = snapshot.threadIds
        current.value = request
        timer = scope.launch {
            try {
                // 页面只展示剩余窗口。即使没有观察者，也按首次确认时的截止时间提交。
                while (current.value === request) {
                    val remaining = remainingMillis(request)
                    if (remaining == 0L) break
                    delayMillis(remaining)
                }
                if (current.value !== request) return@launch
                current.value = ServiceDeleteState.Deleting
                try {
                    deleteThreads(request.snapshot)
                } finally {
                    // Provider 可能只完成部分写入，异常时也要重新对账。
                    refresh()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failures.trySend(Unit)
            } finally {
                if (current.value === request || (sequence == request.requestId && current.value == ServiceDeleteState.Deleting)) {
                    release()
                }
            }
        }
    }

    fun undo(requestId: Long) {
        val request = current.value as? ServiceDeleteState.Undo ?: return
        if (request.requestId != requestId || remainingMillis(request) == 0L) return
        val job = timer
        release()
        job?.cancel()
    }

    private fun release() {
        timer = null
        pending.value = emptySet()
        current.value = ServiceDeleteState.Idle
    }
}
