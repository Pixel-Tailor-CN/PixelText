package vip.mystery0.pixel.text.data.backup

import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionConfig
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionType
import vip.mystery0.pixel.text.domain.settings.SmsNotificationIcon
import vip.mystery0.pixel.text.domain.settings.SpamAutoAction
import vip.mystery0.pixel.text.domain.settings.defaultLabelTemplate
import vip.mystery0.pixel.text.domain.settings.defaultOrder
import vip.mystery0.pixel.text.domain.settings.preferenceLabelKey
import vip.mystery0.pixel.text.domain.settings.preferenceOrderKey
import vip.mystery0.pixel.text.domain.settings.validationError

/**
 * 便携偏好白名单，产品与 JVM 校验共用。
 * 显式列表避免资源版本、任务进度、教学提示等随新设置自动进入备份。
 */
internal val PORTABLE_PREFERENCE_SPECS: List<PortablePreference>
    get() = buildList {
        fun bool(key: String, value: Boolean) {
            add(PortablePreference(key, "boolean", value.toString()))
        }
        bool("auto_download_mms", false)
        bool("spam_detection_enabled", true)
        bool("mute_spam_notifications_enabled", false)
        bool("spam_isolation_enabled", false)
        bool("show_spam_content_by_default", false)
        bool("smart_card_enabled", true)
        bool("verification_code_notification_action_enabled", true)
        bool("hide_verification_code_on_lock_screen_enabled", true)
        bool("show_verification_code_content_by_default", true)
        bool("verification_code_auto_delete_enabled", false)
        bool("unread_badge_enabled", true)
        bool("auto_hide_bottom_bar_enabled", true)
        bool("resource_auto_check_enabled", false)
        add(PortablePreference("spam_auto_action", "string", "none"))
        add(
            PortablePreference(
                "navigation_transition_style",
                "string",
                AppSettingsKeys.DEFAULT_NAVIGATION_TRANSITION_STYLE.storageValue,
            ),
        )
        add(PortablePreference("verification_code_retention_days", "int", "7"))
        add(PortablePreference("message_time_display_format", "string", "humanized"))
        add(PortablePreference("right_swipe_action", "string", "toggle_read"))
        add(PortablePreference("left_swipe_action", "string", "archive"))
        add(
            PortablePreference(
                "sms_notification_icon_id",
                "string",
                AppSettingsKeys.DEFAULT_SMS_NOTIFICATION_ICON_ID,
            ),
        )
        add(PortablePreference("resource_auto_check_interval_hours", "long", "24"))
        for (type in NotificationQuickActionType.entries) {
            add(PortablePreference(type.preferenceLabelKey(), "string", type.portableDefaultLabel()))
            add(PortablePreference(type.preferenceOrderKey(), "int", type.defaultOrder().toString()))
        }
    }

/**
 * 默认标签在应用中来自资源；纯 JVM 测试没有 AppStrings 时使用稳定占位，
 * 避免备份核心因缺少 Android 上下文而无法构造白名单。
 */
private fun NotificationQuickActionType.portableDefaultLabel(): String =
    runCatching { defaultLabelTemplate() }.getOrElse {
        when (this) {
            NotificationQuickActionType.MARK_READ -> "mark"
            NotificationQuickActionType.COPY_CODE -> "copy"
            NotificationQuickActionType.REPLY -> "reply"
        }
    }

/** 校验偏好键、类型、范围与枚举；任何多余、缺失或重复键都拒绝。 */
internal fun validatePortablePreferences(
    raw: Any?,
    preferences: List<PortablePreference>,
) {
    backupFailureRequire(raw is List<*>, BackupFailureReason.SETTINGS_INVALID)
    val list = raw as? List<*> ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
    list.forEach { item ->
        val entry = item as? Map<*, *> ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(
            entry["key"] is String && entry["type"] is String && entry["value"] is String,
            BackupFailureReason.SETTINGS_INVALID,
        )
    }
    val keys = preferences.map { it.key }
    backupFailureRequire(
        keys.toSet().size == keys.size &&
            keys.toSet() == PORTABLE_PREFERENCE_SPECS.map { it.key }.toSet(),
        BackupFailureReason.SETTINGS_INVALID,
    )
    preferences.forEach { entry ->
        val spec = PORTABLE_PREFERENCE_SPECS.singleOrNull { it.key == entry.key }
        backupFailureRequire(
            spec != null && entry.type == spec.type,
            BackupFailureReason.SETTINGS_INVALID,
        )
        backupFailureRequire(entry.value.length <= 1024, BackupFailureReason.SETTINGS_INVALID)
        when (entry.type) {
            "boolean" -> backupFailureRequire(
                entry.value == "true" || entry.value == "false",
                BackupFailureReason.SETTINGS_INVALID,
            )
            "int" -> backupFailureRequire(
                entry.value.toIntOrNull() != null,
                BackupFailureReason.SETTINGS_INVALID,
            )
            "long" -> backupFailureRequire(
                entry.value.toLongOrNull() != null,
                BackupFailureReason.SETTINGS_INVALID,
            )
        }
        NotificationQuickActionType.entries
            .firstOrNull { it.preferenceLabelKey() == entry.key }
            ?.let { type ->
                backupFailureRequire(
                    NotificationQuickActionConfig(type, entry.value, 0).validationError() == null,
                    BackupFailureReason.SETTINGS_INVALID,
                )
            }
        when (entry.key) {
            "verification_code_retention_days" -> backupFailureRequire(
                entry.value.toInt() in 1..365,
                BackupFailureReason.SETTINGS_INVALID,
            )
            "resource_auto_check_interval_hours" -> backupFailureRequire(
                entry.value.toLong() >= 1,
                BackupFailureReason.SETTINGS_INVALID,
            )
            "spam_auto_action" -> backupFailureRequire(
                SpamAutoAction.entries.any { it.storageValue == entry.value },
                BackupFailureReason.SETTINGS_INVALID,
            )
            "navigation_transition_style" -> backupFailureRequire(
                NavigationTransitionStyle.entries.any { it.storageValue == entry.value },
                BackupFailureReason.SETTINGS_INVALID,
            )
            "message_time_display_format" -> backupFailureRequire(
                MessageTimeDisplayFormat.entries.any { it.storageValue == entry.value },
                BackupFailureReason.SETTINGS_INVALID,
            )
            "right_swipe_action", "left_swipe_action" -> backupFailureRequire(
                ConversationSwipeAction.entries.any { it.storageValue == entry.value },
                BackupFailureReason.SETTINGS_INVALID,
            )
            "sms_notification_icon_id" -> backupFailureRequire(
                SmsNotificationIcon.fromId(entry.value).storageId == entry.value,
                BackupFailureReason.SETTINGS_INVALID,
            )
        }
    }
}

/** 导出时从 SharedPreferences 读取的显式白名单。 */
internal val PORTABLE_PREFERENCE_KEYS: Set<String>
    get() = PORTABLE_PREFERENCE_SPECS.map { it.key }.toSet()
