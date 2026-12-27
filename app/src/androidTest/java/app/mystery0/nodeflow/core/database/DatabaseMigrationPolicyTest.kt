package app.mystery0.nodeflow.core.database

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import app.mystery0.nodeflow.core.database.entity.ReplyDraftEntity
import app.mystery0.nodeflow.core.database.entity.TopicEntity
import app.mystery0.nodeflow.core.database.entity.toTopic
import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.data.history.DefaultBrowsingHistoryRepository
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication

/** 使用生产 DI 配置验证持久化策略；数据库位于独立临时目录，不接触应用数据库。 */
class DatabaseMigrationPolicyTest {
    private lateinit var context: Context
    private lateinit var directory: File

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        directory = File(target.cacheDir, "database-policy-${UUID.randomUUID()}")
        check(directory.mkdirs())
        context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String): File = File(directory, name)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
                SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, errorHandler: DatabaseErrorHandler?): SQLiteDatabase =
                SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name).path, factory, errorHandler)
            override fun deleteDatabase(name: String): Boolean = SQLiteDatabase.deleteDatabase(getDatabasePath(name))
        }
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun currentSchemaPreservesDraftAfterReopen() = runBlocking {
        withProductionDatabase { database ->
            database.replyDraftDao().upsertDraft(sampleDraft())
        }
        withProductionDatabase { database ->
            val draft = database.replyDraftDao().draft(42L)
            assertThat(draft?.draft?.content).isEqualTo("待发送的回复")
            assertThat(draft?.draft?.selectionStart).isEqualTo(2)
        }
    }

    @Test
    fun migrationFrom1To2PreservesDraftAndTopicsAndCreatesHistory() = runBlocking {
        // 从 androidTest 资产中的 1.json 建库，升级则只使用生产模块注册的迁移。
        val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NodeFlowDatabase::class.java)
        val path = context.getDatabasePath(DATABASE_NAME).absolutePath
        helper.createDatabase(path, 1).use { db ->
            assertThat(db.version).isEqualTo(1)
            db.execSQL("INSERT INTO reply_drafts VALUES (42, '待发送的回复', 2, 2, 1)")
            db.execSQL(
                """INSERT INTO topics VALUES (
                    42, '旧主题', '/t/42', 'dev', '开发', 'Alice', '/avatar.png', 8,
                    100, 150, 'Bob', 1, 5, '正文', '<p>正文</p>', 200000
                )""",
            )
        }
        val topic = TopicEntity(
            id = 42, title = "旧主题", url = "/t/42", nodeName = "dev", nodeTitle = "开发",
            authorName = "Alice", authorAvatarUrl = "/avatar.png", replyCount = 8,
            createdAtEpochSeconds = 100, lastTouchedAtEpochSeconds = 150, lastReplyBy = "Bob",
            isPinned = true, votes = 5, content = "正文", contentRendered = "<p>正文</p>", cachedAtEpochMillis = 200000,
        )
        withProductionDatabase { database ->
            assertThat(database.openHelper.writableDatabase.version).isEqualTo(2)
            assertThat(database.replyDraftDao().draft(42)?.draft).isEqualTo(sampleDraft())
            assertThat(database.topicDao().topic(42)).isEqualTo(topic)

            val dao = database.browsingHistoryDao()
            val repository = DefaultBrowsingHistoryRepository(dao)
            assertThat(repository.observeCount().first()).isEqualTo(0)
            repository.record(topic.toTopic(), 10)
            repository.record(topic.toTopic().copy(title = "新标题", replyCount = 9), 30)
            assertThat(repository.observeHistory().first()).containsExactly(
                BrowsingHistoryItem(42, "新标题", "dev", "开发", "Alice", "/avatar.png", 9, 30),
            )
            val updated = dao.observeAll().first().single()
            val lower = updated.copy(topicId = 41, avatarUrl = null)
            val higher = updated.copy(topicId = 43)
            dao.upsert(lower)
            dao.upsert(updated.copy(topicId = 99, viewedAtEpochSeconds = 20))
            dao.recordAndTrim(higher, limit = 3)
            assertThat(dao.observeAll().first()).containsExactly(higher, updated, lower).inOrder()
            dao.trimToLimit(2)
            assertThat(dao.observeAll().first()).containsExactly(higher, updated).inOrder()
            repository.remove(43)
            assertThat(dao.observeAll().first()).containsExactly(updated)
            repository.clearAll()
            assertThat(dao.observeCount().first()).isEqualTo(0)
            assertThat(database.topicDao().topic(42)).isEqualTo(topic)
            assertThat(database.replyDraftDao().draft(42)?.draft).isEqualTo(sampleDraft())
        }
    }

    @Test
    fun recordingBeyondLimitKeepsNewestFiveHundredAcrossReopen() = runBlocking {
        withProductionDatabase { database ->
            val repository = DefaultBrowsingHistoryRepository(database.browsingHistoryDao())
            val topic = Topic(1, "示例", "/t/1", Node(name = "dev", title = "开发"), User(username = "Alice"))
            database.withTransaction {
                for (id in 1L..500L) repository.record(topic.copy(id = id), viewedAtEpochSeconds = id)
            }
            // 先重访最早的主题，再新增一条，应该淘汰第二条。
            repository.record(topic, viewedAtEpochSeconds = 501)
            repository.record(topic.copy(id = 501), viewedAtEpochSeconds = 502)
        }
        withProductionDatabase { database ->
            val history = database.browsingHistoryDao().observeAll().first()
            assertThat(history.map { it.topicId })
                .containsExactlyElementsIn(listOf(501L, 1L) + (500L downTo 3L)).inOrder()
        }
    }

    @Test
    fun missingDowngradeMigrationRejectsOpenAndPreservesDraft() = runBlocking {
        withProductionDatabase { database ->
            database.replyDraftDao().upsertDraft(sampleDraft())
        }
        // 模拟由更新版本写入的数据库；不修改生产版本或 schema。
        SQLiteDatabase.openDatabase(context.getDatabasePath(DATABASE_NAME).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.version = 3
        }

        val failure = runCatching {
            withProductionDatabase { database ->
                database.replyDraftDao().draft(42L)
            }
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(IllegalStateException::class.java)

        SQLiteDatabase.openDatabase(context.getDatabasePath(DATABASE_NAME).path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            assertThat(database.version).isEqualTo(3)
            database.rawQuery("SELECT content FROM reply_drafts WHERE topicId = 42", null).use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.getString(0)).isEqualTo("待发送的回复")
            }
        }
    }

    private suspend fun withProductionDatabase(block: suspend (NodeFlowDatabase) -> Unit) {
        val application = koinApplication {
            androidContext(context)
            modules(databaseModule)
        }
        val database = application.koin.get<NodeFlowDatabase>()
        try {
            block(database)
        } finally {
            database.close()
            application.close()
        }
    }

    private fun sampleDraft() = ReplyDraftEntity(
        topicId = 42L,
        content = "待发送的回复",
        selectionStart = 2,
        selectionEnd = 2,
        updatedAtEpochMillis = 1L,
    )

    private companion object {
        const val DATABASE_NAME = "nodeflow.db"
    }
}
