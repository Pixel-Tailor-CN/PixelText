package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.data.repository.HubResourceRepository
import vip.mystery0.pixel.text.data.repository.SenderProfileInstallResult
import vip.mystery0.pixel.text.data.repository.SenderProfileRepository
import vip.mystery0.pixel.text.data.repository.SenderProfileUpdateAvailability
import vip.mystery0.pixel.text.data.resource.BundledResourceVersionProvider
import vip.mystery0.pixel.text.domain.hub.HubOperationResult
import vip.mystery0.pixel.text.domain.hub.HubResourceManifest
import vip.mystery0.pixel.text.domain.hub.ResourceUpdateAvailability
import vip.mystery0.pixel.text.domain.hub.ResourceUpdateDetail
import vip.mystery0.pixel.text.domain.repository.MessageRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionConfig
import vip.mystery0.pixel.text.domain.settings.SpamAutoAction
import vip.mystery0.pixel.text.domain.settings.formatResourceVersionForDisplay
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.worker.ResourceUpdateScheduler
import vip.mystery0.pixel.text.worker.VerificationCodeIndexScheduler
import vip.mystery0.pixel.text.worker.VerificationCodeCleanupScheduler

class SettingsViewModel(
    private val settingsRepository: AppSettingsRepository,
    private val hubResourceRepository: HubResourceRepository,
    private val messageRepository: MessageRepository,
    private val resourceUpdateScheduler: ResourceUpdateScheduler,
    private val verificationCodeIndexScheduler: VerificationCodeIndexScheduler,
    private val verificationCodeCleanupScheduler: VerificationCodeCleanupScheduler,
    private val senderProfileRepository: SenderProfileRepository,
    bundledResourceVersionProvider: BundledResourceVersionProvider,
) : ViewModel() {
    val settings = settingsRepository.settings
    private val bundledResourceVersions = bundledResourceVersionProvider.read()
    private val _resourceUpdateState =
        MutableStateFlow<ResourceUpdateState>(ResourceUpdateState.Idle)
    val resourceUpdateState: StateFlow<ResourceUpdateState> =
        _resourceUpdateState.asStateFlow()
    private val _senderProfileUpdateState =
        MutableStateFlow<SenderProfileUpdateState>(SenderProfileUpdateState.Idle)
    val senderProfileUpdateState: StateFlow<SenderProfileUpdateState> =
        _senderProfileUpdateState.asStateFlow()
    private val _senderProfileVersion = MutableStateFlow<String?>(null)
    val senderProfileVersion: StateFlow<String?> = _senderProfileVersion.asStateFlow()
    private val _smsSyncState = MutableStateFlow<SmsSyncState>(SmsSyncState.Idle)
    val smsSyncState: StateFlow<SmsSyncState> = _smsSyncState.asStateFlow()
    val isVerificationCodeIndexRunning: StateFlow<Boolean> =
        verificationCodeIndexScheduler.observeIsRunning().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            false,
        )
    private var pendingManifest: HubResourceManifest? = null
    private var pendingSenderProfileManifest:
        vip.mystery0.pixel.text.domain.model.SenderProfileManifest? = null

    init {
        viewModelScope.launch {
            senderProfileRepository.observeActiveVersion().collect { _senderProfileVersion.value = it }
        }
    }

    fun setAutoDownloadMms(enabled: Boolean) {
        settingsRepository.setAutoDownloadMms(enabled)
    }

    fun setSpamDetectionEnabled(enabled: Boolean) {
        settingsRepository.setSpamDetectionEnabled(enabled)
    }

    fun setMuteSpamNotificationsEnabled(enabled: Boolean) {
        settingsRepository.setMuteSpamNotificationsEnabled(enabled)
    }

    fun setSpamAutoAction(action: SpamAutoAction) {
        settingsRepository.setSpamAutoAction(action)
    }

    fun setSpamIsolationEnabled(enabled: Boolean) {
        settingsRepository.setSpamIsolationEnabled(enabled)
    }

    fun setShowSpamContentByDefault(enabled: Boolean) {
        settingsRepository.setShowSpamContentByDefault(enabled)
    }

    fun setSmartCardEnabled(enabled: Boolean) {
        settingsRepository.setSmartCardEnabled(enabled)
    }

    fun setVerificationCodeNotificationActionEnabled(enabled: Boolean) {
        settingsRepository.setVerificationCodeNotificationActionEnabled(enabled)
    }

    fun setHideVerificationCodeOnLockScreenEnabled(enabled: Boolean) {
        settingsRepository.setHideVerificationCodeOnLockScreenEnabled(enabled)
    }

    fun setShowVerificationCodeContentByDefault(enabled: Boolean) {
        settingsRepository.setShowVerificationCodeContentByDefault(enabled)
    }

    fun setVerificationCodeAutoDeleteEnabled(enabled: Boolean) {
        settingsRepository.setVerificationCodeAutoDeleteEnabled(enabled)
        verificationCodeCleanupScheduler.sync()
    }

    fun setVerificationCodeRetentionDays(days: Int): Boolean {
        if (days !in AppSettingsKeys.MIN_VERIFICATION_CODE_RETENTION_DAYS..AppSettingsKeys.MAX_VERIFICATION_CODE_RETENTION_DAYS) {
            return false
        }
        settingsRepository.setVerificationCodeRetentionDays(days)
        if (settingsRepository.isVerificationCodeAutoDeleteEnabled()) {
            verificationCodeCleanupScheduler.sync()
        }
        return true
    }

    fun setReplyFollowReceivedSimEnabled(enabled: Boolean) {
        settingsRepository.setReplyFollowReceivedSimEnabled(enabled)
    }

    fun setNotificationReplyFollowReceivedSimEnabled(enabled: Boolean) {
        settingsRepository.setNotificationReplyFollowReceivedSimEnabled(enabled)
    }

    fun setUnreadBadgeEnabled(enabled: Boolean) {
        settingsRepository.setUnreadBadgeEnabled(enabled)
    }

    fun setAutoHideBottomBarEnabled(enabled: Boolean) {
        settingsRepository.setAutoHideBottomBarEnabled(enabled)
    }

    fun setNavigationTransitionStyle(style: NavigationTransitionStyle) {
        settingsRepository.setNavigationTransitionStyle(style)
    }

    fun setMessageTimeDisplayFormat(format: MessageTimeDisplayFormat) {
        settingsRepository.setMessageTimeDisplayFormat(format)
    }

    fun setRightSwipeAction(action: ConversationSwipeAction) {
        settingsRepository.setRightSwipeAction(action)
    }

    fun setLeftSwipeAction(action: ConversationSwipeAction) {
        settingsRepository.setLeftSwipeAction(action)
    }

    fun setNotificationQuickActionConfigs(configs: List<NotificationQuickActionConfig>) {
        settingsRepository.setNotificationQuickActionConfigs(configs)
    }

    fun setSmsNotificationIconId(iconId: String) {
        settingsRepository.setSmsNotificationIconId(iconId)
    }

    fun setResourceAutoCheckEnabled(enabled: Boolean) {
        settingsRepository.setResourceAutoCheckEnabled(enabled)
        if (enabled) {
            settingsRepository.setResourceAutoCheckLastCheckedAt(System.currentTimeMillis())
        }
        resourceUpdateScheduler.syncAfterSettingsChange()
    }

    fun setResourceAutoCheckIntervalHours(hours: Long): Boolean {
        if (hours <= 0L) return false
        settingsRepository.setResourceAutoCheckIntervalHours(hours)
        if (settingsRepository.isResourceAutoCheckEnabled()) {
            settingsRepository.setResourceAutoCheckLastCheckedAt(System.currentTimeMillis())
        }
        resourceUpdateScheduler.syncAfterSettingsChange()
        return true
    }

    fun displayRuleResourceVersion(version: String): String {
        return formatResourceVersionForDisplay(version, bundledResourceVersions.rulesVersion)
    }

    fun displaySpamModelResourceVersion(version: String): String {
        return formatResourceVersionForDisplay(version, bundledResourceVersions.spamModelVersion)
    }

    fun forceSyncSmsData() {
        if (_smsSyncState.value is SmsSyncState.Syncing) return
        _smsSyncState.value = SmsSyncState.Syncing
        viewModelScope.launch {
            runCatching { messageRepository.forceSyncConversations() }
                .onSuccess {
                    _smsSyncState.value = SmsSyncState.Idle
                }
                .onFailure { error ->
                    _smsSyncState.value =
                        SmsSyncState.Error(error.message ?: AppStrings.get(R.string.sys_settings_sms_sync_failed))
                }
        }
    }

    fun dismissSmsSyncError() {
        if (_smsSyncState.value is SmsSyncState.Error) {
            _smsSyncState.value = SmsSyncState.Idle
        }
    }

    fun rebuildVerificationCodeIndex() {
        if (isVerificationCodeIndexRunning.value) return
        verificationCodeIndexScheduler.scheduleFullRebuild()
    }

    fun checkResourceUpdates() {
        if (_resourceUpdateState.value is ResourceUpdateState.Busy) return
        _resourceUpdateState.value = ResourceUpdateState.Checking
        viewModelScope.launch {
            runCatching { hubResourceRepository.checkResourceUpdateAvailability() }
                .onSuccess { result ->
                    when (result) {
                        is ResourceUpdateAvailability.Available -> {
                            pendingManifest = result.manifest
                            _resourceUpdateState.value =
                                ResourceUpdateState.Available(result.detail)
                        }

                        is ResourceUpdateAvailability.NoUpdate -> {
                            pendingManifest = null
                            _resourceUpdateState.value =
                                ResourceUpdateState.NoUpdate(result.message)
                        }
                    }
                }
                .onFailure { error ->
                    _resourceUpdateState.value =
                        ResourceUpdateState.Error(error.message ?: AppStrings.get(R.string.sys_settings_check_update_failed))
                }
        }
    }

    fun checkReleaseResourceUpdate(releaseId: Long) {
        if (_resourceUpdateState.value is ResourceUpdateState.Busy) return
        if (releaseId <= 0L) {
            _resourceUpdateState.value =
                ResourceUpdateState.Error(AppStrings.get(R.string.domain_hub_invalid_release_id))
            return
        }
        _resourceUpdateState.value = ResourceUpdateState.Checking
        viewModelScope.launch {
            runCatching { hubResourceRepository.fetchReleaseResourceUpdate(releaseId) }
                .onSuccess { result ->
                    pendingManifest = result.manifest
                    _resourceUpdateState.value = ResourceUpdateState.Available(result.detail)
                }
                .onFailure { error ->
                    pendingManifest = null
                    _resourceUpdateState.value =
                        ResourceUpdateState.Error(
                            error.message ?: AppStrings.get(R.string.sys_settings_check_update_failed)
                        )
                }
        }
    }

    fun installResourceUpdates() {
        val manifest = pendingManifest ?: return
        if (_resourceUpdateState.value is ResourceUpdateState.Busy) return
        _resourceUpdateState.value = ResourceUpdateState.Updating(
            message = AppStrings.get(R.string.sys_settings_preparing_download),
            progress = 0f
        )
        viewModelScope.launch {
            val result = hubResourceRepository.updateAll(manifest) { message, progress ->
                _resourceUpdateState.value = ResourceUpdateState.Updating(
                    message = message,
                    progress = progress
                )
            }
            when (result) {
                HubOperationResult.Success -> {
                    pendingManifest = null
                    _resourceUpdateState.value = ResourceUpdateState.Updating(
                        message = AppStrings.get(R.string.sys_settings_resource_update_complete),
                        progress = 1f
                    )
                    _resourceUpdateState.value = ResourceUpdateState.Success(AppStrings.get(R.string.sys_settings_resources_updated))
                }

                is HubOperationResult.Failure -> {
                    pendingManifest = null
                    _resourceUpdateState.value = ResourceUpdateState.Error(result.message)
                }
            }
        }
    }

    fun checkSenderProfileUpdates() {
        if (_senderProfileUpdateState.value is SenderProfileUpdateState.Busy) return
        _senderProfileUpdateState.value = SenderProfileUpdateState.Checking
        viewModelScope.launch {
            runCatching { senderProfileRepository.checkUpdate() }
                .onSuccess { result -> when (result) {
                    is SenderProfileUpdateAvailability.Available -> {
                        pendingSenderProfileManifest = result.manifest
                        _senderProfileUpdateState.value =
                            SenderProfileUpdateState.Available(result.info)
                    }

                    is SenderProfileUpdateAvailability.NoUpdate -> {
                        pendingSenderProfileManifest = null
                        _senderProfileUpdateState.value =
                            SenderProfileUpdateState.NoUpdate(result.message)
                    }
                } }
                .onFailure { error ->
                    pendingSenderProfileManifest = null
                    _senderProfileUpdateState.value =
                        SenderProfileUpdateState.Error(error.message ?: AppStrings.get(R.string.sys_settings_check_sender_profiles_failed))
                }
        }
    }

    fun installSenderProfileUpdate() {
        if (_senderProfileUpdateState.value is SenderProfileUpdateState.Busy) return
        val manifest = pendingSenderProfileManifest ?: return
        _senderProfileUpdateState.value =
            SenderProfileUpdateState.Installing(AppStrings.get(R.string.sys_settings_preparing_install), 0f)
        viewModelScope.launch {
            when (val result = senderProfileRepository.install(manifest) { message, progress ->
                _senderProfileUpdateState.value =
                    SenderProfileUpdateState.Installing(message, progress)
            }) {
                is SenderProfileInstallResult.Success -> {
                    pendingSenderProfileManifest = null
                    _senderProfileVersion.value = result.version
                    _senderProfileUpdateState.value =
                        SenderProfileUpdateState.Success(AppStrings.get(R.string.sys_settings_sender_profiles_installed))
                }

                is SenderProfileInstallResult.Failure -> {
                    pendingSenderProfileManifest = null
                    _senderProfileUpdateState.value =
                        SenderProfileUpdateState.Error(result.message)
                }
            }
        }
    }

    fun dismissSenderProfileUpdateDialog() {
        if (_senderProfileUpdateState.value !is SenderProfileUpdateState.Busy) {
            pendingSenderProfileManifest = null
            _senderProfileUpdateState.value = SenderProfileUpdateState.Idle
        }
    }

    fun deleteDownloadedModelResource() {
        runResourceMaintenance(
            busyState = ResourceUpdateState.Working(AppStrings.get(R.string.sys_settings_deleting_model)),
            successMessage = AppStrings.get(R.string.sys_settings_deleted_model),
            action = hubResourceRepository::deleteDownloadedModel
        )
    }

    fun deleteDownloadedRulesResource() {
        runResourceMaintenance(
            busyState = ResourceUpdateState.Working(AppStrings.get(R.string.sys_settings_deleting_rules)),
            successMessage = AppStrings.get(R.string.sys_settings_deleted_rules),
            action = hubResourceRepository::deleteDownloadedRules
        )
    }

    fun dismissResourceUpdateDialog() {
        when (_resourceUpdateState.value) {
            ResourceUpdateState.Idle,
            is ResourceUpdateState.Busy -> Unit

            else -> {
                pendingManifest = null
                _resourceUpdateState.value = ResourceUpdateState.Idle
            }
        }
    }

    private fun runResourceMaintenance(
        busyState: ResourceUpdateState.Working,
        successMessage: String,
        action: suspend () -> HubOperationResult,
    ) {
        if (_resourceUpdateState.value is ResourceUpdateState.Busy) return
        pendingManifest = null
        _resourceUpdateState.value = busyState
        viewModelScope.launch {
            when (val result = action()) {
                HubOperationResult.Success -> {
                    _resourceUpdateState.value = ResourceUpdateState.Success(successMessage)
                }

                is HubOperationResult.Failure -> {
                    _resourceUpdateState.value = ResourceUpdateState.Error(result.message)
                }
            }
        }
    }
}

