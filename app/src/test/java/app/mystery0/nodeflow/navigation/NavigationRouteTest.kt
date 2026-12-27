package app.mystery0.nodeflow.navigation

import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.link.V2exLink
import app.mystery0.nodeflow.core.model.AccountOverview
import app.mystery0.nodeflow.core.model.AuthSession
import app.mystery0.nodeflow.core.model.DailyCheckIn
import app.mystery0.nodeflow.core.model.PinnedHomeNode
import app.mystery0.nodeflow.core.ui.scrollToTopJumpIndex
import app.mystery0.nodeflow.feature.account.AccountUiState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test

class NavigationRouteTest {
    @Test
    fun settingsPagesHaveStableRootRoutes() {
        assertThat(NodeFlowDestinations.Settings).isEqualTo("settings")
        assertThat(NodeFlowDestinations.SettingsEch).isEqualTo("settings/ech")
        assertThat(NodeFlowDestinations.SettingsContent).isEqualTo("settings/content")
        assertThat(NodeFlowDestinations.SettingsStorage).isEqualTo("settings/storage")
    }

    @Test
    fun search_usesStableRouteName() {
        assertThat(NodeFlowDestinations.Search).isEqualTo("search")
    }

    @Test
    fun browsingHistory_usesStableRouteName() {
        assertThat(NodeFlowDestinations.BrowsingHistory).isEqualTo("browsing-history")
    }

    @Test
    fun navigationRail_startsAt600Dp() {
        assertThat(shouldUseNavigationRail(599.dp)).isFalse()
        assertThat(shouldUseNavigationRail(600.dp)).isTrue()
        assertThat(shouldUseNavigationRail(840.dp)).isTrue()
    }

    @Test
    fun nodeList_usesStableRouteName() {
        assertThat(NodeFlowDestinations.NodeList).isEqualTo("nodes")
    }

    @Test
    fun account_usesStableRouteName() {
        assertThat(NodeFlowDestinations.Account).isEqualTo("account")
    }

    @Test
    fun routeFor_mapsTopicLinkToTopicRoute() {
        // node/member 路由包含 Uri.encode，依赖 Android 运行时，这里只验证 topic 映射
        assertThat(NodeFlowDestinations.routeFor(V2exLink.Topic(1226527)))
            .isEqualTo("topic/1226527")
    }

    @Test
    fun topic_includesReplyFloorWhenProvided() {
        assertThat(NodeFlowDestinations.topic(topicId = 1226527, replyFloor = 18))
            .isEqualTo("topic/1226527?replyFloor=18")
    }

    @Test
    fun messageBottomBarBadgeText_returnsNullWhenLoggedOut() {
        val state = AccountUiState(
            unreadNotificationCount = 8,
        )

        assertThat(messageBottomBarBadgeText(state)).isNull()
    }

    @Test
    fun messageBottomBarBadgeText_returnsNullWhileLoadingUnknownCount() {
        val state = AccountUiState(
            session = loggedInSession(),
            isLoading = true,
        )

        assertThat(messageBottomBarBadgeText(state)).isNull()
    }

    @Test
    fun messageBottomBarBadgeText_returnsBangWhenLoadedCountIsUnavailable() {
        val state = AccountUiState(session = loggedInSession())

        assertThat(messageBottomBarBadgeText(state)).isEqualTo("!")
    }

    @Test
    fun messageBottomBarBadgeText_returnsNullForZeroUnreadCount() {
        val state = AccountUiState(
            session = loggedInSession(),
            unreadNotificationCount = 0,
        )

        assertThat(messageBottomBarBadgeText(state)).isNull()
    }

    @Test
    fun messageBottomBarBadgeText_returnsUnreadCount() {
        val state = AccountUiState(
            session = loggedInSession(),
            unreadNotificationCount = 8,
        )

        assertThat(messageBottomBarBadgeText(state)).isEqualTo("8")
    }

    @Test
    fun messageBottomBarBadgeText_capsLargeUnreadCount() {
        val state = AccountUiState(
            session = loggedInSession(),
            unreadNotificationCount = 100,
        )

        assertThat(messageBottomBarBadgeText(state)).isEqualTo("99+")
    }

