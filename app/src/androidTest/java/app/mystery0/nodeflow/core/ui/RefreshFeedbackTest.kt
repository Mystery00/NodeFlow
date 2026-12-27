package app.mystery0.nodeflow.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import app.mystery0.nodeflow.core.common.NodeFlowException
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.*
import app.mystery0.nodeflow.feature.favorites.FavoriteTopicsScreen
import app.mystery0.nodeflow.feature.favorites.FavoriteTopicsUiState
import app.mystery0.nodeflow.feature.home.*
import app.mystery0.nodeflow.feature.node.*
import app.mystery0.nodeflow.feature.notification.NotificationScreen
import app.mystery0.nodeflow.feature.notification.NotificationUiEvent
import app.mystery0.nodeflow.feature.profile.*
import app.mystery0.nodeflow.feature.topicdetail.TopicDetailScreen
import app.mystery0.nodeflow.feature.topicdetail.TopicDetailUiState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Rule
import org.junit.Test

class RefreshFeedbackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val error = "刷新失败，请重试"
    private val node = Node(name = "test", title = "测试节点")
    private val topic = Topic(1, "保留的主题", "https://example.invalid/t/1", node, User(username = "tester"))

    @Test fun profileShowsRefreshFailureWithExistingUser() {
        show {
            ProfileScreen(ProfileUiState(username = "tester", isLoading = false,
                user = User(username = "tester"), errorMessage = error), {}, {}, {}, {})
        }
        rule.onNodeWithText(error).assertIsDisplayed()
    }

    @Test fun nodeListShowsRefreshFailureWithExistingNodes() {
        show {
            NodeListScreen(NodeListUiState(isLoading = false, errorMessage = error,
                planes = listOf(NodePlane("test", "测试分组", nodes = listOf(node)))), {}, {})
        }
        rule.onNodeWithText(error).assertIsDisplayed()
    }

    @Test fun homeShowsRefreshFailureWithExistingTopics() {
        show { HomeScreen(HomeUiState(), failedTopics().collectAsLazyPagingItems(), {}, {}, {}) }
        rule.onNodeWithText("保留的主题").assertIsDisplayed()
        rule.onNodeWithText(error).assertIsDisplayed()
    }

    @Test fun nodeShowsRefreshFailureWithExistingTopics() {
        show { NodeScreen(NodeUiState(), failedTopics().collectAsLazyPagingItems(), {}, {}, {}, {}, {}) }
        rule.onNodeWithText("保留的主题").assertIsDisplayed()
        rule.onNodeWithText(error).assertIsDisplayed()
    }

    @Test fun notificationsShowRefreshFailureWithExistingItems() {
        show {
            val flow = remember { flowOf(PagingData.from(listOf(Notification(1, User(username = "tester"),
                "回复", 1, "保留的主题", relativeTime = "刚刚")), failedStates())) }
            NotificationScreen(flow.collectAsLazyPagingItems(), {}, {}, { _, _ -> })
        }
        rule.onNodeWithText("保留的主题").assertIsDisplayed()
        rule.onNodeWithText(error).assertIsDisplayed()
    }

    @Test fun homePullDownRefreshesOnceAndSettles() {
        val events = mutableListOf<HomeUiEvent>()
        val idle = LoadState.NotLoading(endOfPaginationReached = true)
        val topics = flowOf(PagingData.from(listOf(topic), LoadStates(idle, idle, idle)))
        show { HomeScreen(HomeUiState(), topics.collectAsLazyPagingItems(), events::add, {}, {}) }
        rule.onNodeWithText(topic.title).assertIsDisplayed()
        val refresh = rule.onNodeWithContentDescription("刷新")
        refresh.assertIsEnabled()
        rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        refresh.assertIsNotDisplayed()
        pullDownList(appBarCollapsed = true)
        rule.runOnIdle { assertThat(events).containsExactly(HomeUiEvent.Refresh) }
        rule.onNodeWithContentDescription("刷新").assertIsDisplayed()
        rule.onNode(progress).assertDoesNotExist()
    }

    @Test fun nodeListPullDownRefreshesOnceAndSettles() {
        val events = mutableListOf<NodeListUiEvent>()
        val state = mutableStateOf(
            NodeListUiState(
                isLoading = false,
                planes = listOf(NodePlane("test", "测试分组", nodes = listOf(node))),
            ),
        )
        show {
            NodeListScreen(state.value, { event ->
                events.add(event)
                if (event == NodeListUiEvent.Refresh) state.value = state.value.copy(isRefreshing = true)
            }, {})
        }
        pullDownList()
        rule.runOnIdle { assertThat(events).containsExactly(NodeListUiEvent.Refresh) }
        rule.onNode(progress).assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = false) }
        rule.onNodeWithContentDescription("刷新").assertIsDisplayed()
        rule.onNode(progress).assertDoesNotExist()
    }

    @Test fun initialLoadingFadesIntoErrorAndRetryReachesEmpty() {
        val state = mutableStateOf(NodeListUiState())
        val events = mutableListOf<NodeListUiEvent>()
        show { NodeListScreen(state.value, events::add, {}) }
        rule.onNode(SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate,
        )).assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle { state.value = NodeListUiState(isLoading = false, errorMessage = error) }
        rule.mainClock.advanceTimeBy(96)
        rule.onNodeWithText("正在加载").assertIsDisplayed()
        rule.onNodeWithText(error).assertIsDisplayed()
        rule.mainClock.autoAdvance = true
        rule.onNode(progress).assertDoesNotExist()
        rule.onNodeWithText("重试").performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(NodeListUiEvent.Retry)
            state.value = NodeListUiState()
        }
        rule.onNodeWithText("正在加载").assertIsDisplayed()
        rule.runOnIdle { state.value = NodeListUiState(isLoading = false) }
        rule.onNodeWithText("暂无节点").assertIsDisplayed()
        rule.onNode(progress).assertDoesNotExist()
    }

    @Test fun nodeReselectExpandsBarAndReturnsToSearchWithoutRefreshing() {
        val requests = Channel<Unit>(Channel.UNLIMITED)
        val flow = requests.receiveAsFlow()
        val events = mutableListOf<NodeListUiEvent>()
        val state = mutableStateOf(NodeListUiState(isLoading = false, planes = List(50) {
            NodePlane("plane$it", "分组$it", nodes = listOf(node))
        }))
        show { NodeListScreen(state.value, events::add, {}, reselectEvents = flow) }
        val list = rule.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(90)
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = true) }
        rule.onNodeWithText("分组30").assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = false) }
        list.performTouchInput { swipeUp() }
        rule.onNodeWithContentDescription("刷新").assertIsNotDisplayed()
        rule.onNodeWithText("搜索节点").assertIsNotDisplayed()
        rule.runOnIdle { requests.trySend(Unit) }
        rule.onNodeWithText("搜索节点").assertIsDisplayed()
        rule.onNodeWithContentDescription("刷新").assertIsDisplayed()
        rule.runOnIdle { assertThat(events).isEmpty() }
    }

    @Test fun notificationReselectReturnsToFirstItemWithoutRefreshing() {
        val requests = Channel<Unit>(Channel.UNLIMITED)
        val flow = requests.receiveAsFlow()
        val events = mutableListOf<NotificationUiEvent>()
        val messages = flowOf(PagingData.from(List(100) {
            Notification(it.toLong(), User(username = "tester"), "回复", 1, "主题$it", relativeTime = "刚刚")
        }))
        show {
            NotificationScreen(messages.collectAsLazyPagingItems(), events::add, {}, { _, _ -> }, reselectEvents = flow)
        }
        rule.onNodeWithText("主题0").assertIsDisplayed()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(80)
        rule.onNodeWithText("主题0").assertIsNotDisplayed()
        rule.runOnIdle { requests.trySend(Unit) }
        rule.onNodeWithText("主题0").assertIsDisplayed()
        rule.runOnIdle { assertThat(events).isEmpty() }
    }

    @Test fun favoriteLoginPromptSeparatesDescriptionAndClickableButton() {
        var clicks = 0
        val topics = flowOf(PagingData.empty<Topic>())
        show {
            FavoriteTopicsScreen(
                state = FavoriteTopicsUiState(),
                topics = topics.collectAsLazyPagingItems(),
                onEvent = {},
                onBackClick = {},
                onLoginClick = { clicks++ },
                onTopicClick = {},
                onNodeClick = {},
            )
        }
        val description = rule.onNodeWithText("登录后可以查看收藏的帖子").fetchSemanticsNode()
        val login = rule.onNodeWithText("登录")
        assertThat(login.fetchSemanticsNode().boundsInRoot.top).isGreaterThan(description.boundsInRoot.bottom)
        login.performClick()
        rule.runOnIdle { assertThat(clicks).isEqualTo(1) }
    }

    @Test fun shortPullReboundsWithoutRefreshing() {
        val events = mutableListOf<ProfileUiEvent>()
        val state = ProfileUiState(username = "tester", isLoading = false, user = User(username = "tester"))
        show { ProfileScreen(state, events::add, {}, {}, {}) }
        val distance = with(rule.density) { 60.dp.toPx() }
        rule.onNode(hasScrollToIndexAction()).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + distance)
        }
        rule.runOnIdle { assertThat(events).isEmpty() }
        rule.onNode(progress).assertDoesNotExist()
    }

    @Test fun profilePullDownShowsProgressUntilRefreshCompletes() {
        val events = mutableListOf<ProfileUiEvent>()
        val state = mutableStateOf(
            ProfileUiState(username = "tester", isLoading = false, user = User(username = "tester")),
        )
        show {
            ProfileScreen(state.value, { event ->
                events.add(event)
                if (event == ProfileUiEvent.Refresh) state.value = state.value.copy(isRefreshing = true)
            }, {}, {}, {})
        }
        rule.onNode(progress).assertDoesNotExist()
        pullDownList()
        rule.runOnIdle { assertThat(events).containsExactly(ProfileUiEvent.Refresh) }
        rule.onNode(progress).assertIsDisplayed()
        rule.onNodeWithText("编辑标签").assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = false) }
        rule.onNode(progress).assertDoesNotExist()
    }

    private val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private fun pullDownList(appBarCollapsed: Boolean = false) {
        rule.onNode(hasScrollToIndexAction()).performTouchInput {
            // 横屏时避开顶部栏，收起状态则留足展开顶栏的拖动距离。
            swipeDown(startY = height * (if (appBarCollapsed) 0.15f else 0.38f), endY = height * 0.96f)
        }
    }

    @Test fun listRefreshExposesProgressSemantics() {
        show { NodeFlowPullToRefreshBox(true, {}, 0.dp) {} }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
    }

    @Test fun horizontalRefreshExposesProgressSemantics() {
        show { NodeFlowHorizontalRefreshIndicator() }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
    }

    @Test fun profileShowsJoinDateAndDispatchesTagEdit() {
        val events = mutableListOf<ProfileUiEvent>()
        val joined = java.time.LocalDate.of(2020, 6, 2).atStartOfDay(java.time.ZoneId.systemDefault())
        val user = User(username = "tester", createdAtEpochSeconds = joined.toEpochSecond())
        val state = ProfileUiState(username = user.username, isLoading = false, user = user)
        show { ProfileScreen(state, events::add, {}, {}, {}) }
        rule.onNodeWithText("加入时间：2020-06-02").assertIsDisplayed()
        rule.onNodeWithText("编辑标签").assertIsDisplayed().performClick()
        rule.runOnIdle { assertThat(events).containsExactly(ProfileUiEvent.EditMemberTags) }
    }

    @Test fun profileRefreshKeepsContentAndStopsProgressAfterCompletion() {
        val state = mutableStateOf(ProfileUiState(username = "tester", isLoading = false,
            user = User(username = "tester"), isRefreshing = true))
        show { ProfileScreen(state.value, {}, {}, {}, {}) }
        rule.onNodeWithText("编辑标签").assertIsDisplayed()
        rule.onNodeWithContentDescription("刷新").assertIsNotEnabled()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = false) }
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertDoesNotExist()
    }

    @Test fun topicRefreshAndErrorAreBelowAppBar() {
        val state = mutableStateOf(TopicDetailUiState(isLoading = false, isRefreshing = true,
            detail = TopicDetail(topic, "", "", emptyList())))
        show { TopicDetailScreen(state.value, {}, {}, {}, {}) }
        val appBarBottom = rule.onNodeWithContentDescription("刷新").fetchSemanticsNode().boundsInRoot.bottom
        val progress = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        progress.assertIsDisplayed()
        assertThat(progress.fetchSemanticsNode().boundsInRoot.top).isAtLeast(appBarBottom)
        rule.runOnIdle { state.value = state.value.copy(isRefreshing = false, errorMessage = error) }
        rule.onNodeWithText(error).assertIsDisplayed()
        assertThat(rule.onNodeWithText(error).fetchSemanticsNode().boundsInRoot.top).isAtLeast(appBarBottom)
    }

    @Test fun profileRefreshErrorRetryDispatchesEvent() {
        val events = mutableListOf<ProfileUiEvent>()
        show { ProfileScreen(ProfileUiState(username = "tester", isLoading = false,
            user = User(username = "tester"), errorMessage = error), events::add, {}, {}, {}) }
        rule.onNodeWithText("重试").performClick()
        rule.runOnIdle { assertThat(events).containsExactly(ProfileUiEvent.Retry) }
    }

    private fun failedStates() = LoadStates(
        LoadState.Error(NodeFlowException(NodeFlowException.Kind.Network, error)),
        LoadState.NotLoading(true), LoadState.NotLoading(true),
    )

    @Composable private fun failedTopics() = remember { flowOf(PagingData.from(listOf(topic), failedStates())) }
    private fun show(content: @Composable () -> Unit) {
        rule.setContent { NodeFlowTheme(AppSettings()) { content() } }
    }
}
