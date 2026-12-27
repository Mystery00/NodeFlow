package app.mystery0.nodeflow.feature.history

sealed interface BrowsingHistoryUiEvent {
    data class QueryChanged(val query: String) : BrowsingHistoryUiEvent
    data class Remove(val topicId: Long) : BrowsingHistoryUiEvent
    data object ClearAll : BrowsingHistoryUiEvent
    data object Retry : BrowsingHistoryUiEvent
    data object DeletionErrorShown : BrowsingHistoryUiEvent
}
