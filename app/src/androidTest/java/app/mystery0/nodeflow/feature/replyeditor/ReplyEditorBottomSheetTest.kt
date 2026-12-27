package app.mystery0.nodeflow.feature.replyeditor

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mystery0.nodeflow.domain.reply.UploadedReplyImage
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReplyEditorBottomSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // 兼容仍支持设置导航栏颜色的 Android 版本，与生产窗口配置保持一致。
    @Suppress("DEPRECATION")
    @Before
    fun setUpEdgeToEdgeWindow() {
        WindowCompat.setDecorFitsSystemWindows(composeRule.activity.window, false)
        composeRule.activity.window.navigationBarColor = AndroidColor.TRANSPARENT
        composeRule.activity.window.isNavigationBarContrastEnforced = false
        WindowInsetsControllerCompat(
            composeRule.activity.window,
            composeRule.activity.window.decorView,
        ).isAppearanceLightNavigationBars = false
    }

    @Test
    fun thumbnailOpensPreviewAndCloseReturnsToEditor() {
        val file = File.createTempFile("thumbnail-", ".png", composeRule.activity.cacheDir)
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(AndroidColor.BLUE)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val image = UploadedReplyImage("local", file.toURI().toString(), "", "preview.png", 0L)
            val events = mutableListOf<ReplyEditorUiEvent>()
            composeRule.setContent {
                MaterialTheme {
                    ReplyEditorBottomSheet(ReplyEditorUiState(isOpen = true, images = listOf(image)), events::add, {})
                }
            }

            composeRule.onNodeWithContentDescription("已上传图片").performScrollTo().performClick()
            composeRule.onNodeWithContentDescription("预览图片").assertIsDisplayed()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
                    .fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithText("图片加载失败").assertDoesNotExist()
            composeRule.onNodeWithContentDescription("关闭大图").assertIsDisplayed().performClick()
            composeRule.onNodeWithContentDescription("关闭大图").assertDoesNotExist()
            composeRule.onNodeWithContentDescription("已上传图片").assertIsDisplayed()
            composeRule.runOnIdle { assertThat(events).isEmpty() }
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }

    @Test
    fun busyIndicatorStaysInsideDisabledPublishButtonWithoutResizingIt() {
        val open = ReplyEditorUiState(isOpen = true)
        var state by mutableStateOf(open)
        composeRule.setContent {
            MaterialTheme { ReplyEditorBottomSheet(state, {}, {}) }
        }
        val publish = composeRule.onNodeWithText("发布").performScrollTo().assertIsEnabled()
        val initial = publish.fetchSemanticsNode().boundsInRoot
        val progress = composeRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
            useUnmergedTree = true,
        )
        progress.assertDoesNotExist()
        for (busy in listOf(open.copy(isUploading = true), open.copy(isSubmitting = true))) {
            composeRule.runOnIdle { state = busy }
            val button = publish.assertIsNotEnabled().fetchSemanticsNode().boundsInRoot
            val indicator = progress.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertThat(button.height).isEqualTo(initial.height)
            assertThat(button.contains(indicator.center)).isTrue()
        }
        composeRule.runOnIdle { state = open }
        publish.assertIsEnabled()
        progress.assertDoesNotExist()
    }

    @Test
    fun headerDrag_reboundsBelowThresholdAndClosesOnceAboveIt() {
        val events = mutableListOf<ReplyEditorUiEvent>()
        composeRule.setContent {
            MaterialTheme {
                ReplyEditorBottomSheet(ReplyEditorUiState(isOpen = true), events::add, {})
            }
        }
        val title = composeRule.onNodeWithText("创建回复")
        val initialTop = title.fetchSemanticsNode().boundsInRoot.top
        title.performTouchInput { swipeDown(startY = centerY, endY = centerY + 40.dp.toPx()) }
        assertThat(title.fetchSemanticsNode().boundsInRoot.top).isWithin(1f).of(initialTop)
        composeRule.runOnIdle { assertThat(events).isEmpty() }
        title.performTouchInput { swipeDown(startY = centerY, endY = centerY + 120.dp.toPx()) }
        composeRule.runOnIdle { assertThat(events).containsExactly(ReplyEditorUiEvent.Close) }
    }

    @Test
    fun openSheet_hidesHostSelectionButKeepsImagePicker() {
        var pickCount = 0
        composeRule.setContent {
            MaterialTheme {
                ReplyEditorBottomSheet(
                    state = ReplyEditorUiState(
                        isOpen = true,
                        currentImageHostId = "imgur",

                    ),
                    onEvent = {},
                    onPickImage = { pickCount++ },
                )
            }
        }

        composeRule.onNodeWithText("创建回复").assertIsDisplayed()
        composeRule.onNodeWithText("V2EX").assertDoesNotExist()
        composeRule.onNodeWithText("Imgur").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("插入图片").performClick()
        composeRule.runOnIdle { assertThat(pickCount).isEqualTo(1) }
    }

    @Test
    fun openSheet_coversBottomNavigationBarAreaWithSheetBackground() {
        composeRule.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surface = Color.Red)) {
                Box(Modifier.fillMaxSize().background(Color.Green)) {
                    ReplyEditorBottomSheet(
                        state = ReplyEditorUiState(isOpen = true),
                        onEvent = {},
                        onPickImage = {},
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        val image = composeRule.onRoot().captureToImage().toPixelMap()
        val bottomCenterPixel = image[image.width / 2, image.height - 1]

        assertThat(bottomCenterPixel.green).isLessThan(0.5f)
        assertThat(bottomCenterPixel.red).isGreaterThan(0.5f)
        assertThat(bottomCenterPixel.red).isGreaterThan(bottomCenterPixel.green)
    }

    // 同时检查旧版导航栏颜色和当前仍有效的对比度设置。
    @Suppress("DEPRECATION")
    @Test
    fun openSheet_disablesNavigationBarContrastAndRestoresItAfterClose() {
        var isOpen by mutableStateOf(false)

        composeRule.setContent {
            MaterialTheme {
                ReplyEditorBottomSheet(
                    state = ReplyEditorUiState(isOpen = isOpen),
                    onEvent = {},
                    onPickImage = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            composeRule.activity.window.isNavigationBarContrastEnforced = true
            isOpen = true
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertThat(composeRule.activity.window.navigationBarColor).isEqualTo(AndroidColor.TRANSPARENT)
        assertThat(composeRule.activity.window.isNavigationBarContrastEnforced).isFalse()

        composeRule.runOnUiThread { isOpen = false }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        assertThat(composeRule.activity.window.isNavigationBarContrastEnforced).isTrue()
    }
}
