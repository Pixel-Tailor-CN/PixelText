package vip.mystery0.pixel.text.data.diagnostics

import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import vip.mystery0.pixel.text.ui.activity.ErrorReportActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * 全局未捕获异常处理器：崩溃前同步落盘堆栈和诊断日志，并拉起独立崩溃报告页。
 */
object AppCrashHandler {
    private const val TAG = "AppCrashHandler"
    private val installed = AtomicBoolean(false)
    private val handling = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (!handling.compareAndSet(false, true)) {
                previous?.uncaughtException(thread, throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            try {
                val crashFile = DiagnosticLogStore.writeCrashSync(appContext, thread.name, throwable)
                val stackTrace = DiagnosticRedactor.redactText(DiagnosticLogStore.formatThrowable(throwable))
                val exceptionType = throwable.javaClass.name
                val exceptionSummary = DiagnosticRedactor.redactLine(throwable.message.orEmpty()).text.take(300)
                val intent = Intent(appContext, ErrorReportActivity::class.java).apply {
                    putExtra(ErrorReportActivity.EXTRA_CRASH_FILE, crashFile.absolutePath)
                    putExtra(ErrorReportActivity.EXTRA_STACK_TRACE, stackTrace.take(16_000))
                    putExtra(ErrorReportActivity.EXTRA_EXCEPTION_TYPE, exceptionType)
                    putExtra(ErrorReportActivity.EXTRA_EXCEPTION_SUMMARY, exceptionSummary)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    )
                }
                appContext.startActivity(intent)
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } catch (secondary: Throwable) {
                Log.e(TAG, "crash handler fallback error=${secondary.javaClass.simpleName}", secondary)
                previous?.uncaughtException(thread, throwable)
            }
        }
    }
}
