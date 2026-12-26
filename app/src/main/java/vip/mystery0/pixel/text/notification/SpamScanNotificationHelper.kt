package vip.mystery0.pixel.text.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vip.mystery0.pixel.text.R

object SpamScanNotificationHelper {
    private const val TAG = "SpamScanNotificationHel"
    const val CHANNEL_ID_SPAM_SCAN = "channel_spam_scan"

    private const val NOTIFICATION_ID_SCAN_PROGRESS = 20010

    fun createNotificationChannel(context: Context) {
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        val channel = NotificationChannel(
            CHANNEL_ID_SPAM_SCAN,
            localized.getString(R.string.sys_channel_spam_scan_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = localized.getString(R.string.sys_channel_spam_scan_desc)
            setShowBadge(false)
        }
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    fun showProgress(context: Context, processed: Int, total: Int) {
        if (!canPostNotifications(context)) return
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        createNotificationChannel(context)

        val percent = percent(processed, total)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SPAM_SCAN)
            .setSmallIcon(R.drawable.ic_notification_sms)
            .setContentTitle(localized.getString(R.string.sys_spam_scan_progress_title))
            .setContentText(localized.getString(R.string.sys_spam_scan_progress_text, processed, total, percent))
            .setProgress(total.coerceAtLeast(1), processed.coerceAtMost(total), total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        postNotification(context, notification)
    }

    fun showCompleted(context: Context, processed: Int, spamCount: Int) {
        if (!canPostNotifications(context)) return
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        createNotificationChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SPAM_SCAN)
            .setSmallIcon(R.drawable.ic_notification_sms)
            .setContentTitle(localized.getString(R.string.sys_spam_scan_completed_title))
            .setContentText(localized.getString(R.string.sys_spam_scan_completed_text, processed, spamCount))
            .setProgress(0, 0, false)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        postNotification(context, notification)
    }

    fun showFailed(context: Context) {
        if (!canPostNotifications(context)) return
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        createNotificationChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_SPAM_SCAN)
            .setSmallIcon(R.drawable.ic_notification_sms)
            .setContentTitle(localized.getString(R.string.sys_spam_scan_failed_title))
            .setContentText(localized.getString(R.string.sys_spam_scan_failed_text))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        postNotification(context, notification)
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(context: Context, notification: Notification) {
        if (!canPostNotifications(context)) {
            Log.w(TAG, "user not grant permission")
            return
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SCAN_PROGRESS, notification)
    }

    private fun canPostNotifications(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun percent(processed: Int, total: Int): Int {
        if (total <= 0) return 100
        return ((processed.toFloat() / total.toFloat()) * 100).toInt().coerceIn(0, 100)
    }
}
