package app.mystery0.nodeflow.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowTheme
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.ThemeMode
import app.mystery0.nodeflow.domain.settings.*
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test

class EchSettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val events = mutableListOf<SettingsUiEvent>()
    private val fast = EchNodeResult("192.0.2.1", 78, "HKG", "TLSv1.3", "http/2", "系统 DNS")
    private val slow = fast.copy(ip = "192.0.2.2", latencyMs = 98, colo = "SIN")
    private val ready = EchSnapshot(EchStatus.Ready, activeNode = fast, nodes = listOf(slow, fast), totalCandidates = 4)
    private val state = mutableStateOf(SettingsUiState(settings = AppSettings(echEnabled = true), echSnapshot = ready))

    private fun show() {
        rule.setContent {
            NodeFlowTheme(state.value.settings) {
                EchSettingsScreen(state.value, events::add, {})
            }
        }
    }

    private fun visible(label: String) = rule.onNodeWithText(label).performScrollTo().assertIsDisplayed()

    @Test
    fun switchRevealsCurrentNodeAndSpeedTestLocksWhileRunning() {
        state.value = SettingsUiState()
        show()
        rule.onNodeWithText("重新测速").assertDoesNotExist()
        visible("启用 ECH 加密直连").assertIsOff().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.EchChanged(true))
            state.value = SettingsUiState(settings = AppSettings(echEnabled = true), echSnapshot = ready)
        }
        visible("启用 ECH 加密直连").assertIsOn()
        for (label in listOf("自动优选", fast.ip, "HKG", "78 ms", "解析来源：系统 DNS", "2/4 个节点可用")) {
            visible(label)
        }
        visible("重新测速").performClick()
        rule.runOnIdle {
            assertThat(events.last()).isEqualTo(SettingsUiEvent.RunEchSpeedTest)
            state.value = state.value.copy(echSnapshot = ready.copy(isSpeedTesting = true))
        }
        visible("重新测速").assertIsNotEnabled()
        visible("启用 ECH 加密直连").performClick()
        rule.runOnIdle { assertThat(events.last()).isEqualTo(SettingsUiEvent.EchChanged(false)) }
    }

    @Test
    fun optionsAreRankedAndCanReturnToAutomaticSelection() {
        show()
        visible("选择节点").performClick()
        val first = rule.onNode(hasText(fast.ip) and isSelectable())
        val second = rule.onNode(hasText(slow.ip) and isSelectable())
        assertThat(first.fetchSemanticsNode().positionInRoot.y).isLessThan(second.fetchSemanticsNode().positionInRoot.y)
        visible("自动优选（推荐）").assertIsSelected()
        second.performScrollTo().assertIsNotSelected().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.SelectEchNode(slow.ip))
            state.value = state.value.copy(echSnapshot = ready.copy(manualIp = slow.ip, activeNode = slow))
        }
        second.assertIsSelected()
        visible("自动优选（推荐）").assertIsNotSelected().performClick()
        rule.runOnIdle { assertThat(events.last()).isEqualTo(SettingsUiEvent.SelectEchNode("")) }
        visible("选择节点").performClick()
        rule.onNodeWithText("自动优选（推荐）").assertDoesNotExist()
    }

    @Test
    fun inspectionOffersStopAndRendersAllFourOutcomes() {
        show()
        visible("开始体检").performClick()
        val hosts = listOf("www.v2ex.com", "cdn.v2ex.com", "i.v2ex.co", "i.v2ex.com")
        val traces = hosts.zip(EchTraceState.entries).mapIndexed { index, (host, status) ->
            EchDomainTrace(host, status, 82L + index, "HKG", "TLSv1.3", "http/2")
        }
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.InspectEchDomains)
            state.value = state.value.copy(echSnapshot = ready.copy(isInspectingDomains = true, domainTraces = traces.take(2)))
        }
        visible("停止 2/4").performClick()
        rule.runOnIdle {
            assertThat(events.last()).isEqualTo(SettingsUiEvent.CancelEchDomainInspection)
            state.value = state.value.copy(echSnapshot = ready.copy(domainTraces = traces))
        }
        hosts.forEach { visible(it) }
        listOf("已加密", "未加密", "无法确认", "失败", "TLSv1.3 · HTTP/2 · HKG · 82 ms").forEach { visible(it) }
    }

    @Test
    fun dnsCanBeConfiguredOrRemovedWhileOff() {
        state.value = SettingsUiState()
        show()
        visible("仅使用内置 DNS（系统 / AliDNS / DNSPod）").performClick()
        val field = rule.onNode(hasSetTextAction())
        field.performTextReplacement("http://example.org")
        rule.onNodeWithText("保存").assertIsNotEnabled()
        field.performTextReplacement("https://example.org/dns-query")
        rule.onNodeWithText("保存").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertThat(events).containsExactly(SettingsUiEvent.EchDnsChanged("https://example.org/dns-query"))
            state.value = SettingsUiState(settings = AppSettings(echFallbackDns = "https://example.org/dns-query"))
        }
        visible("备用 DNS 服务器").performClick()
        field.performTextClearance()
        rule.onNodeWithText("保存").performClick()
        rule.runOnIdle { assertThat(events.last()).isEqualTo(SettingsUiEvent.EchDnsChanged("")) }
    }
}
