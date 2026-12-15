package vip.mystery0.pixel.text.data.theme

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_EXTENSION
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE

enum class ExternalThemeIntentRejectReason {
    UNSUPPORTED_ACTION,
    MULTI_FILE_OR_STREAM,
    NON_CONTENT_SCHEME,
    OWN_PRIVATE_PROVIDER,
    UNSUPPORTED_MIME_TYPE,
    PERMISSION_DENIED,
    MISSING_URI,
}

sealed interface ExternalThemeIntentResult {
    data class Accepted(val uriString: String) : ExternalThemeIntentResult
    data class Rejected(val reason: ExternalThemeIntentRejectReason) : ExternalThemeIntentResult
}

data class ExternalThemeIntentRawInput(
    val action: String?,
    val dataUriString: String?,
    val dataScheme: String?,
    val dataAuthority: String?,
    val declaredMimeType: String?,
    val appPackageName: String,
    val hasExtraStream: Boolean,
    val clipDataCount: Int,
    val clipDataUris: List<String?>,
)

sealed interface ExternalThemeIntentPreFilterResult {
    data class NeedsProviderCheck(val raw: ExternalThemeIntentRawInput) : ExternalThemeIntentPreFilterResult
    data class Rejected(val reason: ExternalThemeIntentRejectReason) : ExternalThemeIntentPreFilterResult
}

data class ExternalThemeIntentInput(
    val action: String?,
    val dataUriString: String?,
    val dataScheme: String?,
    val dataAuthority: String?,
    val declaredMimeType: String?,
    val resolvedProviderMimeType: String?,
    val resolvedProviderPackage: String?,
    val appPackageName: String,
    val hasExtraStream: Boolean,
    val clipDataCount: Int,
    val clipDataUris: List<String?>,
)

enum class ThemeUriOpenFailureReason {
    PERMISSION_DENIED,
    DISALLOWED_SOURCE,
    IO_ERROR,
}

