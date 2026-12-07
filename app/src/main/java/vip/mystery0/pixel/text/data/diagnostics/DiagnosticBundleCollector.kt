package vip.mystery0.pixel.text.data.diagnostics

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.PermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.data.db.mirror.MessageMirrorDatabase
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 编排 PixelText 诊断信息采集、自动脱敏与 ZIP 打包；单项失败不阻断整体打包。
 * 严格只采集设备/系统信息、初始化与同步元数据及应用日志，绝不读取任何短信内容、号码或附件。
 */
class DiagnosticBundleCollector(private val context: Context) {
    data class BundleItemRecord(
        val fileName: String,
        val status: String,
        val bytes: Int = 0,
        val replacements: Int = 0,
        val detail: String? = null,
    )

    data class CollectResult(
        val zipFile: File,
        val items: List<BundleItemRecord>,
        val totalRedactions: Int,
    )

    suspend fun collect(
        crashFilePath: String? = null,
        extraStackTrace: String? = null,
    ): CollectResult = withContext(Dispatchers.IO) {
        val startedAt = SystemClock.elapsedRealtime()
        DiagnosticLogStore.flushSync()

        val privateWorkRoot = File(context.cacheDir, "diagnostics_work")
        val exportRoot = File(context.cacheDir, "diagnostics_exports").apply { mkdirs() }
        cleanupStaleFiles(exportRoot, privateWorkRoot)

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        val workDir = File(privateWorkRoot, "${stamp}_$uniqueSuffix").apply { mkdirs() }
        val zipFile = File(exportRoot, "pixeltext_diag_${stamp}_${uniqueSuffix.take(4)}.zip")

        val entries = mutableListOf<CollectedEntry>()
        try {
            entries += collectAppState(workDir)
            entries += collectDiagnosticLogs(workDir)
            entries += collectCrashLog(workDir, crashFilePath, extraStackTrace)
            entries += collectLocalLogcat(workDir)

            val records = mutableListOf<BundleItemRecord>()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zip ->
                for (entry in entries) {
                    val source = entry.file
                    if (source == null || !source.isFile || source.length() == 0L) {
                        records += BundleItemRecord(entry.fileName, entry.status, detail = entry.detail)
                        continue
                    }
                    zip.putNextEntry(ZipEntry(entry.fileName))
                    val writer = OutputStreamWriter(zip, Charsets.UTF_8)
                    val stats = source.inputStream().use { input ->
                        DiagnosticRedactor.redactStream(
                            input = InputStreamReader(input, Charsets.UTF_8),
                            output = writer,
                            maxOutputBytes = entry.maxOutputBytes,
                        )
                    }
                    writer.flush()
                    zip.closeEntry()
                    val status = if (entry.status == "OK" && stats.truncated) "OK_TRUNCATED" else entry.status
                    records += BundleItemRecord(
                        fileName = entry.fileName,
                        status = status,
                        bytes = stats.bytesWritten,
                        replacements = stats.replacements,
                        detail = entry.detail,
                    )
                }

                val durationMs = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                val summary = buildSummary(durationMs, records)
                zip.putNextEntry(ZipEntry("summary.txt"))
                zip.write(summary.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            CollectResult(
                zipFile = zipFile,
                items = records,
                totalRedactions = records.sumOf { it.replacements },
            )
        } catch (error: Throwable) {
            runCatching { zipFile.delete() }
            throw error
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private fun collectAppState(workDir: File): CollectedEntry {
        val file = File(workDir, "app_state.txt")
        return try {
            val roles = context.getSystemService(RoleManager::class.java)
            val isDefaultSms = runCatching { roles?.isRoleHeld(RoleManager.ROLE_SMS) == true }.getOrDefault(false)
            val hasReadSms = PermissionChecker.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PermissionChecker.PERMISSION_GRANTED
            val hasReadContacts = PermissionChecker.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PermissionChecker.PERMISSION_GRANTED
            val hasPhoneState = PermissionChecker.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
                PermissionChecker.PERMISSION_GRANTED
            val hasPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionChecker.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PermissionChecker.PERMISSION_GRANTED
            } else true

            val settingsPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            val content = buildString {
                appendLine("=== App Info ===")
                appendLine("App Version: ${BuildConfig.VERSION_NAME} (code=${BuildConfig.VERSION_CODE})")
                appendLine("Application ID: ${BuildConfig.APPLICATION_ID} (debug=${BuildConfig.DEBUG})")
                appendLine("Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
                appendLine()
                appendLine("=== Device & ROM Info ===")
                appendLine("Manufacturer: ${Build.MANUFACTURER}")
                appendLine("Brand: ${Build.BRAND}")
                appendLine("Model: ${Build.MODEL}")
                appendLine("Device: ${Build.DEVICE}")
                appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("Build Display: ${Build.DISPLAY}")
                appendLine("Build Fingerprint: ${Build.FINGERPRINT}")
                appendLine("Security Patch: ${Build.VERSION.SECURITY_PATCH}")
                appendLine("Locale: ${Locale.getDefault()}")
                appendLine()
                appendLine("=== Permissions & Role ===")
                appendLine("Default SMS Role: $isDefaultSms")
                appendLine("READ_SMS: $hasReadSms")
                appendLine("READ_CONTACTS: $hasReadContacts")
                appendLine("READ_PHONE_STATE: $hasPhoneState")
                appendLine("POST_NOTIFICATIONS: $hasPostNotifications")
                appendLine()
                appendLine("=== Key Settings ===")
                appendLine("spamDetectionEnabled: ${settingsPrefs.getBoolean("spam_detection_enabled", true)}")
                appendLine("personalLearningEnabled: ${settingsPrefs.getBoolean("personal_learning_enabled", false)}")
                appendLine("spamIsolationEnabled: ${settingsPrefs.getBoolean("spam_isolation_enabled", true)}")
                appendLine("ruleResourceVersion: ${settingsPrefs.getString("rule_resource_version", "builtin")}")
                appendLine("modelResourceVersion: ${settingsPrefs.getString("model_resource_version", "builtin")}")
                appendLine()
                appendLine("=== Local Initialization & Sync Metadata (No SMS Content) ===")
                append(readMirrorMetadataSnapshot())
            }
            file.writeText(content, Charsets.UTF_8)
            CollectedEntry("app_state.txt", file, "OK", 256 * 1024)
        } catch (error: Throwable) {
            Log.w(TAG, "collect app state failed error=${error.javaClass.simpleName}")
            CollectedEntry("app_state.txt", null, "FAILED", 256 * 1024, error.javaClass.simpleName)
        }
    }

    /** 只读查询初始化与同步状态元数据表，不触碰任何短信正文、号码或附件。 */
    private fun readMirrorMetadataSnapshot(): String {
        val dbFile = context.getDatabasePath(MessageMirrorDatabase.DATABASE_NAME)
        if (!dbFile.isFile) return "mirror_db: missing\n"
        return runCatching {
            SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                buildString {
                    appendLine("mirror_db_bytes: ${dbFile.length()}")
                    runCatching {
                        db.rawQuery(
                            "SELECT completedVersion, targetVersion, nextPhase, status, epoch, mirrorRound, afterLocalId, upperLocalId, errorCategory, skipReason, updatedAt FROM data_initialization WHERE id=1",
                            null,
                        ).use { c ->
                            if (c.moveToFirst()) {
                                appendLine(
                                    "data_initialization: completed=${c.getInt(0)} target=${c.getInt(1)} " +
                                        "phase=${c.getString(2)} status=${c.getString(3)} epoch=${c.getLong(4)} " +
                                        "round=${if (c.isNull(5)) "null" else c.getLong(5)} " +
                                        "after=${c.getLong(6)} upper=${if (c.isNull(7)) "null" else c.getLong(7)} " +
                                        "errorCategory=${c.getString(8)} skipReason=${c.getString(9)} updatedAt=${c.getLong(10)}",
                                )
                            } else {
                                appendLine("data_initialization: empty")
                            }
                        }
                    }.onFailure { appendLine("data_initialization: query_error=${it.javaClass.simpleName}") }

                    runCatching {
                        db.rawQuery(
                            "SELECT collection, generation, complete, running, error, processedCount, completedSources FROM mirror_sync_state ORDER BY collection",
                            null,
                        ).use { c ->
                            while (c.moveToNext()) {
                                appendLine(
                                    "sync[${c.getString(0)}]: gen=${c.getLong(1)} complete=${c.getInt(2)} " +
                                        "running=${c.getInt(3)} error=${c.getString(4)} count=${c.getLong(5)} sources=${c.getString(6)}",
                                )
                            }
                        }
                    }.onFailure { appendLine("mirror_sync_state: query_error=${it.javaClass.simpleName}") }

                    runCatching {
                        db.rawQuery("SELECT transport, COUNT(*) FROM mirror_message GROUP BY transport", null).use { c ->
                            while (c.moveToNext()) {
                                appendLine("mirror_message_count[${c.getString(0)}]: ${c.getLong(1)}")
                            }
                        }
                    }.onFailure { appendLine("mirror_message_count: query_error=${it.javaClass.simpleName}") }
                }
            }
        }.getOrElse { "mirror_db: open_error=${it.javaClass.simpleName}\n" }
    }

    private fun collectDiagnosticLogs(workDir: File): CollectedEntry {
        val outFile = File(workDir, "app_diagnostics.log")
        val files = DiagnosticLogStore.listLogFiles(context)
        if (files.isEmpty()) {
            return CollectedEntry("app_diagnostics.log", null, "EMPTY", 1024 * 1024, "No recorded diagnostic logs")
        }
        return try {
            FileOutputStream(outFile).use { out ->
                files.forEach { src ->
                    out.write("=== ${src.name} ===\n".toByteArray(Charsets.UTF_8))
                    src.inputStream().use { it.copyTo(out) }
                    out.write('\n'.code)
                }
            }
            CollectedEntry("app_diagnostics.log", outFile.takeIf { it.length() > 0 }, "OK", 1024 * 1024)
        } catch (error: Throwable) {
            CollectedEntry("app_diagnostics.log", null, "FAILED", 1024 * 1024, error.javaClass.simpleName)
        }
    }

    private fun collectCrashLog(workDir: File, crashFilePath: String?, extraStackTrace: String?): CollectedEntry {
        val outFile = File(workDir, "crash_latest.log")
        val sourceFile = crashFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
            ?: DiagnosticLogStore.latestCrashFile(context)
        return try {
            when {
                sourceFile != null -> {
                    sourceFile.copyTo(outFile, overwrite = true)
                    CollectedEntry("crash_latest.log", outFile, "OK", 512 * 1024)
                }
                !extraStackTrace.isNullOrBlank() -> {
                    outFile.writeText(extraStackTrace, Charsets.UTF_8)
                    CollectedEntry("crash_latest.log", outFile, "OK", 512 * 1024)
                }
                else -> CollectedEntry("crash_latest.log", null, "NONE", 512 * 1024, "No crash report")
            }
        } catch (error: Throwable) {
            CollectedEntry("crash_latest.log", null, "FAILED", 512 * 1024, error.javaClass.simpleName)
        }
    }

    private fun collectLocalLogcat(workDir: File): CollectedEntry {
        val file = File(workDir, "app_logcat.txt")
        val maxBytes = 2 * 1024 * 1024
        var process: Process? = null
        val timedOut = AtomicBoolean(false)
        var watchdogTask: java.util.concurrent.ScheduledFuture<*>? = null
        return try {
            val started = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", "3000")
                .redirectErrorStream(true)
                .start()
            process = started
            watchdogTask = watchdog.schedule({
                timedOut.set(true)
                runCatching { started.destroyForcibly() }
            }, 5_000L, TimeUnit.MILLISECONDS)

            var truncated = false
            val buffer = ByteArray(16 * 1024)
            var remaining = maxBytes
            FileOutputStream(file).use { out ->
                started.inputStream.use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        if (read > remaining) {
                            if (remaining > 0) out.write(buffer, 0, remaining)
                            truncated = true
                            started.destroyForcibly()
                            break
                        }
                        out.write(buffer, 0, read)
                        remaining -= read
                    }
                }
            }
            if (!timedOut.get() && !truncated && !started.waitFor(500, TimeUnit.MILLISECONDS)) {
                started.destroyForcibly()
                timedOut.set(true)
            }
            val status = when {
                timedOut.get() -> "TIMEOUT"
                truncated -> "OK_TRUNCATED"
                else -> "OK"
            }
            CollectedEntry("app_logcat.txt", file.takeIf { it.length() > 0 }, status, maxBytes)
        } catch (error: Throwable) {
            if (timedOut.get()) {
                CollectedEntry("app_logcat.txt", file.takeIf { it.length() > 0 }, "TIMEOUT", maxBytes, "logcat timeout")
            } else {
                CollectedEntry("app_logcat.txt", null, "FAILED", maxBytes, error.javaClass.simpleName)
            }
        } finally {
            watchdogTask?.cancel(false)
            runCatching { process?.destroyForcibly() }
        }
    }

