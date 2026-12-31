package vip.mystery0.pixel.text.worker

import android.content.Context
import vip.mystery0.pixel.text.data.repository.SenderProfileRepository
import vip.mystery0.pixel.text.data.repository.SenderProfileUpdateAvailability
import vip.mystery0.pixel.text.domain.hub.ResourceUpdateCheck
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import vip.mystery0.pixel.text.data.repository.HubResourceRepository
import vip.mystery0.pixel.text.domain.hub.ResourceUpdateAvailability
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.notification.ResourceUpdateNotificationHelper

class ResourceUpdateCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val settingsRepository: AppSettingsRepository by inject()
    private val hubResourceRepository: HubResourceRepository by inject()

    private val profiles: SenderProfileRepository by inject()

    override suspend fun doWork(): Result {
        if (!settingsRepository.isResourceAutoCheckEnabled()) {
            ResourceUpdateNotificationHelper.cancel(applicationContext)
            return Result.success()
        }

        val summary = ResourceUpdateCheck.check(
            folding = settingsRepository.isServiceMessagesFoldEnabled(),
            installed = { profiles.currentVersion() != null },
            resources = {
                (hubResourceRepository.checkResourceUpdateAvailability() as? ResourceUpdateAvailability.Available)?.detail
            },
            profiles = { (profiles.checkUpdate() as? SenderProfileUpdateAvailability.Available)?.info?.version },
            onFailure = { source, error ->
                Log.w(TAG, "resource check failed source=$source error=${error.javaClass.simpleName}")
            },
        )
        if (summary.retry) return Result.retry()
        settingsRepository.setResourceAutoCheckLastCheckedAt(System.currentTimeMillis())
        if (summary.hasUpdate && settingsRepository.isResourceAutoCheckEnabled()) {
            ResourceUpdateNotificationHelper.showUpdateAvailable(applicationContext, summary)
        } else {
            ResourceUpdateNotificationHelper.cancel(applicationContext)
        }
        return Result.success()
    }

    private companion object {
        private const val TAG = "ResourceUpdateCheckWorker"
    }
}
