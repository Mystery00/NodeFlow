package app.mystery0.nodeflow.data.search

import androidx.paging.Pager
import androidx.paging.PagingConfig
import app.mystery0.nodeflow.core.datastore.SearchHistoryStore
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.domain.search.SearchRepository

class DefaultSearchRepository(
    private val remote: Sov2exRemoteDataSource,
    private val history: SearchHistoryStore,
) : SearchRepository {
    override fun searchTopicsPaging(query: SearchQuery, onTotalKnown: (Int) -> Unit) = Pager(
        config = PagingConfig(
            pageSize = SEARCH_PAGE_SIZE,
            initialLoadSize = SEARCH_PAGE_SIZE,
            enablePlaceholders = false,
        ),
    ) { Sov2exPagingSource(remote, query, onTotalKnown) }.flow

    override fun observeRecentQueries() = history.recentQueries
    override suspend fun recordQuery(query: String) = history.record(query)
    override suspend fun removeQuery(query: String) = history.remove(query)
    override suspend fun clearHistory() = history.clearAll()
}
