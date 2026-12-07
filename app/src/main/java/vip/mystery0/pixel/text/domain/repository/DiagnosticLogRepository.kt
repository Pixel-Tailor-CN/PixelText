package vip.mystery0.pixel.text.domain.repository

import vip.mystery0.pixel.text.domain.hub.DiagnosticLogHistoryItem
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSource
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSubmission

interface DiagnosticLogRepository {
    suspend fun collectAndUpload(
        source: DiagnosticLogSource,
        userNote: String = "",
        exceptionType: String = "",
        exceptionSummary: String = "",
        crashFilePath: String? = null,
        extraStackTrace: String? = null,
    ): DiagnosticLogSubmission

    fun loadHistory(): List<DiagnosticLogHistoryItem>
}
