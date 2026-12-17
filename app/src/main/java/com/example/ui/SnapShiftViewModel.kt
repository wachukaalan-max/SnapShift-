package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiCoachRecommendation
import com.example.ai.AiCoachUiState
import com.example.ai.GeminiTelemetryCoach
import com.example.core.benchmark.BenchmarkEngine
import com.example.core.benchmark.BenchmarkKind
import com.example.core.gamediscovery.DiscoveredApp
import com.example.core.gamediscovery.GameDiscoveryEngine
import com.example.core.hardware.HardwareInspector
import com.example.core.hardware.ThermalAndPowerMonitor
import com.example.core.model.FpsConfidence
import com.example.core.model.FpsReading
import com.example.core.model.FpsSource
import com.example.core.model.FpsTarget
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkSnapshot
import com.example.core.model.ShizukuCapabilities
import com.example.core.model.ShizukuConnectionState
import com.example.core.model.SnapdragonSeries
import com.example.core.model.StabilizerDecision
import com.example.core.model.StabilizerMode
import com.example.core.model.StabilizerState
import com.example.core.model.ThermalGuardState
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot
import com.example.core.networking.NetworkStabilizerEngine
import com.example.core.shizuku.AuditRecord
import com.example.core.shizuku.BackgroundDiagnostics
import com.example.core.shizuku.ShizukuManager
import com.example.core.shizuku.SnapShiftUserService
import com.example.core.stabilizer.AdaptiveStabilizerEngine
import com.example.data.local.BenchmarkEntity
import com.example.data.local.GameProfileEntity
import com.example.data.local.SessionLogEntity
import com.example.data.local.SnapShiftDatabase
import com.example.data.local.SnapShiftRepository
import com.example.data.preferences.HudPreferences
import com.example.data.preferences.ThemePreferences
import com.example.data.preferences.UserPreferencesStore
import com.example.hud.FloatingHudService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActiveSessionUi(
    val game: GameProfileEntity,
    val resolvedPackage: String,
    val startedAtMs: Long,
    val elapsedSeconds: Long,
    val startTempC: Float,
    val peakTempC: Float,
    val peakThermalLevel: ThermalLevel,
    val ownedSettingsApplied: Boolean
)

class SnapShiftViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val hardwareInspector = HardwareInspector(appContext)
    private val thermalMonitor = ThermalAndPowerMonitor(appContext)
    private val shizukuManager = ShizukuManager(appContext)
    private val stabilizerEngine = AdaptiveStabilizerEngine()
    private val networkEngine = NetworkStabilizerEngine(appContext)
    private val gameDiscovery = GameDiscoveryEngine(appContext)
    private val benchmarkEngine = BenchmarkEngine(thermalMonitor)
    private val geminiCoach = GeminiTelemetryCoach()

    private val db = SnapShiftDatabase.getInstance(appContext)
    private val repository = SnapShiftRepository(db.dao())
    private val prefsStore = UserPreferencesStore(appContext)

    private val _hardwareProfile = MutableStateFlow(
        HardwareProfile(
            isSnapdragon = false,
            series = SnapdragonSeries.NON_SNAPDRAGON,
            socManufacturer = "Scanning...",
            socModel = "...",
            hardwareBoard = Build.HARDWARE,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersionLabel = "Android ${Build.VERSION.RELEASE}",
            apiLevel = Build.VERSION.SDK_INT,
            isAndroid12Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            adrenoGpu = "Inspecting...",
            isAdrenoDetected = false,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuArchitecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            cpuFrequenciesMhz = emptyList(),
            totalRamMb = 0L,
            availableRamMb = 0L,
            supportedRefreshRatesHz = listOf(60),
            currentRefreshRateHz = 60,
            adpfPerformanceHintSupported = false,
            gameManagerSupported = false
        )
    )
    val hardwareProfile: StateFlow<HardwareProfile> = _hardwareProfile.asStateFlow()

    val thermalSnapshot: StateFlow<ThermalSnapshot> = thermalMonitor.observeTelemetry(2000L)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = thermalMonitor.readCurrentSnapshot()
        )

    val shizukuState: StateFlow<ShizukuConnectionState> = shizukuManager.connectionState
    val shizukuCapabilities: StateFlow<ShizukuCapabilities> = shizukuManager.capabilities
    val shizukuAuditLog: StateFlow<List<AuditRecord>> = shizukuManager.auditLog

    val networkSnapshot: StateFlow<NetworkSnapshot> = networkEngine.snapshot

    val gameProfiles: StateFlow<List<GameProfileEntity>> = repository.gameProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionLogs: StateFlow<List<SessionLogEntity>> = repository.sessionLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val benchmarks: StateFlow<List<BenchmarkEntity>> = repository.benchmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val themePreferences: StateFlow<ThemePreferences> = prefsStore.themePreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreferences())

    val hudPreferences: StateFlow<HudPreferences> = prefsStore.hudPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HudPreferences())

    private val _installedMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val installedMap: StateFlow<Map<String, Boolean>> = _installedMap.asStateFlow()

    private val _launchableApps = MutableStateFlow<List<DiscoveredApp>>(emptyList())
    val launchableApps: StateFlow<List<DiscoveredApp>> = _launchableApps.asStateFlow()

    private val _fpsReading = MutableStateFlow(FpsReading())
    val fpsReading: StateFlow<FpsReading> = _fpsReading.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveSessionUi?>(null)
    val activeSession: StateFlow<ActiveSessionUi?> = _activeSession.asStateFlow()

    private val _selectedGameId = MutableStateFlow("game.efootball")
    val selectedGameId: StateFlow<String> = _selectedGameId.asStateFlow()

    private val _stabilizerDecision = MutableStateFlow(
        StabilizerDecision(
            state = StabilizerState.STABLE,
            thermalGuardState = ThermalGuardState.NORMAL,
            actions = listOf("monitoring_ready"),
            recommendation = "Select a game to initialize target 30–60 FPS stabilization.",
            recommendedFpsTarget = FpsTarget.FPS_60
        )
    )
    val stabilizerDecision: StateFlow<StabilizerDecision> = _stabilizerDecision.asStateFlow()

    private val _aiCoachState = MutableStateFlow<AiCoachUiState>(AiCoachUiState.Idle)
    val aiCoachState: StateFlow<AiCoachUiState> = _aiCoachState.asStateFlow()

    private val _backgroundDiagnostics = MutableStateFlow<BackgroundDiagnostics?>(null)
    val backgroundDiagnostics: StateFlow<BackgroundDiagnostics?> = _backgroundDiagnostics.asStateFlow()

    private val _benchmarkRunning = MutableStateFlow<BenchmarkKind?>(null)
    val benchmarkRunning: StateFlow<BenchmarkKind?> = _benchmarkRunning.asStateFlow()

    private val _benchmarkProgress = MutableStateFlow(0f)
    val benchmarkProgress: StateFlow<Float> = _benchmarkProgress.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _gyroTelemetry = MutableStateFlow(Triple(0f, 0f, 0f))
    val gyroTelemetry: StateFlow<Triple<Float, Float, Float>> = _gyroTelemetry.asStateFlow()
    private val _gyroAvailable = MutableStateFlow(false)
    val gyroAvailable: StateFlow<Boolean> = _gyroAvailable.asStateFlow()

    private val _touchLatenciesMs = MutableStateFlow<List<Float>>(emptyList())
    val touchLatenciesMs: StateFlow<List<Float>> = _touchLatenciesMs.asStateFlow()

    private var sessionTickerJob: Job? = null
    private var gyroSensorListener: SensorEventListener? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaultGamesSeeded()
            refreshHardware()
            refreshInstalledGames()
        }
        networkEngine.startObserving()

        // Reconcile any leftover Shizuku settings on startup if connected
        viewModelScope.launch {
            shizukuState.collect { state ->
                if (state == ShizukuConnectionState.DISCONNECTED && _activeSession.value?.ownedSettingsApplied == true) {
                    _activeSession.value = _activeSession.value?.copy(ownedSettingsApplied = false)
                    _statusBanner.value = "Shizuku disconnected; reverted to standard mode."
                }
            }
        }

        // Continuously evaluate deterministic stabilizer rules when telemetry updates
        viewModelScope.launch {
            combine(
                hardwareProfile,
                thermalSnapshot,
                fpsReading,
                gameProfiles,
                selectedGameId
            ) { hw, thermal, fps, games, selId ->
                val game = _activeSession.value?.game ?: games.firstOrNull { it.id == selId } ?: games.firstOrNull()
                if (game != null) {
                    val target = when (game.targetFps) {
                        30 -> FpsTarget.FPS_30
                        45 -> FpsTarget.FPS_45
                        else -> FpsTarget.FPS_60
                    }
                    val fallback = if (game.fallbackFps <= 30) FpsTarget.FPS_30 else FpsTarget.FPS_45
                    val mode = runCatching { StabilizerMode.valueOf(game.stabilizerMode) }
                        .getOrDefault(StabilizerMode.INTELLIGENT)
                    stabilizerEngine.evaluate(
                        hardware = hw,
                        thermal = thermal,
                        fpsReading = fps,
                        targetFps = target,
                        fallbackFps = fallback,
                        mode = mode,
                        thermalProtectionEnabled = game.thermalProtectionEnabled
                    )
                } else null
            }.collect { decision ->
                if (decision != null) {
                    _stabilizerDecision.value = decision
                }
                publishLiveHudBridge()
            }
        }
    }

    private fun publishLiveHudBridge() {
        val session = _activeSession.value
        val selectedGame = session?.game ?: gameProfiles.value.firstOrNull { it.id == _selectedGameId.value }
        com.example.hud.SnapShiftLiveHudBridge.publish(
            com.example.hud.LiveHudState(
                gameName = selectedGame?.displayName ?: "SnapShift Monitor",
                targetFps = selectedGame?.targetFps ?: 60,
                fpsReading = _fpsReading.value,
                stabilizerState = _stabilizerDecision.value.state,
                thermal = thermalSnapshot.value,
                hardware = _hardwareProfile.value,
                network = networkSnapshot.value,
                elapsedSeconds = session?.elapsedSeconds ?: 0L
            )
        )
    }

    fun probeSurfaceFpsNow(packageName: String) {
        viewModelScope.launch {
            val diag = shizukuManager.getSurfaceDiagnostics(packageName)
            _fpsReading.value = if (diag.reliable && diag.measuredFps != null) {
                FpsReading(
                    actualFps = diag.measuredFps,
                    frameTimeMs = diag.frameTimeMs,
                    source = diag.source,
                    confidence = diag.confidence,
                    layerName = diag.layerName,
                    isStale = diag.isStale,
                    statusMessage = diag.note
                )
            } else {
                FpsReading(
                    actualFps = null,
                    frameTimeMs = null,
                    source = FpsSource.UNAVAILABLE,
                    confidence = FpsConfidence.UNAVAILABLE,
                    layerName = diag.layerName,
                    isStale = diag.isStale,
                    statusMessage = diag.note.ifBlank { "FPS unavailable" }
                )
            }
            publishLiveHudBridge()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun refreshHardware() {
        viewModelScope.launch {
            _hardwareProfile.value = hardwareInspector.inspect()
        }
    }

    fun refreshInstalledGames() {
        viewModelScope.launch {
            val profiles = gameProfiles.value
            val map = mutableMapOf<String, Boolean>()
            profiles.forEach { game ->
                val primaryInstalled = gameDiscovery.isPackageInstalled(game.packageName)
                val secondaryInstalled = game.secondaryPackageName?.let { gameDiscovery.isPackageInstalled(it) } ?: false
                map[game.id] = primaryInstalled || secondaryInstalled
            }
            _installedMap.value = map
        }
    }

    fun scanAppsToAdd() {
        viewModelScope.launch {
            _launchableApps.value = gameDiscovery.scanLaunchableApps()
        }
    }

    fun selectGame(gameId: String) {
        _selectedGameId.value = gameId
    }

    fun addCustomGame(app: DiscoveredApp) {
        viewModelScope.launch {
            val entity = GameProfileEntity(
                id = "custom.${app.packageName}",
                packageName = app.packageName,
                displayName = app.displayName,
                category = if (app.isLikelyGame) "Installed Game" else "Custom App",
                targetFps = 60,
                fallbackFps = 30,
                stabilizerMode = StabilizerMode.INTELLIGENT.name,
                thermalProtectionEnabled = true,
                networkMonitoringEnabled = true,
                supportedSettingsNote = "Custom profile — verify in-game FPS cap matches device refresh rate"
            )
            repository.saveGameProfile(entity)
            refreshInstalledGames()
            _statusBanner.value = "Added ${app.displayName} to SnapShift library"
        }
    }

    fun updateGameProfile(updated: GameProfileEntity) {
        viewModelScope.launch {
            repository.saveGameProfile(updated)
        }
    }

    fun toggleFavorite(game: GameProfileEntity) {
        viewModelScope.launch {
            repository.saveGameProfile(game.copy(isFavorite = !game.isFavorite))
        }
    }

    fun toggleHidden(game: GameProfileEntity) {
        viewModelScope.launch {
            repository.saveGameProfile(game.copy(isHidden = !game.isHidden))
        }
    }

    fun setCustomCover(game: GameProfileEntity, uriString: String?) {
        viewModelScope.launch {
            repository.saveGameProfile(game.copy(customCoverUri = uriString))
        }
    }

    fun resolvePlayablePackage(game: GameProfileEntity): String? {
        if (gameDiscovery.isPackageInstalled(game.packageName)) return game.packageName
        val sec = game.secondaryPackageName
        if (sec != null && gameDiscovery.isPackageInstalled(sec)) return sec
        return null
    }

    fun startStabilizerSession(game: GameProfileEntity, launchGameAfter: Boolean) {
        viewModelScope.launch {
            _selectedGameId.value = game.id
            prefsStore.setLastPlayedGame(game.id)
            stabilizerEngine.reset()
            val startSnap = thermalMonitor.readCurrentSnapshot()
            val resolvedPkg = resolvePlayablePackage(game) ?: game.packageName

            var appliedOwned = false
            if (shizukuState.value == ShizukuConnectionState.CONNECTED &&
                shizukuCapabilities.value.displaySettings
            ) {
                val res = shizukuManager.applyApprovedSetting(
                    SnapShiftUserService.SETTING_SCREEN_TIMEOUT,
                    "600000"
                )
                appliedOwned = res.success
            }

            _activeSession.value = ActiveSessionUi(
                game = game,
                resolvedPackage = resolvedPkg,
                startedAtMs = System.currentTimeMillis(),
                elapsedSeconds = 0L,
                startTempC = startSnap.batteryTempCelsius,
                peakTempC = startSnap.batteryTempCelsius,
                peakThermalLevel = startSnap.thermalLevel,
                ownedSettingsApplied = appliedOwned
            )

            // Start optional floating HUD overlay if user explicitly opted in and granted overlay permission
            val hudPrefs = hudPreferences.value
            if (hudPrefs.floatingOverlayOptIn && Settings.canDrawOverlays(appContext)) {
                startFloatingHudService(game.targetFps, hudPrefs)
            }

            startSessionTicker(resolvedPkg)

            if (launchGameAfter) {
                val launched = gameDiscovery.launchGame(resolvedPkg)
                if (!launched) {
                    _statusBanner.value = "${game.displayName} is not installed on this device; stabilization monitoring active."
                }
            } else {
                _statusBanner.value = "Stabilizer active for ${game.displayName} (${game.targetFps} FPS target)."
            }
        }
    }

    private fun startSessionTicker(targetPackage: String) {
        sessionTickerJob?.cancel()
        sessionTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val current = _activeSession.value ?: break
                val snap = thermalMonitor.readCurrentSnapshot()
                val elapsed = ((System.currentTimeMillis() - current.startedAtMs) / 1000L).coerceAtLeast(0L)
                val peakTemp = maxOf(current.peakTempC, snap.batteryTempCelsius)
                val peakThermal = if (snap.thermalLevel.severityRank > current.peakThermalLevel.severityRank) {
                    snap.thermalLevel
                } else current.peakThermalLevel

                _activeSession.value = current.copy(
                    elapsedSeconds = elapsed,
                    peakTempC = peakTemp,
                    peakThermalLevel = peakThermal
                )

                // Poll Shizuku SurfaceFlinger diagnostics every 2 seconds when connected
                if (elapsed % 2L == 0L) {
                    if (shizukuState.value == ShizukuConnectionState.CONNECTED) {
                        val diag = shizukuManager.getSurfaceDiagnostics(targetPackage)
                        _fpsReading.value = if (diag.reliable && diag.measuredFps != null) {
                            FpsReading(
                                actualFps = diag.measuredFps,
                                frameTimeMs = diag.frameTimeMs,
                                source = diag.source,
                                confidence = diag.confidence,
                                layerName = diag.layerName,
                                isStale = diag.isStale,
                                statusMessage = diag.note
                            )
                        } else {
                            FpsReading(
                                actualFps = null,
                                frameTimeMs = null,
                                source = FpsSource.UNAVAILABLE,
                                confidence = FpsConfidence.UNAVAILABLE,
                                layerName = diag.layerName,
                                isStale = diag.isStale,
                                statusMessage = diag.note.ifBlank { "FPS unavailable" }
                            )
                        }
                    } else {
                        _fpsReading.value = FpsReading(
                            actualFps = null,
                            frameTimeMs = null,
                            source = FpsSource.UNAVAILABLE,
                            confidence = FpsConfidence.UNAVAILABLE,
                            isStale = true,
                            statusMessage = "FPS unavailable: Shizuku not connected"
                        )
                    }
                }
                publishLiveHudBridge()
            }
        }
    }

    fun endStabilizerSession() {
        viewModelScope.launch {
            sessionTickerJob?.cancel()
            val session = _activeSession.value ?: return@launch
            var restoredOk = true
            if (session.ownedSettingsApplied && shizukuState.value == ShizukuConnectionState.CONNECTED) {
                val results = shizukuManager.restoreTemporarySettings()
                restoredOk = results.all { it.success }
            }
            stopFloatingHudService()

            val endMs = System.currentTimeMillis()
            val duration = ((endMs - session.startedAtMs) / 1000L).coerceAtLeast(1L)
            repository.recordSession(
                SessionLogEntity(
                    gameId = session.game.id,
                    gameName = session.game.displayName,
                    startedAtMs = session.startedAtMs,
                    endedAtMs = endMs,
                    durationSec = duration,
                    peakThermalLabel = session.peakThermalLevel.label,
                    startTempC = session.startTempC,
                    peakTempC = session.peakTempC,
                    avgFps = _fpsReading.value.actualFps,
                    networkQualityScore = networkSnapshot.value.qualityScore,
                    stabilizerState = _stabilizerDecision.value.state.label,
                    settingsRestored = restoredOk
                )
            )
            repository.saveGameProfile(
                session.game.copy(
                    totalPlaytimeSec = session.game.totalPlaytimeSec + duration,
                    lastPlayedMs = endMs
                )
            )
            _activeSession.value = null
            _fpsReading.value = FpsReading()
            publishLiveHudBridge()
            _statusBanner.value = if (restoredOk) {
                "Session ended & temporary settings restored."
            } else {
                "Session logged (Shizuku offline during restore)."
            }
        }
    }

    fun requestShizukuPermission() = shizukuManager.requestAuthorization()
    fun refreshShizuku() = shizukuManager.refreshStatus()
    fun inspectBackgroundProcesses() {
        viewModelScope.launch {
            _backgroundDiagnostics.value = shizukuManager.inspectBackgroundActivity()
        }
    }

    fun runNetworkProbe(endpointHost: String = "1.1.1.1", port: Int = 443) {
        viewModelScope.launch {
            networkEngine.runDiagnosticProbe(host = endpointHost, port = port)
        }
    }

    fun analyzeWithAiCoach(game: GameProfileEntity) {
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState.Loading
            try {
                val rec = geminiCoach.analyzeTelemetry(
                    game = game,
                    hardware = hardwareProfile.value,
                    thermal = thermalSnapshot.value,
                    decision = stabilizerDecision.value,
                    network = networkSnapshot.value,
                    shizukuConnected = shizukuState.value == ShizukuConnectionState.CONNECTED,
                    onStreamProgress = { chars ->
                        _aiCoachState.value = AiCoachUiState.Streaming(chars)
                    }
                )
                _aiCoachState.value = AiCoachUiState.Success(rec)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SnapShiftVM", "Gemini AI Telemetry Coach failed", e)
                _aiCoachState.value = AiCoachUiState.Error(
                    e.localizedMessage ?: "Unable to reach AI Telemetry Coach. Verify network & App Check."
                )
            }
        }
    }

    fun applyAiRecommendation(game: GameProfileEntity, rec: AiCoachRecommendation) {
        viewModelScope.launch {
            val mode = runCatching { StabilizerMode.valueOf(rec.recommendedMode) }
                .getOrDefault(StabilizerMode.INTELLIGENT)
            repository.saveGameProfile(
                game.copy(
                    targetFps = rec.recommendedTargetFps,
                    stabilizerMode = mode.name
                )
            )
            _statusBanner.value = "Applied AI Coach profile: ${rec.recommendedTargetFps} FPS (${mode.label})"
        }
    }

    fun runBenchmark(kind: BenchmarkKind) {
        if (_benchmarkRunning.value != null) return
        viewModelScope.launch {
            _benchmarkRunning.value = kind
            _benchmarkProgress.value = 0f
            try {
                val outcome = benchmarkEngine.runBenchmark(kind) { p ->
                    _benchmarkProgress.value = p
                }
                repository.recordBenchmark(
                    BenchmarkEntity(
                        kind = outcome.kind.label,
                        score = outcome.score,
                        primaryMetricLabel = outcome.primaryMetricLabel,
                        p95FrameTimeMs = outcome.p95FrameTimeMs,
                        startTempC = outcome.startTempC,
                        endTempC = outcome.endTempC,
                        peakThermalLabel = outcome.peakThermalLevel.label,
                        abortedForThermal = outcome.abortedForThermalSafety,
                        timestampMs = outcome.timestampMs
                    )
                )
                _statusBanner.value = if (outcome.abortedForThermalSafety) {
                    "Benchmark stopped early for thermal safety (${outcome.peakThermalLevel.label})."
                } else {
                    "${outcome.kind.label} complete: ${outcome.score} pts"
                }
            } finally {
                _benchmarkRunning.value = null
                _benchmarkProgress.value = 0f
            }
        }
    }

    fun recordTouchResponseSample(latencyMs: Float) {
        _touchLatenciesMs.value = (_touchLatenciesMs.value + latencyMs).takeLast(12)
    }

    fun resetTouchSamples() {
        _touchLatenciesMs.value = emptyList()
    }

    fun startGyroscopeTest() {
        val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        _gyroAvailable.value = gyro != null
        if (gyro == null || gyroSensorListener != null) return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                _gyroTelemetry.value = Triple(event.values[0], event.values[1], event.values[2])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        gyroSensorListener = listener
        sensorManager.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
    }

    fun stopGyroscopeTest() {
        val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        gyroSensorListener?.let { sensorManager.unregisterListener(it) }
        gyroSensorListener = null
    }

    fun updateThemePreferences(transform: (ThemePreferences) -> ThemePreferences) {
        viewModelScope.launch {
            prefsStore.updateThemePreferences(transform)
        }
    }

    fun updateHudPreferences(transform: (HudPreferences) -> HudPreferences) {
        viewModelScope.launch {
            prefsStore.updateHudPreferences(transform)
            val updated = hudPreferences.value
            if (!updated.floatingOverlayOptIn) {
                stopFloatingHudService()
            } else if (_activeSession.value != null && Settings.canDrawOverlays(appContext)) {
                startFloatingHudService(_activeSession.value!!.game.targetFps, updated)
            }
        }
    }

    fun startFloatingHudService(targetFps: Int, prefs: HudPreferences) {
        if (!Settings.canDrawOverlays(appContext)) return
        publishLiveHudBridge()
        val intent = Intent(appContext, FloatingHudService::class.java).apply {
            putExtra(FloatingHudService.EXTRA_TARGET_FPS, targetFps)
            putExtra(FloatingHudService.EXTRA_OPACITY, prefs.opacity)
            putExtra(FloatingHudService.EXTRA_ACCENT_HEX, prefs.accentHex)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
        } else {
            appContext.startService(intent)
        }
    }

    fun stopFloatingHudService() {
        appContext.stopService(Intent(appContext, FloatingHudService::class.java))
    }

    override fun onCleared() {
        stopGyroscopeTest()
        networkEngine.stopObserving()
        shizukuManager.cleanup()
        super.onCleared()
    }
}
