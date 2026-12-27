package app.mystery0.nodeflow.data.search

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.mystery0.nodeflow.core.common.NodeFlowException
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchTopicHit

class Sov2exPagingSource(
    private val remote: Sov2exRemoteDataSource,
    private val query: SearchQuery,
    private val onTotalKnown: (Int) -> Unit,
) : PagingSource<Int, SearchTopicHit>() {
    override fun getRefreshKey(state: PagingState<Int, SearchTopicHit>): Int? = null

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SearchTopicHit> {
        val from = params.key ?: 0
        return try {
            val page = remote.search(query, from, params.loadSize)
            onTotalKnown(page.total)
            LoadResult.Page(
                data = page.items,
                prevKey = null,
                nextKey = if (page.hasMore) from + page.consumedHits else null,
            )
        } catch (error: NodeFlowException) {
            LoadResult.Error(error)
        }
    }
}
