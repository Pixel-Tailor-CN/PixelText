package vip.mystery0.pixel.text.domain.model

import vip.mystery0.pixel.text.domain.service.ServiceMessageCandidates

data class ServiceMessageSummary(
    val conversationCount: Int,
    val unreadCount: Int,
    val latestTimestamp: Long,
    val latestDisplayName: String,
    val latestSnippet: String,
    val latestIsMms: Boolean,
    val threadIds: Set<Long>,
    val unreadThreadIds: Set<Long>,
) {
    fun readTargets(selection: Set<Long>?) = selection?.intersect(unreadThreadIds) ?: unreadThreadIds
    fun deleteTargets(selection: Set<Long>?) = selection?.intersect(threadIds) ?: threadIds
}

data class ConversationPartition(
    val personalConversations: List<ConversationModel>,
    val serviceConversations: List<ConversationModel>,
    val serviceSummary: ServiceMessageSummary?,
    val showServiceEntryInMenu: Boolean,
    val candidates: ServiceMessageCandidates,
) {
    val showServiceEntryAtTop get() = serviceSummary != null && !showServiceEntryInMenu
    val serviceUnreadCount get() = serviceSummary?.unreadCount ?: 0
}

/** 镜像按最新时间、消息 ID 降序返回，每个线程一行，保留并列时间的原顺序。 */
fun partitionConversations(
    conversations: List<ConversationModel>,
    enabled: Boolean,
    collapsed: Boolean,
): ConversationPartition {
    val recent = conversations.take(20)
    val recentCount = recent.count { it.isService }
    val count = conversations.count { it.isService }
    val (services, personal) = if (enabled) conversations.partition { it.isService }
        else emptyList<ConversationModel>() to conversations
    val summary = services.firstOrNull()?.let { latest ->
        ServiceMessageSummary(
            services.size, services.sumOf { it.unreadCount }, latest.timestamp,
            latest.displayName ?: latest.address, latest.snippet, latest.isMms,
            services.mapTo(linkedSetOf()) { it.threadId },
            services.filter { it.unreadCount > 0 }.mapTo(linkedSetOf()) { it.threadId },
        )
    }
    return ConversationPartition(
        personal, services, summary, enabled && (collapsed || summary == null),
        ServiceMessageCandidates(count, conversations.size - count, recentCount, recent.size - recentCount),
    )
}

/** 保存镜像行身份和 Provider 消息 ID，避免撤销窗口内同一线程的新消息被整线程删除。 */
data class ServiceMessageId(val threadId: Long, val localId: Long, val messageId: Long)

data class ServiceDeletionSnapshot(val messages: Set<ServiceMessageId>) {
    val threadIds = messages.mapTo(linkedSetOf()) { it.threadId }
    val messageCount get() = messages.size

    fun remaining(current: ServiceDeletionSnapshot) =
        messages.intersect(current.messages).mapTo(linkedSetOf()) { it.messageId }
}
