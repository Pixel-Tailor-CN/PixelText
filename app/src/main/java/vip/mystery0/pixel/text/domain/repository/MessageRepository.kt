package vip.mystery0.pixel.text.domain.repository

import kotlinx.coroutines.flow.Flow
import vip.mystery0.pixel.text.domain.model.ServiceDeletionSnapshot
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride
import vip.mystery0.pixel.text.domain.model.ConversationModel
import vip.mystery0.pixel.text.domain.model.MessageModel
import vip.mystery0.pixel.text.domain.model.search.MessageSearchBatch
import vip.mystery0.pixel.text.domain.model.search.MessageSearchRequest

enum class ConversationContentFilter {
    ALL,
    NORMAL,
    SPAM,
}

interface MessageRepository {
    fun startCacheObserving()
    suspend fun isCacheReady(): Boolean

    suspend fun forceSyncConversations()
    suspend fun refreshConversations()
    fun getAllConversations(): Flow<List<ConversationModel>>
    fun observeConversation(threadId: Long): Flow<ConversationModel?>
    /** 输入为 ConversationModel.overrideAddress，单聊和群聊均已完成规范化。 */
    suspend fun setServiceMessageOverride(addressKeys: Collection<String>, classification: ServiceMessageOverride)
    suspend fun clearServiceMessageOverride(addressKeys: Collection<String>)
    suspend fun restoreServiceMessageOverrides(previous: Map<String, ServiceMessageOverride?>)
    suspend fun serviceDeletionSnapshot(threadIds: Set<Long>): ServiceDeletionSnapshot
    suspend fun countMessagesInThreads(threadIds: Set<Long>): Int = serviceDeletionSnapshot(threadIds).messageCount
    suspend fun deleteThreads(snapshot: ServiceDeletionSnapshot)
    fun getArchivedConversations(limit: Int, offset: Int): Flow<List<ConversationModel>>
    fun getSpamConversations(limit: Int, offset: Int): Flow<List<ConversationModel>>
    fun searchMessages(request: MessageSearchRequest): Flow<MessageSearchBatch>
    fun getMessagesByThread(
        threadId: Long,
        limit: Int,
        offset: Int,
        contentFilter: ConversationContentFilter = ConversationContentFilter.ALL,
    ): Flow<List<MessageModel>>
    suspend fun getLatestReceivedSubId(threadId: Long, contentFilter: ConversationContentFilter): Int?
    suspend fun archiveConversations(conversations: List<ConversationModel>)
    suspend fun unarchiveThreads(threadIds: Set<Long>)
    suspend fun deleteThreads(threadIds: Set<Long>)
    suspend fun deleteMessages(messageIds: Set<Long>): Int
    suspend fun markMessagesAsRead(messageIds: Set<Long>): Int
    suspend fun markThreadAsRead(threadId: Long)
    suspend fun markThreadsAsRead(threadIds: Set<Long>)
    suspend fun markThreadAsUnread(threadId: Long)
}
