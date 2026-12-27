package app.mystery0.nodeflow.core.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

// asPaddingValues 读取的是窗口原始值，需排除侧栏已避让的部分。
internal val LocalRailInsets = staticCompositionLocalOf { WindowInsets(0, 0, 0, 0) }

@Composable
internal fun PaddingValues.listContentPadding(
    extraBottom: Dp,
    top: Dp = calculateTopPadding(),
): PaddingValues = mergeHorizontalInsets(
    safePadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        .exclude(LocalRailInsets.current).asPaddingValues(),
    direction = LocalLayoutDirection.current,
    top = top,
    bottom = calculateBottomPadding() + extraBottom,
)

internal fun PaddingValues.mergeHorizontalInsets(
    safePadding: PaddingValues,
    direction: LayoutDirection,
    top: Dp = calculateTopPadding(),
    bottom: Dp = calculateBottomPadding(),
): PaddingValues = PaddingValues(
    start = maxOf(calculateStartPadding(direction), safePadding.calculateStartPadding(direction)),
    end = maxOf(calculateEndPadding(direction), safePadding.calculateEndPadding(direction)),
    top = top,
    bottom = bottom,
)
