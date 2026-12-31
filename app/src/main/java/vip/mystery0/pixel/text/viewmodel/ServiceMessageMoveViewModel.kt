package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.model.ConversationModel
import vip.mystery0.pixel.text.domain.repository.MessageRepository
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride

sealed interface ServiceMoveEvent {
    data object Failed : ServiceMoveEvent
    data class Moved(
        val target: ServiceMessageOverride?,
        val previous: Map<String, ServiceMessageOverride?>,
    ) : ServiceMoveEvent
}

class ServiceMessageMoveViewModel(private val repository: MessageRepository) : ViewModel() {
    private val results = Channel<ServiceMoveEvent>(Channel.BUFFERED)
    val events = results.receiveAsFlow()
    private val writes = Mutex()

    fun observe(threadId: Long) = repository.observeConversation(threadId)

    fun move(rows: List<ConversationModel>, target: ServiceMessageOverride?) {
        if (rows.isEmpty() || rows.any { it.overrideAddress == null }) {
            results.trySend(ServiceMoveEvent.Failed)
            return
        }
        val previous = rows.associate { requireNotNull(it.overrideAddress) to it.serviceOverride }
        write(ServiceMoveEvent.Moved(target, previous)) {
            if (target == null) repository.clearServiceMessageOverride(previous.keys)
            else repository.setServiceMessageOverride(previous.keys, target)
        }
    }

    fun undo(event: ServiceMoveEvent.Moved) {
        write { repository.restoreServiceMessageOverrides(event.previous) }
    }

    private fun write(success: ServiceMoveEvent.Moved? = null, operation: suspend () -> Unit) {
        // 同步接手用户已确认的写入，仅这一段本地事务可在页面出栈后继续。
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                withContext(NonCancellable) { writes.withLock { operation() } }
                if (success != null) results.send(success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                results.send(ServiceMoveEvent.Failed)
            }
        }
    }
}
