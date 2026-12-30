package vip.mystery0.pixel.text.data.source

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.telephony.SubscriptionManager

/** 部分系统不支持查询订阅列，仍按原有字段读取消息，保持通知可用。 */
internal fun <T> ContentResolver.queryMessageWithSubscription(
    uri: Uri,
    columns: Array<String>,
    subscriptionColumn: String,
    read: (Cursor, Int) -> T?,
): T? {
    val cursor = try {
        query(uri, columns + subscriptionColumn, null, null, null)
    } catch (_: RuntimeException) {
        null
    } ?: query(uri, columns, null, null, null)

    return cursor?.use {
        if (!it.moveToFirst()) return@use null
        val subscriptionId = try {
            val index = it.getColumnIndex(subscriptionColumn)
            if (index < 0 || it.isNull(index)) null else it.getString(index)?.toIntOrNull()
        } catch (_: RuntimeException) {
            null
        }
        read(it, subscriptionId?.takeIf { id -> id >= 0 } ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    }
}
