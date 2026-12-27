package app.mystery0.nodeflow.testing

import androidx.paging.PagingData
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchTopicHit
import app.mystery0.nodeflow.domain.search.SearchRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class FakeSearchRepository(initial: List<String> = emptyList()) : SearchRepository {
    val queries = mutableListOf<SearchQuery>()
    val totals = mutableListOf<(Int) -> Unit>()
    val records = mutableListOf<String>()
    private val history = MutableStateFlow(initial)

    override fun searchTopicsPaging(query: SearchQuery, onTotalKnown: (Int) -> Unit) =
        flowOf(PagingData.empty<SearchTopicHit>()).also {
            queries += query
            totals += onTotalKnown
        }

    override fun observeRecentQueries() = history

    override suspend fun recordQuery(query: String) {
        records += query
        history.value = listOf(query) + (history.value - query)
    }

    override suspend fun removeQuery(query: String) {
        history.value -= query
    }

    override suspend fun clearHistory() {
        history.value = emptyList()
    }
}
