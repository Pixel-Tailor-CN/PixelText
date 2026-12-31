package vip.mystery0.pixel.text.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.data.repository.SenderProfileInstallResult
import vip.mystery0.pixel.text.data.repository.SenderProfileUpdateAvailability
import vip.mystery0.pixel.text.domain.model.SenderProfileManifest

sealed interface EnableState {
    data object Idle : EnableState
    data object Confirm : EnableState
    data class Busy(val label: String, val progress: Float? = null) : EnableState
    data class Error(val reason: String) : EnableState
}

/** 由页面 ViewModel 的作用域串行驱动。版本查询期间保留原状态，不显示网络进度。 */
internal class ServiceMessageEnableCoordinator(
    private val scope: CoroutineScope,
    private val currentVersion: suspend () -> String?,
    private val checkUpdate: suspend () -> SenderProfileUpdateAvailability,
    private val install: suspend (SenderProfileManifest, (String, Float) -> Unit) -> SenderProfileInstallResult,
    private val dismissPrompt: suspend () -> Unit,
    private val enableFolding: () -> Unit,
    private val checkingLabel: () -> String,
    private val failureLabel: () -> String,
) {
    private val dialog = MutableStateFlow<EnableState>(EnableState.Idle)
    val state = dialog.asStateFlow()
    private var request: Job? = null

    fun cancel() {
        if (dialog.value is EnableState.Busy) return
        request?.cancel()
        dialog.value = EnableState.Idle
    }

    fun enable(downloadConfirmed: Boolean = false) {
        if (request?.isActive == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val version = currentVersion()
                // 查询可能在用户关闭确认框后才返回，旧请求不能提交或覆盖下一次操作。
                ensureActive()
                if (version.isNullOrBlank()) {
                    if (!downloadConfirmed) {
                        dialog.value = EnableState.Confirm
                        return@launch
                    }
                    dialog.value = EnableState.Busy(checkingLabel())
                    val manifest = when (val update = checkUpdate()) {
                        is SenderProfileUpdateAvailability.Available -> update.manifest
                        is SenderProfileUpdateAvailability.NoUpdate -> {
                            dialog.value = EnableState.Error(update.message)
                            return@launch
                        }
                    }
                    val result = install(manifest) { label, progress ->
                        dialog.value = EnableState.Busy(label, progress)
                    }
                    if (result is SenderProfileInstallResult.Failure) {
                        dialog.value = EnableState.Error(result.message)
                        return@launch
                    }
                }
                dismissPrompt()
                enableFolding()
                dialog.value = EnableState.Idle
            } catch (cancelled: CancellationException) {
                if (request === coroutineContext[Job]) dialog.value = EnableState.Idle
                throw cancelled
            } catch (_: Exception) {
                ensureActive()
                dialog.value = EnableState.Error(failureLabel())
            }
        }
        request = job
        job.start()
    }
}
