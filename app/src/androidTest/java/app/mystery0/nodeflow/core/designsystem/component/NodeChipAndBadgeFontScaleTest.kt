package app.mystery0.nodeflow.core.designsystem.component

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.Node
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.core.model.Topic
import app.mystery0.nodeflow.core.model.User
import app.mystery0.nodeflow.core.ui.TopicListItem
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test

class NodeChipAndBadgeFontScaleTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun chipAndBadgesGrowWithoutClippingText() {
        val scale = mutableFloatStateOf(1f)
        val topic = Topic(
            id = 1L,
            title = "示例主题",
            url = "/t/1",
            node = Node(name = "dev", title = "开发"),
            author = User(username = "alice"),
            replyCount = 42,
            isPinned = true,
        )
        rule.setContent {
            NodeFlowTheme(AppSettings(dynamicColor = false)) {
                val density = Density(LocalDensity.current.density, fontScale = scale.floatValue)
                CompositionLocalProvider(LocalDensity provides density) {
                    TopicListItem(topic, onClick = {}, onNodeClick = {})
                }
            }
        }

        val labels = listOf(
            topic.node.title,
            topic.replyCount.toString(),
            rule.activity.getString(R.string.topic_pinned),
        )
        val normal = labels.associateWith(::measureLabel)
        assertThat(normal.getValue(topic.node.title)).isWithin(1f).of(24f)
        assertThat(normal.getValue(topic.replyCount.toString())).isWithin(1f).of(22f)

        for (fontScale in listOf(1.5f, 2f)) {
            rule.runOnIdle { scale.floatValue = fontScale }
            for (label in labels) {
                val height = measureLabel(label)
                assertWithMessage("$label 在 ${fontScale} 倍字号下的高度")
                    .that(height).isGreaterThan(normal.getValue(label))
            }
        }
    }

    // 未合并语义树中，文字的直接语义父节点就是对应的 Surface。
    private fun measureLabel(label: String): Float {
        val text = rule.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        val bounds = text.fetchSemanticsNode().boundsInRoot
        val container = text.onParent().fetchSemanticsNode().boundsInRoot
        val details = "$label 排版 ${layout.size}，段落 ${layout.multiParagraph.width} × " +
            "${layout.multiParagraph.height}，容器 $container"
        assertWithMessage(details).that(layout.isLineEllipsized(0)).isFalse()
        assertWithMessage(details).that(layout.getLineEnd(0, visibleEnd = true)).isEqualTo(label.length)
        assertWithMessage(details).that(layout.didOverflowHeight).isFalse()
        // 段落宽度可能是整行可用空间，用实际文字行的左右边界检查横向裁切。
        assertWithMessage(details).that(layout.getLineLeft(0)).isAtLeast(0f)
        assertWithMessage(details).that(layout.getLineRight(0)).isAtMost(bounds.width)
        assertThat(bounds.height).isAtLeast(layout.size.height.toFloat())
        assertThat(container.height).isAtLeast(bounds.height)
        assertThat(container.top).isAtMost(bounds.top)
        assertThat(container.bottom).isAtLeast(bounds.bottom)
        return container.height / rule.density.density
    }

    @Test
    fun manualThemeChangesUpdateBothSystemBars() {
        val mode = mutableStateOf(ThemeMode.Light)
        rule.setContent {
            NodeFlowTheme(AppSettings(themeMode = mode.value, dynamicColor = false)) {}
        }
        assertSystemBars(light = true)
        rule.runOnIdle { mode.value = ThemeMode.Dark }
        assertSystemBars(light = false)
        rule.runOnIdle { mode.value = ThemeMode.Light }
        assertSystemBars(light = true)
    }

    private fun assertSystemBars(light: Boolean) {
        rule.runOnIdle {
            val window = rule.activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            assertThat(controller.isAppearanceLightStatusBars).isEqualTo(light)
            assertThat(controller.isAppearanceLightNavigationBars).isEqualTo(light)
        }
    }
}
