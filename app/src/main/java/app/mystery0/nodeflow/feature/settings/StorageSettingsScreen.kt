package app.mystery0.nodeflow.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R

@Composable
fun StorageSettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(stringResource(R.string.settings_data), state, onEvent, onBackClick, modifier) {
        SettingsGroup(stringResource(R.string.settings_app_cache)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsDetail(stringResource(R.string.settings_clear_cache_description))
                FilledTonalButton(
                    enabled = !state.isClearingCache,
                    onClick = { onEvent(SettingsUiEvent.ClearCache) },
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    SettingsButtonIcon(Icons.Outlined.DeleteSweep, state.isClearingCache)
                    Text(stringResource(R.string.settings_clear_cache))
                }
            }
        }
        HistoryGroup(
            title = stringResource(R.string.browsing_history),
            summary = stringResource(R.string.settings_history_count, state.browsingHistoryCount),
            enabled = state.browsingHistoryCount > 0 && !state.isClearingHistory,
            question = stringResource(R.string.history_clear_title),
            warning = stringResource(R.string.history_clear_message),
        ) { onEvent(SettingsUiEvent.ClearBrowsingHistory) }
        HistoryGroup(
            title = stringResource(R.string.settings_search_history),
            summary = stringResource(R.string.settings_search_count, state.searchHistoryCount),
            enabled = state.searchHistoryCount > 0 && !state.isClearingSearchHistory,
            question = stringResource(R.string.settings_search_question),
            warning = stringResource(R.string.settings_search_warning),
        ) { onEvent(SettingsUiEvent.ClearSearchHistory) }
    }
}

@Composable
private fun HistoryGroup(
    title: String,
    summary: String,
    enabled: Boolean,
    question: String,
    warning: String,
    onClear: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(title) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { SettingsDetail(summary) }
            OutlinedButton(onClick = { confirming = true }, enabled = enabled) {
                Text(stringResource(R.string.history_clear))
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(question) },
            text = { Text(warning) },
            confirmButton = {
                TextButton(
                    enabled = enabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirming = false
                        onClear()
                    },
                ) { Text(stringResource(R.string.history_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.account_cancel)) }
            },
        )
    }
}
