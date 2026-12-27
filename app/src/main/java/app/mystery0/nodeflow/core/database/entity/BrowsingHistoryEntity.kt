package app.mystery0.nodeflow.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "browsing_history", indices = [Index(value = ["viewedAtEpochSeconds"])])
data class BrowsingHistoryEntity(
    @PrimaryKey val topicId: Long,
    val title: String,
    val nodeName: String,
    val nodeTitle: String,
    val authorUsername: String,
    val avatarUrl: String?,
    val replyCount: Int,
    val viewedAtEpochSeconds: Long,
)
