package app.mystery0.nodeflow.feature.search

import app.mystery0.nodeflow.core.model.SearchSortMode

sealed interface SearchUiEvent {
    data class KeywordChanged(val value: String) : SearchUiEvent
    data object Submit : SearchUiEvent
    data class SortChanged(val sort: SearchSortMode) : SearchUiEvent
    data class NodeChanged(val value: String) : SearchUiEvent
    data class AuthorChanged(val value: String) : SearchUiEvent
    data class SelectRecent(val keyword: String) : SearchUiEvent
    data class RemoveRecent(val keyword: String) : SearchUiEvent
    data object ClearHistory : SearchUiEvent
    data object HistoryErrorShown : SearchUiEvent
}
