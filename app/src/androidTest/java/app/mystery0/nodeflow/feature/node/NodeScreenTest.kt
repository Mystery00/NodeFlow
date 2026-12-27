package app.mystery0.nodeflow.feature.node

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.User
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test

class NodeScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val node = Node(name = "create", title = "分享创造", header = " ", avatarUrl = "")
    private val state = mutableStateOf(NodeUiState(nodeName = node.name, node = node))
    private val events = mutableListOf<NodeUiEvent>()

    private fun show(count: Int) {
        val idle = LoadState.NotLoading(endOfPaginationReached = true)
        val topics = flowOf(PagingData.from(List(count) {
            Topic(it.toLong(), "主题 $it", "/t/$it", Node(name = "create", title = ""), User(username = "author"))
        }, LoadStates(idle, idle, idle)))
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                NodeScreen(state.value, topics.collectAsLazyPagingItems(), events::add, {}, {}, {}, {})
            }
        }
        rule.onNodeWithText("主题 0").assertIsDisplayed()
    }

    @Test
    fun hidesRedundantChipAndEmptyHeaderButShowsDescription() {
        show(1)
        rule.onAllNodesWithText("分享创造", useUnmergedTree = true).assertCountEquals(1)
        rule.onNodeWithText("create", useUnmergedTree = true).assertDoesNotExist()
        rule.runOnIdle { state.value = state.value.copy(node = node.copy(header = "展示作品")) }
        rule.onNodeWithText("展示作品").assertIsDisplayed()
        rule.onAllNodesWithText("分享创造", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun scrollCollapsesAndReverseScrollRestoresBar() {
        show(60)
        val list = rule.onNode(hasScrollToIndexAction())
        val refresh = rule.onNodeWithContentDescription("刷新")
        repeat(2) { list.performTouchInput { swipeUp() } }
        refresh.assertIsNotDisplayed()
        list.performTouchInput { swipeDown(height * 0.3f, height * 0.5f, 500) }
        refresh.assertIsDisplayed()
        rule.onNodeWithText("主题 0").assertIsNotDisplayed()
        rule.runOnIdle { assertThat(events).isEmpty() }
    }

    @Test
    fun pullAtTopTriggersRefreshOnce() {
        show(1)
        val refresh = rule.onNodeWithContentDescription("刷新")
        refresh.assertIsEnabled()
        val list = rule.onNode(hasScrollToIndexAction())
        list.performTouchInput { swipeUp() }
        refresh.assertIsNotDisplayed()
        list.performTouchInput { swipeDown(startY = height * 0.15f, endY = height * 0.96f) }
        refresh.assertIsDisplayed()
        rule.runOnIdle { assertThat(events).containsExactly(NodeUiEvent.Refresh) }
    }
}
