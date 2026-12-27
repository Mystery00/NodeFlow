package app.mystery0.nodeflow.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

class ZoomableImageViewerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun localImageLoadsAndShareAndCloseCallbacksWork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val image = File.createTempFile("zoom-preview-", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            // 本地生成图片，避免依赖真实图床或账号数据。
            bitmap.eraseColor(Color.BLUE)
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            var shared = false
            var closed = false
            rule.setContent {
                MaterialTheme {
                    ZoomableImageViewer(image.toURI().toString(), { closed = true }, onShare = { shared = true })
                }
            }
            rule.waitUntil(timeoutMillis = 10_000) {
                rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
                    .fetchSemanticsNodes().isEmpty()
            }
            rule.onNodeWithText("图片加载失败").assertDoesNotExist()
            rule.onNodeWithContentDescription("分享图片").assertIsDisplayed().performClick()
            rule.onNodeWithContentDescription("关闭大图").assertIsDisplayed().performClick()
            rule.runOnIdle {
                assertThat(shared).isTrue()
                assertThat(closed).isTrue()
            }
        } finally {
            bitmap.recycle()
            image.delete()
        }
    }

    @Test fun missingImageShowsFailureAndDisablesShare() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missing = File(context.cacheDir, "missing-${System.nanoTime()}.png")
        rule.setContent {
            MaterialTheme { ZoomableImageViewer(missing.toURI().toString(), {}, onShare = {}) }
        }
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithText("图片加载失败").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("图片加载失败").assertIsDisplayed()
        rule.onNodeWithContentDescription("分享图片").assertIsNotEnabled()
        rule.onNodeWithContentDescription("关闭大图").assertIsDisplayed()
    }

    @OptIn(DelicateCoilApi::class)
    @Test fun retryStartsNewLoadForSameFileAndRecovers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val original = SingletonImageLoader.get(context)
        val file = File(context.cacheDir, "retry-${System.nanoTime()}.png")
        val requests = AtomicInteger()
        val resume = CompletableDeferred<Unit>()
        val loader = ImageLoader.Builder(context).components {
            add(Interceptor { chain ->
                if (requests.incrementAndGet() > 1) resume.await()
                chain.proceed()
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            rule.setContent {
                MaterialTheme { ZoomableImageViewer(file.toURI().toString(), {}, onShare = {}) }
            }
            rule.waitUntil(10_000) { rule.onAllNodesWithText("重试").fetchSemanticsNodes().isNotEmpty() }
            writeImage(file)
            rule.onNodeWithText("重试").performClick()
            rule.waitUntil(10_000) { requests.get() == 2 }
            rule.onNodeWithText("图片加载失败").assertDoesNotExist()
            rule.onNode(progress).assertIsDisplayed()
            resume.complete(Unit)
            waitForImage()
            rule.onNodeWithContentDescription("分享图片").assertIsEnabled()
        } finally {
            resume.complete(Unit)
            SingletonImageLoader.setUnsafe(original)
            loader.shutdown()
            file.delete()
        }
    }

    @Test fun imageFillsViewportAndTapTogglesChrome() = withImage {
        val image = rule.onNodeWithContentDescription("预览图片")
        val viewport = rule.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val bounds = image.fetchSemanticsNode().boundsInRoot
        assertThat(bounds.left).isEqualTo(viewport.left)
        assertThat(bounds.right).isEqualTo(viewport.right)
        // 还要检查真实像素，避免外层语义铺满、内部图片依旧有边距。
        val pixels = rule.onNodeWithTag("viewport").captureToImage().toPixelMap()
        assertThat(pixels[1, pixels.height / 2].blue).isGreaterThan(0.9f)
        assertThat(pixels[pixels.width - 2, pixels.height / 2].blue).isGreaterThan(0.9f)
        image.performTouchInput { click() }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription("关闭大图").fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithContentDescription("分享图片").assertDoesNotExist()
        image.performTouchInput { click() }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithContentDescription("关闭大图").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("分享图片").assertIsDisplayed()
    }

    @Test fun shortDragSpringsBackAndLongDragDismissesOnce() = withImage { dismissals ->
        val image = rule.onNodeWithContentDescription("预览图片")
        val original = image.fetchSemanticsNode().boundsInRoot
        image.performTouchInput { swipeDown(height * 0.3f, height * 0.37f) }
        rule.runOnIdle { assertThat(dismissals.get()).isEqualTo(0) }
        assertThat(image.fetchSemanticsNode().boundsInRoot).isEqualTo(original)
        image.performTouchInput { swipeDown(height * 0.25f, height * 0.8f) }
        rule.runOnIdle { assertThat(dismissals.get()).isEqualTo(1) }
    }

    @Test fun doubleTapZoomAllowsVerticalPanWithoutDismissal() = withImage { dismissals ->
        val image = rule.onNodeWithContentDescription("预览图片")
        image.performTouchInput { doubleClick() }
        rule.mainClock.advanceTimeBy(1_000)
        image.performTouchInput { swipeDown(height * 0.25f, height * 0.8f) }
        rule.runOnIdle { assertThat(dismissals.get()).isEqualTo(0) }
        rule.onNodeWithContentDescription("关闭大图").assertIsDisplayed()
    }

    @Test fun pinchThenDragDoesNotDismissZoomedImage() = withImage { dismissals ->
        val image = rule.onNodeWithContentDescription("预览图片")
        image.performTouchInput {
            down(0, center - Offset(width * 0.1f, 0f))
            down(1, center + Offset(width * 0.1f, 0f))
            for (step in 1..15) {
                val distance = Offset(width * (0.1f + step * 0.02f), 0f)
                updatePointerTo(0, center - distance)
                updatePointerTo(1, center + distance)
                move()
            }
            up(0)
            up(1)
        }
        rule.mainClock.advanceTimeBy(1_000)
        image.performTouchInput { swipeDown(height * 0.25f, height * 0.8f) }
        rule.runOnIdle { assertThat(dismissals.get()).isEqualTo(0) }
    }

    private val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private fun waitForImage() {
        rule.waitUntil(10_000) { rule.onAllNodes(progress).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("图片加载失败").assertDoesNotExist()
        rule.onNodeWithContentDescription("预览图片").assertIsDisplayed()
    }

    private fun writeImage(file: File) {
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.BLUE)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun withImage(check: (AtomicInteger) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("gesture-", ".png", context.cacheDir)
        val dismissals = AtomicInteger()
        try {
            writeImage(file)
            rule.setContent {
                MaterialTheme {
                    ZoomableImageViewer(
                        file.toURI().toString(),
                        { dismissals.incrementAndGet() },
                        modifier = Modifier.testTag("viewport"),
                        onShare = {},
                    )
                }
            }
            waitForImage()
            check(dismissals)
        } finally {
            file.delete()
        }
    }
}
