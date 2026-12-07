package vip.mystery0.pixel.text.data.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import vip.mystery0.pixel.text.BuildConfig
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogHistoryItem
import vip.mystery0.pixel.text.domain.hub.DiagnosticLogSource
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 轻量级应用内诊断日志与崩溃记录存储。
 * 所有文件均保存在私有 noBackupFilesDir/diagnostics/ 下，不写入外部存储。
 */
object DiagnosticLogStore {
    private const val TAG = "DiagnosticLogStore"
    private const val MAX_LOG_FILE_BYTES = 1024 * 1024L
    private const val MAX_LOG_FILES = 3
    private const val MAX_CRASH_FILES = 5
    private const val MAX_HISTORY_ITEMS = 10
    private const val HISTORY_PREFS = "diagnostic_log_history"
    private const val KEY_HISTORY = "items"

    private val writeLock = Any()
    private val writerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pixeltext-diag-log").apply { isDaemon = true }
    }

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun rootDir(context: Context): File = File(context.noBackupFilesDir, "diagnostics").apply { mkdirs() }
    fun logsDir(context: Context): File = File(rootDir(context), "logs").apply { mkdirs() }
    fun crashesDir(context: Context): File = File(rootDir(context), "crashes").apply { mkdirs() }

    fun recordInfo(tag: String, message: String) {
        record("I", tag, message, null)
    }

    fun recordWarn(tag: String, message: String, throwable: Throwable? = null) {
        record("W", tag, message, throwable)
    }

    fun recordError(tag: String, message: String, throwable: Throwable? = null) {
        record("E", tag, message, throwable)
    }

    fun record(level: String, tag: String, message: String, throwable: Throwable? = null) {
        val ctx = appContext ?: return
        val entry = formatEntry(level, tag, message, throwable)
        runCatching {
            writerExecutor.execute {
                appendEntrySync(ctx, entry)
            }
        }
    }

    fun flushSync(timeoutMs: Long = 1_000L) {
        runCatching {
            val future = writerExecutor.submit {}
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        }
    }

    /** 崩溃瞬间同步写入独立崩溃文件并同步追加到诊断日志。 */
    fun writeCrashSync(context: Context, threadName: String, throwable: Throwable): File {
        flushSync()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val crashDir = crashesDir(context)
        val file = File(crashDir, "crash_$stamp.log")
        val stack = formatThrowable(throwable)
        val rawReport = buildString {
            appendLine("=== FATAL CRASH ===")
            appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())}")
            appendLine("Thread: $threadName")
            appendLine("App: ${BuildConfig.VERSION_NAME} (code=${BuildConfig.VERSION_CODE}, debug=${BuildConfig.DEBUG})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Display: ${Build.DISPLAY}")
            appendLine("Fingerprint: ${Build.FINGERPRINT}")
            appendLine()
            append(stack)
        }
        val redacted = DiagnosticRedactor.redactText(rawReport)
        synchronized(writeLock) {
            runCatching {
                file.writeText(redacted, Charsets.UTF_8)
                pruneOldFiles(crashDir, MAX_CRASH_FILES)
            }
            appendEntrySync(
                context,
                formatEntry("E", "CrashHandler", "fatal uncaught exception thread=$threadName", throwable),
            )
        }
        return file
    }

    fun latestCrashFile(context: Context): File? =
        crashesDir(context).listFiles()
            ?.filter { it.isFile && it.length() > 0 }
            ?.maxByOrNull { it.lastModified() }

    fun listLogFiles(context: Context): List<File> =
        logsDir(context).listFiles()
            ?.filter { it.isFile && it.length() > 0 }
            ?.sortedBy { it.lastModified() }
            .orEmpty()

    fun saveHistory(context: Context, item: DiagnosticLogHistoryItem) {
        val current = loadHistory(context).filterNot { it.feedbackCode == item.feedbackCode }
        val updated = (listOf(item) + current).take(MAX_HISTORY_ITEMS)
        val array = JSONArray()
        updated.forEach { record ->
            array.put(JSONObject().apply {
                put("feedbackCode", record.feedbackCode)
                put("source", record.source.apiValue)
                put("createdAtMillis", record.createdAtMillis)
                put("expiresAt", record.expiresAt)
                put("exceptionType", record.exceptionType)
                put("userNote", record.userNote)
            })
        }
        context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_HISTORY, array.toString())
        }
    }

    fun loadHistory(context: Context): List<DiagnosticLogHistoryItem> {
        val raw = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val code = obj.optString("feedbackCode").trim()
                    if (code.isEmpty()) continue
                    add(
                        DiagnosticLogHistoryItem(
                            feedbackCode = code,
                            source = DiagnosticLogSource.fromApiValue(obj.optString("source")),
                            createdAtMillis = obj.optLong("createdAtMillis"),
                            expiresAt = obj.optString("expiresAt"),
                            exceptionType = obj.optString("exceptionType"),
                            userNote = obj.optString("userNote"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun appendEntrySync(context: Context, entry: String) {
        synchronized(writeLock) {
            try {
                val dir = logsDir(context)
                val active = File(dir, "diagnostics.log")
                if (active.exists() && active.length() > MAX_LOG_FILE_BYTES) {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    active.renameTo(File(dir, "diagnostics_$stamp.log"))
                    pruneOldFiles(dir, MAX_LOG_FILES)
                }
                active.appendText(entry, Charsets.UTF_8)
            } catch (e: Throwable) {
                Log.w(TAG, "write diagnostic log failed error=${e.javaClass.simpleName}")
            }
        }
    }

    private fun pruneOldFiles(dir: File, keepCount: Int) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > keepCount) {
            files.drop(keepCount).forEach { runCatching { it.delete() } }
        }
    }

    private fun formatEntry(level: String, tag: String, message: String, throwable: Throwable?): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val thread = Thread.currentThread().name
        val safeMessage = DiagnosticRedactor.redactLine(message).text
        return buildString {
            append("$time $level/$tag [$thread]: $safeMessage\n")
            if (throwable != null) {
                append(DiagnosticRedactor.redactText(formatThrowable(throwable)))
                if (!endsWith('\n')) append('\n')
            }
        }
    }

    fun formatThrowable(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
