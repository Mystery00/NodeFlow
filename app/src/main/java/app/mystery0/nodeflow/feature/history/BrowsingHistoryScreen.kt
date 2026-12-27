package app.mystery0.nodeflow.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.component.EmptyContent
import app.mystery0.nodeflow.core.designsystem.component.NodeChip
import app.mystery0.nodeflow.core.designsystem.component.ScreenStateContent
import app.mystery0.nodeflow.core.designsystem.component.UserAvatar
import app.mystery0.nodeflow.core.model.BrowsingHistoryItem
import app.mystery0.nodeflow.core.ui.ReplyCountBadge
import app.mystery0.nodeflow.core.ui.formatEpochSeconds
import app.mystery0.nodeflow.core.ui.listContentPadding
import app.mystery0.nodeflow.core.ui.topicNodeChip

@Composable
fun BrowsingHistoryScreen(
    state: BrowsingHistoryUiState,
    onEvent: (BrowsingHistoryUiEvent) -> Unit,
    onBackClick: () -> Unit,
    onTopicClick: (Long) -> Unit,
    onNodeClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    val snackbar = remember { SnackbarHostState() }
    val deletionError = stringResource(R.string.history_delete_error)
    LaunchedEffect(state.deletionFailed) {
        if (state.deletionFailed) {
            snackbar.showSnackbar(deletionError)
            onEvent(BrowsingHistoryUiEvent.DeletionErrorShown)
        }
    }
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection).imePadding(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.browsing_history)) },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(enabled = state.items.isNotEmpty(), onClick = { confirmClear = true }) {
                        Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.history_clear))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding.listContentPadding(extraBottom = 16.dp))) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { onEvent(BrowsingHistoryUiEvent.QueryChanged(it)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                placeholder = { Text(stringResource(R.string.history_filter), maxLines = 1) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onEvent(BrowsingHistoryUiEvent.QueryChanged("")) }) {
                            Icon(Icons.Outlined.Clear, stringResource(R.string.history_reset_filter))
                        }
                    }
                },
            )
            ScreenStateContent(
                hasContent = state.visibleItems.isNotEmpty(),
                isLoading = state.isLoading,
                errorMessage = if (state.loadFailed) stringResource(R.string.history_load_error) else null,
                onRetry = { onEvent(BrowsingHistoryUiEvent.Retry) },
                emptyContent = {
                    val message = if (state.items.isEmpty()) R.string.history_empty else R.string.history_no_matches
                    EmptyContent(message = stringResource(message))
                },
            ) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.visibleItems, key = { it.topicId }) { item ->
                        HistoryRow(
                            item = item,
                            onClick = { onTopicClick(item.topicId) },
                            onNodeClick = onNodeClick,
                            onRemove = { onEvent(BrowsingHistoryUiEvent.Remove(item.topicId)) },
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onEvent(BrowsingHistoryUiEvent.ClearAll)
                }) {
                    Text(stringResource(R.string.history_clear_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.account_cancel)) }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    item: BrowsingHistoryItem,
    onClick: () -> Unit,
    onNodeClick: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(avatarUrl = item.avatarUrl, username = item.authorUsername, size = 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                topicNodeChip(item.nodeName, item.nodeTitle)?.let { chip ->
                    NodeChip(title = chip.label, onClick = { onNodeClick(chip.nodeName) })
                }
                Text(
                    text = stringResource(R.string.history_metadata, item.authorUsername, formatEpochSeconds(item.viewedAtEpochSeconds)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ReplyCountBadge(item.replyCount)
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.history_remove, item.title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), thickness = 0.5.dp)
}
