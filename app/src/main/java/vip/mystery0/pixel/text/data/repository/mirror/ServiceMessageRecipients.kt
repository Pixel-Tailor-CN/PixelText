package vip.mystery0.pixel.text.data.repository.mirror

import vip.mystery0.pixel.text.domain.service.serviceMessageAddressKey

/** 彩信主记录可能先于地址行到达。缺少对端地址时仅采用系统已确认的单聊成员。 */
internal fun resolveMmsPeerAddress(
    incoming: Boolean,
    recipientIds: Set<Long>,
    canonical: Map<Long, String>,
    mms: List<Pair<Int?, String?>>,
): String? {
    val preferred = if (incoming) 137 else 151
    val peer = mms.firstNotNullOfOrNull { (type, value) ->
        value?.takeIf { type == preferred && serviceMessageAddressKey(it) != null }
    }
    return peer ?: recipientIds.singleOrNull()?.let(canonical::get)?.takeIf { serviceMessageAddressKey(it) != null }
}

/** null 表示单聊，空列表表示群聊但尚无可安全写入覆写键的完整成员。 */
internal fun resolveGroupRecipients(
    recipientIds: Set<Long>,
    canonical: Map<Long, String>,
    mms: List<Pair<Int?, String?>>,
): List<String>? {
    if (recipientIds.isEmpty()) {
        // 收件彩信通常同时含发件人和本机 TO。只用收件方数量推断群聊，绝不以此生成键。
        val recipients = mms.mapNotNullTo(mutableSetOf()) { (type, address) ->
            when (type) {
                151, 130, 129 -> address?.let(::serviceMessageAddressKey)
                else -> null
            }
        }
        return if (recipients.size > 1) emptyList() else null
    }
    if (recipientIds.size == 1) return null
    val members = linkedMapOf<String, String>()
    for (id in recipientIds) {
        val address = canonical[id] ?: return emptyList()
        val key = serviceMessageAddressKey(address) ?: return emptyList()
        members[key] = address
    }
    return if (members.size >= 2) members.values.toList() else emptyList()
}

/** 仅补本轮消息引用的缺口。系统尚未提供全部映射时通知调用方交给完整对账。 */
internal suspend fun supplementRecipients(
    threadIds: Set<Long>,
    cached: Map<Long, Set<Long>>,
    fetchThreads: suspend (Set<Long>) -> Map<Long, Set<Long>>,
    cachedCanonical: suspend (Set<Long>) -> Set<Long>,
    fetchCanonical: suspend (Set<Long>) -> Set<Long>,
): Boolean {
    val missing = threadIds.filterTo(mutableSetOf()) { cached[it].isNullOrEmpty() }
    val fetched = if (missing.isEmpty()) emptyMap() else fetchThreads(missing)
    val ids = threadIds.flatMapTo(mutableSetOf()) { fetched[it] ?: cached[it].orEmpty() }
    val absent = if (ids.isEmpty()) emptySet() else ids - cachedCanonical(ids)
    val resolved = absent.isEmpty() || fetchCanonical(absent).containsAll(absent)
    return resolved && missing.all { !fetched[it].isNullOrEmpty() }
}
