package vip.mystery0.pixel.text.data.theme

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason

/**
 * Android SAF / ContentResolver / FileProvider 网关：
 * - 预过滤先检查 action/scheme/ClipData，不阻塞主线程查询 Provider 或 `getType`；
 * - Provider 归属与 `getType` 校验放到后台 IO 执行；
 * - SAF 写入与关闭完整成功后才算成功，失败/取消仅清理本次新建文档；
 * - 分享只授予系统选择器临时只读权限（`ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`）。
 */
class AndroidThemePackageUriGateway(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ThemePackageUriGateway {
    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val logger = Logger.getLogger("ThemePackageUriGateway")

    fun extractExternalRawInput(intent: Intent?): ExternalThemeIntentPreFilterResult {
        if (intent == null) {
            return ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION)
        }
        return try {
            val data = intent.data
            val clipData = intent.clipData
            val clipCount = clipData?.itemCount ?: 0
            val clipUris = buildList {
                if (clipData != null && clipCount <= 4) {
                    for (index in 0 until clipCount) {
                        add(clipData.getItemAt(index)?.uri?.toString())
                    }
                }
            }
            ThemePackageExternalIntentParser.preFilter(
                ExternalThemeIntentRawInput(
                    action = intent.action,
                    dataUriString = data?.toString(),
                    dataScheme = data?.scheme,
                    dataAuthority = data?.authority,
                    declaredMimeType = intent.type,
                    appPackageName = appContext.packageName,
                    hasExtraStream = intent.hasExtra(Intent.EXTRA_STREAM),
                    clipDataCount = clipCount,
                    clipDataUris = clipUris,
                ),
            )
        } catch (error: Throwable) {
            logger.warning("external theme intent extract failed type=${error::class.java.simpleName}")
            ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION)
        }
    }

    override suspend fun resolveExternalIntent(
        raw: ExternalThemeIntentRawInput,
    ): ExternalThemeIntentResult = withContext(ioDispatcher) {
        currentCoroutineContext().ensureActive()
        val uri = raw.dataUriString?.toUri()
            ?: return@withContext ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.MISSING_URI)
        val authority = raw.dataAuthority?.substringAfterLast('@')?.takeIf { it.isNotBlank() }
        val resolvedPackage = authority?.let(::resolveProviderPackage)
        if (ThemePackageExternalIntentParser.isOwnPrivateAuthority(
                rawAuthority = raw.dataAuthority,
                resolvedProviderPackage = resolvedPackage,
                appPackageName = raw.appPackageName,
            )
        ) {
            return@withContext ExternalThemeIntentResult.Rejected(
                ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER,
            )
        }

        var providerMimeDenied = false
        val resolvedMime = if (raw.declaredMimeType.isNullOrBlank()) {
            try {
                contentResolver.getType(uri)
            } catch (_: SecurityException) {
                providerMimeDenied = true
                null
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        val effectiveDeclaredOrResolved = raw.declaredMimeType?.takeIf { it.isNotBlank() } ?: resolvedMime
        val needsDisplayNameCheck = !effectiveDeclaredOrResolved.equals(THEME_PACKAGE_MIME_TYPE, ignoreCase = true) &&
            !ThemePackageExternalIntentParser.hasThemePackageExtension(raw.dataUriString)
        val resolvedDisplayName = if (needsDisplayNameCheck && !providerMimeDenied) {
            queryDisplayName(uri) { providerMimeDenied = true }
        } else {
            null
        }
        currentCoroutineContext().ensureActive()
        ThemePackageExternalIntentParser.completeWithProviderInfo(
            raw = raw,
            resolvedProviderMimeType = resolvedMime,
            resolvedProviderPackage = resolvedPackage,
            providerMimeDenied = providerMimeDenied,
            resolvedDisplayName = resolvedDisplayName,
        )
    }

    @SuppressLint("Recycle")
    override suspend fun openImportInputStream(uriString: String): InputStream = withContext(ioDispatcher) {
        val uri = uriString.toUri()
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            throw ThemePackageException(
                ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
                "disallowed uri scheme",
                cause = ThemeUriOpenException(ThemeUriOpenFailureReason.DISALLOWED_SOURCE),
            )
        }
        val authority = uri.authority?.substringAfterLast('@')
        val resolvedPackage = authority?.takeIf { it.isNotBlank() }?.let(::resolveProviderPackage)
        if (ThemePackageExternalIntentParser.isOwnPrivateAuthority(
                rawAuthority = uri.authority,
                resolvedProviderPackage = resolvedPackage,
                appPackageName = appContext.packageName,
            )
        ) {
            throw ThemePackageException(
                ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
                "own private provider disallowed",
                cause = ThemeUriOpenException(ThemeUriOpenFailureReason.DISALLOWED_SOURCE),
            )
        }
        try {
            contentResolver.openInputStream(uri)
                ?: throw ThemePackageException(
                    ThemePackageFailureReason.IO_ERROR,
                    "null content input stream",
                    cause = ThemeUriOpenException(ThemeUriOpenFailureReason.IO_ERROR),
                )
        } catch (error: CancellationException) {
            throw error
        } catch (error: ThemePackageException) {
            throw error
        } catch (error: SecurityException) {
            logger.warning("theme import uri permission denied")
            throw ThemePackageException(
                ThemePackageFailureReason.IO_ERROR,
                "permission denied",
                cause = ThemeUriOpenException(ThemeUriOpenFailureReason.PERMISSION_DENIED, cause = error),
            )
        } catch (error: Throwable) {
            logger.warning("theme import uri open failed type=${error::class.java.simpleName}")
            throw ThemePackageException(
                ThemePackageFailureReason.IO_ERROR,
                "failed to open uri stream",
                cause = ThemeUriOpenException(ThemeUriOpenFailureReason.IO_ERROR, cause = error),
            )
        }
    }

    override suspend fun writeExportToSaf(
        uriString: String,
        write: suspend (OutputStream) -> Result<Long>,
    ): Result<Long> {
        val result = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = uriString,
            ioDispatcher = ioDispatcher,
            openOutput = { target ->
                contentResolver.openOutputStream(target.toUri(), "wt")
            },
            deleteDocument = { target ->
                deleteSafUri(target.toUri())
            },
            write = write,
        )
        return result.fold(
            onSuccess = { Result.success(it) },
            onFailure = { error ->
                val mapped = if (error is SecurityException) {
                    ThemePackageException(
                        ThemePackageFailureReason.IO_ERROR,
                        "saf permission denied",
                        cause = ThemeUriOpenException(ThemeUriOpenFailureReason.PERMISSION_DENIED, cause = error),
                    )
                } else {
                    error
                }
                logger.warning("theme saf export failed type=${error::class.java.simpleName}")
                Result.failure(mapped)
            },
        )
    }

    override suspend fun deleteCreatedSafDocument(uriString: String) {
        ThemeSafDocumentWriter.cleanupCreatedDocument(
            uriString = uriString,
            ioDispatcher = ioDispatcher,
            deleteDocument = { target -> deleteSafUri(target.toUri()) },
        )
    }

    fun buildShareChooserIntent(
        shareFile: File,
        displayLabel: String,
        displayName: String,
        chooserTitle: String,
    ): Result<Intent> = runCatching {
        val authority = "${BuildConfig.APPLICATION_ID}.theme.share"
        val shareUri = FileProvider.getUriForFile(appContext, authority, shareFile, displayName)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = THEME_PACKAGE_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = ClipData.newRawUri(displayLabel, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }.onFailure { error ->
        logger.warning("theme share uri build failed type=${error::class.java.simpleName}")
    }

    private fun deleteSafUri(uri: Uri): Boolean =
        try {
            DocumentsContract.deleteDocument(contentResolver, uri)
        } catch (error: Throwable) {
            logger.warning("saf failed document cleanup error type=${error::class.java.simpleName}")
            false
        }

    private fun queryDisplayName(
        uri: Uri,
        onPermissionDenied: () -> Unit,
    ): String? = try {
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    } catch (_: SecurityException) {
        onPermissionDenied()
        null
    } catch (_: Throwable) {
        null
    }

    @Suppress("DEPRECATION")
    private fun resolveProviderPackage(authority: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.packageManager.resolveContentProvider(
                authority,
                PackageManager.ComponentInfoFlags.of(0L),
            )?.packageName
        } else {
            appContext.packageManager.resolveContentProvider(authority, 0)?.packageName
        }
    }.getOrNull()
}
