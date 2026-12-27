package app.mystery0.nodeflow.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.mystery0.nodeflow.core.database.entity.BrowsingHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowsingHistoryDao {
    @Query("SELECT * FROM browsing_history ORDER BY viewedAtEpochSeconds DESC, topicId DESC")
    fun observeAll(): Flow<List<BrowsingHistoryEntity>>

    @Query("SELECT COUNT(*) FROM browsing_history")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(entity: BrowsingHistoryEntity)

    @Query("DELETE FROM browsing_history WHERE topicId = :topicId")
    suspend fun deleteByTopicId(topicId: Long)

    @Query("DELETE FROM browsing_history")
    suspend fun deleteAll()

    @Query(
        """DELETE FROM browsing_history WHERE topicId NOT IN (
            SELECT topicId FROM browsing_history ORDER BY viewedAtEpochSeconds DESC, topicId DESC LIMIT :limit
        )""",
    )
    suspend fun trimToLimit(limit: Int)

    @Transaction
    suspend fun recordAndTrim(entity: BrowsingHistoryEntity, limit: Int) {
        upsert(entity)
        trimToLimit(limit)
    }
}
