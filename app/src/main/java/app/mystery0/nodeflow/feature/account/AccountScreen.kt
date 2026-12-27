package app.mystery0.nodeflow.feature.account

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.component.EmptyContent
import app.mystery0.nodeflow.core.designsystem.component.ScreenStateContent
import app.mystery0.nodeflow.core.designsystem.component.SignedOutPromptContent
import app.mystery0.nodeflow.core.ui.NodeFlowPullToRefreshBox
import app.mystery0.nodeflow.core.ui.rememberRefreshErrorSnackbar

@Composable
fun AccountScreen(
    state: AccountUiState,
    onEvent: (AccountUiEvent) -> Unit,
    onSettingsClick: () -> Unit,
    onLoginClick: () -> Unit,
    onFavoriteTopicsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBrowsingHistoryClick: () -> Unit = {},
) {
    val context = LocalContext.current
    var showLogoutConfirmation by rememberSaveable(state.session.username) { mutableStateOf(false) }
    LaunchedEffect(state.isLoggedIn) {
        if (!state.isLoggedIn) showLogoutConfirmation = false
    }
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            onEvent(AccountUiEvent.ToastShown)
        }
    }
    val refreshErrorHost = rememberRefreshErrorSnackbar(
        state.errorMessage.takeIf { state.isLoggedIn && state.user != null },
    ) { onEvent(AccountUiEvent.Retry) }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(refreshErrorHost) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.account_title)) },
                actions = {
                    if (state.isLoggedIn) {
                        IconButton(enabled = !state.isLoading, onClick = { onEvent(AccountUiEvent.Refresh) }) {
                            Icon(Icons.Outlined.Refresh, stringResource(R.string.favorites_refresh))
                        }
                    }
                },
            )
        },
    ) { padding ->
        NodeFlowPullToRefreshBox(
            isRefreshing = state.isLoggedIn && state.user != null && state.isLoading,
            onRefresh = { onEvent(AccountUiEvent.Refresh) },
            indicatorTopPadding = padding.calculateTopPadding(),
            enabled = state.isLoggedIn && state.user != null,
            modifier = Modifier.fillMaxSize(),
        ) {
            ScreenStateContent(
                hasContent = state.isLoggedIn && state.user != null,
                isLoading = state.isLoggedIn && state.isLoading,
                errorMessage = state.errorMessage.takeIf { state.isLoggedIn },
                onRetry = { onEvent(AccountUiEvent.Retry) },
                placeholderLayout = { placeholder ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        Box(Modifier.weight(1f)) { placeholder() }
                        AccountMenu(state.isLoggedIn, onFavoriteTopicsClick, onBrowsingHistoryClick, onSettingsClick)
                    }
                },
                emptyContent = {
                    if (state.isLoggedIn) {
                        EmptyContent(message = stringResource(R.string.account_no_profile))
                    } else {
                        SignedOutPromptContent(
                            title = stringResource(R.string.account_signed_out),
                            description = stringResource(R.string.account_login_description),
                            onLoginClick = onLoginClick,
                            buttonText = stringResource(R.string.favorites_login),
                        )
                    }
                },
            ) {
                if (!state.isLoggedIn || state.user == null) return@ScreenStateContent
                Column(
                    modifier = Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(padding)
                        .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    AccountProfileHeader(user = state.user)
                    if (state.overview != null || state.activityPercent != null) {
                        AccountOverviewCard(
                            overview = state.overview ?: app.mystery0.nodeflow.core.model.AccountOverview(),
                            activityPercent = state.activityPercent,
                            isCheckingIn = state.isCheckingIn,
                            onCheckInClick = { onEvent(AccountUiEvent.CheckIn) },
                        )
                    }
                    AccountMenu(true, onFavoriteTopicsClick, onBrowsingHistoryClick, onSettingsClick)
                    OutlinedButton(
                        onClick = { showLogoutConfirmation = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.account_logout))
                    }
                }
            }
        }
    }
    if (showLogoutConfirmation && state.isLoggedIn) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmation = false },
            title = { Text(stringResource(R.string.account_logout_title)) },
            text = { Text(stringResource(R.string.account_logout_description)) },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirmation = false
                    onEvent(AccountUiEvent.Logout)
                }) {
                    Text(stringResource(R.string.account_logout_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmation = false }) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }
}

@Composable
private fun AccountMenu(
    showFavorites: Boolean,
    onFavoriteTopicsClick: () -> Unit,
    onBrowsingHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            if (showFavorites) {
                AccountMenuItem(stringResource(R.string.favorite_topics), Icons.Outlined.StarBorder, onFavoriteTopicsClick)
                AccountMenuDivider()
            }
            AccountMenuItem(stringResource(R.string.browsing_history), Icons.Outlined.History, onBrowsingHistoryClick)
            AccountMenuDivider()
            AccountMenuItem(stringResource(R.string.account_settings), Icons.Outlined.Settings, onSettingsClick)
        }
    }
}

@Composable
private fun AccountMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    )
}

@Composable
private fun AccountMenuItem(title: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        content = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}
