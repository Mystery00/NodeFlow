package app.mystery0.nodeflow.testing

import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.domain.history.BrowsingHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeBrowsingHistoryRepository(
    initial: List<BrowsingHistoryItem> = emptyList(),
) : BrowsingHistoryRepository {
    private val history = MutableStateFlow(initial)
    val recordAttempts = mutableListOf<Topic>()
    var recordFailure: Exception? = null
    var deleteFailure: Exception? = null

    override fun observeHistory(): Flow<List<BrowsingHistoryItem>> = history
    override fun observeCount(): Flow<Int> = history.map { it.size }

    override suspend fun record(topic: Topic, viewedAtEpochSeconds: Long) {
        recordAttempts += topic
        recordFailure?.let { throw it }
        val item = BrowsingHistoryItem(
            topic.id, topic.title, topic.node.name, topic.node.title, topic.author.username,
            topic.avatarUrl, topic.replyCount, viewedAtEpochSeconds,
        )
        history.update { rows ->
            (rows.filterNot { it.topicId == topic.id } + item)
                .sortedWith(compareByDescending<BrowsingHistoryItem> { it.viewedAtEpochSeconds }.thenByDescending { it.topicId })
        }
    }

    override suspend fun remove(topicId: Long) {
        deleteFailure?.let { throw it }
        history.update { rows -> rows.filterNot { it.topicId == topicId } }
    }

    override suspend fun clearAll() {
        deleteFailure?.let { throw it }
        history.value = emptyList()
    }
}
