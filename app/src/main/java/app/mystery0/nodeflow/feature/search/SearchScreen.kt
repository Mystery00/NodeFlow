package app.mystery0.nodeflow.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.common.toUserMessage
import app.mystery0.nodeflow.core.designsystem.component.EmptyContent
import app.mystery0.nodeflow.core.designsystem.component.ScreenStateContent
import app.mystery0.nodeflow.core.model.SearchQuery
import app.mystery0.nodeflow.core.model.SearchSortMode
import app.mystery0.nodeflow.core.model.SearchTopicHit
import app.mystery0.nodeflow.core.ui.NodeFlowHorizontalRefreshIndicator
import app.mystery0.nodeflow.core.ui.ReplyCountBadge
import app.mystery0.nodeflow.core.ui.formatEpochSeconds
import app.mystery0.nodeflow.core.ui.listContentPadding

@Composable
fun SearchScreen(
    state: SearchUiState,
    onEvent: (SearchUiEvent) -> Unit,
    onBackClick: () -> Unit,
    onTopicClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }
    val historyError = stringResource(R.string.search_history_error)
    LaunchedEffect(state.historyError) {
        if (state.historyError) {
            snackbar.showSnackbar(historyError)
            onEvent(SearchUiEvent.HistoryErrorShown)
        }
    }
    val dispatch: (SearchUiEvent) -> Unit = { event ->
        if (event is SearchUiEvent.SelectRecent || event == SearchUiEvent.Submit) focus.clearFocus()
        onEvent(event)
    }
    Scaffold(
        modifier = modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets)) {
                SearchBarRow(state.input.keyword, dispatch, onBackClick)
                SearchFilters(state.input, dispatch)
            }
        },
    ) { padding ->
        val results = state.results
        if (results == null) {
            RecentSearches(state.recentQueries, dispatch, padding)
        } else {
            key(results) {
                SearchResults(results.collectAsLazyPagingItems(), state.total, padding, onTopicClick)
            }
        }
    }
}

@Composable
private fun SearchBarRow(keyword: String, onEvent: (SearchUiEvent) -> Unit, onBackClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBackClick) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
        }
        OutlinedTextField(
            value = keyword,
            onValueChange = { onEvent(SearchUiEvent.KeywordChanged(it)) },
            modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1) },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onEvent(SearchUiEvent.Submit) }),
            trailingIcon = {
                if (keyword.isNotEmpty()) {
                    IconButton(onClick = { onEvent(SearchUiEvent.KeywordChanged("")) }) {
                        Icon(Icons.Outlined.Clear, stringResource(R.string.auth_clear_input))
                    }
                }
            },
        )
        IconButton(onClick = { onEvent(SearchUiEvent.Submit) }, enabled = keyword.isNotBlank()) {
            Icon(Icons.Outlined.Search, stringResource(R.string.search_submit))
        }
    }
}

private enum class FilterField { Node, Author }

@Composable
private fun SearchFilters(query: SearchQuery, onEvent: (SearchUiEvent) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<FilterField?>(null) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchSortMode.entries.forEach { mode ->
            val selected = query.sort == mode
            val label = when (mode) {
                SearchSortMode.Relevance -> R.string.search_relevance
                SearchSortMode.Latest -> R.string.search_latest
            }
            FilterChip(
                selected = selected,
                onClick = { onEvent(SearchUiEvent.SortChanged(mode)) },
                label = { Text(stringResource(label)) },
                leadingIcon = if (selected) {
                    { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else null,
            )
        }
        FilterField.entries.forEach { field ->
            val node = field == FilterField.Node
            val value = if (node) query.node else query.username
            val title = stringResource(if (node) R.string.search_node else R.string.search_author)
            val selectedLabel = if (node) R.string.search_node_value else R.string.search_author_value
            FilterChip(
                selected = value.isNotEmpty(),
                onClick = { editing = field },
                label = {
                    Text(
                        if (value.isEmpty()) title else stringResource(selectedLabel, value),
                        Modifier.widthIn(max = 180.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
            if (editing == field) {
                var draft by rememberSaveable { mutableStateOf(value) }
                fun applyFilter(text: String) {
                    onEvent(if (node) SearchUiEvent.NodeChanged(text) else SearchUiEvent.AuthorChanged(text))
                    editing = null
                }
                AlertDialog(
                    onDismissRequest = { editing = null },
                    title = { Text(title) },
                    text = {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = {
                                Text(stringResource(if (node) R.string.search_node_hint else R.string.search_author_hint))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { applyFilter(draft) }),
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { applyFilter(draft) }) { Text(stringResource(R.string.search_apply)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { applyFilter("") }) { Text(stringResource(R.string.history_clear)) }
                        TextButton(onClick = { editing = null }) { Text(stringResource(R.string.account_cancel)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun RecentSearches(queries: List<String>, onEvent: (SearchUiEvent) -> Unit, padding: PaddingValues) {
    if (queries.isEmpty()) {
        EmptyContent(stringResource(R.string.search_guide), paddingValues = padding, icon = Icons.Outlined.Search)
        return
    }
    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.search_recent), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onEvent(SearchUiEvent.ClearHistory) }) {
                Text(stringResource(R.string.history_clear))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            queries.forEach { keyword ->
                InputChip(
                    selected = false,
                    onClick = { onEvent(SearchUiEvent.SelectRecent(keyword)) },
                    label = { Text(keyword, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        Icon(
                            Icons.Outlined.Clear,
                            stringResource(R.string.search_remove, keyword),
                            Modifier.clickable { onEvent(SearchUiEvent.RemoveRecent(keyword)) }.size(20.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    results: LazyPagingItems<SearchTopicHit>,
    total: Int?,
    padding: PaddingValues,
    onTopicClick: (Long) -> Unit,
) {
    val refresh = results.loadState.refresh
    ScreenStateContent(
        hasContent = results.itemCount > 0,
        isLoading = refresh is LoadState.Loading,
        errorMessage = (refresh as? LoadState.Error)?.error?.toUserMessage(),
        onRetry = results::retry,
        paddingValues = padding,
        emptyContent = { EmptyContent(stringResource(R.string.search_empty), paddingValues = padding) },
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = padding.listContentPadding(extraBottom = 16.dp),
        ) {
            if (total != null) {
                item {
                    Text(
                        stringResource(R.string.search_count, total),
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            items(results.itemCount, key = { index -> "$index-${results.peek(index)?.topicId}" }) { index ->
                results[index]?.let { hit -> SearchResultRow(hit) { onTopicClick(hit.topicId) } }
            }
            when (val append = results.loadState.append) {
                is LoadState.Loading -> item {
                    NodeFlowHorizontalRefreshIndicator(Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
                }
                is LoadState.Error -> item {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(append.error.toUserMessage(), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = results::retry) { Text(stringResource(R.string.action_retry)) }
                    }
                }
                is LoadState.NotLoading -> Unit
            }
        }
    }
}

@Composable
private fun SearchResultRow(hit: SearchTopicHit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                hit.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (hit.contentExcerpt.isNotEmpty()) {
                Text(
                    hit.contentExcerpt,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val time = formatEpochSeconds(hit.createdAtEpochSeconds)
            val metadata = when {
                time.isEmpty() -> hit.authorUsername
                hit.authorUsername.isEmpty() -> time
                else -> stringResource(R.string.search_metadata, hit.authorUsername, time)
            }
            if (metadata.isNotEmpty()) {
                Text(
                    metadata,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (hit.replyCount > 0) ReplyCountBadge(hit.replyCount)
    }
}
