package com.example.core.shizuku

import android.os.Binder
import android.os.Parcel
import com.example.core.model.FpsConfidence
import com.example.core.model.FpsSource
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Runs inside Shizuku's UserService process (shell UID 2000 when started via ADB).
 * Implements the allowlisted SurfaceFlinger TimeStats / Latency + GfxInfo FPS pipeline
 * and reversible settings controls.
 */
class SnapShiftUserService : Binder() {

    private val ownedOriginalSettings = mutableMapOf<String, String>()

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == INTERFACE_TRANSACTION) {
            reply?.writeString(DESCRIPTOR)
            return true
        }
        if (code !in OP_PING..OP_DESTROY) {
            return super.onTransact(code, data, reply, flags)
        }
        data.enforceInterface(DESCRIPTOR)
        when (code) {
            OP_PING -> {
                reply?.writeNoException()
                reply?.writeInt(1)
                return true
            }
            OP_GET_CAPABILITIES -> {
                val sfOk = runAllowlisted(listOf("dumpsys", "SurfaceFlinger", "--list")).first
                val bgOk = runAllowlisted(listOf("dumpsys", "activity", "processes")).first
                val settingsOk = runAllowlisted(listOf("settings", "get", "system", "screen_off_timeout")).first
                reply?.writeNoException()
                reply?.writeInt(1) // systemInfo
                reply?.writeInt(if (sfOk) 1 else 0)
                reply?.writeInt(if (bgOk) 1 else 0)
                reply?.writeInt(if (settingsOk) 1 else 0)
                return true
            }
            OP_GET_SURFACE_DIAGNOSTICS -> {
                val pkg = data.readString().orEmpty()
                val safePkg = pkg.takeIf { PACKAGE_REGEX.matches(it) }
                if (safePkg == null) {
                    reply?.writeNoException()
                    reply?.writeInt(0)
                    reply?.writeString("")
                    reply?.writeFloat(-1f)
                    reply?.writeFloat(-1f)
                    reply?.writeInt(0)
                    reply?.writeString(FpsSource.UNAVAILABLE.name)
                    reply?.writeString(FpsConfidence.UNAVAILABLE.name)
                    reply?.writeInt(0)
                    reply?.writeString("FPS unavailable: invalid package identifier")
                    return true
                }
                val parsed = measureSurfaceFpsPipeline(safePkg)
                reply?.writeNoException()
                reply?.writeInt(if (parsed.reliable) 1 else 0)
                reply?.writeString(parsed.layerName ?: "")
                reply?.writeFloat(parsed.measuredFps ?: -1f)
                reply?.writeFloat(parsed.frameTimeMs ?: -1f)
                reply?.writeInt(parsed.jankFramesCount)
                reply?.writeString(parsed.source.name)
                reply?.writeString(parsed.confidence.name)
                reply?.writeInt(if (parsed.isStale) 1 else 0)
                reply?.writeString(parsed.note)
                return true
            }
            OP_INSPECT_BACKGROUND -> {
                val (ok, output) = runAllowlisted(listOf("dumpsys", "activity", "lru"))
                val lines = output.lines().filter { it.contains("Proc #") }
                val cached = lines.count { it.contains("cch", ignoreCase = true) }
                reply?.writeNoException()
                reply?.writeInt(if (ok) 1 else 0)
                reply?.writeInt(lines.size)
                reply?.writeInt(cached)
                reply?.writeString(if (ok) "${lines.size} active/cached entries inspected" else "Process inspection unavailable")
                return true
            }
            OP_GET_SCREEN_TIMEOUT -> {
                val (ok, output) = runAllowlisted(listOf("settings", "get", "system", "screen_off_timeout"))
                reply?.writeNoException()
                reply?.writeInt(if (ok) 1 else 0)
                reply?.writeString(output.trim())
                return true
            }
            OP_APPLY_SETTING -> {
                val settingId = data.readString().orEmpty()
                val value = data.readString().orEmpty()
                val result = handleApplySetting(settingId, value)
                reply?.writeNoException()
                reply?.writeInt(if (result.first) 1 else 0)
                reply?.writeString(result.second)
                reply?.writeString(result.third ?: "")
                return true
            }
            OP_RESTORE_SETTINGS -> {
                val restoredCount = restoreOwnedSettings()
                reply?.writeNoException()
                reply?.writeInt(restoredCount)
                return true
            }
            OP_DESTROY -> {
                restoreOwnedSettings()
                reply?.writeNoException()
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }

    /**
     * Multi-stage SurfaceFlinger FPS pipeline:
     * 1. Layer matching via `dumpsys SurfaceFlinger --list` (preferring game SurfaceView layers)
     * 2. SurfaceFlinger TimeStats dump (`--timestats -dump`) if exposed for that package/layer
     * 3. SurfaceFlinger `--latency <layer>` rolling frame timestamp calculation
     * 4. Fallback to `dumpsys gfxinfo <pkg> framestats`
     * Returns unavailable explicitly if all providers fail or timestamps are stale.
     */
    private fun measureSurfaceFpsPipeline(pkg: String): SurfaceDiagnostics {
        val (listOk, listOut) = runAllowlisted(listOf("dumpsys", "SurfaceFlinger", "--list"))
        val matchedLayer = if (listOk) findBestGameLayer(pkg, listOut) else null

        // Provider A1: SurfaceFlinger --latency <layer>
        if (matchedLayer != null && LAYER_NAME_REGEX.matches(matchedLayer)) {
            val (latOk, latOut) = runAllowlisted(listOf("dumpsys", "SurfaceFlinger", "--latency", matchedLayer))
            if (latOk) {
                val latencyDiag = parseSurfaceFlingerLatency(pkg, matchedLayer, latOut)
                if (latencyDiag != null) {
                    return latencyDiag
                }
            }
        }

        // Provider A2: SurfaceFlinger --timestats -dump (Android 12+ TimeStats)
        val (tsOk, tsOut) = runAllowlisted(listOf("dumpsys", "SurfaceFlinger", "--timestats", "-dump"))
        if (tsOk && tsOut.isNotBlank()) {
            val tsDiag = parseSurfaceFlingerTimeStats(pkg, matchedLayer, tsOut)
            if (tsDiag != null) {
                return tsDiag
            }
        }

        // Provider B: dumpsys gfxinfo <pkg> framestats
        val (gfxOk, gfxOut) = runAllowlisted(listOf("dumpsys", "gfxinfo", pkg, "framestats"))
        if (gfxOk && gfxOut.isNotBlank()) {
            val gfxDiag = parseGfxInfo(pkg, matchedLayer, gfxOut)
            if (gfxDiag != null) {
                return gfxDiag
            }
        }

        return SurfaceDiagnostics(
            packageName = pkg,
            layerName = matchedLayer,
            measuredFps = null,
            frameTimeMs = null,
            jankFramesCount = 0,
            reliable = false,
            source = FpsSource.UNAVAILABLE,
            confidence = FpsConfidence.UNAVAILABLE,
            isStale = true,
            note = "FPS unavailable: SurfaceFlinger & GfxInfo returned no active game frames"
        )
    }

    private fun findBestGameLayer(pkg: String, listOutput: String): String? {
        val candidates = listOutput.lines()
            .map { it.trim() }
            .filter { line ->
                line.contains(pkg, ignoreCase = false) &&
                    !line.contains("Screenshot", ignoreCase = true) &&
                    !line.contains("Snapshot", ignoreCase = true)
            }
        if (candidates.isEmpty()) return null
        // Prefer SurfaceView game rendering layers over container/activity layers
        return candidates.firstOrNull { it.startsWith("SurfaceView[") }
            ?: candidates.firstOrNull { it.contains("SurfaceView", ignoreCase = true) }
            ?: candidates.firstOrNull()
    }

    private fun parseSurfaceFlingerLatency(
        pkg: String,
        layer: String,
        output: String
    ): SurfaceDiagnostics? {
        val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 4) return null
        // Line 0 is refresh period in nanoseconds; subsequent lines have 3 tab-separated longs:
        // desiredPresentTime \t actualPresentTime \t frameReadyTime
        val presentTimestampsNs = lines.drop(1).mapNotNull { row ->
            val parts = row.split(Regex("\\s+"))
            if (parts.size >= 3) {
                val actualPresent = parts[1].toLongOrNull() ?: return@mapNotNull null
                // Filter invalid/pending sentinel timestamps (0 or Long.MAX_VALUE)
                if (actualPresent > 0L && actualPresent < Long.MAX_VALUE / 2L) actualPresent else null
            } else null
        }.sorted()

        if (presentTimestampsNs.size < 5) return null
        val latestNs = presentTimestampsNs.last()
        val windowStartNs = latestNs - 2_000_000_000L // rolling 2s window
        val recent = presentTimestampsNs.filter { it >= windowStartNs }
        if (recent.size < 3) {
            return SurfaceDiagnostics(
                packageName = pkg,
                layerName = layer,
                measuredFps = null,
                frameTimeMs = null,
                jankFramesCount = 0,
                reliable = false,
                source = FpsSource.UNAVAILABLE,
                confidence = FpsConfidence.UNAVAILABLE,
                isStale = true,
                note = "FPS unavailable: SurfaceFlinger frames are stale"
            )
        }
        val spanSec = (recent.last() - recent.first()) / 1_000_000_000.0
        if (spanSec <= 0.15) return null
        val fps = ((recent.size - 1) / spanSec).toFloat().coerceIn(1f, 144f)
        val avgFrameMs = 1000f / fps
        return SurfaceDiagnostics(
            packageName = pkg,
            layerName = layer,
            measuredFps = fps,
            frameTimeMs = avgFrameMs,
            jankFramesCount = 0,
            reliable = true,
            source = FpsSource.SURFACEFLINGER_LATENCY,
            confidence = FpsConfidence.HIGH,
            isStale = false,
            note = "Measured ${recent.size - 1} frames over ${String.format("%.2f", spanSec)}s via SurfaceFlinger"
        )
    }

    private fun parseSurfaceFlingerTimeStats(
        pkg: String,
        preferredLayer: String?,
        output: String
    ): SurfaceDiagnostics? {
        val lines = output.lines()
        val layerSectionIdx = lines.indexOfFirst { line ->
            (preferredLayer != null && line.contains(preferredLayer)) || line.contains(pkg)
        }
        if (layerSectionIdx < 0) return null
        val slice = lines.drop(layerSectionIdx).take(35).joinToString("\n")
        val fpsMatch = Regex("averageFPS\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE)
            .find(slice)
            ?: Regex("fps\\s*[:=]\\s*([0-9]+(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE).find(slice)
        val fps = fpsMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()?.takeIf { it in 1f..144f } ?: return null
        return SurfaceDiagnostics(
            packageName = pkg,
            layerName = preferredLayer ?: pkg,
            measuredFps = fps,
            frameTimeMs = 1000f / fps,
            jankFramesCount = 0,
            reliable = true,
            source = FpsSource.SURFACEFLINGER_TIMESTATS,
            confidence = FpsConfidence.HIGH,
            isStale = false,
            note = "Measured via SurfaceFlinger TimeStats"
        )
    }

    private fun parseGfxInfo(pkg: String, layer: String?, output: String): SurfaceDiagnostics? {
        val jankLine = output.lines().firstOrNull { it.contains("Janky frames:") }
        val jankCount = jankLine?.substringAfter("Janky frames:")?.trim()?.substringBefore(" ")?.toIntOrNull() ?: 0
        val p50Line = output.lines().firstOrNull { it.contains("50th percentile:") }
        val p50Ms = p50Line?.substringAfter("50th percentile:")?.trim()?.removeSuffix("ms")?.toFloatOrNull()
        val estFps = p50Ms?.takeIf { it > 0f }?.let { (1000f / it).coerceIn(1f, 144f) } ?: return null
        return SurfaceDiagnostics(
            packageName = pkg,
            layerName = layer ?: "$pkg/MainSurface",
            measuredFps = estFps,
            frameTimeMs = p50Ms,
            jankFramesCount = jankCount,
            reliable = true,
            source = FpsSource.GFXINFO_FRAMESTATS,
            confidence = FpsConfidence.MEDIUM,
            isStale = false,
            note = "Estimated from GfxInfo P50 frame time"
        )
    }

    private fun handleApplySetting(settingId: String, value: String): Triple<Boolean, String, String?> {
        if (settingId == SETTING_SCREEN_TIMEOUT) {
            val allowed = setOf("60000", "120000", "300000", "600000")
            if (value !in allowed) {
                return Triple(false, "Rejected unsupported timeout value", null)
            }
            val (readOk, currentRaw) = runAllowlisted(listOf("settings", "get", "system", "screen_off_timeout"))
            val currentVal = currentRaw.trim()
            if (readOk && currentVal.isNotBlank() && currentVal != "null" && !ownedOriginalSettings.containsKey(settingId)) {
                ownedOriginalSettings[settingId] = currentVal
            }
            val (writeOk, writeOut) = runAllowlisted(listOf("settings", "put", "system", "screen_off_timeout", value))
            return if (writeOk) {
                Triple(true, "Applied screen timeout ${value.toInt() / 1000}s", ownedOriginalSettings[settingId])
            } else {
                Triple(false, "Failed to update screen timeout: $writeOut", null)
            }
        }
        return Triple(false, "Unknown or unsupported setting: $settingId", null)
    }

    private fun restoreOwnedSettings(): Int {
        var restored = 0
        val timeoutOrig = ownedOriginalSettings.remove(SETTING_SCREEN_TIMEOUT)
        if (!timeoutOrig.isNullOrBlank()) {
            val (ok, _) = runAllowlisted(listOf("settings", "put", "system", "screen_off_timeout", timeoutOrig))
            if (ok) restored++
        }
        return restored
    }

    private fun runAllowlisted(command: List<String>): Pair<Boolean, String> {
        return try {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(2500L, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false to "Operation timed out"
            }
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            (process.exitValue() == 0) to output
        } catch (e: Exception) {
            false to (e.message ?: "Execution failed")
        }
    }

    companion object {
        const val DESCRIPTOR = "com.example.core.shizuku.ISnapShiftSystemService"
        const val OP_PING = FIRST_CALL_TRANSACTION + 0
        const val OP_GET_CAPABILITIES = FIRST_CALL_TRANSACTION + 1
        const val OP_GET_SURFACE_DIAGNOSTICS = FIRST_CALL_TRANSACTION + 2
        const val OP_INSPECT_BACKGROUND = FIRST_CALL_TRANSACTION + 3
        const val OP_GET_SCREEN_TIMEOUT = FIRST_CALL_TRANSACTION + 4
        const val OP_APPLY_SETTING = FIRST_CALL_TRANSACTION + 5
        const val OP_RESTORE_SETTINGS = FIRST_CALL_TRANSACTION + 6
        const val OP_DESTROY = FIRST_CALL_TRANSACTION + 7
        const val SETTING_SCREEN_TIMEOUT = "display.screen_off_timeout"
        private val PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
        private val LAYER_NAME_REGEX = Regex("^[a-zA-Z0-9._/\\-\\[\\]#$: ]+$")
    }
}
