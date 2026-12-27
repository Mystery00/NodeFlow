package app.mystery0.nodeflow.data.history

import app.mystery0.nodeflow.core.database.dao.BrowsingHistoryDao
import app.mystery0.nodeflow.core.database.entity.BrowsingHistoryEntity
import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.domain.history.BrowsingHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val MAX_HISTORY_COUNT = 500

class DefaultBrowsingHistoryRepository(
    private val dao: BrowsingHistoryDao,
) : BrowsingHistoryRepository {
    override fun observeHistory(): Flow<List<BrowsingHistoryItem>> =
        dao.observeAll().map { rows -> rows.map { it.toItem() } }

    override fun observeCount(): Flow<Int> = dao.observeCount()

    override suspend fun record(topic: Topic, viewedAtEpochSeconds: Long) {
        val entity = BrowsingHistoryEntity(
            topicId = topic.id,
            title = topic.title,
            nodeName = topic.node.name,
            nodeTitle = topic.node.title,
            authorUsername = topic.author.username,
            avatarUrl = topic.avatarUrl ?: topic.author.avatarUrl,
            replyCount = topic.replyCount,
            viewedAtEpochSeconds = viewedAtEpochSeconds,
        )
        dao.recordAndTrim(entity, MAX_HISTORY_COUNT)
    }

    override suspend fun remove(topicId: Long) = dao.deleteByTopicId(topicId)

    override suspend fun clearAll() = dao.deleteAll()
}

private fun BrowsingHistoryEntity.toItem() = BrowsingHistoryItem(
    topicId = topicId,
    title = title,
    nodeName = nodeName,
    nodeTitle = nodeTitle,
    authorUsername = authorUsername,
    avatarUrl = avatarUrl,
    replyCount = replyCount,
    viewedAtEpochSeconds = viewedAtEpochSeconds,
)