class ThemeUriOpenException(
    val reason: ThemeUriOpenFailureReason,
    message: String = reason.name,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * 纯 JVM 可测的外部 `ACTION_VIEW` Intent 安全校验器：
 * 1. 先执行无 IPC 的 action/scheme/ClipData/声明 MIME/显式包名预过滤；
 * 2. 再在后台结合 ContentProvider 归属与 `getType` 完成最终核验。
 */
object ThemePackageExternalIntentParser {
    private const val ACTION_VIEW = "android.intent.action.VIEW"
    private const val BASE_PACKAGE_PREFIX = "vip.mystery0.pixel.text"
    private const val THEME_PACKAGE_DOT_EXTENSION = ".$THEME_PACKAGE_EXTENSION"
    private val ALLOWED_GENERIC_MIME_TYPES = setOf(
        "application/octet-stream",
        "application/zip",
        "application/x-zip-compressed",
        "application/x-zip",
        "application/binary",
        "application/unknown",
        "*/*",
    )

    fun preFilter(raw: ExternalThemeIntentRawInput): ExternalThemeIntentPreFilterResult {
        if (raw.action != ACTION_VIEW) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION)
        }
        if (raw.hasExtraStream || raw.clipDataCount > 1) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM)
        }
        val dataUri = raw.dataUriString?.takeIf { it.isNotBlank() }
            ?: return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.MISSING_URI)
        if (raw.clipDataCount == 1) {
            val clipUri = raw.clipDataUris.firstOrNull()
            if (clipUri != null && clipUri != dataUri) {
                return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM)
            }
        }
        if (!raw.dataScheme.equals("content", ignoreCase = true)) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME)
        }
        val authority = stripUserInfoFromAuthority(raw.dataAuthority)
        if (authority.isEmpty()) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME)
        }
        if (isOwnPrivateAuthority(raw.dataAuthority, resolvedProviderPackage = null, appPackageName = raw.appPackageName)) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER)
        }
        val declared = normalizeMimeType(raw.declaredMimeType)
        if (declared != null && declared != THEME_PACKAGE_MIME_TYPE && declared !in ALLOWED_GENERIC_MIME_TYPES) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE)
        }
        return ExternalThemeIntentPreFilterResult.NeedsProviderCheck(raw)
    }

    fun completeWithProviderInfo(
        raw: ExternalThemeIntentRawInput,
        resolvedProviderMimeType: String?,
        resolvedProviderPackage: String?,
        providerMimeDenied: Boolean = false,
        resolvedDisplayName: String? = null,
    ): ExternalThemeIntentResult {
        if (isOwnPrivateAuthority(raw.dataAuthority, resolvedProviderPackage, raw.appPackageName)) {
            return ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER)
        }
        val declared = normalizeMimeType(raw.declaredMimeType)
        val providerMime = normalizeMimeType(resolvedProviderMimeType)
        val effectiveMime = declared ?: providerMime
        if (effectiveMime == THEME_PACKAGE_MIME_TYPE) {
            // 专用 MIME 直接放行。
        } else if (effectiveMime == null || effectiveMime in ALLOWED_GENERIC_MIME_TYPES) {
            if (providerMimeDenied) {
                return ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.PERMISSION_DENIED)
            }
            if (!hasThemePackageExtension(raw.dataUriString, resolvedDisplayName)) {
                return ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE)
            }
        } else {
            return ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE)
        }
        val dataUri = raw.dataUriString?.takeIf { it.isNotBlank() }
            ?: return ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.MISSING_URI)
        return ExternalThemeIntentResult.Accepted(dataUri)
    }

    internal fun hasThemePackageExtension(
        uriString: String?,
        displayName: String? = null,
    ): Boolean {
        if (endsWithThemeExtension(displayName)) return true
        if (uriString.isNullOrBlank()) return false
        val pathPart = uriString.substringBefore('#').substringBefore('?')
        if (endsWithThemeExtension(pathPart)) return true
        val decoded = runCatching { URLDecoder.decode(pathPart, StandardCharsets.UTF_8.name()) }.getOrNull()
        return endsWithThemeExtension(decoded)
    }

    private fun endsWithThemeExtension(value: String?): Boolean {
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return trimmed.lowercase(Locale.ROOT).endsWith(THEME_PACKAGE_DOT_EXTENSION)
    }

    fun validate(input: ExternalThemeIntentInput): ExternalThemeIntentResult {
        val preFiltered = preFilter(
            ExternalThemeIntentRawInput(
                action = input.action,
                dataUriString = input.dataUriString,
                dataScheme = input.dataScheme,
                dataAuthority = input.dataAuthority,
                declaredMimeType = input.declaredMimeType,
                appPackageName = input.appPackageName,
                hasExtraStream = input.hasExtraStream,
                clipDataCount = input.clipDataCount,
                clipDataUris = input.clipDataUris,
            ),
        )
        return when (preFiltered) {
            is ExternalThemeIntentPreFilterResult.Rejected ->
                ExternalThemeIntentResult.Rejected(preFiltered.reason)
            is ExternalThemeIntentPreFilterResult.NeedsProviderCheck ->
                completeWithProviderInfo(
                    raw = preFiltered.raw,
                    resolvedProviderMimeType = input.resolvedProviderMimeType,
                    resolvedProviderPackage = input.resolvedProviderPackage,
                )
        }
    }

    fun isOwnPrivateAuthority(
        rawAuthority: String?,
        resolvedProviderPackage: String?,
        appPackageName: String,
    ): Boolean {
        val authority = stripUserInfoFromAuthority(rawAuthority).lowercase(Locale.ROOT)
        if (authority.isEmpty()) return false
        val appPkg = appPackageName.trim().lowercase(Locale.ROOT)
        val resolvedPkg = resolvedProviderPackage?.trim()?.lowercase(Locale.ROOT)
        if (!resolvedPkg.isNullOrEmpty() && (resolvedPkg == appPkg || resolvedPkg == BASE_PACKAGE_PREFIX)) {
            return true
        }
        if (appPkg.isNotEmpty() && (authority == appPkg || authority.startsWith("$appPkg."))) {
            return true
        }
        return authority == BASE_PACKAGE_PREFIX || authority.startsWith("$BASE_PACKAGE_PREFIX.")
    }

    private fun stripUserInfoFromAuthority(rawAuthority: String?): String =
        rawAuthority?.trim()?.substringAfterLast('@').orEmpty()

    private fun normalizeMimeType(mimeType: String?): String? =
        mimeType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
}

interface ThemePackageUriGateway {
    suspend fun resolveExternalIntent(raw: ExternalThemeIntentRawInput): ExternalThemeIntentResult =
        ThemePackageExternalIntentParser.completeWithProviderInfo(
            raw = raw,
            resolvedProviderMimeType = null,
            resolvedProviderPackage = null,
        )

    suspend fun openImportInputStream(uriString: String): InputStream

    suspend fun writeExportToSaf(
        uriString: String,
        write: suspend (OutputStream) -> Result<Long>,
    ): Result<Long>

    suspend fun deleteCreatedSafDocument(uriString: String) = Unit
}
