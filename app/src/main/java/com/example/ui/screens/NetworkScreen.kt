package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.NetworkClassification
import com.example.core.model.NetworkSnapshot
import com.example.ui.components.MetricTile
import com.example.ui.components.SnapCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.components.TelemetryGaugeRing
import com.example.ui.theme.LocalSnapShiftTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(
    network: NetworkSnapshot,
    onRunProbe: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSnapShiftTokens.current
    var selectedHost by remember { mutableStateOf("1.1.1.1") }

    val scoreColor = when (network.classification) {
        NetworkClassification.EXCELLENT -> tokens.stableColor
        NetworkClassification.GOOD -> MaterialTheme.colorScheme.primary
        NetworkClassification.UNSTABLE -> tokens.warningColor
        NetworkClassification.POOR -> tokens.criticalColor
        NetworkClassification.UNMEASURED -> MaterialTheme.colorScheme.primary
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Network Stabilizer & Diagnostics", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Evaluates connectivity to SnapShift's diagnostic endpoint without forcing disruptive network switches.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quality Score + Live Transport Card
        item {
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = scoreColor
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryGaugeRing(
                        progress = (network.qualityScore ?: 0) / 100f,
                        centerLabel = network.qualityScore?.toString() ?: "--",
                        caption = "SCORE",
                        accent = scoreColor,
                        size = 104.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TelemetryBadge(text = network.classification.label, color = scoreColor)
                        Text(
                            text = "${network.transport.label} • ${if (network.isValidated) "Validated" else "Checking"}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (network.isMetered) "Metered connection" else "Unmetered link",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        network.wifiRssiDbm?.let { rssi ->
                            Text(
                                text = "Wi-Fi RSSI: $rssi dBm • ${network.wifiLinkSpeedMbps ?: "--"} Mbps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = network.recommendation,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Note: Q = 100 - (0.4L + 0.3J + 0.3P) reflects diagnostic endpoint ${network.endpointHost}, not eFootball or CODM game servers directly.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Probe Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "RTT Ping",
                    value = network.rttMs?.let { "${it.toInt()}ms" } ?: "--",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Jitter",
                    value = network.jitterMs?.let { "${it.toInt()}ms" } ?: "--",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Loss",
                    value = network.packetLossPct?.let { "${it.toInt()}%" } ?: "--",
                    accent = if ((network.packetLossPct ?: 0f) > 5f) tokens.criticalColor else tokens.stableColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Diagnostic Endpoint & Probe Action
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Diagnostic Probe Endpoint", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1.1.1.1" to "Cloudflare (1.1.1.1)", "8.8.8.8" to "Google DNS (8.8.8.8)").forEach { (host, label) ->
                        FilterChip(
                            selected = selectedHost == host,
                            onClick = { selectedHost = host },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (network.isProbing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Button(
                    onClick = { onRunProbe(selectedHost, 443) },
                    enabled = !network.isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_network_probe_button")
                ) {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (network.isProbing) "Measuring 6 Samples..." else "Run Diagnostic Stability Probe")
                }
            }
        }

        // Link Bandwidth Info
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Text("Android Link Capabilities", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Est. Down",
                        value = "${network.linkDownstreamKbps / 1000} Mbps",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Est. Up",
                        value = "${network.linkUpstreamKbps / 1000} Mbps",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
