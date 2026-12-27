package app.mystery0.nodeflow.domain.history

import app.mystery0.nodeflow.core.model.Topic

class ObserveBrowsingHistoryUseCase(private val repository: BrowsingHistoryRepository) {
    operator fun invoke() = repository.observeHistory()
}

class ObserveBrowsingHistoryCountUseCase(private val repository: BrowsingHistoryRepository) {
    operator fun invoke() = repository.observeCount()
}

class RecordBrowsingHistoryUseCase(private val repository: BrowsingHistoryRepository) {
    suspend operator fun invoke(topic: Topic) = repository.record(topic)
}

class RemoveBrowsingHistoryItemUseCase(private val repository: BrowsingHistoryRepository) {
    suspend operator fun invoke(topicId: Long) = repository.remove(topicId)
}

class ClearBrowsingHistoryUseCase(private val repository: BrowsingHistoryRepository) {
    suspend operator fun invoke() = repository.clearAll()
}
