package app.mystery0.nodeflow.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `browsing_history` (" +
                "`topicId` INTEGER NOT NULL, `title` TEXT NOT NULL, `nodeName` TEXT NOT NULL, " +
                "`nodeTitle` TEXT NOT NULL, `authorUsername` TEXT NOT NULL, `avatarUrl` TEXT, " +
                "`replyCount` INTEGER NOT NULL, `viewedAtEpochSeconds` INTEGER NOT NULL, PRIMARY KEY(`topicId`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_browsing_history_viewedAtEpochSeconds` " +
                "ON `browsing_history` (`viewedAtEpochSeconds`)",
        )
    }
}
