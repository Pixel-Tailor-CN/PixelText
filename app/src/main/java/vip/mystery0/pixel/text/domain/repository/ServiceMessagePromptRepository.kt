package vip.mystery0.pixel.text.domain.repository

import kotlinx.coroutines.flow.StateFlow
import vip.mystery0.pixel.text.domain.service.ServiceMessagePromptState

interface ServiceMessagePromptRepository {
    val state: StateFlow<ServiceMessagePromptState>
    suspend fun visit()
    suspend fun markShown(now: Long)
    suspend fun dismiss()
}
