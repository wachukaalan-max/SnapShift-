package com.example.ai

import android.util.Log
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkSnapshot
import com.example.core.model.StabilizerDecision
import com.example.core.model.ThermalSnapshot
import com.example.data.local.GameProfileEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiCoachRecommendation(
    val gameName: String,
    val summary: String,
    val recommendedTargetFps: Int,
    val recommendedMode: String,
    val thermalRiskLevel: String,
    val inGameSettingsAdvice: List<String>,
    val networkAction: String
)

sealed interface AiCoachUiState {
    data object Idle : AiCoachUiState
    data object Loading : AiCoachUiState
    data class Streaming(val partialChars: Int) : AiCoachUiState
    data class Success(val recommendation: AiCoachRecommendation) : AiCoachUiState
    data class Error(val message: String) : AiCoachUiState
}

class GeminiTelemetryCoach {

    private val coachSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise 2-sentence telemetry diagnosis referencing actual thermal, RAM, and SoC metrics."),
            "recommendedTargetFps" to Schema.integer(description = "Must be 30, 45, or 60 based on thermal headroom and device capability."),
            "recommendedMode" to Schema.enumeration(
                values = listOf("INTELLIGENT", "PERFORMANCE", "MANUAL", "BATTERY_SAVER"),
                description = "Best stabilizer operating mode."
            ),
            "thermalRiskLevel" to Schema.enumeration(
                values = listOf("LOW", "MODERATE", "HIGH"),
                description = "Current thermal throttling risk."
            ),
            "inGameSettingsAdvice" to Schema.array(
                items = Schema.string(),
                description = "3 concrete, realistic in-game settings recommendations for the target game without claiming to bypass game limits."
            ),
            "networkAction" to Schema.string(description = "Actionable network recommendation based on diagnostic endpoint RTT/jitter.")
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "You are SnapShift AI Telemetry Coach for Qualcomm Snapdragon Android 12+ gaming smartphones. " +
                "Analyze real device telemetry honestly. Never promise fake FPS multipliers, never recommend disabling OEM thermal limits, " +
                "and keep target FPS strictly within 30, 45, or 60 FPS based on thermal stability."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = coachSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeTelemetry(
        game: GameProfileEntity,
        hardware: HardwareProfile,
        thermal: ThermalSnapshot,
        decision: StabilizerDecision,
        network: NetworkSnapshot,
        shizukuConnected: Boolean,
        onStreamProgress: (Int) -> Unit
    ): AiCoachRecommendation {
        val prompt = buildString {
            appendLine("Analyze this live Snapdragon gaming telemetry and recommend an optimal sustainable profile for ${game.displayName}:")
            appendLine("- Game Package: ${game.packageName}, Category: ${game.category}, Current Target: ${game.targetFps} FPS, Mode: ${game.stabilizerMode}")
            appendLine("- Hardware: ${hardware.series.label} (${hardware.socManufacturer} ${hardware.socModel}), GPU: ${hardware.adrenoGpu}, Cores: ${hardware.cpuCores}, Refresh: ${hardware.currentRefreshRateHz}Hz (Supported: ${hardware.supportedRefreshRatesHz.joinToString()})")
            appendLine("- Memory: ${hardware.availableRamMb} MB free / ${hardware.totalRamMb} MB total (${hardware.availableRamPercent}% free)")
            appendLine("- Thermal: Status=${thermal.thermalLevel.label}, BatteryTemp=${String.format("%.1f", thermal.batteryTempCelsius)}C, Battery=${thermal.batteryPercent}%, Charging=${thermal.isCharging}, PowerSave=${thermal.isPowerSaveMode}, Headroom=${thermal.thermalHeadroom ?: "N/A"}")
            appendLine("- Stabilizer State: ${decision.state.label}, ThermalGuard=${decision.thermalGuardState.label}")
            appendLine("- Shizuku Connected: $shizukuConnected")
            appendLine("- Diagnostic Network: Transport=${network.transport.label}, Score=${network.qualityScore ?: "Unmeasured"}, RTT=${network.rttMs ?: "N/A"}ms, Jitter=${network.jitterMs ?: "N/A"}ms, Loss=${network.packetLossPct ?: "N/A"}%")
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text.orEmpty()
                if (delta.isNotEmpty()) {
                    buffer.append(delta)
                    onStreamProgress(buffer.length)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty telemetry recommendation.")
        }

        val json = JSONObject(jsonText)
        val rawFps = json.optInt("recommendedTargetFps", game.targetFps)
        val safeFps = when {
            rawFps <= 35 -> 30
            rawFps <= 50 -> 45
            else -> 60
        }
        val adviceArr = json.optJSONArray("inGameSettingsAdvice")
        val adviceList = if (adviceArr != null) {
            (0 until adviceArr.length()).map { adviceArr.getString(it) }
        } else emptyList()

        return AiCoachRecommendation(
            gameName = game.displayName,
            summary = json.getString("summary"),
            recommendedTargetFps = safeFps,
            recommendedMode = json.getString("recommendedMode"),
            thermalRiskLevel = json.getString("thermalRiskLevel"),
            inGameSettingsAdvice = adviceList,
            networkAction = json.getString("networkAction")
        )
    }

    companion object {
        private const val TAG = "GeminiTelemetryCoach"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
