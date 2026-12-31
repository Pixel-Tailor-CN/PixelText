package vip.mystery0.pixel.text.data.source

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Streaming
import retrofit2.http.Url
import retrofit2.http.Query
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.hub.HubArtifact
import vip.mystery0.pixel.text.domain.hub.HubFileArtifact
import vip.mystery0.pixel.text.domain.hub.HubResourceManifest
import vip.mystery0.pixel.text.domain.hub.HubSpamModelArtifact
import vip.mystery0.pixel.text.domain.hub.*
import vip.mystery0.pixel.text.domain.model.SenderProfileManifest
import vip.mystery0.pixel.text.util.AppStrings
import java.io.File
import java.util.concurrent.TimeUnit

class PixelTextHubClient(
    private val baseUrl: String,
) {
    private val service: PixelTextHubService by lazy {
        Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(baseUrl))
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(PixelTextHubService::class.java)
    }

    suspend fun fetchManifest(): HubResourceManifest = withContext(Dispatchers.IO) {
        val response = service.fetchManifest(BuildConfig.VERSION_CODE, 2)
        if (response.code() == 204) HubResourceManifest(rules = null, spamModel = null)
        else bodyOrThrow(response).toDomain()
    }

    suspend fun fetchReleaseManifest(releaseId: Long): HubResourceManifest = withContext(Dispatchers.IO) {
        require(releaseId > 0L) { AppStrings.get(R.string.domain_hub_invalid_release_id) }
        releaseBodyOrThrow(
            service.fetchReleaseManifest(releaseId, BuildConfig.VERSION_CODE, 2)
        ).toDomain()
    }

    suspend fun submitReport(request: SampleReportRequest): SampleReportSubmission = withContext(Dispatchers.IO) {
        val result = reportBody(service.submitReport(request.toBody()), ReportOperation.SUBMIT)
        SampleReportSubmission(result.report.detail(), result.created)
    }

    suspend fun listReports(identity: SampleReportIdentity, cursor: String?, limit: Int = 20): SampleReportPage =
        withContext(Dispatchers.IO) {
            val result = reportBody(service.listReports(SampleReportQuery(identity.androidId,
                identity.installationId, cursor, limit)), ReportOperation.LIST)
            SampleReportPage(result.items.map { it.summary() }, result.nextCursor)
        }

    suspend fun getReport(identity: SampleReportIdentity, reportId: String): SampleReportDetail =
        withContext(Dispatchers.IO) {
            require(isValidSampleReportId(reportId))
            reportBody(service.getReport(SampleReportDetailQuery(identity.androidId,
                identity.installationId, reportId)), ReportOperation.DETAIL).report.detail()
        }

    suspend fun uploadDiagnosticLog(
        zipFile: File,
        metadata: DiagnosticLogMetadata,
        totalRedactions: Int = 0,
    ): DiagnosticLogSubmission = withContext(Dispatchers.IO) {
        val textPlain = "text/plain; charset=utf-8".toMediaType()
        fun field(value: String): RequestBody = value.toRequestBody(textPlain)
        val filePart = MultipartBody.Part.createFormData(
            name = "file",
            filename = zipFile.name,
            body = zipFile.asRequestBody("application/zip".toMediaType()),
        )
        val response = service.uploadDiagnosticLog(
            file = filePart,
            source = field(metadata.source.apiValue),
            appVersion = field(metadata.appVersion),
            appVersionCode = field(metadata.appVersionCode.toString()),
            androidVersion = field(metadata.androidVersion),
            sdkInt = field(metadata.sdkInt.toString()),
            deviceManufacturer = field(metadata.deviceManufacturer),
            deviceModel = field(metadata.deviceModel),
            buildFingerprint = field(metadata.buildFingerprint),
            romDisplay = field(metadata.romDisplay),
            exceptionType = field(metadata.exceptionType),
            exceptionSummary = field(metadata.exceptionSummary),
            userNote = field(metadata.userNote),
        )
        if (response.isSuccessful) {
            val body = response.body()
                ?: throw DiagnosticLogException("INVALID_RESPONSE", AppStrings.get(R.string.diag_error_unknown))
            return@withContext DiagnosticLogSubmission(
                feedbackCode = body.feedbackCode,
                expiresAt = body.expiresAt,
                sizeBytes = body.sizeBytes,
                sha256 = body.sha256,
                totalRedactions = totalRedactions,
            )
        }
        val errorCode = response.errorBody()?.use { body ->
            runCatching { moshi.adapter(DiagnosticLogErrorDto::class.java).fromJson(body.string())?.code }.getOrNull()
        }.orEmpty()
        val retryAfter = if (response.code() == 429) {
            (response.headers()["Retry-After"]?.toLongOrNull() ?: 60L).coerceIn(1, 86400)
        } else null
        val message = when (response.code()) {
            400 -> AppStrings.get(R.string.diag_error_invalid_request)
            413 -> AppStrings.get(R.string.diag_error_too_large)
            429 -> AppStrings.get(R.string.diag_error_rate_limited, (retryAfter ?: 60L).toInt())
            503 -> AppStrings.get(R.string.diag_error_unavailable)
            else -> AppStrings.get(R.string.diag_error_unknown)
        }
        throw DiagnosticLogException(errorCode.ifBlank { "HTTP_${response.code()}" }, message, retryAfter)
    }

    private enum class ReportOperation { SUBMIT, LIST, DETAIL }

    private fun <T : Any> reportBody(response: Response<T>, operation: ReportOperation): T {
        if (response.isSuccessful) return response.body()
            ?: throw SampleReportException(
                "INVALID_RESPONSE",
                AppStrings.get(R.string.domain_hub_report_incomplete_response),
            )
        val code = response.errorBody()?.use { body ->
            runCatching { moshi.adapter(SampleReportErrorDto::class.java).fromJson(body.string())?.code }.getOrNull()
        }.orEmpty()
        val retryAfter = if (response.code() == 429) {
            (response.headers()["Retry-After"]?.toLongOrNull() ?: 60L).coerceIn(1, 86400)
        } else null
        val message = when (response.code()) {
            400 -> when (operation) {
                ReportOperation.LIST -> if (code == "INVALID_CURSOR") {
                    AppStrings.get(R.string.domain_hub_report_invalid_cursor)
                } else {
                    AppStrings.get(R.string.domain_hub_report_invalid_query)
                }
                ReportOperation.SUBMIT -> AppStrings.get(R.string.domain_hub_report_invalid_submit)
                ReportOperation.DETAIL -> AppStrings.get(R.string.domain_hub_report_invalid_query)
            }
            404 -> if (operation == ReportOperation.DETAIL) {
                AppStrings.get(R.string.domain_hub_report_detail_not_found)
            } else {
                AppStrings.get(R.string.domain_hub_report_service_unavailable)
            }
            409 -> AppStrings.get(R.string.domain_hub_report_conflict)
            413 -> AppStrings.get(R.string.domain_hub_report_payload_too_large)
            429 -> AppStrings.get(R.string.domain_hub_report_rate_limited)
            503 -> AppStrings.get(R.string.domain_hub_report_service_unavailable)
            else -> AppStrings.get(R.string.domain_hub_report_unknown_error)
        }
        throw SampleReportException(code.ifBlank { "HTTP_${response.code()}" }, message, retryAfter,
            operation == ReportOperation.SUBMIT && ((response.code() == 400 && code == "INVALID_REQUEST") ||
                (response.code() == 413 && code == "PAYLOAD_TOO_LARGE")))
    }

    suspend fun fetchSenderProfileManifest(): SenderProfileManifest? =
        withContext(Dispatchers.IO) {
            val response = service.fetchSenderProfileManifest()
            response.errorBody()?.close()
            when {
                response.code() == 204 -> null
                !response.isSuccessful ->
                    throw IllegalStateException("sender profile manifest failed status=${response.code()}")
                else -> response.body()?.toDomain()
                    ?: throw IllegalStateException("sender profile manifest empty body")
            }
        }

    suspend fun downloadSenderProfileTo(
        url: String,
        target: File,
        expectedSizeBytes: Long,
        maxSizeBytes: Long,
        onProgress: (Long) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) {
            throw IllegalStateException("sender profile download url must use https")
        }
        val response = service.download(url)
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw SenderProfileDownloadException(response.code())
        }
        val body = response.body() ?: throw IllegalStateException("sender profile download empty body")
        val contentLength = body.contentLength()
        if (contentLength >= 0 && contentLength != expectedSizeBytes) {
            body.close()
            throw IllegalStateException(
                "sender profile content length mismatch expected=$expectedSizeBytes actual=$contentLength"
            )
        }
        target.parentFile?.mkdirs()
        runCatching {
            body.use {
                it.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var totalBytes = 0L
                        while (true) {
                            val readBytes = input.read(buffer)
                            if (readBytes < 0) break
                            totalBytes += readBytes
                            if (totalBytes > maxSizeBytes || totalBytes > expectedSizeBytes) {
                                throw IllegalStateException("sender profile download size exceeded")
                            }
                            output.write(buffer, 0, readBytes)
                            onProgress(totalBytes)
                        }
                    }
                }
            }
        }.onFailure { target.delete() }.getOrThrow()
        if (target.length() != expectedSizeBytes) {
            target.delete()
            throw IllegalStateException(
                "sender profile download size mismatch expected=$expectedSizeBytes actual=${target.length()}"
            )
        }
        target.length()
    }

    suspend fun downloadTo(
        url: String,
        target: File,
        maxSizeBytes: Long = Long.MAX_VALUE,
        onProgress: (Long) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        val response = service.download(url)
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw IllegalStateException("download failed status=${response.code()}")
        }
        val body = response.body() ?: throw IllegalStateException("download failed empty body")
        target.parentFile?.mkdirs()
        body.use {
            it.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var totalBytes = 0L
                    while (true) {
                        val readBytes = input.read(buffer)
                        if (readBytes < 0) break
                        check(totalBytes <= maxSizeBytes - readBytes) { "download size exceeded" }
                        output.write(buffer, 0, readBytes)
                        totalBytes += readBytes
                        onProgress(totalBytes)
                    }
                }
            }
        }
        target.length()
    }

    private fun <T : Any> bodyOrThrow(response: Response<T>): T {
        response.errorBody()?.close()
        if (!response.isSuccessful) {
            throw IllegalStateException(AppStrings.get(R.string.domain_hub_protocol_v2_unavailable_status, response.code()))
        }
        return response.body() ?: throw IllegalStateException(AppStrings.get(R.string.domain_hub_protocol_v2_unavailable_empty))
    }

    private fun <T : Any> releaseBodyOrThrow(response: Response<T>): T {
        if (response.isSuccessful) {
            response.errorBody()?.close()
            return response.body() ?: throw IllegalStateException(
                AppStrings.get(R.string.domain_hub_protocol_v2_unavailable_empty)
            )
        }
        val serverError = response.errorBody()?.use { body ->
            runCatching { moshi.adapter(HubErrorResponse::class.java).fromJson(body.string())?.error }.getOrNull()
        }.orEmpty()
        val message = when (response.code()) {
            400 -> if (serverError == "invalid release id") {
                AppStrings.get(R.string.domain_hub_invalid_release_id)
            } else {
                AppStrings.get(R.string.domain_hub_release_invalid_request)
            }
            404 -> AppStrings.get(R.string.domain_hub_release_not_found)
            409 -> AppStrings.get(R.string.domain_hub_release_unavailable)
            422 -> AppStrings.get(R.string.domain_hub_release_incompatible)
            503 -> AppStrings.get(R.string.domain_hub_release_service_unavailable)
            else -> AppStrings.get(R.string.domain_hub_protocol_v2_unavailable_status, response.code())
        }
        val detail = serverError.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        throw IllegalStateException("$message$detail")
    }

    private fun normalizeBaseUrl(url: String): String {
        return if (url.endsWith('/')) url else "$url/"
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://pixeltext.api.mystery0.vip"
        private val moshi = Moshi.Builder().build()
        private val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

private interface PixelTextHubService {
    @GET("api/v2/resources/manifest")
    suspend fun fetchManifest(
        @Query("appVersionCode") appVersionCode: Int,
        @Query("modelContractVersion") modelContractVersion: Int,
    ): Response<HubResourceManifestResponse>

    @GET("api/v2/resources/releases/{releaseId}/manifest")
    suspend fun fetchReleaseManifest(
        @Path("releaseId") releaseId: Long,
        @Query("appVersionCode") appVersionCode: Int,
        @Query("modelContractVersion") modelContractVersion: Int,
    ): Response<HubResourceManifestResponse>

    @GET("api/v1/sender-profiles/manifest")
    suspend fun fetchSenderProfileManifest(): Response<SenderProfileManifestResponse>

    @POST("api/v2/sample-reports")
    suspend fun submitReport(@Body body: SampleReportBody): Response<SampleReportSubmissionDto>

    @POST("api/v2/sample-reports/list")
    suspend fun listReports(@Body body: SampleReportQuery): Response<SampleReportPageDto>

    @POST("api/v2/sample-reports/detail")
    suspend fun getReport(@Body body: SampleReportDetailQuery): Response<SampleReportDetailDto>

    @Multipart
    @POST("api/v1/diagnostic-logs")
    suspend fun uploadDiagnosticLog(
        @Part file: MultipartBody.Part,
        @Part("source") source: RequestBody,
        @Part("appVersion") appVersion: RequestBody,
        @Part("appVersionCode") appVersionCode: RequestBody,
        @Part("androidVersion") androidVersion: RequestBody,
        @Part("sdkInt") sdkInt: RequestBody,
        @Part("deviceManufacturer") deviceManufacturer: RequestBody,
        @Part("deviceModel") deviceModel: RequestBody,
        @Part("buildFingerprint") buildFingerprint: RequestBody,
        @Part("romDisplay") romDisplay: RequestBody,
        @Part("exceptionType") exceptionType: RequestBody,
        @Part("exceptionSummary") exceptionSummary: RequestBody,
        @Part("userNote") userNote: RequestBody,
    ): Response<DiagnosticLogUploadResponse>

    @Streaming
    @GET
    suspend fun download(@Url url: String): Response<ResponseBody>
}

@JsonClass(generateAdapter = true)
internal data class HubResourceManifestResponse(
    val rules: HubArtifactResponse?,
    val spamModel: HubSpamModelArtifactResponse?,
) {
    fun toDomain(): HubResourceManifest = HubResourceManifest(
        rules = rules?.toDomain(),
        spamModel = spamModel?.toDomain()
    )
}

@JsonClass(generateAdapter = true)
internal data class HubArtifactResponse(
    val version: String,
    val sha256: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val releaseNotes: String = "",
) {
    fun toDomain(): HubArtifact = HubArtifact(
        version = version,
        sha256 = sha256,
        sizeBytes = sizeBytes,
        downloadUrl = downloadUrl,
        releaseNotes = releaseNotes
    )
}

@JsonClass(generateAdapter = true)
internal data class HubFileArtifactResponse(
    val sha256: String,
    val sizeBytes: Long,
    val downloadUrl: String,
) {
    fun toDomain(): HubFileArtifact = HubFileArtifact(
        sha256 = sha256,
        sizeBytes = sizeBytes,
        downloadUrl = downloadUrl
    )
}

@JsonClass(generateAdapter = true)
internal data class HubSpamModelArtifactResponse(
    val version: String,
    val model: HubFileArtifactResponse,
    val vocab: HubFileArtifactResponse,
    val releaseNotes: String = "",
    val contract: HubFileArtifactResponse,
    val minAppVersionCode: Int,
    val modelContractVersion: Int,
    val preprocessingVersion: String,
    val personalParameterVersion: String,
    val featureCompatibilityId: String,
) {
    fun toDomain(): HubSpamModelArtifact = HubSpamModelArtifact(
        version = version,
        model = model.toDomain(),
        vocab = vocab.toDomain(),
        releaseNotes = releaseNotes,
        contract = contract.toDomain(),
        minAppVersionCode = minAppVersionCode,
        modelContractVersion = modelContractVersion,
        preprocessingVersion = preprocessingVersion,
        personalParameterVersion = personalParameterVersion,
        featureCompatibilityId = featureCompatibilityId,
    )
}

@JsonClass(generateAdapter = true)
internal data class SenderProfileManifestResponse(
    val version: String,
    val schemaVersion: Int,
    val sha256: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val releaseNotes: String = "",
    val minAppVersionCode: Int,
    val publishedAt: String? = null,
) {
    fun toDomain() = SenderProfileManifest(
        version = version,
        schemaVersion = schemaVersion,
        sha256 = sha256,
        sizeBytes = sizeBytes,
        downloadUrl = downloadUrl,
        releaseNotes = releaseNotes,
        minAppVersionCode = minAppVersionCode,
        publishedAt = publishedAt,
    )
}

class SenderProfileDownloadException(val statusCode: Int) :
    IllegalStateException("sender profile download failed status=$statusCode")

@JsonClass(generateAdapter = true)
internal data class DiagnosticLogUploadResponse(
    val feedbackCode: String,
    val expiresAt: String,
    val sizeBytes: Long,
    val sha256: String,
)

@JsonClass(generateAdapter = true)
internal data class DiagnosticLogErrorDto(
    val error: String? = null,
    val code: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class HubErrorResponse(
    val error: String? = null,
)
