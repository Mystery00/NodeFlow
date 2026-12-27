package app.mystery0.nodeflow.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.imagehosting.contract.*
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test

class ContentAndStorageSettingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val events = mutableListOf<SettingsUiEvent>()

    @Test
    fun narrowHostChipsAndWarningsFollowSelection() {
        val capabilities = ImageHostCapabilities(setOf("image/png"), 1024L, Authentication.None)
        val hosts = listOf(
            ImageHostDescriptor(ImageHostId("v2ex"), "V2EX", capabilities),
            ImageHostDescriptor(ImageHostId("manual"), "手动上传图床", capabilities, enabled = false),
        )
        val state = mutableStateOf(SettingsUiState(imageHostDescriptors = hosts))
        rule.setContent {
            NarrowSettings {
                ContentSettingsScreen(state.value, events::add, {})
            }
        }
        rule.onNodeWithTag("narrowSettings").assertWidthIsEqualTo(320.dp)
        for (label in listOf("V2EX", "手动上传图床")) {
            rule.onNodeWithText(label, useUnmergedTree = true).assertFullLabel(label)
        }
        rule.onNodeWithText("V2EX").assertIsSelected()
        val warning = rule.onNodeWithText("当前图床不支持自动上传，请在其网页中手动上传")
        warning.assertDoesNotExist()
        rule.onNodeWithText("手动上传图床").performScrollTo().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.ReplyImageHostChanged("manual"))
            state.value = state.value.copy(settings = state.value.settings.copy(replyImageHost = "manual"))
        }
        warning.performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("手动上传图床").assertIsSelected()
        rule.onNodeWithText("手动上传图床", useUnmergedTree = true).assertFullLabel("手动上传图床")
        rule.runOnIdle { state.value = state.value.copy(imageHostDescriptors = emptyList()) }
        rule.onNodeWithText("未知图床，请重新选择").performScrollTo().assertIsDisplayed()
        warning.assertDoesNotExist()
    }

    @Test
    fun customHostsCanBeAddedAndRemovedAndSyncLocksWhileBusy() {
        val state = mutableStateOf(SettingsUiState())
        rule.setContent {
            NodeFlowTheme(AppSettings()) { ContentSettingsScreen(state.value, events::add, {}) }
        }
        rule.onNodeWithText("添加").performScrollTo().performClick()
        val add = rule.onNode(hasText("添加") and hasAnyAncestor(isDialog()))
        add.assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("img.example.org")
        add.performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.AddCustomImageHost("img.example.org"))
            state.value = SettingsUiState(settings = AppSettings(customImageHosts = listOf("img.example.org")))
        }
        rule.onNodeWithContentDescription("删除 img.example.org").performScrollTo().performClick()
        rule.onNodeWithText("同步").performScrollTo().performClick()
        rule.runOnIdle {
            assertThat(events.takeLast(2)).containsExactly(
                SettingsUiEvent.RemoveCustomImageHost("img.example.org"), SettingsUiEvent.SyncMemberTags,
            ).inOrder()
            state.value = state.value.copy(isSyncingMemberTags = true)
        }
        rule.onNodeWithText("同步中").assertIsNotEnabled()
    }

    @Test
    fun cacheClearsDirectlyButEachHistoryNeedsItsOwnConfirmation() {
        val state = mutableStateOf(SettingsUiState(browsingHistoryCount = 8, searchHistoryCount = 2))
        rule.setContent {
            NodeFlowTheme(AppSettings(themeMode = ThemeMode.Light)) { StorageSettingsScreen(state.value, events::add, {}) }
        }
        rule.onNodeWithText("清除缓存").performScrollTo().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.ClearCache)
            state.value = state.value.copy(isClearingCache = true)
        }
        rule.onNodeWithText("清除缓存").assertIsNotEnabled()
        val buttons = rule.onAllNodesWithText("清空")
        for ((index, item) in listOf("浏览" to 8, "搜索" to 2).withIndex()) {
            val (kind, count) = item
            rule.onNodeWithText("当前已保存 $count 条${kind}记录").performScrollTo().assertIsDisplayed()
            buttons[index].performScrollTo().performClick()
            rule.onNodeWithText("清空${kind}历史？").assertIsDisplayed()
            rule.onNodeWithText("取消").performClick()
            rule.runOnIdle { assertThat(events).hasSize(index + 1) }
            buttons[index].performScrollTo().performClick()
            rule.onNodeWithText("确认清空").performClick()
            rule.runOnIdle {
                val expected = if (index == 0) SettingsUiEvent.ClearBrowsingHistory else SettingsUiEvent.ClearSearchHistory
                assertThat(events.last()).isEqualTo(expected)
                state.value = if (index == 0) state.value.copy(browsingHistoryCount = 0)
                else state.value.copy(searchHistoryCount = 0)
            }
            buttons[index].assertIsNotEnabled()
        }
    }
}
