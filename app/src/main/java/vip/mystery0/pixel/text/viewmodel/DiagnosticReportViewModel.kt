package vip.mystery0.pixel.text.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogException
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogHistoryItem
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSource
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSubmission
import vip.mystery0.pixel.text.domain.repository.DiagnosticLogRepository
import vip.mystery0.pixel.text.util.AppStrings

data class DiagnosticReportUiState(
    val isUploading: Boolean = false,
    val submission: DiagnosticLogSubmission? = null,
    val error: String? = null,
    val history: List<DiagnosticLogHistoryItem> = emptyList(),
)

class DiagnosticReportViewModel(
    private val repository: DiagnosticLogRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        DiagnosticReportUiState(history = repository.loadHistory()),
    )
    val uiState: StateFlow<DiagnosticReportUiState> = _uiState.asStateFlow()

    fun upload(
        source: DiagnosticLogSource,
        userNote: String,
        exceptionType: String = "",
        exceptionSummary: String = "",
    ) {
        if (_uiState.value.isUploading) return
        _uiState.update { it.copy(isUploading = true, error = null) }
        viewModelScope.launch {
            try {
                val result = repository.collectAndUpload(
                    source = source,
                    userNote = userNote,
                    exceptionType = exceptionType,
                    exceptionSummary = exceptionSummary,
                )
                _uiState.value = DiagnosticReportUiState(
                    isUploading = false,
                    submission = result,
                    error = null,
                    history = repository.loadHistory(),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: DiagnosticLogException) {
                _uiState.update { it.copy(isUploading = false, error = error.message) }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        error = AppStrings.get(R.string.diag_error_unknown),
                    )
                }
            }
        }
    }
}
