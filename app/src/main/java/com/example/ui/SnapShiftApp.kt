package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.CommandHomeScreen
import com.example.ui.screens.LabToolsScreen
import com.example.ui.screens.NetworkScreen
import com.example.ui.screens.StabilizerScreen
import com.example.ui.screens.StudioSettingsScreen
import com.example.ui.theme.SnapShiftTheme

private enum class SnapRoute(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    COMMAND("command", R.string.nav_command, Icons.Filled.Gamepad, Icons.Outlined.Gamepad),
    STABILIZER("stabilizer", R.string.nav_stabilizer, Icons.Filled.Speed, Icons.Outlined.Speed),
    NETWORK("network", R.string.nav_network, Icons.Filled.NetworkCheck, Icons.Outlined.NetworkCheck),
    LAB("lab", R.string.nav_lab, Icons.Filled.Build, Icons.Outlined.Build),
    STUDIO("studio", R.string.nav_settings, Icons.Filled.Palette, Icons.Outlined.Palette)
}

@Composable
fun SnapShiftApp(viewModel: SnapShiftViewModel = viewModel()) {
    val themePrefs by viewModel.themePreferences.collectAsStateWithLifecycle()
    val hudPrefs by viewModel.hudPreferences.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareProfile.collectAsStateWithLifecycle()
    val thermal by viewModel.thermalSnapshot.collectAsStateWithLifecycle()
    val shizukuState by viewModel.shizukuState.collectAsStateWithLifecycle()
    val shizukuCaps by viewModel.shizukuCapabilities.collectAsStateWithLifecycle()
    val shizukuAudit by viewModel.shizukuAuditLog.collectAsStateWithLifecycle()
    val backgroundDiag by viewModel.backgroundDiagnostics.collectAsStateWithLifecycle()
    val fpsReading by viewModel.fpsReading.collectAsStateWithLifecycle()
    val decision by viewModel.stabilizerDecision.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val games by viewModel.gameProfiles.collectAsStateWithLifecycle()
    val installedMap by viewModel.installedMap.collectAsStateWithLifecycle()
    val launchableApps by viewModel.launchableApps.collectAsStateWithLifecycle()
    val selectedGameId by viewModel.selectedGameId.collectAsStateWithLifecycle()
    val network by viewModel.networkSnapshot.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    val benchmarks by viewModel.benchmarks.collectAsStateWithLifecycle()
    val sessionLogs by viewModel.sessionLogs.collectAsStateWithLifecycle()
    val runningBenchmark by viewModel.benchmarkRunning.collectAsStateWithLifecycle()
    val benchmarkProgress by viewModel.benchmarkProgress.collectAsStateWithLifecycle()
    val touchSamples by viewModel.touchLatenciesMs.collectAsStateWithLifecycle()
    val gyroTelemetry by viewModel.gyroTelemetry.collectAsStateWithLifecycle()
    val gyroAvailable by viewModel.gyroAvailable.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    SnapShiftTheme(themePrefs = themePrefs) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        val navigateTab: (SnapRoute) -> Unit = { target ->
            navController.navigate(target.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            SnapRoute.entries.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            SnapRoute.entries.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SnapRoute.COMMAND.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(SnapRoute.COMMAND.route) {
                            CommandHomeScreen(
                                hardware = hardware,
                                thermal = thermal,
                                shizukuState = shizukuState,
                                decision = decision,
                                activeSession = activeSession,
                                games = games,
                                installedMap = installedMap,
                                launchableApps = launchableApps,
                                onStartSession = { game, launch -> viewModel.startStabilizerSession(game, launch) },
                                onEndSession = { viewModel.endStabilizerSession() },
                                onUpdateProfile = { viewModel.updateGameProfile(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onToggleHidden = { viewModel.toggleHidden(it) },
                                onSetCustomCover = { g, uri -> viewModel.setCustomCover(g, uri) },
                                onScanApps = { viewModel.scanAppsToAdd() },
                                onAddCustomGame = { viewModel.addCustomGame(it) },
                                onNavigateToStabilizer = { navigateTab(SnapRoute.STABILIZER) }
                            )
                        }

                        composable(SnapRoute.STABILIZER.route) {
                            StabilizerScreen(
                                games = games,
                                selectedGameId = selectedGameId,
                                hardware = hardware,
                                thermal = thermal,
                                fpsReading = fpsReading,
                                decision = decision,
                                shizukuState = shizukuState,
                                shizukuCapabilities = shizukuCaps,
                                shizukuAuditLog = shizukuAudit,
                                backgroundDiagnostics = backgroundDiag,
                                aiCoachState = aiCoachState,
                                onSelectGame = { viewModel.selectGame(it) },
                                onAnalyzeWithAi = { viewModel.analyzeWithAiCoach(it) },
                                onApplyAiRecommendation = { g, rec -> viewModel.applyAiRecommendation(g, rec) },
                                onRequestShizuku = { viewModel.requestShizukuPermission() },
                                onRefreshShizuku = { viewModel.refreshShizuku() },
                                onInspectBackground = { viewModel.inspectBackgroundProcesses() },
                                onProbeSurfaceFps = { pkg -> viewModel.probeSurfaceFpsNow(pkg) }
                            )
                        }

                        composable(SnapRoute.NETWORK.route) {
                            NetworkScreen(
                                network = network,
                                onRunProbe = { host, port -> viewModel.runNetworkProbe(host, port) }
                            )
                        }

                        composable(SnapRoute.LAB.route) {
                            LabToolsScreen(
                                hardware = hardware,
                                benchmarks = benchmarks,
                                sessionLogs = sessionLogs,
                                runningBenchmark = runningBenchmark,
                                benchmarkProgress = benchmarkProgress,
                                touchSamplesMs = touchSamples,
                                gyroTelemetry = gyroTelemetry,
                                gyroAvailable = gyroAvailable,
                                onRefreshHardware = { viewModel.refreshHardware() },
                                onRunBenchmark = { viewModel.runBenchmark(it) },
                                onRecordTouchSample = { viewModel.recordTouchResponseSample(it) },
                                onResetTouchSamples = { viewModel.resetTouchSamples() },
                                onStartGyro = { viewModel.startGyroscopeTest() },
                                onStopGyro = { viewModel.stopGyroscopeTest() }
                            )
                        }

                        composable(SnapRoute.STUDIO.route) {
                            StudioSettingsScreen(
                                themePrefs = themePrefs,
                                hudPrefs = hudPrefs,
                                hardware = hardware,
                                thermal = thermal,
                                fpsReading = fpsReading,
                                network = network,
                                onUpdateTheme = { viewModel.updateThemePreferences(it) },
                                onUpdateHud = { viewModel.updateHudPreferences(it) },
                                onTestOverlayNow = { viewModel.startFloatingHudService(60, hudPrefs) }
                            )
                        }
                    }
                }
            }
        }
    }
}
