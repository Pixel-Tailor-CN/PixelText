package vip.mystery0.pixel.text.domain.settings

import kotlinx.coroutines.flow.StateFlow

data class AppSettings(
    val personalLearningEnabled: Boolean = false,
    val autoDownloadMms: Boolean = false,
    val spamDetectionEnabled: Boolean = AppSettingsKeys.DEFAULT_SPAM_DETECTION_ENABLED,
    val muteSpamNotificationsEnabled: Boolean =
        AppSettingsKeys.DEFAULT_MUTE_SPAM_NOTIFICATIONS_ENABLED,
    val spamAutoAction: SpamAutoAction = AppSettingsKeys.DEFAULT_SPAM_AUTO_ACTION,
    val serviceMessagesFoldEnabled: Boolean = false,
    val serviceMessagesCollapsedToMenu: Boolean = false,
    val spamIsolationEnabled: Boolean = AppSettingsKeys.DEFAULT_SPAM_ISOLATION_ENABLED,
    val showSpamContentByDefault: Boolean =
        AppSettingsKeys.DEFAULT_SHOW_SPAM_CONTENT_BY_DEFAULT,
    val smartCardEnabled: Boolean = AppSettingsKeys.DEFAULT_SMART_CARD_ENABLED,
    val verificationCodeNotificationActionEnabled: Boolean =
        AppSettingsKeys.DEFAULT_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED,
    val hideVerificationCodeOnLockScreenEnabled: Boolean =
        AppSettingsKeys.DEFAULT_HIDE_VERIFICATION_CODE_ON_LOCK_SCREEN_ENABLED,
    val showVerificationCodeContentByDefault: Boolean =
        AppSettingsKeys.DEFAULT_SHOW_VERIFICATION_CODE_CONTENT_BY_DEFAULT,
    val verificationCodeAutoDeleteEnabled: Boolean =
        AppSettingsKeys.DEFAULT_VERIFICATION_CODE_AUTO_DELETE_ENABLED,
    val verificationCodeRetentionDays: Int =
        AppSettingsKeys.DEFAULT_VERIFICATION_CODE_RETENTION_DAYS,
    val replyFollowReceivedSimEnabled: Boolean =
        AppSettingsKeys.DEFAULT_REPLY_FOLLOW_RECEIVED_SIM,
    val notificationReplyFollowReceivedSimEnabled: Boolean =
        AppSettingsKeys.DEFAULT_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM,
    val unreadBadgeEnabled: Boolean = AppSettingsKeys.DEFAULT_UNREAD_BADGE_ENABLED,
    val autoHideBottomBarEnabled: Boolean = AppSettingsKeys.DEFAULT_AUTO_HIDE_BOTTOM_BAR_ENABLED,
    val navigationTransitionStyle: NavigationTransitionStyle =
        AppSettingsKeys.DEFAULT_NAVIGATION_TRANSITION_STYLE,
    val messageTimeDisplayFormat: MessageTimeDisplayFormat =
        AppSettingsKeys.DEFAULT_MESSAGE_TIME_DISPLAY_FORMAT,
    val rightSwipeAction: ConversationSwipeAction =
        AppSettingsKeys.DEFAULT_RIGHT_SWIPE_ACTION,
    val leftSwipeAction: ConversationSwipeAction =
        AppSettingsKeys.DEFAULT_LEFT_SWIPE_ACTION,
    val notificationQuickActionConfigs: List<NotificationQuickActionConfig> =
        defaultNotificationQuickActionConfigs(),
    val smsNotificationIconId: String = AppSettingsKeys.DEFAULT_SMS_NOTIFICATION_ICON_ID,
    val ruleResourceVersion: String = AppSettingsKeys.DEFAULT_RESOURCE_VERSION,
    val spamModelResourceVersion: String = AppSettingsKeys.DEFAULT_RESOURCE_VERSION,
    val vocabResourceVersion: String = AppSettingsKeys.DEFAULT_RESOURCE_VERSION,
    val resourceUpdatedAt: Long = AppSettingsKeys.DEFAULT_RESOURCE_UPDATED_AT,
    val resourceAutoCheckEnabled: Boolean =
        AppSettingsKeys.DEFAULT_RESOURCE_AUTO_CHECK_ENABLED,
    val resourceAutoCheckIntervalHours: Long =
        AppSettingsKeys.DEFAULT_RESOURCE_AUTO_CHECK_INTERVAL_HOURS,
    val resourceAutoCheckLastCheckedAt: Long =
        AppSettingsKeys.DEFAULT_RESOURCE_AUTO_CHECK_LAST_CHECKED_AT,
    val sampleSubmissionShortcutHintShown: Boolean =
        AppSettingsKeys.DEFAULT_SAMPLE_SUBMISSION_SHORTCUT_HINT_SHOWN,
)

