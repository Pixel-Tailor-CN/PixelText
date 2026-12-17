package vip.mystery0.pixel.text.domain.settings

import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.util.AppStrings

const val NOTIFICATION_CODE_PLACEHOLDER = "{code}"
const val MAX_VISIBLE_NOTIFICATION_ACTIONS = 3
private const val NOTIFICATION_ACTION_LABEL_MAX_UNITS = 8

enum class NotificationQuickActionType(val storageValue: String) {
    MARK_READ("mark_read"),
    COPY_CODE("copy_code"),
    REPLY("reply"),
    DELETE("delete");

}

data class NotificationQuickActionConfig(
    val type: NotificationQuickActionType,
    val labelTemplate: String,
    val order: Int,
    val enabled: Boolean = type.defaultEnabled(),
)

fun defaultNotificationQuickActionConfigs(): List<NotificationQuickActionConfig> {
    return NotificationQuickActionType.entries.mapIndexed { index, type ->
        NotificationQuickActionConfig(
            type = type,
            labelTemplate = type.defaultLabelTemplate(),
            order = index,
            enabled = type.defaultEnabled(),
        )
    }
}

fun List<NotificationQuickActionConfig>.normalizeNotificationQuickActionConfigs(): List<NotificationQuickActionConfig> {
    val defaults = defaultNotificationQuickActionConfigs().associateBy { it.type }
    val merged = NotificationQuickActionType.entries.mapIndexed { defaultIndex, type ->
        val fallback = defaults.getValue(type)
        val current = firstOrNull { it.type == type }
        IndexedNotificationQuickActionConfig(
            defaultIndex = defaultIndex,
            order = current?.order ?: fallback.order,
            config = NotificationQuickActionConfig(
                type = type,
                labelTemplate = current?.labelTemplate
                    ?.trim()
                    ?.ifBlank { fallback.labelTemplate }
                    ?: fallback.labelTemplate,
                order = current?.order ?: fallback.order,
                enabled = current?.enabled ?: fallback.enabled,
            )
        )
    }
    return merged
        .sortedWith(
            compareBy<IndexedNotificationQuickActionConfig> { it.order }
                .thenBy { it.defaultIndex }
        )
        .mapIndexed { index, item ->
            item.config.copy(order = index)
        }
}

fun NotificationQuickActionConfig.renderLabel(code: String): String {
    return if (type == NotificationQuickActionType.COPY_CODE) {
        labelTemplate.replace(NOTIFICATION_CODE_PLACEHOLDER, code)
    } else {
        labelTemplate
    }
}

fun NotificationQuickActionConfig.validationErrorRes(): Int? {
    val trimmedLabel = labelTemplate.trim()
    if (trimmedLabel.isBlank()) {
        return R.string.domain_notification_action_error_empty
    }
    return when (type) {
        NotificationQuickActionType.COPY_CODE -> validateCopyCodeLabelRes(trimmedLabel)
        NotificationQuickActionType.MARK_READ,
        NotificationQuickActionType.REPLY,
        NotificationQuickActionType.DELETE -> validateNormalLabelRes(trimmedLabel)
    }
}

fun NotificationQuickActionConfig.validationError(): String? =
    validationErrorRes()?.let(AppStrings::get)

fun NotificationQuickActionType.defaultLabelTemplate(): String {
    return when (this) {
        NotificationQuickActionType.MARK_READ ->
            AppStrings.get(R.string.domain_notification_action_mark_read)
        NotificationQuickActionType.COPY_CODE ->
            AppStrings.get(R.string.domain_notification_action_copy_code)
        NotificationQuickActionType.REPLY ->
            AppStrings.get(R.string.domain_notification_action_reply)
        NotificationQuickActionType.DELETE ->
            AppStrings.get(R.string.domain_notification_action_delete)
    }
}

fun NotificationQuickActionType.preferenceLabelKey(): String {
    return when (this) {
        NotificationQuickActionType.MARK_READ ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_MARK_READ_LABEL

        NotificationQuickActionType.COPY_CODE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_COPY_CODE_LABEL

        NotificationQuickActionType.REPLY ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_REPLY_LABEL

        NotificationQuickActionType.DELETE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_DELETE_LABEL
    }
}

fun NotificationQuickActionType.preferenceOrderKey(): String {
    return when (this) {
        NotificationQuickActionType.MARK_READ ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_MARK_READ_ORDER

        NotificationQuickActionType.COPY_CODE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_COPY_CODE_ORDER

        NotificationQuickActionType.REPLY ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_REPLY_ORDER

        NotificationQuickActionType.DELETE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_DELETE_ORDER
    }
}

fun NotificationQuickActionType.preferenceEnabledKey(): String {
    return when (this) {
        NotificationQuickActionType.MARK_READ ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_MARK_READ_ENABLED

        NotificationQuickActionType.COPY_CODE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_COPY_CODE_ENABLED

        NotificationQuickActionType.REPLY ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_REPLY_ENABLED

        NotificationQuickActionType.DELETE ->
            AppSettingsKeys.KEY_NOTIFICATION_ACTION_DELETE_ENABLED
    }
}

fun NotificationQuickActionType.defaultOrder(): Int {
    return when (this) {
        NotificationQuickActionType.MARK_READ -> 0
        NotificationQuickActionType.COPY_CODE -> 1
        NotificationQuickActionType.REPLY -> 2
        NotificationQuickActionType.DELETE -> 3
    }
}

fun NotificationQuickActionType.defaultEnabled(): Boolean {
    return when (this) {
        NotificationQuickActionType.MARK_READ,
        NotificationQuickActionType.COPY_CODE,
        NotificationQuickActionType.REPLY -> true

        NotificationQuickActionType.DELETE -> false
    }
}

private fun validateNormalLabelRes(label: String): Int? {
    if (label.contains(NOTIFICATION_CODE_PLACEHOLDER)) {
        return R.string.domain_notification_action_error_no_placeholder
    }
    return if (label.displayWidthUnits() > NOTIFICATION_ACTION_LABEL_MAX_UNITS) {
        R.string.domain_notification_action_error_too_long
    } else {
        null
    }
}

private fun validateCopyCodeLabelRes(label: String): Int? {
    val placeholderCount = label.countPlaceholderOccurrences()
    if (placeholderCount > 1) {
        return R.string.domain_notification_action_error_duplicate_placeholder
    }
    val fixedLabel = label.replace(NOTIFICATION_CODE_PLACEHOLDER, "")
    return if (fixedLabel.displayWidthUnits() > NOTIFICATION_ACTION_LABEL_MAX_UNITS) {
        R.string.domain_notification_action_error_fixed_too_long
    } else {
        null
    }
}

private fun String.countPlaceholderOccurrences(): Int {
    if (isEmpty()) return 0
    var count = 0
    var searchStart = 0
    while (true) {
        val index = indexOf(NOTIFICATION_CODE_PLACEHOLDER, startIndex = searchStart)
        if (index < 0) return count
        count += 1
        searchStart = index + NOTIFICATION_CODE_PLACEHOLDER.length
    }
}

private fun String.displayWidthUnits(): Int {
    var index = 0
    var width = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        width += if (codePoint <= 0x7F) 1 else 2
        index += Character.charCount(codePoint)
    }
    return width
}

private data class IndexedNotificationQuickActionConfig(
    val defaultIndex: Int,
    val order: Int,
    val config: NotificationQuickActionConfig,
)
