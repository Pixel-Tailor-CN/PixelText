package vip.mystery0.pixel.text.data.repository

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.data.diagnostics.DiagnosticBundleCollector
import vip.mystery0.pixel.text.data.diagnostics.DiagnosticLogStore
import vip.mystery0.pixel.text.data.diagnostics.DiagnosticRedactor
import vip.mystery0.pixel.text.data.source.PixelTextHubClient
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogHistoryItem
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogMetadata
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSource
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSubmission
import vip.mystery0.pixel.text.domain.repository.DiagnosticLogRepository

class DiagnosticLogRepositoryImpl(
    private val context: Context,
    private val hubClient: PixelTextHubClient,
) : DiagnosticLogRepository {
    private val collector = DiagnosticBundleCollector(context.applicationContext)

    override suspend fun collectAndUpload(
        source: DiagnosticLogSource,
        userNote: String,
        exceptionType: String,
        exceptionSummary: String,
        crashFilePath: String?,
        extraStackTrace: String?,
    ): DiagnosticLogSubmission = withContext(Dispatchers.IO) {
        val bundle = collector.collect(
            crashFilePath = crashFilePath,
            extraStackTrace = extraStackTrace,
        )
        try {
            val safeExceptionSummary = DiagnosticRedactor.redactLine(exceptionSummary).text.take(512)
            val safeNote = userNote.trim().take(1000)
            val metadata = DiagnosticLogMetadata(
                source = source,
                appVersion = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                androidVersion = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                deviceModel = Build.MODEL.orEmpty(),
                buildFingerprint = Build.FINGERPRINT.orEmpty(),
                romDisplay = Build.DISPLAY.orEmpty(),
                exceptionType = exceptionType.trim().take(128),
                exceptionSummary = safeExceptionSummary,
                userNote = safeNote,
            )
            val submission = hubClient.uploadDiagnosticLog(
                zipFile = bundle.zipFile,
                metadata = metadata,
                totalRedactions = bundle.totalRedactions,
            )
            DiagnosticLogStore.saveHistory(
                context,
                DiagnosticLogHistoryItem(
                    feedbackCode = submission.feedbackCode,
                    source = source,
                    createdAtMillis = System.currentTimeMillis(),
                    expiresAt = submission.expiresAt,
                    exceptionType = metadata.exceptionType,
                    userNote = metadata.userNote,
                ),
            )
            submission
        } finally {
            runCatching { bundle.zipFile.delete() }
        }
    }

    override fun loadHistory(): List<DiagnosticLogHistoryItem> = DiagnosticLogStore.loadHistory(context)
}