enum class SpamAutoAction(val storageValue: String) {
    NONE("none"),
    MARK_READ("mark_read"),
    DELETE("delete");

    companion object {
        fun fromStorageValue(value: String?): SpamAutoAction {
            return entries.firstOrNull { it.storageValue == value } ?: NONE
        }
    }
}

enum class MessageTimeDisplayFormat(val storageValue: String) {
    HUMANIZED("humanized"),
    DETAILED("detailed");

    companion object {
        fun fromStorageValue(value: String?): MessageTimeDisplayFormat {
            return entries.firstOrNull { it.storageValue == value } ?: HUMANIZED
        }
    }
}

enum class ConversationSwipeAction(val storageValue: String) {
    ARCHIVE("archive"),
    DELETE("delete"),
    TOGGLE_READ("toggle_read"),
    NONE("none");

    companion object {
        fun fromStorageValue(value: String?): ConversationSwipeAction {
            return entries.firstOrNull { it.storageValue == value } ?: NONE
        }
    }
}

interface AppSettingsRepository {
    val settings: StateFlow<AppSettings>

    fun setPersonalLearningEnabled(enabled: Boolean)

    fun setAutoDownloadMms(enabled: Boolean)

    fun setSpamDetectionEnabled(enabled: Boolean)
    fun setMuteSpamNotificationsEnabled(enabled: Boolean)
    fun setSpamAutoAction(action: SpamAutoAction)
    fun setServiceMessagesFoldEnabled(enabled: Boolean)
    fun setServiceMessagesCollapsedToMenu(collapsed: Boolean)
    fun isServiceMessagesFoldEnabled(): Boolean
    fun setSpamIsolationEnabled(enabled: Boolean)
    fun setShowSpamContentByDefault(enabled: Boolean)
    fun setSmartCardEnabled(enabled: Boolean)
    fun setVerificationCodeNotificationActionEnabled(enabled: Boolean)
    fun setHideVerificationCodeOnLockScreenEnabled(enabled: Boolean)
    fun setShowVerificationCodeContentByDefault(enabled: Boolean)
    fun setVerificationCodeAutoDeleteEnabled(enabled: Boolean)
    fun setVerificationCodeRetentionDays(days: Int)
    fun setReplyFollowReceivedSimEnabled(enabled: Boolean)
    fun setNotificationReplyFollowReceivedSimEnabled(enabled: Boolean)
    fun setUnreadBadgeEnabled(enabled: Boolean)
    fun setAutoHideBottomBarEnabled(enabled: Boolean)
    fun setNavigationTransitionStyle(style: NavigationTransitionStyle)
    fun setMessageTimeDisplayFormat(format: MessageTimeDisplayFormat)
    fun setRightSwipeAction(action: ConversationSwipeAction)
    fun setLeftSwipeAction(action: ConversationSwipeAction)
    fun setNotificationQuickActionConfigs(configs: List<NotificationQuickActionConfig>)
    fun setSmsNotificationIconId(iconId: String)
    fun setRuleResourceVersion(version: String)
    fun setSpamModelResourceVersion(version: String)
    fun setVocabResourceVersion(version: String)
    fun setResourceUpdatedAt(timestamp: Long)
    fun setResourceAutoCheckEnabled(enabled: Boolean)
    fun setResourceAutoCheckIntervalHours(hours: Long)
    fun setResourceAutoCheckLastCheckedAt(timestamp: Long)
    fun setSampleSubmissionShortcutHintShown(shown: Boolean)

