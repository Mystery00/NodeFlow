package app.mystery0.nodeflow.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.ui.formatEpochSeconds

@Composable
fun ContentSettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    var adding by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_browsing), state, onEvent, onBackClick, modifier) {
        SettingsGroup(stringResource(R.string.settings_reply_image_host)) {
            Column(Modifier.padding(12.dp)) {
                val selected = state.imageHostDescriptors.find { it.id.value == settings.replyImageHost }
                if (selected?.enabled != true) {
                    val warning = if (selected == null) R.string.settings_image_host_unknown
                    else R.string.settings_image_host_disabled_manual
                    Text(stringResource(warning), color = MaterialTheme.colorScheme.error)
                }
                SettingsChoices {
                    state.imageHostDescriptors.forEach { host ->
                        SettingsChoiceChip(host == selected, host.displayName) {
                            onEvent(SettingsUiEvent.ReplyImageHostChanged(host.id.value))
                        }
                    }
                }
            }
        }
        SettingsGroup {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsLabel(stringResource(R.string.settings_custom_image_host))
                    Button(
                        onClick = { adding = true },
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                    ) {
                        SettingsButtonIcon(Icons.Outlined.Add)
                        Text(stringResource(R.string.action_add))
                    }
                }
                SettingsDetail(stringResource(R.string.settings_custom_image_host_description))
            }
            settings.customImageHosts.forEach { host ->
                SettingsDivider()
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(host, Modifier.weight(1f))
                    IconButton(onClick = { onEvent(SettingsUiEvent.RemoveCustomImageHost(host)) }) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.settings_delete_host, host))
                    }
                }
            }
        }
        SettingsGroup {
            SettingsSwitch(
                title = stringResource(R.string.settings_member_tags),
                detail = stringResource(R.string.settings_member_tags_description),
                checked = settings.showMemberTags,
                onChange = { onEvent(SettingsUiEvent.MemberTagVisibilityChanged(it)) },
            )
            SettingsDivider()
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsDetail(
                    state.memberTagSyncedAtEpochSeconds?.let {
                        stringResource(R.string.settings_last_sync, formatEpochSeconds(it))
                    } ?: stringResource(R.string.settings_not_synced),
                )
                TextButton(
                    enabled = !state.isSyncingMemberTags,
                    onClick = { onEvent(SettingsUiEvent.SyncMemberTags) },
                ) {
                    Text(stringResource(if (state.isSyncingMemberTags) R.string.settings_syncing else R.string.settings_sync))
                }
            }
        }
    }
    if (adding) {
        var input by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.settings_add_host)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_add_host_description))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.settings_host_example)) },
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = input.isNotBlank(), onClick = {
                    onEvent(SettingsUiEvent.AddCustomImageHost(input))
                    adding = false
                }) { Text(stringResource(R.string.action_add)) }
            },
            dismissButton = {
                TextButton(onClick = { adding = false }) { Text(stringResource(R.string.account_cancel)) }
            },
        )
    }
}
