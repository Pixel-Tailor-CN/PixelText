package vip.mystery0.pixel.text.domain.service

enum class ServiceMessageOverride { SERVICE, PERSONAL }

internal fun String.compactAddress() = filterNot { it.isWhitespace() || it in "-()" }

internal fun String.domesticNumber() = when {
    startsWith("+86") -> drop(3)
    startsWith("0086") -> drop(4)
    else -> this
}

/** 仅用于用户覆写。资料库查询始终使用原始地址。 */
fun serviceMessageAddressKey(address: String): String? {
    if (address.trim().equals("insert-address-token", ignoreCase = true)) return null
    val compact = address.compactAddress()
    val domestic = compact.domesticNumber()
    if (domestic.isEmpty()) return null
    if (domestic.all { it in '0'..'9' }) return domestic
    return compact.uppercase().takeIf { it.any(Char::isLetterOrDigit) }
}

/**
 * 单聊键中的 ASCII 字母统一大写，群聊专用小写前缀不会与任何单聊键冲突。
 * 各段带长度，避免成员地址本身包含分隔符时产生歧义。
 */
fun serviceMessageGroupAddressKey(addresses: Collection<String>): String? {
    val members = addresses.mapNotNull(::serviceMessageAddressKey).toSortedSet()
    if (members.size < 2) return null
    return members.joinToString(separator = "", prefix = "group:") { "${it.length}:$it" }
}
