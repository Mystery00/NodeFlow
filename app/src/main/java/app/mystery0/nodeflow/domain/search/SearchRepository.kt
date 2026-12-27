package app.mystery0.nodeflow.domain.search

import androidx.paging.PagingData
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchTopicHit
import kotlinx.coroutines.flow.Flow

interface SearchRepository {
    fun searchTopicsPaging(
        query: SearchQuery,
        onTotalKnown: (Int) -> Unit = {},
    ): Flow<PagingData<SearchTopicHit>>

    fun observeRecentQueries(): Flow<List<String>>
    suspend fun recordQuery(query: String)
    suspend fun removeQuery(query: String)
    suspend fun clearHistory()
}
