package app.mystery0.nodeflow.core.designsystem.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowMotion

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingContent(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(paddingValues),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingIndicator()
        Spacer(Modifier.height(16.dp))
        Text(text = stringResource(R.string.state_loading), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
fun EmptyContent(
    message: String,
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(),
    icon: ImageVector = Icons.Outlined.Inbox,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
fun SignedOutPromptContent(
    title: String,
    description: String,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(),
    buttonText: String = stringResource(R.string.auth_login),
) {
    Column(
        modifier = modifier.fillMaxSize().padding(paddingValues)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            text = description,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onLoginClick) { Text(buttonText) }
    }
}

private enum class NodeFlowScreenState { Loading, Error, Empty, Content }

/** 只按首屏状态切换，已有内容时刷新、分页或错误提示均沿用同一个列表。 */
@Composable
internal fun ScreenStateContent(
    hasContent: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    paddingValues: PaddingValues = PaddingValues(),
    placeholderLayout: @Composable (@Composable () -> Unit) -> Unit = { it() },
    emptyContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val target = when {
        hasContent -> NodeFlowScreenState.Content
        isLoading -> NodeFlowScreenState.Loading
        errorMessage != null -> NodeFlowScreenState.Error
        else -> NodeFlowScreenState.Empty
    }
    Crossfade(
        targetState = target,
        animationSpec = tween(NodeFlowMotion.STATE_CROSSFADE_DURATION_MS),
        label = "screenState",
    ) { screen ->
        if (screen == NodeFlowScreenState.Content) {
            content()
        } else {
            placeholderLayout {
                when (screen) {
                    NodeFlowScreenState.Loading -> LoadingContent(paddingValues = paddingValues)
                    NodeFlowScreenState.Error -> {
                        // 重试后错误可能已清空，淡出期间仍显示原文。
                        val initialMessage = remember { errorMessage.orEmpty() }
                        ErrorContent(errorMessage ?: initialMessage, onRetry, paddingValues = paddingValues)
                    }
                    NodeFlowScreenState.Empty -> emptyContent()
                    NodeFlowScreenState.Content -> Unit
                }
            }
        }
    }
}
