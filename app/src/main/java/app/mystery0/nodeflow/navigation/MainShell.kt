package app.mystery0.nodeflow.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.paging.compose.collectAsLazyPagingItems
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowMotion
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.PinnedHomeNode
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.ui.LocalRailInsets
import app.mystery0.nodeflow.feature.account.AccountScreen
import app.mystery0.nodeflow.feature.account.AccountUiState
import app.mystery0.nodeflow.feature.account.AccountViewModel
import app.mystery0.nodeflow.feature.home.HomeScreen
import app.mystery0.nodeflow.feature.home.HomeViewModel
import app.mystery0.nodeflow.feature.node.NodeListScreen
import app.mystery0.nodeflow.feature.node.NodeListViewModel
import app.mystery0.nodeflow.feature.notification.NotificationScreen
import app.mystery0.nodeflow.feature.notification.NotificationSignedOutScreen
import app.mystery0.nodeflow.feature.notification.NotificationViewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import org.koin.androidx.compose.koinViewModel

@Composable
fun MainShell(
    settings: AppSettings,
    onTopicClick: (Topic) -> Unit,
    onNodeClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onNotificationTopicClick: (Long, Int?) -> Unit,
    onSettingsClick: () -> Unit,
    onFavoriteTopicsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onBrowsingHistoryClick: () -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route
    val reselectRequests = remember { TabReselectRequests() }
    val accountViewModel: AccountViewModel = koinViewModel()
    val accountState by accountViewModel.uiState.collectAsStateWithLifecycle()

    MainShellLayout(
        currentRoute = currentRoute,
        pinnedHomeNode = settings.pinnedHomeNode,
        messageBadgeText = messageBottomBarBadgeText(accountState),
        showAccountCheckInBadge = shouldShowAccountCheckInBadge(accountState),
        onDestinationClick = { route ->
            reselectRequests.dispatch(currentRoute, route, accountState.isLoggedIn) {
                navController.navigateTopLevel(it)
            }
        },
        modifier = modifier,
    ) { hostModifier ->
        NavHost(
            navController = navController,
            startDestination = NodeFlowDestinations.Home,
            modifier = hostModifier,
            // 一级 Tab 仅做淡入淡出，预测性返回显式关闭转场，
            // 避免从其他 Tab 返回首页时回退到 Navigation 默认的缩放动画。
            enterTransition = { fadeIn(tween(NodeFlowMotion.TAB_ENTER_DURATION_MS)) },
            exitTransition = { fadeOut(tween(NodeFlowMotion.TAB_EXIT_DURATION_MS)) },
            popEnterTransition = { fadeIn(tween(NodeFlowMotion.TAB_ENTER_DURATION_MS)) },
            popExitTransition = { fadeOut(tween(NodeFlowMotion.TAB_EXIT_DURATION_MS)) },
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None },
        ) {
            composable(NodeFlowDestinations.Home) {
                val viewModel: HomeViewModel = koinViewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val topics = viewModel.topics.collectAsLazyPagingItems()
                HomeScreen(
                    state = state,
                    topics = topics,
                    onEvent = viewModel::onEvent,
                    onTopicClick = onTopicClick,
                    onNodeClick = onNodeClick,
                    onSearchClick = onSearchClick,
                    homeReselectEvents = reselectRequests.home,
                )
            }
            composable(NodeFlowDestinations.NodeList) {
                val viewModel: NodeListViewModel = koinViewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                NodeListScreen(
                    reselectEvents = reselectRequests.nodes,
                    state = state,
                    onEvent = viewModel::onEvent,
                    onNodeClick = onNodeClick,
                )
            }
            composable(NodeFlowDestinations.Notification) {
                if (accountState.isLoggedIn) {
                    val viewModel: NotificationViewModel = koinViewModel()
                    val notifications = viewModel.notifications.collectAsLazyPagingItems()
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    NotificationScreen(
                        reselectEvents = reselectRequests.notifications,
                        uiState = uiState,
                        notifications = notifications,
                        onEvent = viewModel::onEvent,
                        onUserClick = onUserClick,
                        onTopicClick = onNotificationTopicClick,
                    )
                } else {
                    NotificationSignedOutScreen(onLoginClick = onLoginClick)
                }
            }
            composable(NodeFlowDestinations.Account) {
                AccountScreen(
                    state = accountState,
                    onEvent = accountViewModel::onEvent,
                    onSettingsClick = onSettingsClick,
                    onFavoriteTopicsClick = onFavoriteTopicsClick,
                    onBrowsingHistoryClick = onBrowsingHistoryClick,
                    onLoginClick = onLoginClick,
                )
            }
        }
    }
}

fun rootNavHostPadding(scaffoldPadding: PaddingValues): PaddingValues = PaddingValues(
    bottom = scaffoldPadding.calculateBottomPadding(),
)

internal fun shouldUseNavigationRail(maxWidth: Dp): Boolean = maxWidth >= 600.dp

private data class MainDestination(
    val route: String,
    val label: String,
    val icon: @Composable (selected: Boolean) -> Unit,
)

