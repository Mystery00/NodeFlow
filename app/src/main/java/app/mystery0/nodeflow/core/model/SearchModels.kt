package app.mystery0.nodeflow.core.model

enum class SearchSortMode(val apiValue: String) {
    Relevance("sumup"),
    Latest("created"),
}

data class SearchQuery(
    val keyword: String,
    val sort: SearchSortMode = SearchSortMode.Relevance,
    val node: String = "",
    val username: String = "",
)

data class SearchTopicHit(
    val topicId: Long,
    val title: String,
    val contentExcerpt: String,
    val authorUsername: String,
    val replyCount: Int,
    val createdAtEpochSeconds: Long?,
)

data class SearchPage(
    val total: Int,
    val items: List<SearchTopicHit>,
    val hasMore: Boolean,
    // 偏移量包含缺少有效主题 ID 等被过滤的记录。
    val consumedHits: Int = items.size,
)
