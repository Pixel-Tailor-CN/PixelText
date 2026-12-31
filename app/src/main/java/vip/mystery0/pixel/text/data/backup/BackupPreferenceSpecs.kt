package vip.mystery0.pixel.text.data.backup

import vip.mystery0.pixel.text.domain.settings.AppSettingsKeys
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.settings.MessageTimeDisplayFormat
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionConfig
import vip.mystery0.pixel.text.domain.settings.NotificationQuickActionType
import vip.mystery0.pixel.text.domain.settings.SmsNotificationIcon
import vip.mystery0.pixel.text.domain.settings.SpamAutoAction
import vip.mystery0.pixel.text.domain.settings.defaultEnabled
import vip.mystery0.pixel.text.domain.settings.defaultOrder
import vip.mystery0.pixel.text.domain.settings.preferenceEnabledKey
import vip.mystery0.pixel.text.domain.settings.preferenceLabelKey
import vip.mystery0.pixel.text.domain.settings.preferenceOrderKey
import vip.mystery0.pixel.text.domain.settings.validationErrorRes

/**
 * 便携偏好固定键、类型与非本地化默认值。
 * 校验与 JVM 测试只依赖这份纯数据；Android 导出再按需要替换本地化标签默认值。
 */
internal val PORTABLE_PREFERENCE_SHAPES: List<PortablePreference> = buildList {
    fun bool(key: String, value: Boolean) {
        add(PortablePreference(key, "boolean", value.toString()))
    }
    bool(AppSettingsKeys.KEY_SERVICE_FOLD, false)
    bool(AppSettingsKeys.KEY_SERVICE_COLLAPSED, false)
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
    bool(AppSettingsKeys.KEY_REPLY_FOLLOW_RECEIVED_SIM, AppSettingsKeys.DEFAULT_REPLY_FOLLOW_RECEIVED_SIM)
    bool(AppSettingsKeys.KEY_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM, AppSettingsKeys.DEFAULT_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM)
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
        add(PortablePreference(type.preferenceLabelKey(), "string", ""))
        add(PortablePreference(type.preferenceOrderKey(), "int", type.defaultOrder().toString()))
        bool(type.preferenceEnabledKey(), type.defaultEnabled())
    }
}

/** 兼容旧版备份：允许旧备份缺少后续新增的偏好，恢复时回退默认值。 */
internal val OPTIONAL_PORTABLE_PREFERENCE_KEYS: Set<String> = buildSet {
    add(AppSettingsKeys.KEY_SERVICE_FOLD)
    add(AppSettingsKeys.KEY_SERVICE_COLLAPSED)
    add(AppSettingsKeys.KEY_REPLY_FOLLOW_RECEIVED_SIM)
    add(AppSettingsKeys.KEY_NOTIFICATION_REPLY_FOLLOW_RECEIVED_SIM)
    add(NotificationQuickActionType.DELETE.preferenceLabelKey())
    add(NotificationQuickActionType.DELETE.preferenceOrderKey())
    NotificationQuickActionType.entries.forEach { add(it.preferenceEnabledKey()) }
}

private val REQUIRED_PORTABLE_PREFERENCE_KEYS: Set<String> =
    PORTABLE_PREFERENCE_SHAPES.mapTo(mutableSetOf()) { it.key } - OPTIONAL_PORTABLE_PREFERENCE_KEYS

private val PORTABLE_PREFERENCE_SHAPE_BY_KEY: Map<String, PortablePreference> =
    PORTABLE_PREFERENCE_SHAPES.associateBy { it.key }

/** 从固定白名单导出，只有没有保存过的快捷动作标签需要读取本地化文案。 */
internal fun exportPortablePreferences(
    values: Map<String, *>,
    defaultLabel: (NotificationQuickActionType) -> String,
): List<PortablePreference> = PORTABLE_PREFERENCE_SHAPES.map { spec ->
    val value = values[spec.key]
    val fallback = NotificationQuickActionType.entries.firstOrNull { it.preferenceLabelKey() == spec.key }
    spec.copy(value = when (spec.type) {
        "boolean" -> (value as Boolean?)?.toString()
        "int" -> (value as Int?)?.toString()
        "long" -> (value as Long?)?.toString()
        else -> (value as String?) ?: fallback?.let(defaultLabel)
    } ?: spec.value)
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
    val keySet = keys.toSet()
    backupFailureRequire(
        keySet.size == keys.size &&
            keySet.containsAll(REQUIRED_PORTABLE_PREFERENCE_KEYS) &&
            PORTABLE_PREFERENCE_SHAPE_BY_KEY.keys.containsAll(keySet),
        BackupFailureReason.SETTINGS_INVALID,
    )
    preferences.forEach { entry ->
        val spec = PORTABLE_PREFERENCE_SHAPE_BY_KEY[entry.key]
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
                    NotificationQuickActionConfig(type, entry.value, 0).validationErrorRes() == null,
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

internal val PORTABLE_PREFERENCE_KEYS: Set<String>
    get() = PORTABLE_PREFERENCE_SHAPE_BY_KEY.keys
