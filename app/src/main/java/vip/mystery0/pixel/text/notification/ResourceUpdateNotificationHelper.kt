package vip.mystery0.pixel.text.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vip.mystery0.pixel.text.MainActivity
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.hub.CombinedResourceUpdateSummary

object ResourceUpdateNotificationHelper {
    const val CHANNEL_ID_RESOURCE_UPDATES = "channel_resource_updates"
    private const val NOTIFICATION_ID_RESOURCE_UPDATE = 20020

    fun createNotificationChannel(context: Context) {
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        val channel = NotificationChannel(
            CHANNEL_ID_RESOURCE_UPDATES,
            localized.getString(R.string.sys_channel_resource_updates_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = localized.getString(R.string.sys_channel_resource_updates_desc)
            setShowBadge(false)
        }
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun showUpdateAvailable(context: Context, summary: CombinedResourceUpdateSummary) {
        if (!summary.hasUpdate) return
        if (!canPostNotifications(context)) return
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        createNotificationChannel(context)
        cancel(context)

        val detail = summary.resources
        val version = summary.profileVersion
        val title = when {
            version == null -> R.string.sys_resource_update_available_title
            detail == null -> R.string.service_profile_update_title
            else -> R.string.service_combined_update_title
        }
        val versions = listOfNotNull(
            detail?.let { localized.getString(R.string.sys_resource_update_available_subtext, it.modelVersion, it.ruleVersion) },
            version?.let { localized.getString(R.string.service_profile_version, it) },
        ).joinToString(" · ")
        val contentText = if (version == null) localized.getString(R.string.sys_resource_update_available_text)
            else versions
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_RESOURCE_UPDATE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                putExtra(MainActivity.EXTRA_TRIGGER_RESOURCE_UPDATE_CHECK, detail != null)
                putExtra(MainActivity.EXTRA_TRIGGER_SENDER_PROFILE_UPDATE_CHECK, version != null)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_RESOURCE_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_sms)
            .setContentTitle(localized.getString(title))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setSubText(versions.takeIf { version == null })
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context)
            .notify(NOTIFICATION_ID_RESOURCE_UPDATE, notification)
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_RESOURCE_UPDATE)
    }

    private fun canPostNotifications(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
