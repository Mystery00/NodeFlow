package app.mystery0.nodeflow.feature.home

import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.res.stringResource
import app.mystery0.nodeflow.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import app.mystery0.nodeflow.core.common.toUserMessage
import app.mystery0.nodeflow.core.designsystem.component.EmptyContent
import app.mystery0.nodeflow.core.designsystem.component.ScreenStateContent
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.ui.NodeFlowHorizontalRefreshIndicator
import app.mystery0.nodeflow.core.ui.NodeFlowPullToRefreshBox
import app.mystery0.nodeflow.core.ui.TabReselectEffect
import app.mystery0.nodeflow.core.ui.TopicListItem
import app.mystery0.nodeflow.core.ui.listContentPadding
import app.mystery0.nodeflow.core.ui.rememberRefreshErrorSnackbar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun HomeScreen(
    state: HomeUiState,
    topics: LazyPagingItems<Topic>,
    onEvent: (HomeUiEvent) -> Unit,
    onTopicClick: (Topic) -> Unit,
    onNodeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    homeReselectEvents: Flow<Unit> = emptyFlow(),
    onSearchClick: () -> Unit = {},
) {
    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(topAppBarState)
    val listState = rememberLazyListState()
    TabReselectEffect(homeReselectEvents, listState, topAppBarState) {
        if (topics.loadState.refresh !is LoadState.Loading) onEvent(HomeUiEvent.Refresh)
    }
    val refreshErrorHost = rememberRefreshErrorSnackbar(
        (topics.loadState.refresh as? LoadState.Error)?.error?.toUserMessage()
            .takeIf { topics.itemCount > 0 },
    ) { topics.retry() }
    Scaffold(
        snackbarHost = { SnackbarHost(refreshErrorHost) },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(state.title) },
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search_topics))
                    }
                    IconButton(
                        enabled = topics.loadState.refresh !is LoadState.Loading,
                        onClick = { onEvent(HomeUiEvent.Refresh) },
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        val refreshState = topics.loadState.refresh
        ScreenStateContent(
            hasContent = topics.itemCount > 0,
            isLoading = refreshState is LoadState.Loading,
            errorMessage = (refreshState as? LoadState.Error)?.error?.toUserMessage(),
            onRetry = { onEvent(HomeUiEvent.Retry) },
            paddingValues = paddingValues,
            emptyContent = {
                EmptyContent(message = "暂无主题", paddingValues = paddingValues)
            },
        ) {
            TopicList(
                topics = topics,
                isRefreshing = refreshState is LoadState.Loading,
                onRetry = { topics.retry() },
                onTopicClick = onTopicClick,
                onNodeClick = onNodeClick,
                onRefresh = { onEvent(HomeUiEvent.Refresh) },
                contentPadding = paddingValues,
                listState = listState,
            )
        }
    }
}

@Composable
private fun TopicList(
    topics: LazyPagingItems<Topic>,
    isRefreshing: Boolean,
    onRetry: () -> Unit,
    onTopicClick: (Topic) -> Unit,
    onNodeClick: (String) -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
    listState: LazyListState,
) {
    NodeFlowPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        indicatorTopPadding = contentPadding.calculateTopPadding(),
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding.listContentPadding(extraBottom = 16.dp),
        ) {
            items(
                count = topics.itemCount,
                key = { index -> topics.peek(index)?.id ?: "home-topic-placeholder-$index" },
            ) { index ->
                topics[index]?.let { topic ->
                    TopicListItem(
                        topic = topic,
                        onClick = { onTopicClick(topic) },
                        onNodeClick = onNodeClick,
                    )
                }
            }
            when (val appendState = topics.loadState.append) {
                is LoadState.Loading -> item(key = "home-topics-append-loading") {
                    NodeFlowHorizontalRefreshIndicator(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
                is LoadState.Error -> item(key = "home-topics-append-error") {
                    AppendErrorContent(
                        message = appendState.error.toUserMessage(),
                        onRetry = onRetry,
                    )
                }
                is LoadState.NotLoading -> Unit
            }
        }
    }
}

@Composable
private fun AppendErrorContent(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onRetry) {
            Text("重试")
        }
    }
}
