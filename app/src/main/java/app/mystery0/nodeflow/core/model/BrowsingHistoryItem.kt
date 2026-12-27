package app.mystery0.nodeflow.core.model

data class BrowsingHistoryItem(
    val topicId: Long,
    val title: String,
    val nodeName: String,
    val nodeTitle: String,
    val authorUsername: String,
    val avatarUrl: String?,
    val replyCount: Int,
    val viewedAtEpochSeconds: Long,
)
