package com.ventouxlabs.netlens.feature.lanscan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.LocalStatusColors
import com.ventouxlabs.netlens.core.scan.model.DiscoveryMethod
import com.ventouxlabs.netlens.feature.lanscan.model.HostDetailState
import com.ventouxlabs.netlens.feature.lanscan.model.HostPortResult
import com.ventouxlabs.netlens.core.scan.model.PortRiskLevel
import com.ventouxlabs.netlens.core.scan.model.ServiceLaunch
import com.ventouxlabs.netlens.core.scan.model.ServiceLaunchKind
import com.ventouxlabs.netlens.core.scan.model.ServiceLauncher

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HostDetailSheet(
    state: HostDetailState,
    onDismiss: () -> Unit,
    onScanPorts: (List<Int>) -> Unit,
    onCancelScan: () -> Unit,
    onNavigateToTool: (String, String) -> Unit,
    onShareJson: (() -> Unit)?,
    onOpenService: (ServiceLaunch) -> Unit,
    onRecheckLocalNetwork: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // Host header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.device.ip,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        DisplayText.flatten(state.device.hostname)?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.lanscan_latency_ms, state.device.latencyMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = when (state.device.discoveryMethod) {
                                    DiscoveryMethod.PING -> stringResource(R.string.lanscan_discovery_ping)
                                    DiscoveryMethod.MDNS -> stringResource(R.string.lanscan_discovery_mdns)
                                    DiscoveryMethod.SSDP -> stringResource(R.string.lanscan_discovery_ssdp)
                                    DiscoveryMethod.NETBIOS -> stringResource(R.string.lanscan_discovery_netbios)
                                    DiscoveryMethod.MULTIPLE -> stringResource(R.string.lanscan_discovery_both)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state.device.macAddress?.let { mac ->
                            Text(
                                text = mac,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        val chipLabels = hostDetailChipLabels(
                            type = state.enrichedType ?: state.device.deviceType,
                            os = state.enrichedOs ?: state.device.osGuess,
                            vendor = state.device.vendor,
                            model = state.device.model,
                        )
                        if (chipLabels.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                chipLabels.forEach {
                                    SuggestionChip(onClick = {}, label = { Text(it, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                        }
                    }
                    if (onShareJson != null && state.portResults.isNotEmpty() && !state.isScanning) {
                        IconButton(onClick = onShareJson) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.lanscan_cd_share),
                            )
                        }
                    }
                }
            }

            // Quick actions
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = stringResource(R.string.lanscan_actions_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    AssistChip(
                        onClick = { onNavigateToTool("ping", state.device.ip) },
                        label = { Text(stringResource(R.string.lanscan_action_ping)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("portscan", state.device.ip) },
                        label = { Text(stringResource(R.string.lanscan_action_port_scan)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("traceroute", state.device.ip) },
                        label = { Text(stringResource(R.string.lanscan_action_traceroute)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("whois", state.device.ip) },
                        label = { Text(stringResource(R.string.lanscan_action_whois)) },
                    )
                }
            }

            // Port scan section header + progress
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.lanscan_port_scan_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val scanAgain = { onScanPorts(com.ventouxlabs.netlens.core.scan.model.WellKnownPorts.TOP_1000_PORTS) }
                    when (portScanAction(state)) {
                        PortScanAction.CANCEL -> OutlinedButton(
                            onClick = onCancelScan,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Text(stringResource(R.string.lanscan_cancel_port_scan))
                        }
                        PortScanAction.RESCAN -> OutlinedButton(onClick = scanAgain) {
                            Text(stringResource(R.string.lanscan_rescan))
                        }
                        PortScanAction.RETRY -> OutlinedButton(onClick = scanAgain) {
                            Text(stringResource(R.string.lanscan_port_scan_retry))
                        }
                        null -> Unit
                    }
                }
            }

            if (state.isScanning || state.portResults.isNotEmpty()) {
                item {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Risk summary counts
                        val criticalCount = state.enrichedResults.count { it.riskLevel == PortRiskLevel.CRITICAL }
                        if (criticalCount > 0) {
                            Text(
                                text = stringResource(R.string.lanscan_risk_critical_count, criticalCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    val summary = portScanSummary(state.enrichedResults)
                    Text(
                        text = stringResource(
                            R.string.lanscan_closed_summary,
                            summary.open,
                            summary.closedOrFiltered,
                            summary.scanned,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            state.error?.let { error ->
                item {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (state.blockedByVpn) {
                item {
                    Text(
                        text = stringResource(R.string.lanscan_port_scan_blocked_vpn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }

            if (state.localNetworkBlocked) {
                item { LocalNetworkBlockedNotice(onRecheck = onRecheckLocalNetwork, modifier = Modifier.padding(vertical = 8.dp)) }
            }

            // Grouped port results by risk level
            val grouped = openPortGroups(state.enrichedResults)
            if (grouped.isNotEmpty()) {
                for ((riskLevel, results) in grouped) {
                    item(key = "header_${riskLevel.name}") {
                        RiskGroupHeader(
                            riskLevel = riskLevel,
                            count = results.size,
                        )
                    }
                    // Protocol is part of the key because it is part of the row's identity:
                    // HostPortResult carries one, so 80/TCP and 80/UDP are different rows that
                    // would otherwise both key to "WARNING_80" and crash the list. Nothing emits
                    // anything but TCP today, which is exactly the condition under which #116's
                    // duplicate-key crash sat unnoticed until the data changed underneath it.
                    items(results, key = { "${riskLevel.name}_${it.protocol}_${it.port}" }) { result ->
                        PortResultRow(
                            result = result,
                            launch = if (result.isOpen) {
                                ServiceLauncher.forPort(state.device.ip, result.port)
                            } else {
                                null
                            },
                            onOpenService = onOpenService,
                        )
                    }
                }
            } else if (!state.isScanning && state.portResults.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.lanscan_no_open_ports),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else if (
                !state.isScanning && state.portResults.isEmpty() && state.error == null &&
                !state.blockedByVpn && !state.localNetworkBlocked && !state.canRetry
            ) {
                item {
                    Text(
                        text = stringResource(R.string.lanscan_port_scan_starting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }

            // Fingerprint section
            if (state.fingerprintEvidence.isNotEmpty()) {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = stringResource(R.string.lanscan_fingerprint_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    DisplayText.flatten(state.enrichedType)?.let {
                        Text(
                            text = stringResource(R.string.lanscan_profile_label, it),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (state.enrichedTypeConfidence > 0) {
                            Text(
                                text = stringResource(R.string.lanscan_type_confidence_label, state.enrichedTypeConfidence),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    DisplayText.flatten(state.enrichedOs)?.let {
                        Text(
                            text = stringResource(R.string.lanscan_os_label, it),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (state.enrichedOsConfidence > 0) {
                            Text(
                                text = stringResource(R.string.lanscan_os_confidence_label, state.enrichedOsConfidence),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.lanscan_evidence_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    hostDetailEvidenceLines(state.fingerprintEvidence).forEach { ev ->
                        Text(
                            text = "• $ev",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskGroupHeader(
    riskLevel: PortRiskLevel,
    count: Int,
) {
    val color = riskLevel.toColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = riskLevel.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
        Surface(
            color = color.copy(alpha = 0.12f),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun PortResultRow(
    result: HostPortResult,
    launch: ServiceLaunch?,
    onOpenService: (ServiceLaunch) -> Unit,
) {
    val riskColor = result.riskLevel.toColor()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (result.isOpen) Icons.Default.CheckCircle else Icons.Default.Close,
                contentDescription = null,
                tint = riskColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = result.port.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                modifier = Modifier.width(52.dp),
            )
            Text(
                text = portServiceNameToShow(result.port, result.serviceName).orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = riskColor.copy(alpha = 0.12f),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = result.riskLevel.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = riskColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (result.isOpen && result.latencyMs > 0) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${result.latencyMs}ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val description = portDescriptionToShow(result.serviceName, result.description)
        if (result.isOpen && description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, top = 1.dp),
            )
        }
        if (launch != null) {
            AssistChip(
                onClick = { onOpenService(launch) },
                label = {
                    Text(
                        text = when (launch.kind) {
                            ServiceLaunchKind.WEB ->
                                stringResource(R.string.lanscan_service_open_web, launch.serviceLabel)
                            ServiceLaunchKind.REMOTE ->
                                stringResource(R.string.lanscan_service_connect, launch.serviceLabel)
                            ServiceLaunchKind.FILES ->
                                stringResource(R.string.lanscan_service_browse, launch.serviceLabel)
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = when (launch.kind) {
                            ServiceLaunchKind.WEB -> Icons.Default.Public
                            ServiceLaunchKind.REMOTE -> Icons.Default.Terminal
                            ServiceLaunchKind.FILES -> Icons.Default.Folder
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                modifier = Modifier.padding(start = 24.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun PortRiskLevel.toColor(): Color = when (this) {
    PortRiskLevel.CRITICAL -> MaterialTheme.colorScheme.error
    PortRiskLevel.WARNING -> LocalStatusColors.current.warn
    PortRiskLevel.INFO -> MaterialTheme.colorScheme.tertiary
    PortRiskLevel.CLOSED -> MaterialTheme.colorScheme.outline
}
