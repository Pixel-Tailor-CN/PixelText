package vip.mystery0.pixel.text.data.db.mirror

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import vip.mystery0.pixel.text.domain.model.ServiceMessageId

@Entity(tableName = "service_message_override")
data class ServiceMessageOverrideEntity(
    @PrimaryKey val addressKey: String,
    val classification: String,
    val updatedAt: Long,
)

@Dao
interface ServiceMessageOverrideDao {
    @Query("SELECT * FROM service_message_override")
    fun observeAll(): Flow<List<ServiceMessageOverrideEntity>>

    @Query("SELECT * FROM service_message_override")
    suspend fun getAll(): List<ServiceMessageOverrideEntity>

    @Upsert
    suspend fun upsert(rows: List<ServiceMessageOverrideEntity>)

    @Query("DELETE FROM service_message_override WHERE addressKey IN (:addressKeys)")
    suspend fun delete(addressKeys: List<String>)

    @Query("""
        SELECT m.threadId, m.localId,
               CASE WHEN m.transport = 'MMS' THEN -m.sourceId ELSE m.sourceId END AS messageId
        FROM mirror_message m
        WHERE m.threadId IN (:threadIds)
          AND (:isolate = 0 OR m.isSpam IS NOT 1)
          AND NOT EXISTS (SELECT 1 FROM archived_conversation a WHERE a.thread_id = m.threadId)
    """)
    suspend fun visibleMessageIds(threadIds: List<Long>, isolate: Boolean): List<ServiceMessageId>
}
