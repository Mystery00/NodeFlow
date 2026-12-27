package app.mystery0.nodeflow.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.mystery0.nodeflow.R
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.CoilZoomState
import com.github.panpf.zoomimage.rememberCoilZoomState
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun ZoomableImageViewer(
    imageUrl: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isSharing: Boolean = false,
    onShare: (() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // 由查看器控制遮罩透明度，避免系统窗口的额外暗层影响跟手效果。
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (window != null) {
                window.setDimAmount(0f)
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
            }
        }
        var retryAttempt by remember(imageUrl) { mutableIntStateOf(0) }
        var loadFeedback by remember(imageUrl, retryAttempt) {
            mutableStateOf(ZoomableImageLoadFeedback.Loading)
        }
        var controlsVisible by remember(imageUrl) { mutableStateOf(true) }
        var offset by remember(imageUrl) { mutableFloatStateOf(0f) }
        val threshold = with(LocalDensity.current) { 140.dp.toPx() }
        val dismiss by rememberUpdatedState(onDismiss)
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black.copy(alpha = imageDragFeedback(offset, threshold).alpha)) },
        ) {
            key(imageUrl, retryAttempt) {
                val zoomState = rememberCoilZoomState()
                Box(
                    Modifier
                        .fillMaxSize()
                        .dragToDismiss(zoomState, threshold, { offset = it }, { dismiss() }),
                ) {
                    CoilZoomAsyncImage(
                        model = imageUrl,
                        zoomState = zoomState,
                        contentDescription = stringResource(R.string.image_preview),
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val scale = imageDragFeedback(offset, threshold).scale
                            translationY = offset
                            scaleX = scale
                            scaleY = scale
                        },
                        contentScale = ContentScale.Fit,
                        scrollBar = null,
                        onTap = { controlsVisible = !controlsVisible },
                        onLoading = { loadFeedback = ZoomableImageLoadFeedback.Loading },
                        onSuccess = { loadFeedback = ZoomableImageLoadFeedback.None },
                        onError = { loadFeedback = ZoomableImageLoadFeedback.Error },
                    )
                }
            }
            ZoomableImageLoadFeedbackContent(
                feedback = loadFeedback,
                onRetry = { retryAttempt++ },
                modifier = Modifier.align(Alignment.Center),
            )
            AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(statusBarHeight + 96.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(WindowInsets.systemBars.asPaddingValues())
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onShare != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            contentColor = Color.White,
                        ) {
                            IconButton(
                                onClick = onShare,
                                enabled = !isSharing && loadFeedback != ZoomableImageLoadFeedback.Error,
                            ) {
                                if (isSharing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = stringResource(R.string.image_share),
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        contentColor = Color.White,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.image_close),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.dragToDismiss(
    zoomState: CoilZoomState,
    threshold: Float,
    onOffset: (Float) -> Unit,
    dismiss: () -> Unit,
): Modifier = pointerInput(zoomState, threshold) {
    coroutineScope {
        var rebound: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            var offset = 0f
            var dragging = false
            var released = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.singleOrNull() ?: break
                val zoom = zoomState.zoomable
                // 初始 Fit 比例可能大于或小于 1，按实际最小比例识别未放大状态。
                if (change.id != down.id || change.isConsumed ||
                    zoom.transform.scaleX > zoom.minScale * 1.02f
                ) break
                if (!change.pressed) {
                    released = true
                    if (dragging) change.consume()
                    break
                }
                val delta = change.position - down.position
                if (!dragging) {
                    if (delta.getDistance() < viewConfiguration.touchSlop) continue
                    if (delta.y <= abs(delta.x) * 1.5f) break
                    rebound?.cancel()
                    dragging = true
                }
                change.consume()
                offset = delta.y.coerceAtLeast(0f)
                onOffset(offset)
            }
            if (dragging) {
                if (released && imageDragFeedback(offset, threshold).dismiss) {
                    dismiss()
                } else {
                    rebound = launch {
                        Animatable(offset).animateTo(0f, spring()) { onOffset(value) }
                    }
                }
            }
        }
    }
}

internal data class ImageDragFeedback(val scale: Float, val alpha: Float, val dismiss: Boolean)

internal fun imageDragFeedback(offset: Float, threshold: Float): ImageDragFeedback {
    val progress = (offset / threshold).coerceIn(0f, 1f)
    return ImageDragFeedback(
        scale = 1f - 0.22f * progress,
        alpha = 1f - 0.8f * progress,
        dismiss = offset >= threshold,
    )
}

@Composable
private fun ZoomableImageLoadFeedbackContent(
    feedback: ZoomableImageLoadFeedback,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (feedback) {
        ZoomableImageLoadFeedback.Loading -> CircularProgressIndicator(
            modifier = modifier,
            color = Color.White,
        )
        ZoomableImageLoadFeedback.Error -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.image_load_failed),
                color = Color.White.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
        ZoomableImageLoadFeedback.None -> Unit
    }
}

internal enum class ZoomableImageLoadFeedback {
    Loading,
    Error,
    None,
}