@Composable
internal fun MainShellLayout(
    currentRoute: String?,
    pinnedHomeNode: PinnedHomeNode?,
    messageBadgeText: String?,
    showAccountCheckInBadge: Boolean,
    onDestinationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val destinations = listOf(
        MainDestination(NodeFlowDestinations.Home, homeBottomBarLabel(pinnedHomeNode, stringResource(R.string.nav_home))) { selected ->
            HomeBottomBarIcon(pinnedHomeNode, selected)
        },
        MainDestination(NodeFlowDestinations.NodeList, stringResource(R.string.nav_nodes)) { selected ->
            Icon(if (selected) Icons.Filled.AccountTree else Icons.Outlined.AccountTree, contentDescription = null)
        },
        MainDestination(NodeFlowDestinations.Notification, stringResource(R.string.nav_notifications)) { selected ->
            BadgedBox(badge = { messageBadgeText?.let { Badge { Text(it) } } }) {
                Icon(if (selected) Icons.Filled.Notifications else Icons.Outlined.Notifications, contentDescription = null)
            }
        },
        MainDestination(NodeFlowDestinations.Account, stringResource(R.string.account_title)) { selected ->
            BadgedBox(badge = { if (showAccountCheckInBadge) Badge { Text("!") } }) {
                Icon(if (selected) Icons.Filled.Person else Icons.Outlined.Person, contentDescription = null)
            }
        },
    )
    BoxWithConstraints(modifier.fillMaxSize()) {
        val useRail = shouldUseNavigationRail(maxWidth)
        val noInsets = WindowInsets(0, 0, 0, 0)
        val railInsets = if (useRail) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else noInsets
        Scaffold(
            contentWindowInsets = noInsets,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        destinations.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = { onDestinationClick(item.route) },
                                icon = { item.icon(currentRoute == item.route) },
                                label = { DestinationLabel(item.label) },
                            )
                        }
                    }
                }
            },
        ) { paddingValues ->
            Row(Modifier.fillMaxSize()) {
                if (useRail) {
                    NodeFlowNavigationRail(destinations, currentRoute, onDestinationClick)
                }
                // 侧栏占用的宽度由 Row 分配，子页面仍负责底部系统栏。
                val navHostPadding = rootNavHostPadding(paddingValues)
                CompositionLocalProvider(LocalRailInsets provides railInsets) {
                    content(
                        Modifier.weight(1f)
                            .padding(navHostPadding)
                            .consumeWindowInsets(navHostPadding)
                            .consumeWindowInsets(railInsets),
                    )
                }
            }
        }
    }
}

@Composable
private fun NodeFlowNavigationRail(
    destinations: List<MainDestination>,
    currentRoute: String?,
    onDestinationClick: (String) -> Unit,
) {
    NavigationRail(
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        // 矮横屏或大字体下仍能滚动到最后一个入口。
        Column(
            modifier = Modifier.width(80.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            destinations.forEach { item ->
                NavigationRailItem(
                    selected = currentRoute == item.route,
                    onClick = { onDestinationClick(item.route) },
                    icon = { item.icon(currentRoute == item.route) },
                    label = { DestinationLabel(item.label) },
                )
            }
        }
    }
}

@Composable
private fun DestinationLabel(label: String) {
    Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun HomeBottomBarIcon(pinnedHomeNode: PinnedHomeNode?, selected: Boolean) {
    val avatarUrl = pinnedHomeNode?.avatarUrl?.takeIf { it.isNotBlank() }
    if (avatarUrl == null) {
        Icon(
            imageVector = when {
                pinnedHomeNode == null -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                selected -> Icons.Filled.AccountTree
                else -> Icons.Outlined.AccountTree
            },
            contentDescription = null,
        )
    } else {
        AsyncImage(
            model = avatarUrl,
            contentDescription = null,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    }
}

fun homeBottomBarLabel(pinnedHomeNode: PinnedHomeNode?, defaultLabel: String): String =
    pinnedHomeNode?.title?.takeIf { it.isNotBlank() }
        ?: pinnedHomeNode?.name?.takeIf { it.isNotBlank() }
        ?: defaultLabel

internal class TabReselectRequests {
    // 转场期间两个目的地可能同时在收集，分开排队以免另一页消费当前页的事件。
    private val homeRequests = Channel<Unit>(Channel.UNLIMITED)
    private val nodeRequests = Channel<Unit>(Channel.UNLIMITED)
    private val notificationRequests = Channel<Unit>(Channel.UNLIMITED)

    val home: Flow<Unit> = homeRequests.receiveAsFlow()
    val nodes: Flow<Unit> = nodeRequests.receiveAsFlow()
    val notifications: Flow<Unit> = notificationRequests.receiveAsFlow()

    fun dispatch(current: String?, target: String, isLoggedIn: Boolean, navigate: (String) -> Unit) {
        if (current != target) {
            navigate(target)
            return
        }
        val requests = when (target) {
            NodeFlowDestinations.Home -> homeRequests
            NodeFlowDestinations.NodeList -> nodeRequests
            NodeFlowDestinations.Notification -> if (isLoggedIn) notificationRequests else return
            else -> return
        }
        check(requests.trySend(Unit).isSuccess)
    }
}

fun messageBottomBarBadgeText(state: AccountUiState): String? {
    if (!state.isLoggedIn) return null
    val count = state.unreadNotificationCount
    return when {
        count == null && state.isLoading -> null
        count == null -> "!"
        count <= 0 -> null
        count > 99 -> "99+"
        else -> count.toString()
    }
}

fun shouldShowAccountCheckInBadge(state: AccountUiState): Boolean =
    state.isLoggedIn && state.overview?.checkIn?.canCheckIn == true

private fun androidx.navigation.NavController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(NodeFlowDestinations.Home) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
