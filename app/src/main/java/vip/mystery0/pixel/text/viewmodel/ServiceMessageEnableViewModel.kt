package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.repository.SenderProfileRepository
import vip.mystery0.pixel.text.domain.repository.ServiceMessagePromptRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.util.AppStrings

/** 每个导航页面各自保存弹窗状态，下载和开关共用同一流程。 */
class ServiceMessageEnableViewModel(
    private val profiles: SenderProfileRepository,
    private val settings: AppSettingsRepository,
    private val prompts: ServiceMessagePromptRepository,
) : ViewModel() {
    private val coordinator = ServiceMessageEnableCoordinator(
        scope = viewModelScope,
        currentVersion = profiles::currentVersion,
        checkUpdate = profiles::checkUpdate,
        install = profiles::install,
        dismissPrompt = prompts::dismiss,
        enableFolding = { settings.setServiceMessagesFoldEnabled(true) },
        checkingLabel = { AppStrings.get(R.string.settings_resource_checking) },
        failureLabel = { AppStrings.get(R.string.sys_settings_check_sender_profiles_failed) },
    )
    val state = coordinator.state
    fun cancel() = coordinator.cancel()
    fun enable(downloadConfirmed: Boolean = false) = coordinator.enable(downloadConfirmed)

    val installed = profiles.observeActiveVersion().map<String?, Boolean?> { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val prompt = prompts.state
    fun visit() { viewModelScope.launch { prompts.visit() } }
    fun markShown() { viewModelScope.launch { prompts.markShown(System.currentTimeMillis()) } }
    fun dismissPrompt() { viewModelScope.launch { prompts.dismiss() } }
    fun pin(value: Boolean) = settings.setServiceMessagesCollapsedToMenu(!value)
    fun disable() = settings.setServiceMessagesFoldEnabled(false)
}
