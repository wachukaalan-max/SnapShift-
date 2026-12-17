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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiCoachRecommendation
import com.example.ai.AiCoachUiState
import com.example.core.model.FpsReading
import com.example.core.model.FpsTarget
import com.example.core.model.HardwareProfile
import com.example.core.model.ShizukuCapabilities
import com.example.core.model.ShizukuConnectionState
import com.example.core.model.StabilizerDecision
import com.example.core.model.StabilizerState
import com.example.core.model.ThermalSnapshot
import com.example.core.shizuku.AuditRecord
import com.example.core.shizuku.BackgroundDiagnostics
import com.example.data.local.GameProfileEntity
import com.example.ui.components.MetricTile
import com.example.ui.components.SnapCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.LocalSnapShiftTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StabilizerScreen(
    games: List<GameProfileEntity>,
    selectedGameId: String,
    hardware: HardwareProfile,
    thermal: ThermalSnapshot,
    fpsReading: FpsReading,
    decision: StabilizerDecision,
    shizukuState: ShizukuConnectionState,
    shizukuCapabilities: ShizukuCapabilities,
    shizukuAuditLog: List<AuditRecord>,
    backgroundDiagnostics: BackgroundDiagnostics?,
    aiCoachState: AiCoachUiState,
    onSelectGame: (String) -> Unit,
    onAnalyzeWithAi: (GameProfileEntity) -> Unit,
    onApplyAiRecommendation: (GameProfileEntity, AiCoachRecommendation) -> Unit,
    onRequestShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onInspectBackground: () -> Unit,
    onProbeSurfaceFps: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalSnapShiftTokens.current
    val selectedGame = games.firstOrNull { it.id == selectedGameId } ?: games.firstOrNull()

    val stateColor = when (decision.state) {
        StabilizerState.STABLE -> tokens.stableColor
        StabilizerState.RECOVERY -> tokens.warningColor
        StabilizerState.THERMAL_PROTECTION, StabilizerState.COOLDOWN -> tokens.criticalColor
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Target Game Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Game & Thermal Stabilizer", style = MaterialTheme.typography.headlineSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    games.filter { !it.isHidden }.forEach { game ->
                        FilterChip(
                            selected = selectedGame?.id == game.id,
                            onClick = { onSelectGame(game.id) },
                            label = { Text(game.displayName) }
                        )
                    }
                }
            }
        }

        // Deterministic Adaptive Performance Controller Card
        item {
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = stateColor
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Adaptive Controller", style = MaterialTheme.typography.titleLarge)
                    TelemetryBadge(text = decision.state.label, color = stateColor)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Measured FPS",
                        value = fpsReading.actualFps?.let { "${it.toInt()} FPS" } ?: "FPS unavailable",
                        subValue = "${fpsReading.source.label} • ${fpsReading.confidence.label}",
                        accent = if (fpsReading.actualFps != null) MaterialTheme.colorScheme.primary else tokens.warningColor,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Thermal Guard",
                        value = decision.thermalGuardState.label,
                        subValue = "${String.format("%.1f", thermal.batteryTempCelsius)}°C",
                        accent = stateColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = fpsReading.statusMessage + (fpsReading.layerName?.let { " • Layer: $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (selectedGame != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onProbeSurfaceFps(selectedGame.packageName) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("probe_surfaceflinger_fps_button")
                    ) {
                        Text("Probe SurfaceFlinger FPS (${selectedGame.displayName})")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = decision.recommendation,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Frame Budgets: 60 FPS = ${FpsTarget.FPS_60.budgetMs}ms • 45 FPS = ${FpsTarget.FPS_45.budgetMs}ms • 30 FPS = ${FpsTarget.FPS_30.budgetMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Gemini AI Telemetry Coach Card
        item {
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("AI Telemetry Coach", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Personalized thermal & FPS tuning advice",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedGame != null) {
                    Button(
                        onClick = { onAnalyzeWithAi(selectedGame) },
                        enabled = aiCoachState !is AiCoachUiState.Loading && aiCoachState !is AiCoachUiState.Streaming,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_ai_coach_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyze ${selectedGame.displayName} Telemetry")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (aiCoachState) {
                    AiCoachUiState.Idle -> {
                        Text(
                            text = "Tap Analyze to inspect live Snapdragon thermals, memory pressure, and diagnostic network score for tailored 30–60 FPS settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AiCoachUiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Evaluating Snapdragon telemetry...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is AiCoachUiState.Streaming -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                "Streaming AI profile brief (${aiCoachState.partialChars} chars)...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    is AiCoachUiState.Error -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = tokens.criticalColor)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = aiCoachState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.criticalColor
                            )
                        }
                    }
                    is AiCoachUiState.Success -> {
                        val rec = aiCoachState.recommendation
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TelemetryBadge("Target ${rec.recommendedTargetFps} FPS", MaterialTheme.colorScheme.primary)
                                TelemetryBadge("Mode: ${rec.recommendedMode}", MaterialTheme.colorScheme.secondary)
                                TelemetryBadge("Risk: ${rec.thermalRiskLevel}", tokens.warningColor)
                            }
                            Text(rec.summary, style = MaterialTheme.typography.bodyLarge)
                            rec.inGameSettingsAdvice.forEach { tip ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = tokens.stableColor,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tip, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Text(
                                text = "Network: ${rec.networkAction}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (selectedGame != null) {
                                OutlinedButton(
                                    onClick = { onApplyAiRecommendation(selectedGame, rec) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("apply_ai_profile_button")
                                ) {
                                    Text("Apply ${rec.recommendedTargetFps} FPS (${rec.recommendedMode}) to ${selectedGame.displayName}")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Shizuku Privileged Diagnostics & Capability Registry
        item {
            val isConnected = shizukuState == ShizukuConnectionState.CONNECTED
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = if (isConnected) tokens.stableColor else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Shizuku Bridge", style = MaterialTheme.typography.titleLarge)
                    }
                    TelemetryBadge(
                        text = shizukuState.label,
                        color = if (isConnected) tokens.stableColor else MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = shizukuCapabilities.statusDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRequestShizuku,
                        modifier = Modifier.weight(1f).testTag("shizuku_authorize_button")
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isConnected) "Connected" else "Authorize Shizuku")
                    }
                    OutlinedButton(onClick = onRefreshShizuku) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Shizuku status")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Capability Registry", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                CapabilityRow("SurfaceFlinger / GfxInfo FPS", shizukuCapabilities.surfaceFlingerStats)
                CapabilityRow("Background Process Inspection", shizukuCapabilities.backgroundInspection)
                CapabilityRow("Reversible Display Timeout", shizukuCapabilities.displaySettings)
                CapabilityRow("Force Max CPU/GPU Clocks (Non-Root)", false)
                CapabilityRow("Override OEM Thermal Limits", false)

                if (isConnected) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onInspectBackground,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Inspect Background LRU Processes")
                    }
                    backgroundDiagnostics?.let { diag ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${diag.summary} (${diag.cachedProcessCount} cached)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (shizukuAuditLog.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Recent Audit Trail", style = MaterialTheme.typography.labelLarge)
                    shizukuAuditLog.take(4).forEach { entry ->
                        Text(
                            text = "• ${entry.operationId}: ${entry.detail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, available: Boolean) {
    val tokens = LocalSnapShiftTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (available) "VERIFIED" else "UNAVAILABLE",
            style = MaterialTheme.typography.labelSmall,
            color = if (available) tokens.stableColor else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
