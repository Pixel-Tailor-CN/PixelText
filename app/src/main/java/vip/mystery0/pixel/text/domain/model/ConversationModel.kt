package vip.mystery0.pixel.text.domain.model

import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride
import vip.mystery0.pixel.text.domain.service.serviceMessageAddressKey
import vip.mystery0.pixel.text.domain.service.serviceMessageGroupAddressKey

data class ConversationModel(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val timestamp: Long,
    val displayName: String? = null,
    val unreadCount: Int = 0,
    val isMms: Boolean = false,
    val hasMms: Boolean = false,
    val avatarPath: String? = null,
    val avatarSha256: String? = null,
    val groupRecipients: List<String>? = null,
    val isService: Boolean = false,
    val serviceOverride: ServiceMessageOverride? = null,
) {
    // 已知是群聊但成员未同步完整时不生成覆写键，绝不退化为最近发言人的单聊键。
    val overrideAddress: String? = if (groupRecipients == null) serviceMessageAddressKey(address)
        else serviceMessageGroupAddressKey(groupRecipients)
}
