package com.example.hud

import com.example.core.model.FpsReading
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkSnapshot
import com.example.core.model.SnapdragonSeries
import com.example.core.model.StabilizerState
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveHudState(
    val gameName: String = "SnapShift Monitor",
    val targetFps: Int = 60,
    val fpsReading: FpsReading = FpsReading(),
    val stabilizerState: StabilizerState = StabilizerState.STABLE,
    val thermal: ThermalSnapshot = ThermalSnapshot(
        thermalLevel = ThermalLevel.NONE,
        thermalHeadroom = null,
        batteryTempCelsius = 0f,
        batteryPercent = 0,
        isCharging = false,
        isPowerSaveMode = false
    ),
    val hardware: HardwareProfile = HardwareProfile(
        isSnapdragon = false,
        series = SnapdragonSeries.NON_SNAPDRAGON,
        socManufacturer = "",
        socModel = "",
        hardwareBoard = "",
        deviceModel = "",
        androidVersionLabel = "",
        apiLevel = 31,
        isAndroid12Plus = true,
        adrenoGpu = "Unavailable",
        isAdrenoDetected = false,
        cpuCores = 8,
        cpuArchitecture = "arm64-v8a",
        cpuFrequenciesMhz = emptyList(),
        totalRamMb = 0L,
        availableRamMb = 0L,
        supportedRefreshRatesHz = listOf(60),
        currentRefreshRateHz = 60,
        adpfPerformanceHintSupported = false,
        gameManagerSupported = false
    ),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val elapsedSeconds: Long = 0L
)

object SnapShiftLiveHudBridge {
    private val _state = MutableStateFlow(LiveHudState())
    val state: StateFlow<LiveHudState> = _state.asStateFlow()

    fun publish(next: LiveHudState) {
        _state.value = next
    }
}
