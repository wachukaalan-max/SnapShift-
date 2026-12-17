package com.example.core.stabilizer

import com.example.core.model.FpsConfidence
import com.example.core.model.FpsReading
import com.example.core.model.FpsTarget
import com.example.core.model.HardwareProfile
import com.example.core.model.StabilizerDecision
import com.example.core.model.StabilizerMode
import com.example.core.model.StabilizerState
import com.example.core.model.ThermalGuardState
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot

class AdaptiveStabilizerEngine {

    private var thermalGuardState = ThermalGuardState.NORMAL
    private var belowModerateSinceMs: Long? = null
    private var unstableFpsSinceMs: Long? = null

    fun reset() {
        thermalGuardState = ThermalGuardState.NORMAL
        belowModerateSinceMs = null
        unstableFpsSinceMs = null
    }

    fun evaluate(
        hardware: HardwareProfile,
        thermal: ThermalSnapshot,
        fpsReading: FpsReading,
        targetFps: FpsTarget,
        fallbackFps: FpsTarget,
        mode: StabilizerMode,
        thermalProtectionEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): StabilizerDecision {
        updateThermalGuard(thermal.thermalLevel, nowMs)

        val memoryPressure = hardware.availableRamPercent in 1..9
        val reliableFps = fpsReading.confidence != FpsConfidence.UNAVAILABLE && fpsReading.actualFps != null
        val fpsValue = fpsReading.actualFps ?: 0f

        if (reliableFps && fpsValue < (targetFps.fps - 10)) {
            if (unstableFpsSinceMs == null) unstableFpsSinceMs = nowMs
        } else {
            unstableFpsSinceMs = null
        }
        val sustainedFrameDrop = unstableFpsSinceMs != null && (nowMs - unstableFpsSinceMs!!) >= 5_000L

        // Manufacturer thermal protection always takes priority when enabled
        if (thermalProtectionEnabled && thermal.thermalLevel.severityRank >= ThermalLevel.SEVERE.severityRank) {
            return StabilizerDecision(
                state = StabilizerState.THERMAL_PROTECTION,
                thermalGuardState = thermalGuardState,
                actions = listOf(
                    "stop_optional_boosts",
                    "preserve_oem_thermal_limits",
                    "recommend_sustainable_fps_target"
                ),
                recommendation = "Thermal status is ${thermal.thermalLevel.label} (${String.format("%.1f", thermal.batteryTempCelsius)}°C). Switch in-game cap to ${fallbackFps.label} (${String.format("%.2f", fallbackFps.budgetMs)}ms budget) to cool down.",
                recommendedFpsTarget = fallbackFps,
                timestampMs = nowMs
            )
        }

        if (thermalGuardState == ThermalGuardState.RECOVERY) {
            return StabilizerDecision(
                state = StabilizerState.COOLDOWN,
                thermalGuardState = thermalGuardState,
                actions = listOf(
                    "hold_aggressive_optimizations",
                    "verify_30s_thermal_cooldown"
                ),
                recommendation = "Cooling recovery active. Hold ${fallbackFps.label} until thermals remain below Moderate for 30s.",
                recommendedFpsTarget = fallbackFps,
                timestampMs = nowMs
            )
        }

        if (thermal.thermalLevel == ThermalLevel.MODERATE || thermal.thermalHeadroom?.let { it < 0.35f } == true) {
            return StabilizerDecision(
                state = StabilizerState.THERMAL_PROTECTION,
                thermalGuardState = thermalGuardState,
                actions = listOf(
                    "increase_thermal_monitoring",
                    "avoid_aggressive_optimizations"
                ),
                recommendation = if (targetFps == FpsTarget.FPS_60 && mode != StabilizerMode.PERFORMANCE) {
                    "Moderate thermal load detected. Consider stepping down to 45 FPS or ${fallbackFps.label} for sustained pacing."
                } else {
                    "Moderate thermal load detected; monitoring headroom closely without overriding OEM limits."
                },
                recommendedFpsTarget = if (targetFps == FpsTarget.FPS_60) FpsTarget.FPS_45 else targetFps,
                timestampMs = nowMs
            )
        }

        if (sustainedFrameDrop) {
            return StabilizerDecision(
                state = StabilizerState.RECOVERY,
                thermalGuardState = thermalGuardState,
                actions = listOf(
                    "inspect_cpu_pressure",
                    "inspect_memory_pressure",
                    "inspect_frame_time"
                ),
                recommendation = "Measured ${fpsValue.toInt()} FPS below ${targetFps.label} target for 5s+. Lower shader/shadow preset or target ${fallbackFps.label}.",
                recommendedFpsTarget = fallbackFps,
                timestampMs = nowMs
            )
        }

        if (memoryPressure) {
            return StabilizerDecision(
                state = StabilizerState.RECOVERY,
                thermalGuardState = thermalGuardState,
                actions = listOf(
                    "inspect_background_activity",
                    "avoid_killing_game_processes"
                ),
                recommendation = "Available RAM is ${hardware.availableRamPercent}% (${hardware.availableRamMb} MB). Close heavy background apps before launching.",
                recommendedFpsTarget = targetFps,
                timestampMs = nowMs
            )
        }

        val activeModeAction = when (mode) {
            StabilizerMode.INTELLIGENT -> "maintain_intelligent_adpf_profile"
            StabilizerMode.PERFORMANCE -> "prioritize_responsiveness_within_thermal_guard"
            StabilizerMode.MANUAL -> "apply_user_permitted_settings_only"
            StabilizerMode.BATTERY_SAVER -> "enforce_conservative_power_budget"
        }

        val effectiveRecTarget = if (mode == StabilizerMode.BATTERY_SAVER) FpsTarget.FPS_30 else targetFps

        return StabilizerDecision(
            state = StabilizerState.STABLE,
            thermalGuardState = thermalGuardState,
            actions = listOf(activeModeAction),
            recommendation = "System nominal (${String.format("%.1f", thermal.batteryTempCelsius)}°C). Holding ${effectiveRecTarget.label} (${String.format("%.2f", effectiveRecTarget.budgetMs)}ms frame budget).",
            recommendedFpsTarget = effectiveRecTarget,
            timestampMs = nowMs
        )
    }

