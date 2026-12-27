package app.mystery0.nodeflow.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.mystery0.nodeflow.BuildConfig
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.core.ui.formatEpochSeconds

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onEvent(SettingsUiEvent.MessageShown)
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.account_settings)) },
                navigationIcon = {
                    onBackClick?.let {
                        IconButton(onClick = it) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSectionTitle(stringResource(R.string.settings_appearance))
            ListItem(
                content = { Text(stringResource(R.string.settings_dark_mode)) },
                supportingContent = {
                    SettingsChoiceGroup {
                        ThemeMode.entries.forEach { mode ->
                            SettingsChoiceChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { onEvent(SettingsUiEvent.ThemeModeChanged(mode)) },
                                label = stringResource(mode.labelId),
                            )
                        }
                    }
                },
            )
            HorizontalDivider()
            ListItem(
                content = { Text(stringResource(R.string.settings_dynamic_color)) },
                supportingContent = { Text(stringResource(R.string.settings_dynamic_color_description)) },
                trailingContent = {
                    Switch(
                        checked = state.settings.dynamicColor,
                        onCheckedChange = { onEvent(SettingsUiEvent.DynamicColorChanged(it)) },
                    )
                },
            )
            HorizontalDivider()
            SettingsSectionTitle(stringResource(R.string.settings_network))
            EchSettings(state, onEvent)
            HorizontalDivider()
            SettingsSectionTitle(stringResource(R.string.settings_browsing))
            var showAddImageHostDialog by remember { mutableStateOf(false) }
            ListItem(
                content = { Text(stringResource(R.string.settings_custom_image_host)) },
                supportingContent = {
                    Text(stringResource(R.string.settings_custom_image_host_description))
                },
                trailingContent = {
                    Button(
                        onClick = { showAddImageHostDialog = true },
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.action_add))
                    }
                },
            )
            state.settings.customImageHosts.forEach { host ->
                ListItem(
                    content = { Text(host) },
                    trailingContent = {
                        IconButton(
                            onClick = { onEvent(SettingsUiEvent.RemoveCustomImageHost(host)) },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.settings_delete_host, host),
                            )
                        }
                    },
                )
            }
            if (showAddImageHostDialog) {
                AddImageHostDialog(
                    onConfirm = { input ->
                        onEvent(SettingsUiEvent.AddCustomImageHost(input))
                        showAddImageHostDialog = false
                    },
                    onDismiss = { showAddImageHostDialog = false },
                )
            }
            HorizontalDivider()
            ListItem(
                content = { Text(stringResource(R.string.settings_reply_image_host)) },
                supportingContent = {
                    val selected = state.imageHostDescriptors.firstOrNull {
                        it.id.value == state.settings.replyImageHost
                    }
                    Column {
                        if (selected == null) {
                            Text(stringResource(R.string.settings_image_host_unknown))
                        } else if (!selected.enabled) {
                            Text(stringResource(R.string.settings_image_host_disabled_manual))
                        }
                        SettingsChoiceGroup {
                            state.imageHostDescriptors.forEach { descriptor ->
                                SettingsChoiceChip(
                                    selected = descriptor.id.value == state.settings.replyImageHost,
                                    onClick = {
                                        onEvent(SettingsUiEvent.ReplyImageHostChanged(descriptor.id.value))
                                    },
                                    label = descriptor.displayName,
                                )
                            }
                        }
                    }
                },
            )
            HorizontalDivider()
            ListItem(
                content = { Text(stringResource(R.string.settings_member_tags)) },
                supportingContent = {
                    val syncedText = state.memberTagSyncedAtEpochSeconds
                        ?.let { stringResource(R.string.settings_last_sync, formatEpochSeconds(it)) }
                        ?: stringResource(R.string.settings_not_synced)
                    Text(stringResource(R.string.settings_member_tags_description, syncedText))
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            enabled = !state.isSyncingMemberTags,
                            onClick = { onEvent(SettingsUiEvent.SyncMemberTags) },
                        ) {
                            val label = if (state.isSyncingMemberTags) R.string.settings_syncing else R.string.settings_sync
                            Text(stringResource(label))
                        }
                        Switch(
                            checked = state.settings.showMemberTags,
                            onCheckedChange = {
                                onEvent(SettingsUiEvent.MemberTagVisibilityChanged(it))
                            },
                        )
                    }
                },
            )
            HorizontalDivider()
            SettingsSectionTitle(stringResource(R.string.settings_notifications))
            val context = LocalContext.current
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    onEvent(SettingsUiEvent.NotificationReminderChanged(true))
                }
            }
            ListItem(
                content = { Text(stringResource(R.string.settings_reminder)) },
                supportingContent = { Text(stringResource(R.string.settings_reminder_description)) },
                trailingContent = {
                    Switch(
                        checked = state.settings.notificationReminder,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                } else {
                                    onEvent(SettingsUiEvent.NotificationReminderChanged(true))
                                }
                            } else {
                                onEvent(SettingsUiEvent.NotificationReminderChanged(false))
                            }
                        },
                    )
                },
            )
            HorizontalDivider()
            SettingsSectionTitle(stringResource(R.string.settings_data))
            ListItem(
                content = { Text(stringResource(R.string.settings_clear_cache)) },
                supportingContent = { Text(stringResource(R.string.settings_clear_cache_description)) },
                trailingContent = {
                    Button(
                        enabled = !state.isClearingCache,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        onClick = { onEvent(SettingsUiEvent.ClearCache) },
                    ) {
                        Icon(
                            Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        val label = if (state.isClearingCache) R.string.settings_clearing else R.string.settings_clear
                        Text(stringResource(label))
                    }
                },
            )
            HorizontalDivider()
            SettingsSectionTitle(stringResource(R.string.settings_about))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
                Text(stringResource(R.string.settings_description))
                Text(stringResource(R.string.settings_open_source))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_license),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddImageHostDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_add_host)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_add_host_description))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    placeholder = { Text("example.com") },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = input.isNotBlank(),
                onClick = { onConfirm(input) },
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.account_cancel)) }
        },
    )
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SettingsChoiceGroup(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun SettingsChoiceChip(selected: Boolean, onClick: () -> Unit, label: String) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
            }
        } else null,
    )
}

private val ThemeMode.labelId: Int
    get() = when (this) {
        ThemeMode.System -> R.string.settings_theme_system
        ThemeMode.Light -> R.string.settings_theme_light
        ThemeMode.Dark -> R.string.settings_theme_dark
    }