    @Test
    fun shouldShowAccountCheckInBadge_returnsTrueWhenLoggedInAndCanCheckIn() {
        val state = AccountUiState(
            session = loggedInSession(),
            overview = AccountOverview(
                checkIn = DailyCheckIn(checkedIn = false, canCheckIn = true),
            ),
        )

        assertThat(shouldShowAccountCheckInBadge(state)).isTrue()
    }

    @Test
    fun shouldShowAccountCheckInBadge_returnsFalseWhenAlreadyCheckedIn() {
        val state = AccountUiState(
            session = loggedInSession(),
            overview = AccountOverview(
                checkIn = DailyCheckIn(checkedIn = true, canCheckIn = false),
            ),
        )

        assertThat(shouldShowAccountCheckInBadge(state)).isFalse()
    }

    @Test
    fun shouldShowAccountCheckInBadge_returnsFalseWhenLoggedOut() {
        val state = AccountUiState(
            overview = AccountOverview(
                checkIn = DailyCheckIn(checkedIn = false, canCheckIn = true),
            ),
        )

        assertThat(shouldShowAccountCheckInBadge(state)).isFalse()
    }

    @Test
    fun shouldShowAccountCheckInBadge_returnsFalseWhenCheckInStateIsUnknown() {
        val state = AccountUiState(session = loggedInSession())

        assertThat(shouldShowAccountCheckInBadge(state)).isFalse()
    }

    @Test
    fun homeBottomBarLabel_usesPinnedNodeTitleWhenAvailable() {
        val pinned = PinnedHomeNode(
            name = "android",
            title = "Android",
            avatarUrl = "https://cdn.v2ex.com/navatar/android_large.png",
        )

        assertThat(homeBottomBarLabel(pinned, "首页")).isEqualTo("Android")
    }

    @Test
    fun homeBottomBarLabel_usesDefaultTextWhenNoPinnedNode() {
        assertThat(homeBottomBarLabel(null, "默认首页")).isEqualTo("默认首页")
    }

    @Test
    fun reselectRoutesOnlyToCurrentListWithoutNavigating() = runTest {
        val requests = TabReselectRequests()
        val navigated = mutableListOf<String>()
        val routes = mapOf(
            NodeFlowDestinations.Home to requests.home,
            NodeFlowDestinations.NodeList to requests.nodes,
            NodeFlowDestinations.Notification to requests.notifications,
        )
        for ((route, events) in routes) {
            repeat(2) { requests.dispatch(route, route, true, navigated::add) }
            assertThat(events.take(2).toList()).hasSize(2)
            for (stream in routes.values) {
                assertThat(withTimeoutOrNull(1) { stream.first() }).isNull()
            }
        }
        assertThat(navigated).isEmpty()
    }

    @Test
    fun changingTabNavigatesAndSignedOutReselectDoesNotQueueForNextLogin() = runTest {
        val requests = TabReselectRequests()
        val navigated = mutableListOf<String>()
        val nodes = NodeFlowDestinations.NodeList
        val home = NodeFlowDestinations.Home
        val messages = NodeFlowDestinations.Notification
        requests.dispatch(nodes, home, true, navigated::add)
        requests.dispatch(home, nodes, true, navigated::add)
        requests.dispatch(nodes, messages, false, navigated::add)
        requests.dispatch(messages, messages, false, navigated::add)
        assertThat(navigated).containsExactly(home, nodes, messages).inOrder()
        for (events in listOf(requests.home, requests.nodes, requests.notifications)) {
            assertThat(withTimeoutOrNull(1) { events.first() }).isNull()
        }
    }

    @Test
    fun scrollToTopOnlyJumpsBeyondFifteenItems() {
        assertThat(scrollToTopJumpIndex(0)).isNull()
        assertThat(scrollToTopJumpIndex(15)).isNull()
        assertThat(scrollToTopJumpIndex(16)).isEqualTo(15)
        assertThat(scrollToTopJumpIndex(500)).isEqualTo(15)
    }

    private fun loggedInSession() = AuthSession(
        cookieHeader = "test-cookie",
        username = "test-user",
    )
}