    fun isSpamDetectionEnabled(): Boolean
    fun isMuteSpamNotificationsEnabled(): Boolean
    fun getSpamAutoAction(): SpamAutoAction
    fun isSpamIsolationEnabled(): Boolean
    fun isShowSpamContentByDefault(): Boolean
    fun isSmartCardEnabled(): Boolean
    fun isVerificationCodeNotificationActionEnabled(): Boolean
    fun isHideVerificationCodeOnLockScreenEnabled(): Boolean
    fun isShowVerificationCodeContentByDefault(): Boolean
    fun isVerificationCodeAutoDeleteEnabled(): Boolean
    fun getVerificationCodeRetentionDays(): Int
    fun isReplyFollowReceivedSimEnabled(): Boolean
    fun isNotificationReplyFollowReceivedSimEnabled(): Boolean
    fun isUnreadBadgeEnabled(): Boolean
    fun isAutoHideBottomBarEnabled(): Boolean
    fun getNavigationTransitionStyle(): NavigationTransitionStyle
    fun getMessageTimeDisplayFormat(): MessageTimeDisplayFormat
    fun getRightSwipeAction(): ConversationSwipeAction
    fun getLeftSwipeAction(): ConversationSwipeAction
    fun getNotificationQuickActionConfigs(): List<NotificationQuickActionConfig>
    fun getSmsNotificationIconId(): String
    fun getRuleResourceVersion(): String
    fun getSpamModelResourceVersion(): String
    fun getVocabResourceVersion(): String
    fun getResourceUpdatedAt(): Long
    fun isResourceAutoCheckEnabled(): Boolean
    fun getResourceAutoCheckIntervalHours(): Long
    fun getResourceAutoCheckLastCheckedAt(): Long
    fun isSampleSubmissionShortcutHintShown(): Boolean
}

object AppSettingsKeys {
    const val PREFS_NAME = "app_settings"
    const val KEY_SPAM_DETECTION_ENABLED = "spam_detection_enabled"
    const val KEY_MUTE_SPAM_NOTIFICATIONS_ENABLED = "mute_spam_notifications_enabled"
    const val KEY_SPAM_AUTO_ACTION = "spam_auto_action"
    const val KEY_HIDE_FULLY_SPAM_CONVERSATIONS_ENABLED =
        "hide_fully_spam_conversations_enabled"
    const val KEY_SERVICE_FOLD = "service_messages_fold_enabled"
    const val KEY_SERVICE_COLLAPSED = "service_messages_collapsed_to_menu"
    const val KEY_SPAM_ISOLATION_ENABLED = "spam_isolation_enabled"
    const val KEY_SHOW_SPAM_CONTENT_BY_DEFAULT = "show_spam_content_by_default"
    const val KEY_SMART_CARD_ENABLED = "smart_card_enabled"
    const val KEY_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED =
        "verification_code_notification_action_enabled"
    const val KEY_HIDE_VERIFICATION_CODE_ON_LOCK_SCREEN_ENABLED =
        "hide_verification_code_on_lock_screen_enabled"
    const val KEY_SHOW_VERIFICATION_CODE_CONTENT_BY_DEFAULT =
        "show_verification_code_content_by_default"
    const val KEY_VERIFICATION_CODE_AUTO_DELETE_ENABLED =
        "verification_code_auto_delete_enabled"
    const val KEY_VERIFICATION_CODE_RETENTION_DAYS = "verification_code_retention_days"
    const val KEY_REPLY_FOLLOW_RECEIVED_SIM = "reply_follow_received_sim"
    const val KEY_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM = "notification_reply_follow_received_sim"
    const val KEY_UNREAD_BADGE_ENABLED = "unread_badge_enabled"
    const val KEY_AUTO_HIDE_BOTTOM_BAR_ENABLED = "auto_hide_bottom_bar_enabled"
    const val KEY_NAVIGATION_TRANSITION_STYLE = "navigation_transition_style"
    const val KEY_MESSAGE_TIME_DISPLAY_FORMAT = "message_time_display_format"
    const val KEY_RIGHT_SWIPE_ACTION = "right_swipe_action"
    const val KEY_LEFT_SWIPE_ACTION = "left_swipe_action"
    const val KEY_NOTIFICATION_ACTION_MARK_READ_LABEL = "notification_action_mark_read_label"
    const val KEY_NOTIFICATION_ACTION_MARK_READ_ORDER = "notification_action_mark_read_order"
    const val KEY_NOTIFICATION_ACTION_MARK_READ_ENABLED = "notification_action_mark_read_enabled"
    const val KEY_NOTIFICATION_ACTION_COPY_CODE_LABEL = "notification_action_copy_code_label"
    const val KEY_NOTIFICATION_ACTION_COPY_CODE_ORDER = "notification_action_copy_code_order"
    const val KEY_NOTIFICATION_ACTION_COPY_CODE_ENABLED = "notification_action_copy_code_enabled"
    const val KEY_NOTIFICATION_ACTION_REPLY_LABEL = "notification_action_reply_label"
    const val KEY_NOTIFICATION_ACTION_REPLY_ORDER = "notification_action_reply_order"
    const val KEY_NOTIFICATION_ACTION_REPLY_ENABLED = "notification_action_reply_enabled"
    const val KEY_NOTIFICATION_ACTION_DELETE_LABEL = "notification_action_delete_label"
    const val KEY_NOTIFICATION_ACTION_DELETE_ORDER = "notification_action_delete_order"
    const val KEY_NOTIFICATION_ACTION_DELETE_ENABLED = "notification_action_delete_enabled"
    const val KEY_SMS_NOTIFICATION_ICON_ID = "sms_notification_icon_id"
    const val KEY_RULE_RESOURCE_VERSION = "rule_resource_version"
    const val KEY_SPAM_MODEL_RESOURCE_VERSION = "spam_model_resource_version"
    const val KEY_VOCAB_RESOURCE_VERSION = "vocab_resource_version"
    const val KEY_RESOURCE_UPDATED_AT = "resource_updated_at"
    const val KEY_RESOURCE_AUTO_CHECK_ENABLED = "resource_auto_check_enabled"
    const val KEY_RESOURCE_AUTO_CHECK_INTERVAL_HOURS =
        "resource_auto_check_interval_hours"
    const val KEY_RESOURCE_AUTO_CHECK_LAST_CHECKED_AT =
        "resource_auto_check_last_checked_at"
    const val KEY_SAMPLE_SUBMISSION_SHORTCUT_HINT_SHOWN =
        "sample_submission_shortcut_hint_shown"

