package app.mystery0.nodeflow.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.domain.settings.*
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun groupsExposeThreeIndependentLinksAndLiveNetworkStatus() {
        val state = mutableStateOf(SettingsUiState(browsingHistoryCount = 8, searchHistoryCount = 3))
        val opened = mutableListOf<String>()
        rule.setContent {
            NodeFlowTheme(AppSettings(themeMode = ThemeMode.Light)) {
                SettingsScreen(
                    state.value, {}, onBackClick = {},
                    onEchClick = { opened += "ech" },
                    onContentClick = { opened += "content" },
                    onStorageClick = { opened += "storage" },
                )
            }
        }
        for (label in listOf("外观", "网络", "内容与图床", "通知与数据", "关于", "隐私政策", "新消息提醒")) {
            rule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
        rule.onNodeWithText("管理缓存 · 8 条浏览记录 · 3 条搜索记录").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("已关闭").performScrollTo().assertIsDisplayed()
        fun update(snapshot: EchSnapshot, expected: String) {
            rule.runOnIdle {
                state.value = SettingsUiState(echSnapshot = snapshot, settings = AppSettings(echEnabled = true))
            }
            rule.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
        }
        update(EchSnapshot(EchStatus.Checking), "测速中…")
        update(EchSnapshot(EchStatus.Unavailable), "不可用")
        val node = EchNodeResult("192.0.2.1", 78, "HKG", null, null, "DNS")
        update(EchSnapshot(EchStatus.Ready, activeNode = node), "HKG · 78 ms")
        update(EchSnapshot(EchStatus.Ready, activeNode = node.copy(colo = null)), "78 ms")
        for (link in listOf("ECH 加密直连", "内容浏览与图床", "存储与数据")) {
            rule.onNodeWithText(link).performScrollTo().performClick()
        }
        rule.runOnIdle { assertThat(opened).containsExactly("ech", "content", "storage").inOrder() }
    }

    @Test
    fun narrowDarkThemeChoicesAreFullyVisibleAtDoubleFontScale() {
        val events = mutableListOf<SettingsUiEvent>()
        rule.setContent {
            NarrowSettings {
                SettingsScreen(SettingsUiState(), events::add, Modifier, {}, {}, {}, {})
            }
        }
        rule.onNodeWithTag("narrowSettings").assertWidthIsEqualTo(320.dp)
        for (label in listOf("跟随系统", "浅色", "深色")) {
            rule.onNodeWithText(label, useUnmergedTree = true).assertFullLabel(label)
        }
        rule.onNodeWithText("跟随系统").assertIsSelected()
        rule.onNodeWithText("深色").performScrollTo().performClick()
        rule.runOnIdle { assertThat(events).containsExactly(SettingsUiEvent.ThemeModeChanged(ThemeMode.Dark)) }
    }
}

@Composable
internal fun NarrowSettings(content: @Composable () -> Unit) {
    NodeFlowTheme(AppSettings(themeMode = ThemeMode.Dark)) {
        // 主题 Surface 向子项传递屏幕最小宽度，先由外层 Box 解除该约束。
        Box {
            Box(Modifier.width(320.dp).testTag("narrowSettings")) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    content()
                }
            }
        }
    }
}

internal fun SemanticsNodeInteraction.assertFullLabel(label: String) {
    val results = mutableListOf<TextLayoutResult>()
    performScrollTo().assertIsDisplayed()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
    val layout = results.single()
    val bounds = fetchSemanticsNode().boundsInRoot
    val details = "$label 排版 ${layout.size}，段落宽度 ${layout.multiParagraph.width}，可见区域 $bounds"
    assertWithMessage(details).that(layout.lineCount).isEqualTo(1)
    assertWithMessage(details).that(layout.isLineEllipsized(0)).isFalse()
    assertWithMessage(details).that(layout.getLineEnd(0, visibleEnd = true)).isEqualTo(label.length)
    assertWithMessage(details).that(layout.getLineLeft(0)).isAtLeast(0f)
    assertWithMessage(details).that(layout.getLineRight(0)).isAtMost(bounds.width)
    assertWithMessage(details).that(layout.didOverflowHeight).isFalse()
    assertWithMessage(details).that(bounds.height).isAtLeast(layout.size.height.toFloat())
}
