package vip.mystery0.pixel.text.data.repository

import android.annotation.SuppressLint
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.domain.repository.ServiceMessagePromptRepository
import vip.mystery0.pixel.text.domain.service.ServiceMessagePromptState

class ServiceMessagePromptRepositoryImpl(context: Context) : ServiceMessagePromptRepository {
    private val prefs by lazy { context.getSharedPreferences("service_message_prompt", Context.MODE_PRIVATE) }
    private val mutex = Mutex()
    private val closed = ServiceMessagePromptState(dismissed = true)
    private val current = MutableStateFlow(closed)
    override val state = current.asStateFlow()
    private var failed = false

    override suspend fun visit() = update {
        if (it.homeVisits >= 2) it else it.copy(homeVisits = it.homeVisits + 1)
    }

    override suspend fun markShown(now: Long) = update {
        if (it.firstShownAt == 0L && now > 0) it.copy(firstShownAt = now) else it
    }

    override suspend fun dismiss() = update { it.copy(dismissed = true) }

    private fun read(): ServiceMessagePromptState {
        val values = prefs.all
        if (values.isEmpty()) return ServiceMessagePromptState()
        return ServiceMessagePromptState(
            values.getValue("home_visits") as Int,
            values.getValue("first_shown_at") as Long,
            values.getValue("dismissed") as Boolean,
        ).also { check(it.valid) }
    }

    @SuppressLint("UseKtx")
    private suspend fun update(change: (ServiceMessagePromptState) -> ServiceMessagePromptState) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (failed) return@withLock
                try {
                    val previous = read()
                    val next = if (previous.dismissed) previous else change(previous)
                    check(next.valid)
                    if (previous != next) {
                        check(prefs.edit().putInt("home_visits", next.homeVisits)
                            .putLong("first_shown_at", next.firstShownAt)
                            .putBoolean("dismissed", next.dismissed).commit())
                    }
                    current.value = next
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                    current.value = closed
                }
            }
        }
}
