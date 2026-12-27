package app.mystery0.nodeflow.core.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val MAX_ANIMATED_ITEMS = 15

internal fun scrollToTopJumpIndex(firstVisibleIndex: Int): Int? =
    MAX_ANIMATED_ITEMS.takeIf { firstVisibleIndex > it }

internal suspend fun LazyListState.smoothScrollToTop() {
    scrollToTopJumpIndex(firstVisibleItemIndex)?.let { scrollToItem(it) }
    animateScrollToItem(0)
}

internal suspend fun TopAppBarState.animateExpand() {
    if (heightOffset == 0f) return
    animate(
        initialValue = heightOffset,
        targetValue = 0f,
        animationSpec = tween(NodeFlowMotion.APP_BAR_EXPAND_DURATION_MS, easing = NodeFlowMotion.EmphasizedDecelerate),
    ) { offset, _ -> heightOffset = offset }
}

@Composable
internal fun TabReselectEffect(
    events: Flow<Unit>,
    listState: LazyListState,
    topBar: TopAppBarState,
    onReselect: () -> Unit = {},
) {
    val currentOnReselect by rememberUpdatedState(onReselect)
    LaunchedEffect(events, listState, topBar) {
        events.collectLatest {
            currentOnReselect()
            coroutineScope {
                launch { topBar.animateExpand() }
                // 列表可能被手势抢占，仅取消本次滚动，保留后续重选事件的收集。
                if (listState.layoutInfo.totalItemsCount > 0) {
                    launch { listState.smoothScrollToTop() }
                }
            }
        }
    }
}
