package com.example.core.model

enum class SnapdragonSeries(val label: String) {
    SERIES_8("Snapdragon 8 Series"),
    SERIES_7("Snapdragon 7 Series"),
    SERIES_6("Snapdragon 6 Series"),
    SERIES_4("Snapdragon 4 Series"),
    OTHER_QUALCOMM("Qualcomm Snapdragon"),
    NON_SNAPDRAGON("Non-Snapdragon / Emulator")
}

data class HardwareProfile(
    val isSnapdragon: Boolean,
    val series: SnapdragonSeries,
    val socManufacturer: String,
    val socModel: String,
    val hardwareBoard: String,
    val deviceModel: String,
    val androidVersionLabel: String,
    val apiLevel: Int,
    val isAndroid12Plus: Boolean,
    val adrenoGpu: String,
    val isAdrenoDetected: Boolean,
    val cpuCores: Int,
    val cpuArchitecture: String,
    val cpuFrequenciesMhz: List<Int>,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val supportedRefreshRatesHz: List<Int>,
    val currentRefreshRateHz: Int,
    val adpfPerformanceHintSupported: Boolean,
    val gameManagerSupported: Boolean
) {
    val availableRamPercent: Int
        get() = if (totalRamMb > 0) ((availableRamMb * 100L) / totalRamMb).toInt().coerceIn(0, 100) else 0

    val usedRamMb: Long
        get() = (totalRamMb - availableRamMb).coerceAtLeast(0L)
}

enum class ThermalLevel(val label: String, val severityRank: Int) {
    NONE("Nominal", 0),
    LIGHT("Warm", 1),
    MODERATE("Moderate", 2),
    SEVERE("Severe", 3),
    CRITICAL("Critical", 4),
    EMERGENCY("Emergency", 5)
}

data class ThermalSnapshot(
    val thermalLevel: ThermalLevel,
    val thermalHeadroom: Float?,
    val batteryTempCelsius: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class StabilizerMode(val label: String, val summary: String) {
    INTELLIGENT("Intelligent", "Adaptive rules balancing 30–60 FPS and thermals"),
    PERFORMANCE("Performance", "Prioritizes responsiveness within OEM thermal limits"),
    MANUAL("Manual", "User-controlled permitted tweaks only"),
    BATTERY_SAVER("Battery Saver", "Extends playtime with conservative 30 FPS budget")
}

enum class StabilizerState(val label: String) {
    STABLE("STABLE"),
    RECOVERY("RECOVERY"),
    THERMAL_PROTECTION("THERMAL PROTECTION"),
    COOLDOWN("COOLDOWN")
}

enum class ThermalGuardState(val label: String) {
    NORMAL("NORMAL"),
    MONITOR("MONITOR"),
    WARNING("WARNING"),
    PROTECTION("PROTECTION"),
    RECOVERY("RECOVERY")
}

enum class FpsTarget(val fps: Int, val budgetMs: Float, val label: String) {
    FPS_30(30, 33.33f, "30 FPS"),
    FPS_45(45, 22.22f, "45 FPS"),
    FPS_60(60, 16.67f, "60 FPS")
}

enum class FpsSource(val label: String) {
    SURFACEFLINGER_TIMESTATS("SurfaceFlinger TimeStats"),
    SURFACEFLINGER_LATENCY("SurfaceFlinger Latency"),
    GFXINFO_FRAMESTATS("GfxInfo FrameStats"),
    LOCAL_BENCHMARK("Local Frame Pacing"),
    UNAVAILABLE("Measurement unavailable")
}

enum class FpsConfidence(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    UNAVAILABLE("Unavailable")
}

data class FpsReading(
    val actualFps: Float? = null,
    val frameTimeMs: Float? = null,
    val source: FpsSource = FpsSource.UNAVAILABLE,
    val confidence: FpsConfidence = FpsConfidence.UNAVAILABLE,
    val layerName: String? = null,
    val isStale: Boolean = false,
    val statusMessage: String = "FPS unavailable"
)

data class StabilizerDecision(
    val state: StabilizerState,
    val thermalGuardState: ThermalGuardState,
    val actions: List<String>,
    val recommendation: String,
    val recommendedFpsTarget: FpsTarget?,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class NetworkTransport(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Cellular"),
    ETHERNET("Ethernet"),
    OFFLINE("Offline"),
    OTHER("Other")
}

enum class NetworkClassification(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    UNSTABLE("Unstable"),
    POOR("Poor"),
    UNMEASURED("Ready to Probe")
}

data class NetworkSnapshot(
    val isConnected: Boolean = false,
    val isValidated: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.OFFLINE,
    val isMetered: Boolean = false,
    val linkDownstreamKbps: Int = 0,
    val linkUpstreamKbps: Int = 0,
    val wifiRssiDbm: Int? = null,
    val wifiLinkSpeedMbps: Int? = null,
    val endpointHost: String = "1.1.1.1:443",
    val rttMs: Float? = null,
    val jitterMs: Float? = null,
    val packetLossPct: Float? = null,
    val qualityScore: Int? = null,
    val classification: NetworkClassification = NetworkClassification.UNMEASURED,
    val isProbing: Boolean = false,
    val recommendation: String = "Run diagnostic probe to measure latency & jitter to test endpoint."
)

enum class ShizukuConnectionState(val label: String) {
    NOT_INSTALLED("Not Installed"),
    INSTALLED_NOT_RUNNING("Installed (Not Running)"),
    RUNNING_UNAUTHORIZED("Running (Unauthorized)"),
    AUTHORIZED("Authorized"),
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected")
}

data class ShizukuCapabilities(
    val systemInformation: Boolean = false,
    val surfaceFlingerStats: Boolean = false,
    val backgroundInspection: Boolean = false,
    val displaySettings: Boolean = false,
    val cpuFrequencyControl: Boolean = false,
    val gpuFrequencyControl: Boolean = false,
    val thermalOverride: Boolean = false,
    val statusDetail: String = "Standard Android mode active"
)
