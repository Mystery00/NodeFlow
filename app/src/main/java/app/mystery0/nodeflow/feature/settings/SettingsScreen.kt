package app.mystery0.nodeflow.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.mystery0.nodeflow.BuildConfig
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.domain.settings.EchStatus

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
    onEchClick: () -> Unit,
    onContentClick: () -> Unit,
    onStorageClick: () -> Unit,
) {
    val settings = state.settings
    SettingsPage(stringResource(R.string.account_settings), state, onEvent, onBackClick, modifier) {
        SettingsGroup(stringResource(R.string.settings_appearance)) {
            Column(Modifier.padding(16.dp)) {
                SettingsLabel(stringResource(R.string.settings_dark_mode), Icons.Outlined.DarkMode)
                SettingsChoices {
                    ThemeMode.entries.forEach { mode ->
                        SettingsChoiceChip(settings.themeMode == mode, stringResource(mode.labelId)) {
                            onEvent(SettingsUiEvent.ThemeModeChanged(mode))
                        }
                    }
                }
            }
            SettingsDivider()
            SettingsSwitch(
                title = stringResource(R.string.settings_dynamic_color),
                detail = stringResource(R.string.settings_dynamic_color_description),
                icon = Icons.Outlined.Palette,
                checked = settings.dynamicColor,
                onChange = { onEvent(SettingsUiEvent.DynamicColorChanged(it)) },
            )
        }
        SettingsGroup(stringResource(R.string.settings_network)) {
            SettingsLink(Icons.Outlined.Shield, stringResource(R.string.settings_ech), onEchClick) {
                EchSummary(state)
            }
        }
        SettingsGroup(stringResource(R.string.settings_browsing)) {
            val host = state.imageHostDescriptors.find { it.id.value == settings.replyImageHost }
            SettingsLink(
                Icons.Outlined.PhotoLibrary,
                stringResource(R.string.settings_content_link),
                onContentClick,
                stringResource(
                    R.string.settings_content_summary,
                    host?.displayName ?: stringResource(R.string.settings_unknown_host),
                    settings.customImageHosts.size,
                    stringResource(if (settings.showMemberTags) R.string.settings_on else R.string.settings_off),
                ),
            )
        }
        SettingsGroup(stringResource(R.string.settings_notifications)) {
            NotificationReminder(settings.notificationReminder, onEvent)
            SettingsDivider()
            SettingsLink(
                Icons.Outlined.Storage,
                stringResource(R.string.settings_data),
                onStorageClick,
                stringResource(R.string.settings_data_summary, state.browsingHistoryCount, state.searchHistoryCount),
            )
        }
        SettingsGroup(stringResource(R.string.settings_about)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                SettingsDetail(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
                Text(stringResource(R.string.settings_description))
                SettingsDetail(stringResource(R.string.settings_open_source))
                SettingsDetail(stringResource(R.string.settings_license))
            }
            SettingsDivider()
            val uriHandler = LocalUriHandler.current
            val privacyUrl = stringResource(R.string.settings_privacy_url)
            SettingsLink(Icons.Outlined.PrivacyTip, stringResource(R.string.settings_privacy), {
                runCatching { uriHandler.openUri(privacyUrl) }
            })
        }
    }
}

@Composable
private fun EchSummary(state: SettingsUiState) {
    val snapshot = state.echSnapshot
    val colors = MaterialTheme.colorScheme
    val node = snapshot.activeNode
    when {
        !state.settings.echEnabled -> SettingsBadge(stringResource(R.string.settings_off), colors.surfaceContainerHighest)
        snapshot.testing -> SettingsBadge(stringResource(R.string.settings_testing))
        snapshot.status == EchStatus.Unavailable ->
            SettingsBadge(stringResource(R.string.settings_unavailable), colors.errorContainer)
        node != null -> SettingsBadge(
            listOfNotNull(node.colo, stringResource(R.string.settings_latency, node.latencyMs))
                .joinToString(stringResource(R.string.settings_separator)),
            colors.primaryContainer,
        )
        else -> SettingsBadge(stringResource(R.string.settings_on))
    }
}

@Composable
private fun NotificationReminder(enabled: Boolean, onEvent: (SettingsUiEvent) -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onEvent(SettingsUiEvent.NotificationReminderChanged(true))
    }
    SettingsSwitch(
        title = stringResource(R.string.settings_reminder),
        detail = stringResource(R.string.settings_reminder_description),
        icon = Icons.Outlined.Notifications,
        checked = enabled,
        onChange = { checked ->
            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onEvent(SettingsUiEvent.NotificationReminderChanged(checked))
            }
        },
    )
}

private val ThemeMode.labelId: Int
    get() = when (this) {
        ThemeMode.System -> R.string.settings_theme_system
        ThemeMode.Light -> R.string.settings_theme_light
        ThemeMode.Dark -> R.string.settings_theme_dark
    }
