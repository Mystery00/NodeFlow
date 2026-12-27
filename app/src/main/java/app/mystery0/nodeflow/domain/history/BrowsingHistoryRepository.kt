package app.mystery0.nodeflow.domain.history

import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.core.model.Topic
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface BrowsingHistoryRepository {
    /** 最近浏览在前，同秒按主题 ID 降序排列。 */
    fun observeHistory(): Flow<List<BrowsingHistoryItem>>
    fun observeCount(): Flow<Int>
    suspend fun record(topic: Topic, viewedAtEpochSeconds: Long = Instant.now().epochSecond)
    suspend fun remove(topicId: Long)
    suspend fun clearAll()
}
