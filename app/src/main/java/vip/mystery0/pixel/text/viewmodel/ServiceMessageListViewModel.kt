package vip.mystery0.pixel.text.viewmodel

import vip.mystery0.pixel.text.data.repository.initialization.DataInitializationRepository
import vip.mystery0.pixel.text.domain.repository.MessageRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.worker.DataInitializationScheduler

class ServiceMessageListViewModel(
    repository: MessageRepository,
    settings: AppSettingsRepository,
    initialization: DataInitializationRepository,
    scheduler: DataInitializationScheduler,
    deletion: ServiceMessageListDeletionStateMachine,
) : ConversationListViewModel(repository, settings, initialization, scheduler, deletion) {
    override fun onCleared() {
        serviceDeletion.cancel()
    }

    fun prepareDelete(selection: Set<Long>? = null, swipe: Boolean = false) {
        val summary = (uiState.value as? ConversationListUiState.Success)?.partition?.serviceSummary ?: return
        serviceDeletion.prepare(summary.deleteTargets(selection), clear = selection == null, swipe = swipe)
    }

    fun cancelDelete() = serviceDeletion.cancel()
    fun confirmDelete() = serviceDeletion.confirm()
}