    const val DEFAULT_SPAM_DETECTION_ENABLED = true
    const val DEFAULT_MUTE_SPAM_NOTIFICATIONS_ENABLED = false
    val DEFAULT_SPAM_AUTO_ACTION = SpamAutoAction.NONE
    const val DEFAULT_SPAM_ISOLATION_ENABLED = false
    const val DEFAULT_SHOW_SPAM_CONTENT_BY_DEFAULT = false
    const val DEFAULT_SMART_CARD_ENABLED = true
    const val DEFAULT_VERIFICATION_CODE_NOTIFICATION_ACTION_ENABLED = true
    const val DEFAULT_HIDE_VERIFICATION_CODE_ON_LOCK_SCREEN_ENABLED = true
    const val DEFAULT_SHOW_VERIFICATION_CODE_CONTENT_BY_DEFAULT = true
    const val DEFAULT_VERIFICATION_CODE_AUTO_DELETE_ENABLED = false
    const val DEFAULT_VERIFICATION_CODE_RETENTION_DAYS = 7
    const val MIN_VERIFICATION_CODE_RETENTION_DAYS = 1
    const val MAX_VERIFICATION_CODE_RETENTION_DAYS = 365
    const val DEFAULT_REPLY_FOLLOW_RECEIVED_SIM = true
    const val DEFAULT_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM = true
    const val DEFAULT_UNREAD_BADGE_ENABLED = true
    const val DEFAULT_AUTO_HIDE_BOTTOM_BAR_ENABLED = true
    val DEFAULT_NAVIGATION_TRANSITION_STYLE = NavigationTransitionStyle.DEFAULT
    val DEFAULT_MESSAGE_TIME_DISPLAY_FORMAT = MessageTimeDisplayFormat.HUMANIZED
    val DEFAULT_RIGHT_SWIPE_ACTION = ConversationSwipeAction.TOGGLE_READ
    val DEFAULT_LEFT_SWIPE_ACTION = ConversationSwipeAction.ARCHIVE
    val DEFAULT_SMS_NOTIFICATION_ICON_ID = SmsNotificationIcon.default.storageId
    const val DEFAULT_RESOURCE_VERSION = "builtin"
    const val DEFAULT_RESOURCE_UPDATED_AT = 0L
    const val DEFAULT_RESOURCE_AUTO_CHECK_ENABLED = false
    const val DEFAULT_RESOURCE_AUTO_CHECK_INTERVAL_HOURS = 24L
    const val DEFAULT_RESOURCE_AUTO_CHECK_LAST_CHECKED_AT = 0L
    const val DEFAULT_SAMPLE_SUBMISSION_SHORTCUT_HINT_SHOWN = false
}
