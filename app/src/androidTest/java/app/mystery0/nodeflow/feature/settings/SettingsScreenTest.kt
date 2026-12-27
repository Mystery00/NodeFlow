package app.mystery0.nodeflow.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.imagehosting.contract.Authentication
import app.mystery0.nodeflow.imagehosting.contract.ImageHostCapabilities
import app.mystery0.nodeflow.imagehosting.contract.ImageHostDescriptor
import app.mystery0.nodeflow.imagehosting.contract.ImageHostId
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun narrowScreenWrapsChoicesAndOnlyShowsHostWarningWhenNeeded() {
        val capabilities = ImageHostCapabilities(setOf("image/png"), 1024L, Authentication.None)
        val hosts = listOf(
            ImageHostDescriptor(ImageHostId("v2ex"), "V2EX", capabilities),
            ImageHostDescriptor(ImageHostId("manual"), "手动上传图床", capabilities, enabled = false),
        )
        val state = mutableStateOf(SettingsUiState(imageHostDescriptors = hosts))
        val events = mutableListOf<SettingsUiEvent>()
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    SettingsScreen(state.value, events::add, Modifier.width(320.dp))
                }
            }
        }

        for (label in listOf("跟随系统", "浅色", "深色", "V2EX", "手动上传图床")) {
            val results = mutableListOf<TextLayoutResult>()
            val text = rule.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            val bounds = text.fetchSemanticsNode().boundsInRoot
            val details = "$label 排版 ${layout.size}，段落宽度 ${layout.multiParagraph.width}，可见区域 $bounds"
            assertWithMessage(details).that(layout.lineCount).isEqualTo(1)
            assertWithMessage(details).that(layout.isLineEllipsized(0)).isFalse()
            assertWithMessage(details).that(layout.getLineEnd(0, visibleEnd = true)).isEqualTo(label.length)
            assertWithMessage(details).that(layout.getLineLeft(0)).isAtLeast(0f)
            assertWithMessage(details).that(layout.getLineRight(0)).isAtMost(bounds.width)
            assertWithMessage(details).that(layout.didOverflowHeight).isFalse()
            assertWithMessage(details).that(bounds.height).isAtLeast(layout.size.height.toFloat())
        }
        rule.onNodeWithText("跟随系统").assertIsSelected()
        rule.onNodeWithText("深色").performScrollTo().performClick()
        rule.onNodeWithText("V2EX").performScrollTo().assertIsSelected()
        val warning = rule.onNodeWithText("当前图床不支持自动上传，请在其网页中手动上传")
        warning.assertDoesNotExist()
        rule.onNodeWithText("手动上传图床").performScrollTo().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(
                SettingsUiEvent.ThemeModeChanged(ThemeMode.Dark),
                SettingsUiEvent.ReplyImageHostChanged("manual"),
            ).inOrder()
            state.value = state.value.copy(settings = state.value.settings.copy(replyImageHost = "manual"))
        }
        warning.performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("手动上传图床").assertIsSelected()
        rule.runOnIdle { state.value = state.value.copy(imageHostDescriptors = emptyList()) }
        rule.onNodeWithText("未知图床，请重新选择").performScrollTo().assertIsDisplayed()
        warning.assertDoesNotExist()
    }
}
