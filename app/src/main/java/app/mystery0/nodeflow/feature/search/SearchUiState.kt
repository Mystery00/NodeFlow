package app.mystery0.nodeflow.feature.search

import androidx.paging.PagingData
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchTopicHit
import kotlinx.coroutines.flow.Flow

data class SearchUiState(
    val input: SearchQuery = SearchQuery(""),
    val recentQueries: List<String> = emptyList(),
    val results: Flow<PagingData<SearchTopicHit>>? = null,
    val total: Int? = null,
    val historyError: Boolean = false,
)