    private fun buildSummary(durationMs: Long, records: List<BundleItemRecord>): String = buildString {
        appendLine("PixelText Diagnostic Bundle Summary")
        appendLine("====================================")
        appendLine("Generated At: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
        appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Duration: ${durationMs} ms")
        appendLine("Total Redactions: ${records.sumOf { it.replacements }}")
        appendLine()
        appendLine("Items:")
        records.forEach { item ->
            val extra = item.detail?.let { " detail=$it" }.orEmpty()
            appendLine("- ${item.fileName}: status=${item.status} bytes=${item.bytes} redactions=${item.replacements}$extra")
        }
    }

    private fun cleanupStaleFiles(exportRoot: File, privateWorkRoot: File) {
        val cutoff = System.currentTimeMillis() - STALE_MS
        runCatching {
            exportRoot.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".zip") && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
        runCatching {
            privateWorkRoot.listFiles()
                ?.filter { it.lastModified() < cutoff }
                ?.forEach { it.deleteRecursively() }
        }
    }

    private data class CollectedEntry(
        val fileName: String,
        val file: File?,
        val status: String,
        val maxOutputBytes: Int,
        val detail: String? = null,
    )

    companion object {
        private const val TAG = "DiagnosticCollector"
        private const val STALE_MS = 24 * 60 * 60 * 1000L
        private val watchdog = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "pixeltext-diag-watchdog").apply { isDaemon = true }
        }
    }
}
