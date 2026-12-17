package com.example

import com.example.core.model.FpsConfidence
import com.example.core.model.FpsReading
import com.example.core.model.FpsSource
import com.example.core.model.FpsTarget
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkClassification
import com.example.core.model.SnapdragonSeries
import com.example.core.model.StabilizerMode
import com.example.core.model.StabilizerState
import com.example.core.model.ThermalGuardState
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot
import com.example.core.networking.NetworkStabilizerEngine
import com.example.core.stabilizer.AdaptiveStabilizerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    private fun sampleHardware(availRamMb: Long = 4096L, totalRamMb: Long = 8192L) = HardwareProfile(
        isSnapdragon = true,
        series = SnapdragonSeries.SERIES_8,
        socManufacturer = "Qualcomm",
        socModel = "SM8650",
        hardwareBoard = "qcom",
        deviceModel = "Snapdragon Test",
        androidVersionLabel = "Android 15 (API 35)",
        apiLevel = 35,
        isAndroid12Plus = true,
        adrenoGpu = "Adreno (TM) 750",
        isAdrenoDetected = true,
        cpuCores = 8,
        cpuArchitecture = "arm64-v8a",
        cpuFrequenciesMhz = listOf(2800, 3200),
        totalRamMb = totalRamMb,
        availableRamMb = availRamMb,
        supportedRefreshRatesHz = listOf(60, 120),
        currentRefreshRateHz = 120,
        adpfPerformanceHintSupported = true,
        gameManagerSupported = true
    )

    @Test
    fun stabilizerEntersThermalProtectionOnSevereHeat() {
        val engine = AdaptiveStabilizerEngine()
        val decision = engine.evaluate(
            hardware = sampleHardware(),
            thermal = ThermalSnapshot(
                thermalLevel = ThermalLevel.SEVERE,
                thermalHeadroom = 0.2f,
                batteryTempCelsius = 44.5f,
                batteryPercent = 68,
                isCharging = false,
                isPowerSaveMode = false
            ),
            fpsReading = FpsReading(48f, 20.8f, FpsSource.SURFACEFLINGER_TIMESTATS, FpsConfidence.HIGH),
            targetFps = FpsTarget.FPS_60,
            fallbackFps = FpsTarget.FPS_30,
            mode = StabilizerMode.PERFORMANCE,
            thermalProtectionEnabled = true,
            nowMs = 10_000L
        )
        assertEquals(StabilizerState.THERMAL_PROTECTION, decision.state)
        assertEquals(ThermalGuardState.PROTECTION, decision.thermalGuardState)
        assertEquals(FpsTarget.FPS_30, decision.recommendedFpsTarget)
        assertEquals("FPS unavailable", FpsReading().statusMessage)
    }

    @Test
    fun stabilizerRequires30sRecoveryBeforeNormal() {
        val engine = AdaptiveStabilizerEngine()
        val hw = sampleHardware()
        val severe = ThermalSnapshot(ThermalLevel.SEVERE, 0.1f, 45f, 50, false, false)
        val cool = ThermalSnapshot(ThermalLevel.NONE, 1.0f, 32f, 50, false, false)

        engine.evaluate(hw, severe, FpsReading(), FpsTarget.FPS_60, FpsTarget.FPS_30, StabilizerMode.INTELLIGENT, true, 1000L)
        val cooldown = engine.evaluate(hw, cool, FpsReading(), FpsTarget.FPS_60, FpsTarget.FPS_30, StabilizerMode.INTELLIGENT, true, 10_000L)
        assertEquals(StabilizerState.COOLDOWN, cooldown.state)
        assertEquals(ThermalGuardState.RECOVERY, cooldown.thermalGuardState)

        val recovered = engine.evaluate(hw, cool, FpsReading(), FpsTarget.FPS_60, FpsTarget.FPS_30, StabilizerMode.INTELLIGENT, true, 42_000L)
        assertEquals(StabilizerState.STABLE, recovered.state)
        assertEquals(ThermalGuardState.NORMAL, recovered.thermalGuardState)
    }

    @Test
    fun networkQualityScoreClassifiesAccurately() {
        val excellent = NetworkStabilizerEngine.computeQualityScore(rttMs = 18f, jitterMs = 2f, packetLossPct = 0f)
        assertTrue(excellent >= 90)
        assertEquals(NetworkClassification.EXCELLENT, NetworkStabilizerEngine.classifyScore(excellent, true))

        val poor = NetworkStabilizerEngine.computeQualityScore(rttMs = 220f, jitterMs = 45f, packetLossPct = 20f)
        assertTrue(poor < 50)
        assertEquals(NetworkClassification.POOR, NetworkStabilizerEngine.classifyScore(poor, true))
    }
}
