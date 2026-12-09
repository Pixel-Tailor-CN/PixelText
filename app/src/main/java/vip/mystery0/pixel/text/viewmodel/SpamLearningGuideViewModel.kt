package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.domain.spam.learning.PersonalLearningCoordinator

class SpamLearningGuideViewModel(
    private val repository: AppSettingsRepository,
    private val learning: PersonalLearningCoordinator,
) : ViewModel() {
    val settings = repository.settings
    private val applyingSettings = MutableStateFlow(false)
    val applying = applyingSettings.asStateFlow()
    private val applyResults = Channel<Int>(Channel.BUFFERED)
    val results = applyResults.receiveAsFlow()

    /** 只写用户在演示里改动的设置。剧本选项不进入真实学习或贡献流程。 */
    fun apply(modelEnabled: Boolean?, learningEnabled: Boolean?, muteSpam: Boolean?) {
        if (!applyingSettings.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                // 已明确应用：返回上一页也应完成这组写入。
                val current = settings.value
                val enableLearning = learningEnabled == true && !current.personalLearningEnabled
                withContext(NonCancellable) {
                    val model = if (enableLearning) true else modelEnabled
                    if (model != null && model != current.spamDetectionEnabled) {
                        repository.setSpamDetectionEnabled(model)
                    }
                    if (learningEnabled != null && learningEnabled != current.personalLearningEnabled) {
                        learning.setEnabled(learningEnabled)
                    }
                    if (muteSpam != null && muteSpam != settings.value.muteSpamNotificationsEnabled) {
                        repository.setMuteSpamNotificationsEnabled(muteSpam)
                    }
                }
                val message = if (enableLearning && !current.spamDetectionEnabled) {
                    R.string.spam_guide_settings_enabled_both
                } else {
                    R.string.spam_guide_settings_applied
                }
                applyResults.trySend(message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                applyResults.trySend(R.string.spam_guide_settings_apply_failed)
            } finally {
                applyingSettings.value = false
            }
        }
    }
}
