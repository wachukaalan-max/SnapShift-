package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.benchmark.BenchmarkKind
import com.example.core.model.HardwareProfile
import com.example.data.local.BenchmarkEntity
import com.example.data.local.SessionLogEntity
import com.example.ui.components.MetricTile
import com.example.ui.components.SnapCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSnapShiftTokens

@Composable
fun LabToolsScreen(
    hardware: HardwareProfile,
    benchmarks: List<BenchmarkEntity>,
    sessionLogs: List<SessionLogEntity>,
    runningBenchmark: BenchmarkKind?,
    benchmarkProgress: Float,
    touchSamplesMs: List<Float>,
    gyroTelemetry: Triple<Float, Float, Float>,
    gyroAvailable: Boolean,
    onRefreshHardware: () -> Unit,
    onRunBenchmark: (BenchmarkKind) -> Unit,
    onRecordTouchSample: (Float) -> Unit,
    onResetTouchSamples: () -> Unit,
    onStartGyro: () -> Unit,
    onStopGyro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSnapShiftTokens.current
    var touchCueAtNs by remember { mutableLongStateOf(0L) }
    var touchCueArmed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onStartGyro()
        onDispose { onStopGyro() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Hardware Lab & Gaming Tools", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Snapdragon chipset analyzer, thermal-safe local benchmarks, touch & gyro testers, and session history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Snapdragon & Adreno Hardware Analyzer
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Snapdragon Hardware Analyzer", style = MaterialTheme.typography.titleLarge)
                    }
                    OutlinedButton(onClick = onRefreshHardware) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh hardware")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HardwareLine("SoC Identification", "${hardware.socManufacturer} ${hardware.socModel} (${hardware.series.label})")
                HardwareLine("GPU Renderer", hardware.adrenoGpu)
                HardwareLine("CPU Topology", "${hardware.cpuCores} cores • ${hardware.cpuArchitecture}")
                HardwareLine(
                    "CPU Clocks (Readable)",
                    if (hardware.cpuFrequenciesMhz.isNotEmpty()) {
                        hardware.cpuFrequenciesMhz.joinToString(" / ") { "${it}MHz" }
                    } else "Restricted by kernel sysfs policy"
                )
                HardwareLine("Memory", "${hardware.availableRamMb} MB free / ${hardware.totalRamMb} MB total")
                HardwareLine("Display Refresh", "${hardware.currentRefreshRateHz} Hz (Modes: ${hardware.supportedRefreshRatesHz.joinToString()} Hz)")
                HardwareLine("ADPF Perf Hint API", if (hardware.adpfPerformanceHintSupported) "Supported" else "Unavailable")
                HardwareLine("Android GameManager", if (hardware.gameManagerSupported) "Supported" else "Unavailable")
            }
        }

        // Local Benchmarking Suite
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Text("Local Benchmarking Suite", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Executes deterministic CPU, memory, and 60 FPS pacing stress checks with thermal guard protection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (runningBenchmark != null) {
                    Text(
                        text = "Running ${runningBenchmark.label} (${(benchmarkProgress * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { benchmarkProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                BenchmarkKind.entries.forEach { kind ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(kind.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                kind.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onRunBenchmark(kind) },
                            enabled = runningBenchmark == null,
                            modifier = Modifier.testTag("benchmark_${kind.name.lowercase()}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Run ${kind.label}")
                        }
                    }
                }

                if (benchmarks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Recent Benchmark Runs", style = MaterialTheme.typography.titleMedium)
                    benchmarks.take(4).forEach { run ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(run.kind, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${run.primaryMetricLabel} • ${String.format("%.1f", run.startTempC)}→${String.format("%.1f", run.endTempC)}°C",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${run.score} pts",
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Touch Response Latency Tester
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Touch Reaction Tester", style = MaterialTheme.typography.titleLarge)
                    }
                    if (touchSamplesMs.isNotEmpty()) {
                        OutlinedButton(onClick = onResetTouchSamples) { Text("Clear") }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val avgTouch = if (touchSamplesMs.isNotEmpty()) touchSamplesMs.average().toFloat() else null
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (touchCueArmed) tokens.stableColor.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            1.dp,
                            if (touchCueArmed) tokens.stableColor else tokens.borderColor,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            if (!touchCueArmed) {
                                touchCueAtNs = System.nanoTime()
                                touchCueArmed = true
                            } else {
                                val elapsedMs = (System.nanoTime() - touchCueAtNs) / 1_000_000f
                                onRecordTouchSample(elapsedMs)
                                touchCueArmed = false
                            }
                        }
                        .testTag("touch_tester_pad"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (touchCueArmed) "TAP NOW!" else "TAP TO ARM & MEASURE RESPONSE",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (touchCueArmed) tokens.stableColor else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = avgTouch?.let { "Avg: ${it.toInt()} ms (${touchSamplesMs.size} samples)" }
                                ?: "Measures tap-to-tap reaction & input dispatch",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Gyroscope Live Sensor Tester
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gyroscope Sensor Monitor", style = MaterialTheme.typography.titleLarge)
                    }
                    TelemetryBadge(
                        text = if (gyroAvailable) "Live Sensor" else "No Hardware Gyro",
                        color = if (gyroAvailable) tokens.stableColor else tokens.warningColor
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile("Gyro X", String.format("%.2f", gyroTelemetry.first), modifier = Modifier.weight(1f))
                    MetricTile("Gyro Y", String.format("%.2f", gyroTelemetry.second), modifier = Modifier.weight(1f))
                    MetricTile("Gyro Z", String.format("%.2f", gyroTelemetry.third), modifier = Modifier.weight(1f))
                }
            }
        }

        // Gaming Session History & Comparison
        item {
            Text("Gaming Session History", style = MaterialTheme.typography.titleLarge)
        }
        if (sessionLogs.isEmpty()) {
            item {
                SnapCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No completed sessions recorded yet. Start and end a stabilization session to compare thermal deltas and frame delivery.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(sessionLogs.take(10), key = { it.id }) { log ->
                SnapCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.gameName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${log.durationSec}s • ${String.format("%.1f", log.startTempC)}→${String.format("%.1f", log.peakTempC)}°C • ${log.stabilizerState}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TelemetryBadge(
                            text = if (log.settingsRestored) "Restored" else "Logged",
                            color = tokens.stableColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}