    private fun updateThermalGuard(level: ThermalLevel, nowMs: Long) {
        when (thermalGuardState) {
            ThermalGuardState.NORMAL -> {
                if (level == ThermalLevel.LIGHT) {
                    thermalGuardState = ThermalGuardState.MONITOR
                } else if (level == ThermalLevel.MODERATE) {
                    thermalGuardState = ThermalGuardState.WARNING
                } else if (level.severityRank >= ThermalLevel.SEVERE.severityRank) {
                    thermalGuardState = ThermalGuardState.PROTECTION
                }
            }
            ThermalGuardState.MONITOR -> {
                when {
                    level.severityRank >= ThermalLevel.SEVERE.severityRank -> thermalGuardState = ThermalGuardState.PROTECTION
                    level == ThermalLevel.MODERATE -> thermalGuardState = ThermalGuardState.WARNING
                    level == ThermalLevel.NONE -> thermalGuardState = ThermalGuardState.NORMAL
                }
            }
            ThermalGuardState.WARNING -> {
                when {
                    level.severityRank >= ThermalLevel.SEVERE.severityRank -> thermalGuardState = ThermalGuardState.PROTECTION
                    level.severityRank < ThermalLevel.MODERATE.severityRank -> {
                        belowModerateSinceMs = nowMs
                        thermalGuardState = ThermalGuardState.RECOVERY
                    }
                }
            }
            ThermalGuardState.PROTECTION -> {
                if (level.severityRank < ThermalLevel.MODERATE.severityRank) {
                    belowModerateSinceMs = nowMs
                    thermalGuardState = ThermalGuardState.RECOVERY
                }
            }
            ThermalGuardState.RECOVERY -> {
                if (level.severityRank >= ThermalLevel.SEVERE.severityRank) {
                    belowModerateSinceMs = null
                    thermalGuardState = ThermalGuardState.PROTECTION
                } else if (level == ThermalLevel.MODERATE) {
                    belowModerateSinceMs = null
                    thermalGuardState = ThermalGuardState.WARNING
                } else {
                    val start = belowModerateSinceMs ?: nowMs.also { belowModerateSinceMs = it }
                    if (nowMs - start >= 30_000L) {
                        belowModerateSinceMs = null
                        thermalGuardState = if (level == ThermalLevel.NONE) {
                            ThermalGuardState.NORMAL
                        } else {
                            ThermalGuardState.MONITOR
                        }
                    }
                }
            }
        }
    }
}
