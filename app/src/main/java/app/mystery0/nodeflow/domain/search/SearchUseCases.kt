package app.mystery0.nodeflow.domain.search

import app.mystery0.nodeflow.core.model.SearchQuery

class SearchTopicsPagingUseCase(private val repository: SearchRepository) {
    operator fun invoke(query: SearchQuery, onTotalKnown: (Int) -> Unit = {}) =
        repository.searchTopicsPaging(query, onTotalKnown)
}

class ObserveSearchHistoryUseCase(private val repository: SearchRepository) {
    operator fun invoke() = repository.observeRecentQueries()
}

class RecordSearchQueryUseCase(private val repository: SearchRepository) {
    suspend operator fun invoke(query: String) = repository.recordQuery(query)
}

class RemoveSearchQueryUseCase(private val repository: SearchRepository) {
    suspend operator fun invoke(query: String) = repository.removeQuery(query)
}

class ClearSearchHistoryUseCase(private val repository: SearchRepository) {
    suspend operator fun invoke() = repository.clearHistory()
}
