package com.example.core.benchmark

import com.example.core.hardware.ThermalAndPowerMonitor
import com.example.core.model.ThermalLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.security.MessageDigest

enum class BenchmarkKind(val label: String, val subtitle: String) {
    CPU_COMPUTE("CPU Compute Burst", "Multi-core SHA-256 & prime arithmetic throughput"),
    MEMORY_BANDWIDTH("Memory Bandwidth", "Sequential & strided buffer throughput test"),
    FRAME_PACING("Frame Pacing Run", "Sustained 16.67ms frame-deadline consistency check")
}

data class BenchmarkRunOutcome(
    val kind: BenchmarkKind,
    val score: Int,
    val primaryMetricLabel: String,
    val p95FrameTimeMs: Float,
    val startTempC: Float,
    val endTempC: Float,
    val peakThermalLevel: ThermalLevel,
    val abortedForThermalSafety: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

class BenchmarkEngine(private val thermalMonitor: ThermalAndPowerMonitor) {

    suspend fun runBenchmark(
        kind: BenchmarkKind,
        onProgress: (Float) -> Unit
    ): BenchmarkRunOutcome = withContext(Dispatchers.Default) {
        val startSnap = thermalMonitor.readCurrentSnapshot()
        var peakThermal = startSnap.thermalLevel
        var endTemp = startSnap.batteryTempCelsius
        var aborted = false

        when (kind) {
            BenchmarkKind.CPU_COMPUTE -> {
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                var totalHashes = 0L
                val rounds = 10
                for (round in 1..rounds) {
                    val snap = thermalMonitor.readCurrentSnapshot()
                    endTemp = snap.batteryTempCelsius
                    if (snap.thermalLevel.severityRank > peakThermal.severityRank) peakThermal = snap.thermalLevel
                    if (snap.thermalLevel.severityRank >= ThermalLevel.SEVERE.severityRank) {
                        aborted = true
                        break
                    }
                    val roundCount = coroutineScope {
                        (0 until cores.coerceAtMost(4)).map { workerIdx ->
                            async {
                                val md = MessageDigest.getInstance("SHA-256")
                                var local = 0L
                                val input = ByteArray(64) { (it + workerIdx + round).toByte() }
                                val tEnd = System.nanoTime() + 180_000_000L
                                while (System.nanoTime() < tEnd) {
                                    md.update(input)
                                    val digest = md.digest()
                                    input[0] = digest[0]
                                    local++
                                }
                                local
                            }
                        }.awaitAll().sum()
                    }
                    totalHashes += roundCount
                    onProgress(round / rounds.toFloat())
                }
                val kOpsPerSec = ((totalHashes / 1.8) / 1000.0).toInt().coerceAtLeast(1)
                val score = (kOpsPerSec * 12).coerceIn(100, 99999)
                BenchmarkRunOutcome(
                    kind = kind,
                    score = score,
                    primaryMetricLabel = "$kOpsPerSec kHashes/s ($cores threads)",
                    p95FrameTimeMs = 0f,
                    startTempC = startSnap.batteryTempCelsius,
                    endTempC = endTemp,
                    peakThermalLevel = peakThermal,
                    abortedForThermalSafety = aborted
                )
            }

            BenchmarkKind.MEMORY_BANDWIDTH -> {
                val bufferSizeInts = 1_500_000 // ~6 MB per pass
                val buffer = IntArray(bufferSizeInts) { it xor 0x5A5A }
                val rounds = 10
                var totalMb = 0.0
                var totalSec = 0.0
                for (round in 1..rounds) {
                    val snap = thermalMonitor.readCurrentSnapshot()
                    endTemp = snap.batteryTempCelsius
                    if (snap.thermalLevel.severityRank > peakThermal.severityRank) peakThermal = snap.thermalLevel
                    if (snap.thermalLevel.severityRank >= ThermalLevel.SEVERE.severityRank) {
                        aborted = true
                        break
                    }
                    val t0 = System.nanoTime()
                    var checksum = 0L
                    for (pass in 0..3) {
                        for (i in buffer.indices step 2) {
                            buffer[i] = buffer[i] + pass
                            checksum += buffer[i]
                        }
                    }
                    if (checksum == Long.MIN_VALUE) break
                    val dt = (System.nanoTime() - t0) / 1_000_000_000.0
                    totalSec += dt.coerceAtLeast(0.001)
                    totalMb += (bufferSizeInts * 4.0 * 4.0) / (1024.0 * 1024.0)
                    delay(40L)
                    onProgress(round / rounds.toFloat())
                }
                val mbPerSec = (totalMb / totalSec.coerceAtLeast(0.01)).toInt()
                val score = (mbPerSec * 2).coerceIn(100, 99999)
                BenchmarkRunOutcome(
                    kind = kind,
                    score = score,
                    primaryMetricLabel = "$mbPerSec MB/s sustained",
                    p95FrameTimeMs = 0f,
                    startTempC = startSnap.batteryTempCelsius,
                    endTempC = endTemp,
                    peakThermalLevel = peakThermal,
                    abortedForThermalSafety = aborted
                )
            }

            BenchmarkKind.FRAME_PACING -> {
                val frameTimesMs = mutableListOf<Float>()
                val totalFrames = 180 // ~3s @ 60Hz target
                val targetNs = 16_666_667L
                for (frame in 1..totalFrames) {
                    val tStart = System.nanoTime()
                    // Light deterministic shader-math proxy workload
                    var acc = 0.0
                    for (k in 1..6000) {
                        acc += kotlin.math.sin(k * 0.013) * kotlin.math.cos(frame * 0.05)
                    }
                    if (acc == Double.NaN) break
                    val workNs = System.nanoTime() - tStart
                    val sleepMs = ((targetNs - workNs) / 1_000_000L).coerceAtLeast(0L)
                    if (sleepMs > 0L) delay(sleepMs)
                    val totalFrameMs = (System.nanoTime() - tStart) / 1_000_000f
                    frameTimesMs.add(totalFrameMs)

                    if (frame % 30 == 0) {
                        val snap = thermalMonitor.readCurrentSnapshot()
                        endTemp = snap.batteryTempCelsius
                        if (snap.thermalLevel.severityRank > peakThermal.severityRank) peakThermal = snap.thermalLevel
                        if (snap.thermalLevel.severityRank >= ThermalLevel.SEVERE.severityRank) {
                            aborted = true
                            break
                        }
                        onProgress(frame / totalFrames.toFloat())
                    }
                }
                val sorted = frameTimesMs.sorted()
                val p95 = sorted.getOrElse((sorted.size * 0.95).toInt().coerceAtMost(sorted.lastIndex)) { 16.67f }
                val avgMs = frameTimesMs.average().toFloat().coerceAtLeast(1f)
                val estFps = (1000f / avgMs).coerceAtMost(60f)
                val stabilityScore = ((60f / p95.coerceAtLeast(16.67f)) * 1000f).toInt().coerceIn(100, 10000)
                BenchmarkRunOutcome(
                    kind = kind,
                    score = stabilityScore,
                    primaryMetricLabel = "${String.format("%.1f", estFps)} FPS avg | P95 ${String.format("%.1f", p95)}ms",
                    p95FrameTimeMs = p95,
                    startTempC = startSnap.batteryTempCelsius,
                    endTempC = endTemp,
                    peakThermalLevel = peakThermal,
                    abortedForThermalSafety = aborted
                )
            }
        }
    }
}