sealed interface ResourceUpdateState {
    sealed interface Busy : ResourceUpdateState

    data object Idle : ResourceUpdateState
    data object Checking : ResourceUpdateState, Busy
    data class Available(val detail: ResourceUpdateDetail) : ResourceUpdateState
    data class NoUpdate(val message: String) : ResourceUpdateState
    data class Updating(
        val message: String,
        val progress: Float,
    ) : ResourceUpdateState, Busy
    data class Working(val message: String) : ResourceUpdateState, Busy
    data class Success(val message: String) : ResourceUpdateState
    data class Error(val message: String) : ResourceUpdateState
}

sealed interface SenderProfileUpdateState {
    sealed interface Busy : SenderProfileUpdateState

    data object Idle : SenderProfileUpdateState
    data object Checking : SenderProfileUpdateState, Busy
    data class Available(val info: vip.mystery0.pixel.text.domain.model.SenderProfileUpdateInfo) :
        SenderProfileUpdateState
    data class NoUpdate(val message: String) : SenderProfileUpdateState
    data class Installing(val message: String, val progress: Float) :
        SenderProfileUpdateState, Busy
    data class Success(val message: String) : SenderProfileUpdateState
    data class Error(val message: String) : SenderProfileUpdateState
}

sealed interface SmsSyncState {
    data object Idle : SmsSyncState
    data object Syncing : SmsSyncState
    data class Error(val message: String) : SmsSyncState
}
