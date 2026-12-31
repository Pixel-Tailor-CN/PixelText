package vip.mystery0.pixel.text.notification

import androidx.core.net.toUri
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import vip.mystery0.pixel.text.MainActivity
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.model.ParsedResult
import vip.mystery0.pixel.text.domain.parser.MessageParser
import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.domain.settings.MAX_VISIBLE_NOTIFICATION_ACTIONS
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionConfig
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionType
import vip.mystery0.pixel.text.domain.settings.SmsNotificationIcon
import vip.mystery0.pixel.text.domain.settings.defaultEnabled
import vip.mystery0.pixel.text.domain.settings.defaultLabelTemplate
import vip.mystery0.pixel.text.domain.settings.defaultOrder
import vip.mystery0.pixel.text.domain.settings.normalizeNotificationQuickActionConfigs
import vip.mystery0.pixel.text.domain.settings.preferenceEnabledKey
import vip.mystery0.pixel.text.domain.settings.preferenceLabelKey
import vip.mystery0.pixel.text.domain.settings.preferenceOrderKey
import vip.mystery0.pixel.text.domain.settings.renderLabel
import vip.mystery0.pixel.text.receiver.NotificationActionReceiver

object SmsNotificationHelper {

    const val CHANNEL_ID_SMS = "channel_new_sms"
    private const val TAG = "SmsNotificationHelper"


