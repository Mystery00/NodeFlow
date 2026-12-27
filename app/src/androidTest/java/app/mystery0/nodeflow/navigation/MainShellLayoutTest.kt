package app.mystery0.nodeflow.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.core.ui.listContentPadding
import app.mystery0.nodeflow.feature.home.HomeScreen
import app.mystery0.nodeflow.feature.home.HomeUiEvent
import app.mystery0.nodeflow.feature.home.HomeUiState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

class MainShellLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun narrowWindowPlacesNavigationBelowHost() {
        showShell(widthDp = 400)
        val host = rule.onNodeWithTag("host").fetchSemanticsNode().boundsInRoot
        val home = rule.onNodeWithText("首页").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val account = rule.onNodeWithText("我的").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val body = rule.onNodeWithTag("body").fetchSemanticsNode().boundsInRoot
        assertThat(body.bottom).isEqualTo(host.bottom)
        assertThat(home.top).isAtLeast(host.bottom)
        assertThat(account.left).isAtLeast(home.right)
        checkDestinations()
    }

    @Test fun wideWindowPlacesNavigationBesideHost() {
        showShell(widthDp = 720)
        val host = rule.onNodeWithTag("host").fetchSemanticsNode().boundsInRoot
        val home = rule.onNodeWithText("首页").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val account = rule.onNodeWithText("我的").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val body = rule.onNodeWithTag("body").fetchSemanticsNode().boundsInRoot
        assertThat(body.left).isEqualTo(host.left)
        assertThat(host.bottom - body.bottom).isWithin(1f).of(bottomInset.toFloat())
        assertThat(home.right).isAtMost(host.left)
        assertThat(account.top).isAtLeast(home.bottom)
        checkDestinations()
    }

    @Test fun tappingSelectedHomeExpandsBarReturnsToTopAndRefreshesOnce() {
        val requests = TabReselectRequests()
        val events = mutableListOf<HomeUiEvent>()
        val home = NodeFlowDestinations.Home
        val node = Node(name = "test", title = "测试节点")
        val idle = LoadState.NotLoading(endOfPaginationReached = true)
        val items = List(80) {
            Topic(it.toLong(), "主题$it", "https://example.invalid/t/$it", node, User(username = "tester"))
        }
        val topics = MutableStateFlow(PagingData.from(items, LoadStates(idle, idle, idle)))
        rule.setContent {
            NodeFlowTheme(AppSettings()) {
                MainShellLayout(
                    currentRoute = home,
                    pinnedHomeNode = null,
                    messageBadgeText = null,
                    showAccountCheckInBadge = false,
                    onDestinationClick = { requests.dispatch(home, it, true, clicks::add) },
                ) { modifier ->
                    HomeScreen(
                        HomeUiState(), topics.collectAsLazyPagingItems(), events::add, {}, {},
                        modifier = modifier,
                        homeReselectEvents = requests.home,
                    )
                }
            }
        }
        rule.onNodeWithText("主题0").assertIsDisplayed()
        val refresh = rule.onNodeWithContentDescription("刷新")
        refresh.assertIsEnabled()
        val list = rule.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(40)
        list.performTouchInput { swipeUp() }
        rule.onNodeWithText("主题0").assertIsNotDisplayed()
        rule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()
        rule.onNodeWithText("首页").assertIsSelected().performClick()
        rule.onNodeWithText("主题0").assertIsDisplayed()
        rule.onNodeWithContentDescription("刷新").assertIsDisplayed()
        rule.runOnIdle {
            assertThat(clicks).isEmpty()
            assertThat(events).containsExactly(HomeUiEvent.Refresh)
            topics.value = PagingData.from(items, LoadStates(LoadState.Loading, idle, idle))
        }
        refresh.assertIsNotEnabled()
        list.performScrollToIndex(40)
        rule.onNodeWithText("主题0").assertIsNotDisplayed()
        rule.onNodeWithText("首页").performClick()
        rule.onNodeWithText("主题0").assertIsDisplayed()
        rule.runOnIdle {
            assertThat(clicks).isEmpty()
            assertThat(events).containsExactly(HomeUiEvent.Refresh)
        }
    }

    private var bottomInset = 0
    private val clicks = mutableListOf<String>()

    private fun checkDestinations() {
        rule.onNodeWithText("99+", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("!", useUnmergedTree = true).assertIsDisplayed()
        listOf("首页", "节点", "消息", "我的").forEach { rule.onNodeWithText(it).performClick() }
        rule.runOnIdle {
            assertThat(clicks).containsExactly(
                NodeFlowDestinations.Home, NodeFlowDestinations.NodeList,
                NodeFlowDestinations.Notification, NodeFlowDestinations.Account,
            ).inOrder()
        }
    }

    private fun showShell(widthDp: Int) {
        rule.setContent {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // 使用实际像素宽度模拟窗口，避免强制宽度使导航项被裁到屏幕外。
                val density = Density(constraints.maxWidth.toFloat() / widthDp)
                CompositionLocalProvider(LocalDensity provides density) {
                    NodeFlowTheme(AppSettings()) {
                        MainShellLayout(
                            currentRoute = NodeFlowDestinations.Home,
                            pinnedHomeNode = null,
                            messageBadgeText = "99+",
                            showAccountCheckInBadge = true,
                            onDestinationClick = clicks::add,
                        ) { modifier ->
                            bottomInset = WindowInsets.safeDrawing.getBottom(density)
                            Scaffold(modifier.fillMaxSize().testTag("host")) { padding ->
                                Box(
                                    Modifier.fillMaxSize()
                                        .padding(padding.listContentPadding(extraBottom = 0.dp))
                                        .testTag("body"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
