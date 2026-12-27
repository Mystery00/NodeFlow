package app.mystery0.nodeflow.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class NodeChipLayout(
    val minHeight: Dp,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
)

fun compactNodeChipLayout(): NodeChipLayout = NodeChipLayout(
    minHeight = 24.dp,
    horizontalPadding = 8.dp,
    verticalPadding = 3.dp,
)

@Composable
fun NodeChip(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactLabelChip(
        title = title,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun CompactLabelChip(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val layout = compactNodeChipLayout()
    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .heightIn(min = layout.minHeight)
                .padding(horizontal = layout.horizontalPadding, vertical = layout.verticalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val chipModifier = modifier.heightIn(min = layout.minHeight)
    val chipShape = RoundedCornerShape(6.dp)
    if (onClick == null) {
        Surface(
            modifier = chipModifier,
            shape = chipShape,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            content = content,
        )
    } else {
        // 让文字决定紧凑标签的布局高度，触摸范围仍由 Compose 自动扩展。
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
                onClick = onClick,
                modifier = chipModifier,
                shape = chipShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                content = content,
            )
        }
    }
}