    /**
     * 在 Application.onCreate() 中调用，注册通知渠道。
     */
    fun createNotificationChannel(context: Context) {
        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        val channel = NotificationChannel(
            CHANNEL_ID_SMS,
            localized.getString(R.string.sys_channel_new_sms_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = localized.getString(R.string.sys_channel_new_sms_desc)
            enableVibration(true)
            enableLights(true)
        }
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    /**
     * 发送新短信通知。
     *
     * 普通短信显示“已阅”和“回复”，验证码短信会额外显示“复制验证码”操作。
     * 三个操作的顺序和文案都由设置决定。
     */
    @Synchronized fun showSmsNotification(
        context: Context,
        sender: String,
        body: String,
        threadId: Long = 0L,
        messageUri: String? = null,
        displaySender: String = sender,
        avatarPath: String? = null,
        notificationIdOverride: Int? = null,
        silent: Boolean = false,
        updateExistingOnly: Boolean = false,
        isSpam: Boolean = false,
        subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }
        createNotificationChannel(context)

        val notificationId = notificationIdOverride ?:
            if (threadId != 0L) threadId.toInt() else System.currentTimeMillis().toInt()
        // 后台检测只能更新仍存在的同一条通知，不能复活已划掉的通知或覆盖新消息。
        if (messageUri?.startsWith("content://sms/") == true) {
            val unread = context.contentResolver.query(
                messageUri.toUri(), arrayOf(Telephony.Sms.READ), null, null, null,
            )?.use { it.moveToFirst() && it.getInt(0) == 0 } == true
            if (!unread) return
        }
        if (updateExistingOnly) {
            val current = context.getSystemService(NotificationManager::class.java)
                .activeNotifications.firstOrNull { it.id == notificationId }
            if (current == null || current.notification.extras.getString("pixeltext_message_uri") != messageUri) return
        }
        val actionConfigs = readNotificationQuickActionConfigs(context)
        val actionConfigByType = actionConfigs.associateBy { it.type }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            putExtra(MainActivity.EXTRA_ADDRESS, sender)
            putExtra(MainActivity.EXTRA_IS_SPAM, isSpam)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_READ
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 1,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            0,
            actionConfigByType[NotificationQuickActionType.MARK_READ]?.labelTemplate
                ?: NotificationQuickActionType.MARK_READ.defaultLabelTemplate(),
            markReadPendingIntent
        ).build()

        val localized = vip.mystery0.pixel.text.util.AppLocaleManager.localizedContext(context)
        val replyLabel = localized.getString(R.string.notification_reply_hint)
        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.EXTRA_REPLY_TEXT)
            .setLabel(replyLabel)
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY_SMS
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_REPLY_ADDRESS, sender)
            putExtra(NotificationActionReceiver.EXTRA_REPLY_SUBSCRIPTION_ID, subscriptionId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 2,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val replyAction = NotificationCompat.Action.Builder(
            0,
            actionConfigByType[NotificationQuickActionType.REPLY]?.labelTemplate
                ?: NotificationQuickActionType.REPLY.defaultLabelTemplate(),
            replyPendingIntent
        ).addRemoteInput(remoteInput).build()

        val verificationCode = parseVerificationCode(context, sender, body)
        val copyCodeAction = verificationCode?.let { code ->
            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_VERIFICATION_CODE
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                putExtra(NotificationActionReceiver.EXTRA_MESSAGE_URI, messageUri)
                putExtra(NotificationActionReceiver.EXTRA_VERIFICATION_CODE, code)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 3,
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action.Builder(
                0,
                actionConfigByType[NotificationQuickActionType.COPY_CODE]
                    ?.renderLabel(code)
                    ?: code,
                copyPendingIntent
            ).build()
        }

        val deleteAction = messageUri
            ?.takeIf {
                actionConfigByType[NotificationQuickActionType.DELETE]?.enabled == true &&
                    NotificationActionReceiver.messageIdFromUri(it) != null &&
                    isDefaultSmsRoleHeld(context)
            }
            ?.let { uri ->
                val deleteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_DELETE_MESSAGE
                    putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                    putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                    putExtra(NotificationActionReceiver.EXTRA_MESSAGE_URI, uri)
                }
                val deletePendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId * 10 + 4,
                    deleteIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                NotificationCompat.Action.Builder(
                    0,
                    actionConfigByType[NotificationQuickActionType.DELETE]?.labelTemplate
                        ?: NotificationQuickActionType.DELETE.defaultLabelTemplate(),
                    deletePendingIntent
                )
                    .setAuthenticationRequired(true)
                    .build()
            }

        val actionMap = buildMap {
            put(NotificationQuickActionType.MARK_READ, markReadAction)
            put(NotificationQuickActionType.REPLY, replyAction)
            copyCodeAction?.let {
                put(NotificationQuickActionType.COPY_CODE, it)
            }
            deleteAction?.let {
                put(NotificationQuickActionType.DELETE, it)
            }
        }
        val orderedActions = orderNotificationActions(actionConfigs, actionMap)

        val senderPerson = Person.Builder()
            .setName(displaySender)
            .setIcon(
                avatarPath
                    ?.let(BitmapFactory::decodeFile)
                    ?.let(IconCompat::createWithBitmap)
            )
            .build()
        val messagingStyle = NotificationCompat.MessagingStyle(
            Person.Builder()
                .setName(localized.getString(R.string.app_name))
                .build()
        ).addMessage(body, System.currentTimeMillis(), senderPerson)

        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID_SMS)
            .setSmallIcon(resolveSmallIcon(context))
            .setContentTitle(displaySender)
            .setContentText(body)
            .setStyle(messagingStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAllowSystemGeneratedContextualActions(false)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(notificationIdOverride != null || updateExistingOnly)
            .setSilent(silent || updateExistingOnly)
            .addExtras(android.os.Bundle().apply {
                putLong("pixeltext_thread_id", threadId)
                putString("pixeltext_message_uri", messageUri)
            })
            .setGroup("sms_group_$threadId")

        verificationCode
            ?.takeIf { shouldHideVerificationCodeOnLockScreen(context) }
            ?.let { code ->
                notificationBuilder
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(
                        buildLockScreenSafeNotification(
                            context = context,
                            sender = displaySender,
                            body = body,
                            threadId = threadId,
                            verificationCode = code,
                            contentPendingIntent = contentPendingIntent,
                            actions = orderNotificationActions(
                                actionConfigs,
                                actionMap.filterKeys {
                                    it != NotificationQuickActionType.COPY_CODE &&
                                        it != NotificationQuickActionType.DELETE
                                }
                            )
                        )
                    )
            }

        val notification = notificationBuilder
            .apply {
                orderedActions.forEach(::addAction)
            }
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun parseVerificationCode(context: Context, sender: String, body: String): String? {
        val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        val isActionEnabled = prefs.getBoolean(
            AppSettingsKeys.KEY_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED,
            AppSettingsKeys.DEFAULT_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED
        )
        if (!isActionEnabled) return null

        return try {
            val result = getMessageParser().parse(sender, body)
            (result as? ParsedResult.VerificationCode)?.code
        } catch (e: Exception) {
            Log.e(TAG, "failed to parse verification code for notification", e)
            null
        }
    }

    private fun shouldHideVerificationCodeOnLockScreen(context: Context): Boolean {
        val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        val isActionEnabled = prefs.getBoolean(
            AppSettingsKeys.KEY_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED,
            AppSettingsKeys.DEFAULT_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED
        )
        val isHideEnabled = prefs.getBoolean(
            AppSettingsKeys.KEY_HIDE_VERIFICATION_CODE_ON_LOCK_SCREEN_ENABLED,
            AppSettingsKeys.DEFAULT_HIDE_VERIFICATION_CODE_ON_LOCK_SCREEN_ENABLED
        )
        return isActionEnabled && isHideEnabled
    }

    private fun buildLockScreenSafeNotification(
        context: Context,
        sender: String,
        body: String,
        threadId: Long,
        verificationCode: String,
        contentPendingIntent: PendingIntent,
        actions: List<NotificationCompat.Action>,
    ): Notification {
        val maskedBody = maskVerificationCode(body, verificationCode)
        return NotificationCompat.Builder(context, CHANNEL_ID_SMS)
            .setSmallIcon(resolveSmallIcon(context))
            .setContentTitle(sender)
            .setContentText(maskedBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(maskedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAllowSystemGeneratedContextualActions(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setGroup("sms_group_$threadId")
            .apply {
                actions.forEach(::addAction)
            }
            .build()
    }

    private fun maskVerificationCode(body: String, verificationCode: String): String {
        if (verificationCode.isBlank()) return body
        val mask = "*".repeat(verificationCode.length)
        return body.replace(verificationCode, mask)
    }

    private fun getMessageParser(): MessageParser {
        return org.koin.core.context.GlobalContext.get().get<MessageParser>()
    }

    private fun readNotificationQuickActionConfigs(context: Context): List<NotificationQuickActionConfig> {
        val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationQuickActionType.entries.map { type ->
            NotificationQuickActionConfig(
                type = type,
                labelTemplate = prefs.getString(
                    type.preferenceLabelKey(),
                    type.defaultLabelTemplate()
                ) ?: type.defaultLabelTemplate(),
                order = prefs.getInt(type.preferenceOrderKey(), type.defaultOrder()),
                enabled = prefs.getBoolean(type.preferenceEnabledKey(), type.defaultEnabled()),
            )
        }.normalizeNotificationQuickActionConfigs()
    }

    private fun isDefaultSmsRoleHeld(context: Context): Boolean {
        return context.getSystemService(RoleManager::class.java)
            ?.isRoleHeld(RoleManager.ROLE_SMS) == true
    }

    /** 读取当前短信通知小图标；无效或旧版本设置会回退到默认图标。 */
    fun resolveSmallIcon(context: Context): Int {
        val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        return SmsNotificationIcon.fromId(
            prefs.getString(
                AppSettingsKeys.KEY_SMS_NOTIFICATION_ICON_ID,
                AppSettingsKeys.DEFAULT_SMS_NOTIFICATION_ICON_ID
            )
        ).drawableRes
    }

    private fun orderNotificationActions(
        actionConfigs: List<NotificationQuickActionConfig>,
        actions: Map<NotificationQuickActionType, NotificationCompat.Action>,
    ): List<NotificationCompat.Action> {
        return actionConfigs
            .asSequence()
            .filter { it.enabled }
            .mapNotNull { config -> actions[config.type] }
            .take(MAX_VISIBLE_NOTIFICATION_ACTIONS)
            .toList()
    }

    fun cancelThreadNotification(context: Context, threadId: Long) {
        if (threadId <= 0L) return
        NotificationManagerCompat.from(context).cancel(threadId.toInt())
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.notification.extras.getLong("pixeltext_thread_id") == threadId }
            .forEach { NotificationManagerCompat.from(context).cancel(it.id) }
    }

    fun cancelThreadNotifications(context: Context, threadIds: Set<Long>) {
        if (threadIds.size <= 1) {
            threadIds.forEach { cancelThreadNotification(context, it) }
            return
        }
        // 清空分组只需读取一次系统通知快照，避免按会话反复跨进程查询。
        val manager = context.getSystemService(NotificationManager::class.java)
        val legacyIds = threadIds.filter { it > 0 }.mapTo(mutableSetOf()) { it.toInt() }
        manager.activeNotifications.forEach { active ->
            val id = active.notification.extras.getLong("pixeltext_thread_id")
            if (id in threadIds || (id == 0L && active.id in legacyIds)) manager.cancel(active.id)
        }
    }
}
