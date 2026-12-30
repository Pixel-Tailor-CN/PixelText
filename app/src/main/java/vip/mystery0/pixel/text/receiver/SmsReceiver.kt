package vip.mystery0.pixel.text.receiver

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import vip.mystery0.pixel.text.data.repository.ConversationCacheRepository
import vip.mystery0.pixel.text.data.source.ContactDataSource
import vip.mystery0.pixel.text.domain.repository.VerificationCodeRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.notification.SmsNotificationHelper
import vip.mystery0.pixel.text.smartspacer.SmartspacerIntegration
import vip.mystery0.pixel.text.worker.SpamDetectionWorker

class SmsReceiver : BroadcastReceiver(), KoinComponent {
    private val conversationCacheRepository: ConversationCacheRepository by inject()
    private val verificationCodeRepository: VerificationCodeRepository by inject()
    private val senderProfileRepository: vip.mystery0.pixel.text.data.repository.SenderProfileRepository by inject()
    private val contactDataSource: ContactDataSource by inject()

    companion object {
        private const val TAG = "SmsReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_DELIVER_ACTION) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (messages.isEmpty()) return

            // 合并多段短信（长短信拆包）
            val sender = messages[0]?.displayOriginatingAddress ?: return
            val body = messages.joinToString("") { it?.displayMessageBody ?: "" }
            val timestamp = messages[0]?.timestampMillis ?: System.currentTimeMillis()

            // 从 intent 取本次短信归属的 SIM 卡 subId，用于双卡分流
            val subId = intent.getIntExtra(
                "subscription",
                SubscriptionManager.INVALID_SUBSCRIPTION_ID
            )

            // 写入系统短信数据库
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, sender)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.DATE_SENT, timestamp)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subId)
                }
            }

            var threadId = 0L
            var insertedUri: android.net.Uri? = null
            try {
                insertedUri =
                    context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
                // 从插入后的记录中读取 thread_id，用于通知分组和后续跳转
                if (insertedUri != null) {
                    context.contentResolver.query(
                        insertedUri,
                        arrayOf(Telephony.Sms.THREAD_ID),
                        null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            threadId =
                                cursor.getLong(cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "failed to insert SMS into database", e)
            }

            // 触发骚扰检测
            val messageId = insertedUri?.lastPathSegment?.toLongOrNull()
            val deferNotification = shouldDeferNotificationForSpamCheck(context)
            val canScheduleSpamCheck = messageId != null && threadId > 0

            val shouldShowNotification = !deferNotification || !canScheduleSpamCheck
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    supervisorScope {
                        if (threadId > 0) {
                            launch {
                                try {
                                    if (messageId != null) {
                                        conversationCacheRepository.syncIncomingSms(messageId)
                                    } else {
                                        conversationCacheRepository.syncLocalChanges()
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    Log.e(
                                        TAG,
                                        "conversation cache sync failed thread_id=$threadId",
                                        error,
                                    )
                                }
                            }

                            if (messageId != null) {
                                launch {
                                    try {
                                        verificationCodeRepository.indexMessage(
                                            messageId = messageId,
                                            threadId = threadId,
                                            address = sender,
                                            body = body,
                                            timestamp = timestamp,
                                        )
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        Log.e(
                                            TAG,
                                            "verification index failed message_id=$messageId error=${error::class.java.simpleName}",
                                            error,
                                        )
                                    }
                                }
                            }
                        }

                        launch {
                            try {
                                if (shouldShowNotification) {
                                    val profile = runCatching { senderProfileRepository.findByNumber(sender) }.getOrNull()
                                    SmsNotificationHelper.showSmsNotification(
                                        context = context, sender = sender, body = body, threadId = threadId,
                                        messageUri = insertedUri?.toString(),
                                        subscriptionId = subId,
                                        displaySender = contactDataSource.getDisplayName(sender) ?: profile?.displayName ?: sender,
                                        avatarPath = profile?.avatarPath,
                                    )
                                }
                            } catch (error: Exception) {
                                Log.e(TAG, "initial sms notification failed message_id=$messageId", error)
                            } finally {
                                // 只等待即时通知，不等待可能被历史重建占用的验证码索引锁。
                                if (canScheduleSpamCheck) {
                                    try {
                                        SpamDetectionWorker.schedule(
                                            context, messageId, threadId, timestamp,
                                            deferNotification, insertedUri.toString(),
                                        )
                                    } catch (error: Exception) {
                                        Log.e(TAG, "spam scheduling failed message_id=$messageId", error)
                                        if (deferNotification) runCatching {
                                            SmsNotificationHelper.showSmsNotification(
                                                context, sender, body, threadId, insertedUri.toString(),
                                                subscriptionId = subId,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }

            SmartspacerIntegration.notifyChanged(context)
        }
    }

    private fun shouldDeferNotificationForSpamCheck(context: Context): Boolean {
        val prefs = context.getSharedPreferences(AppSettingsKeys.PREFS_NAME, Context.MODE_PRIVATE)
        val muteSpamNotificationsEnabled = prefs.getBoolean(
            AppSettingsKeys.KEY_MUTE_SPAM_NOTIFICATIONS_ENABLED,
            AppSettingsKeys.DEFAULT_MUTE_SPAM_NOTIFICATIONS_ENABLED
        )
        return muteSpamNotificationsEnabled
    }
}
