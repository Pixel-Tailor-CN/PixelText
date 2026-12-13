package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import vip.mystery0.pixel.text.data.backup.PortablePreference

/**
 * 固定合成的便携偏好，独立于 Android 资源与生产默认标签。
 * 覆盖当前白名单的全部键和类型，供 JVM 备份载荷使用。
 */
internal fun testPortablePreferences(): List<PortablePreference> = listOf(
    PortablePreference("auto_download_mms", "boolean", "false"),
    PortablePreference("spam_detection_enabled", "boolean", "true"),
    PortablePreference("mute_spam_notifications_enabled", "boolean", "false"),
    PortablePreference("spam_isolation_enabled", "boolean", "false"),
    PortablePreference("show_spam_content_by_default", "boolean", "false"),
    PortablePreference("smart_card_enabled", "boolean", "true"),
    PortablePreference("verification_code_notification_action_enabled", "boolean", "true"),
    PortablePreference("hide_verification_code_on_lock_screen_enabled", "boolean", "true"),
    PortablePreference("show_verification_code_content_by_default", "boolean", "true"),
    PortablePreference("verification_code_auto_delete_enabled", "boolean", "false"),
    PortablePreference("unread_badge_enabled", "boolean", "true"),
    PortablePreference("auto_hide_bottom_bar_enabled", "boolean", "true"),
    PortablePreference("resource_auto_check_enabled", "boolean", "false"),
    PortablePreference("spam_auto_action", "string", "none"),
    PortablePreference("navigation_transition_style", "string", "default"),
    PortablePreference("verification_code_retention_days", "int", "7"),
    PortablePreference("message_time_display_format", "string", "humanized"),
    PortablePreference("right_swipe_action", "string", "toggle_read"),
    PortablePreference("left_swipe_action", "string", "archive"),
    PortablePreference("sms_notification_icon_id", "string", "double_bubble"),
    PortablePreference("resource_auto_check_interval_hours", "long", "24"),
    PortablePreference("notification_action_mark_read_label", "string", "Read"),
    PortablePreference("notification_action_mark_read_order", "int", "0"),
    PortablePreference("notification_action_copy_code_label", "string", "Copy"),
    PortablePreference("notification_action_copy_code_order", "int", "1"),
    PortablePreference("notification_action_reply_label", "string", "Reply"),
    PortablePreference("notification_action_reply_order", "int", "2"),
)

internal fun testPortablePreferencesJson(): String =
    Moshi.Builder().build().adapter<List<PortablePreference>>(
        Types.newParameterizedType(
            List::class.java,
            PortablePreference::class.java,
        ),
    ).toJson(testPortablePreferences())
