package vip.mystery0.pixel.text.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import vip.mystery0.pixel.text.data.diagnostics.DiagnosticLogStore
import vip.mystery0.pixel.text.data.repository.initialization.DataInitializationCoordinator
import vip.mystery0.pixel.text.data.repository.initialization.DataInitializationRepository
import vip.mystery0.pixel.text.data.repository.initialization.InitializationSpamPendingException
import vip.mystery0.pixel.text.data.repository.mms.MmsTextIndexer
import vip.mystery0.pixel.text.data.source.requireSmsAccess
import vip.mystery0.pixel.text.domain.model.InitializationStatus
import vip.mystery0.pixel.text.domain.model.InitializationStepResult

class DataInitializationWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters), KoinComponent {
    private val repository: DataInitializationRepository by inject()
    private val coordinator: DataInitializationCoordinator by inject()
    private val indexer: MmsTextIndexer by inject()
    private val scheduler: DataInitializationScheduler by inject()
    private val database: vip.mystery0.pixel.text.data.db.mirror.MessageMirrorDatabase by inject()

    override suspend fun doWork(): Result {
        val initial = repository.read()
        if (initial.isCurrent || initial.isNewerVersion) return Result.success()
        return try {
            applicationContext.requireSmsAccess()
            when (val result = coordinator.runSlice()) {
                InitializationStepResult.Complete -> {
                    indexer.start()
                    getKoin().get<MessageMirrorScheduler>()
                        .schedule(reason = "initialization_complete")
                    Result.success()
                }

                InitializationStepResult.More -> {
                    val latest = repository.read()
                    val yielded = listOf("SMS", "MMS").any {
                        database.syncDao().state(it)?.error == "budget_yield"
                    }
                    val advanced = latest.nextPhase != initial.nextPhase ||
                        latest.afterLocalId != initial.afterLocalId
                    if (yielded || advanced) {
                        scheduler.enqueueContinuation()
                        Log.i("DataInitialization", "initialization continuation phase=${latest.nextPhase} checkpoint=${latest.afterLocalId}")
                        Result.success()
                    } else Result.retry()
                }
                is InitializationStepResult.Blocked -> {
                    failure(result.category, InitializationStatus.FAILED)
                    Result.failure()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (pending: InitializationSpamPendingException) {
            val state = repository.read()
            if (runAttemptCount + 1 >= MAX_PENDING_ATTEMPTS) {
                // 长时间未就绪时转为可见的可重试状态，不让对话框无限显示“正在准备”。
                failure(pending.category, InitializationStatus.FAILED)
                return Result.failure()
            }
            if (!state.isCurrent && !state.isNewerVersion) {
                repository.save(state.epoch, state.copy(status = InitializationStatus.RUNNING, errorCategory = null))
            }
            Log.i("DataInitialization", "initialization waiting phase=${state.nextPhase} reason=${pending.category} attempt=$runAttemptCount")
            Result.retry()
        } catch (_: SecurityException) {
            failure("permission_required", InitializationStatus.WAITING_PERMISSION)
            Result.failure()
        } catch (error: Exception) {
            val category = if (error is java.io.IOException) "io_error" else error.javaClass.simpleName
            failure(category, InitializationStatus.FAILED, error)
            Result.retry()
        } finally {
            repository.pauseProgress()
        }
    }

    private suspend fun failure(category: String, status: InitializationStatus, error: Throwable? = null) {
        val state = repository.read()
        if (!state.isCurrent && !state.isNewerVersion) {
            repository.save(state.epoch, state.copy(status = status, errorCategory = category))
        }
        val summary = "initialization incomplete phase=${state.nextPhase} category=$category attempt=$runAttemptCount"
        if (error != null) {
            Log.w("DataInitialization", summary, error)
            DiagnosticLogStore.recordError("DataInitialization", summary, error)
        } else {
            Log.w("DataInitialization", summary)
            DiagnosticLogStore.recordWarn("DataInitialization", summary)
        }
    }

    private companion object {
        /** 指数退避（30s 起）累计约 7.5 分钟后交由用户重试。 */
        const val MAX_PENDING_ATTEMPTS = 5
    }
}
