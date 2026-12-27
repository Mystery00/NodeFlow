package app.mystery0.nodeflow.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.mystery0.nodeflow.R
import app.mystery0.nodeflow.core.designsystem.theme.NodeFlowMotion
import app.mystery0.nodeflow.core.network.ech.validResolver
import app.mystery0.nodeflow.core.ui.formatEpochSeconds
import app.mystery0.nodeflow.domain.settings.*

@Composable
fun EchSettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = state.settings.echEnabled
    val dns = state.settings.echFallbackDns
    val snapshot = state.echSnapshot
    var editing by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_ech), state, onEvent, onBackClick, modifier) {
        SettingsMainSwitch(stringResource(R.string.settings_ech_enable), enabled) {
            onEvent(SettingsUiEvent.EchChanged(it))
        }
        AnimatedVisibility(
            visible = enabled,
            enter = expandVertically(tween(NodeFlowMotion.STATE_CROSSFADE_DURATION_MS, easing = NodeFlowMotion.EmphasizedDecelerate)),
            exit = shrinkVertically(tween(NodeFlowMotion.MICRO_DURATION_MS, easing = NodeFlowMotion.EmphasizedAccelerate)),
        ) {
            Column {
                ConnectionGroup(snapshot, onEvent)
                if (snapshot.nodes.isNotEmpty()) NodeGroup(snapshot, onEvent)
                InspectionGroup(snapshot, onEvent)
            }
        }
        SettingsGroup {
            SettingsLink(
                Icons.Outlined.Dns,
                stringResource(R.string.settings_dns),
                onClick = { editing = true },
                detail = dns.ifBlank { stringResource(R.string.settings_dns_builtin) },
            )
        }
    }
    if (editing) {
        DnsDialog(dns, onDismiss = { editing = false }) {
            onEvent(SettingsUiEvent.EchDnsChanged(it))
            editing = false
        }
    }
}

@Composable
private fun ConnectionGroup(snapshot: EchSnapshot, onEvent: (SettingsUiEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val unavailable = snapshot.status == EchStatus.Unavailable
    val status = when {
        snapshot.testing -> R.string.settings_testing
        unavailable -> R.string.settings_unavailable
        snapshot.manualIp.isEmpty() || snapshot.fellBackToAuto -> R.string.settings_auto
        else -> R.string.settings_manual
    }
    SettingsGroup(stringResource(R.string.settings_connection)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsBadge(stringResource(status), if (unavailable) colors.errorContainer else colors.primaryContainer)
                snapshot.activeNode?.let { node ->
                    node.colo?.let { SettingsBadge(it) }
                    Latency(node.latencyMs)
                }
            }
            snapshot.activeNode?.let { node ->
                SelectionContainer {
                    Text(node.ip, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                }
                SettingsDetail(stringResource(R.string.settings_resolver, node.resolverLabel))
            }
            snapshot.lastTestedAtEpochSeconds?.let {
                SettingsDetail(stringResource(R.string.settings_last_test, formatEpochSeconds(it)))
            }
            if (snapshot.fellBackToAuto) SettingsDetail(stringResource(R.string.settings_fallback))
            snapshot.errorMessage?.let { Text(it, color = colors.error) }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    enabled = !snapshot.testing,
                    onClick = { onEvent(SettingsUiEvent.RunEchSpeedTest) },
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    SettingsButtonIcon(Icons.Outlined.Speed, snapshot.testing)
                    Text(stringResource(R.string.settings_retest))
                }
                SettingsDetail(stringResource(R.string.settings_available, snapshot.nodes.size, snapshot.totalCandidates))
            }
        }
    }
}

@Composable
private fun Latency(ms: Long) {
    Text(
        stringResource(R.string.settings_latency, ms),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun NodeGroup(snapshot: EchSnapshot, onEvent: (SettingsUiEvent) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(if (expanded) R.string.settings_expanded else R.string.settings_collapsed)
    SettingsGroup {
        Column(Modifier.animateContentSize(tween(NodeFlowMotion.STATE_CROSSFADE_DURATION_MS))) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = description }.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsLabel(stringResource(R.string.settings_nodes))
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
            if (expanded) {
                Column(Modifier.selectableGroup()) {
                    NodeOption(null, snapshot, onEvent)
                    snapshot.nodes.sortedBy { it.latencyMs }.forEach { node ->
                        NodeOption(node, snapshot, onEvent)
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeOption(node: EchNodeResult?, snapshot: EchSnapshot, onEvent: (SettingsUiEvent) -> Unit) {
    val ip = node?.ip.orEmpty()
    val selected = ip == snapshot.manualIp
    SettingsDivider()
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
            onEvent(SettingsUiEvent.SelectEchNode(ip))
        }.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            if (node == null) {
                Text(stringResource(R.string.settings_recommended))
                SettingsDetail(stringResource(R.string.settings_auto_detail))
            } else {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ip)
                    Latency(node.latencyMs)
                }
                SettingsDetail(listOfNotNull(node.colo, node.resolverLabel).joinToString(stringResource(R.string.settings_separator)))
            }
        }
    }
}

@Composable
private fun InspectionGroup(snapshot: EchSnapshot, onEvent: (SettingsUiEvent) -> Unit) {
    val inspecting = snapshot.isInspectingDomains
    val hosts = EchConnection.managedHosts
    SettingsGroup {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsLabel(stringResource(R.string.settings_inspection))
            TextButton(onClick = {
                onEvent(if (inspecting) SettingsUiEvent.CancelEchDomainInspection else SettingsUiEvent.InspectEchDomains)
            }) {
                if (inspecting) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.settings_stop, snapshot.domainTraces.size, hosts.size))
                } else {
                    Text(stringResource(R.string.settings_inspect))
                }
            }
        }
        hosts.forEach { host ->
            SettingsDivider()
            DomainResult(host, snapshot.domainTraces.find { it.host == host })
        }
    }
}

@Composable
private fun DomainResult(host: String, trace: EchDomainTrace?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(host)
            val (label, color) = when (trace?.state) {
                EchTraceState.Encrypted -> R.string.settings_encrypted to colors.primaryContainer
                EchTraceState.Plaintext -> R.string.settings_plaintext to colors.tertiaryContainer
                EchTraceState.Unknown -> R.string.settings_unknown to colors.secondaryContainer
                EchTraceState.Failed -> R.string.settings_failed to colors.errorContainer
                null -> R.string.settings_pending to colors.surfaceContainerHighest
            }
            SettingsBadge(stringResource(label), color)
        }
        if (trace != null) {
            val detail = listOfNotNull(
                trace.tlsVersion, trace.httpProtocol?.uppercase(), trace.colo,
                trace.latencyMs?.let { stringResource(R.string.settings_latency, it) },
            ).joinToString(stringResource(R.string.settings_separator))
            if (detail.isNotEmpty()) SettingsDetail(detail)
        }
    }
}

@Composable
private fun DnsDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf(initial) }
    val valid = validResolver(input.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_dns)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                label = { Text(stringResource(R.string.settings_dns_address)) },
                isError = !valid,
                supportingText = { Text(stringResource(R.string.settings_dns_help)) },
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(input.trim()) }) { Text(stringResource(R.string.settings_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.account_cancel)) }
        },
    )
}
