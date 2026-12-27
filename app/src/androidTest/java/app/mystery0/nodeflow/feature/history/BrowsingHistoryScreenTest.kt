package app.mystery0.nodeflow.feature.history

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import app.mystery0.nodeflow.core.database.NodeFlowDatabase
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.data.history.DefaultBrowsingHistoryRepository
import app.mystery0.nodeflow.domain.history.ClearBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.ObserveBrowsingHistoryUseCase
import app.mystery0.nodeflow.domain.history.RemoveBrowsingHistoryItemUseCase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class BrowsingHistoryScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var database: NodeFlowDatabase
    private lateinit var repository: DefaultBrowsingHistoryRepository
    private val topics = mutableListOf<Long>()
    private val nodes = mutableListOf<String>()

    @Before
    fun showHistory() {
        database = Room.inMemoryDatabaseBuilder(rule.activity, NodeFlowDatabase::class.java).build()
        repository = DefaultBrowsingHistoryRepository(database.browsingHistoryDao())
        runBlocking {
            repository.record(
                Topic(1, "Compose 布局", "/t/1", Node(name = "mobile", title = "移动开发"), User(username = "Alice"), replyCount = 12),
                viewedAtEpochSeconds = 1700000000,
            )
            repository.record(
                Topic(2, "图像处理", "/t/2", Node(name = "photo", title = "摄影"), User(username = "Bob")),
                viewedAtEpochSeconds = 1700000010,
            )
        }
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                val vm = viewModel {
                    BrowsingHistoryViewModel(
                        ObserveBrowsingHistoryUseCase(repository),
                        RemoveBrowsingHistoryItemUseCase(repository),
                        ClearBrowsingHistoryUseCase(repository),
                    )
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                BrowsingHistoryScreen(state, vm::onEvent, {}, topics::add, nodes::add)
            }
        }
        waitForText("Compose 布局")
    }

    @After
    fun close() {
        database.close()
    }

    @Test
    fun rendersNewestFirstAndOpensTopicAndNodeSeparately() {
        val latest = rule.onNodeWithText("图像处理").assertIsDisplayed()
        val older = rule.onNodeWithText("Compose 布局").assertIsDisplayed()
        assertThat(latest.fetchSemanticsNode().boundsInRoot.top).isLessThan(older.fetchSemanticsNode().boundsInRoot.top)
        rule.onNodeWithText("Alice · 浏览于", substring = true).assertIsDisplayed()
        rule.onNodeWithText("12").assertIsDisplayed()
        older.performClick()
        rule.onNodeWithText("摄影").performClick()
        rule.runOnIdle {
            assertThat(topics).containsExactly(1L)
            assertThat(nodes).containsExactly("photo")
        }
    }

    @Test
    fun filterShowsNoMatchesThenHitAndCanBeReset() {
        val field = rule.onNode(hasSetTextAction())
        field.performTextReplacement("未知")
        rule.onNodeWithText("没有找到匹配的记录").assertIsDisplayed()
        rule.onNodeWithText("图像处理").assertDoesNotExist()
        field.performTextReplacement("aLIce")
        rule.onNodeWithText("Compose 布局").assertIsDisplayed()
        rule.onNodeWithText("图像处理").assertDoesNotExist()
        rule.onNodeWithContentDescription("清除筛选").performClick()
        rule.onNodeWithText("图像处理").assertIsDisplayed()
    }

    @Test
    fun deletesOneRecordWithoutOpeningTopic() {
        rule.onNodeWithContentDescription("删除记录：图像处理").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("图像处理")).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Compose 布局").assertIsDisplayed()
        assertThat(runBlocking { repository.observeHistory().first().map { it.topicId } }).containsExactly(1L)
        rule.runOnIdle { assertThat(topics).isEmpty() }
    }

    @Test
    fun clearRequiresConfirmationAndDisablesActionWhenEmpty() {
        val clear = rule.onNodeWithContentDescription("清空")
        clear.performClick()
        rule.onNodeWithText("清空浏览历史？").assertIsDisplayed()
        rule.onNodeWithText("取消").performClick()
        rule.onNodeWithText("确认清空").assertDoesNotExist()
        assertThat(runBlocking { repository.observeCount().first() }).isEqualTo(2)
        clear.performClick()
        rule.onNodeWithText("确认清空").performClick()
        waitForText("暂无浏览历史")
        clear.assertIsNotEnabled()
        assertThat(runBlocking { repository.observeCount().first() }).isEqualTo(0)
    }

    private fun waitForText(text: String) {
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).assertIsDisplayed()
    }
}
