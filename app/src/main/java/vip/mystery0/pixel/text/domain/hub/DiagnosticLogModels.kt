package vip.mystery0.pixel.text.domain.hub

enum class DiagnosticLogSource(val apiValue: String) {
    MANUAL("manual"),
    CRASH("crash"),
    INIT_ERROR("init_error");

    companion object {
        fun fromApiValue(raw: String?): DiagnosticLogSource =
            entries.firstOrNull { it.apiValue.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

data class DiagnosticLogMetadata(
    val source: DiagnosticLogSource,
    val appVersion: String,
    val appVersionCode: Int,
    val androidVersion: String,
    val sdkInt: Int,
    val deviceManufacturer: String,
    val deviceModel: String,
    val buildFingerprint: String,
    val romDisplay: String,
    val exceptionType: String = "",
    val exceptionSummary: String = "",
    val userNote: String = "",
)

data class DiagnosticLogSubmission(
    val feedbackCode: String,
    val expiresAt: String,
    val sizeBytes: Long,
    val sha256: String,
    val totalRedactions: Int,
)

data class DiagnosticLogHistoryItem(
    val feedbackCode: String,
    val source: DiagnosticLogSource,
    val createdAtMillis: Long,
    val expiresAt: String,
    val exceptionType: String,
    val userNote: String,
)

class DiagnosticLogException(
    val code: String,
    override val message: String,
    val retryAfterSeconds: Long? = null,
) : Exception(message)
