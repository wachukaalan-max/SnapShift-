package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.gamediscovery.DiscoveredApp
import com.example.core.model.HardwareProfile
import com.example.core.model.ShizukuConnectionState
import com.example.core.model.StabilizerDecision
import com.example.core.model.StabilizerMode
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot
import com.example.data.local.GameProfileEntity
import com.example.ui.ActiveSessionUi
import com.example.ui.components.MetricTile
import com.example.ui.components.SnapCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.LocalSnapShiftTokens

private enum class LibraryFilter(val label: String) {
    ALL("All Games"),
    FAVORITES("Favorites"),
    HIDDEN("Hidden")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CommandHomeScreen(
    hardware: HardwareProfile,
    thermal: ThermalSnapshot,
    shizukuState: ShizukuConnectionState,
    decision: StabilizerDecision,
    activeSession: ActiveSessionUi?,
    games: List<GameProfileEntity>,
    installedMap: Map<String, Boolean>,
    launchableApps: List<DiscoveredApp>,
    onStartSession: (GameProfileEntity, Boolean) -> Unit,
    onEndSession: () -> Unit,
    onUpdateProfile: (GameProfileEntity) -> Unit,
    onToggleFavorite: (GameProfileEntity) -> Unit,
    onToggleHidden: (GameProfileEntity) -> Unit,
    onSetCustomCover: (GameProfileEntity, String?) -> Unit,
    onScanApps: () -> Unit,
    onAddCustomGame: (DiscoveredApp) -> Unit,
    onNavigateToStabilizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSnapShiftTokens.current
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var editingGame by remember { mutableStateOf<GameProfileEntity?>(null) }
    var showAddGameDialog by remember { mutableStateOf(false) }

    val filteredGames = remember(games, filter) {
        when (filter) {
            LibraryFilter.ALL -> games.filter { !it.isHidden }
            LibraryFilter.FAVORITES -> games.filter { it.isFavorite && !it.isHidden }
            LibraryFilter.HIDDEN -> games.filter { it.isHidden }
        }
    }

    val photoPickerTarget = remember { mutableStateOf<GameProfileEntity?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = photoPickerTarget.value
        if (target != null && uri != null) {
            onSetCustomCover(target, uri.toString())
        }
        photoPickerTarget.value = null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Snapdragon Command Center Banner
        item {
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = MaterialTheme.colorScheme.primary
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_snapdragon),
                        contentDescription = "Snapdragon thermal and hardware visual banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TelemetryBadge(
                                text = if (hardware.isSnapdragon) hardware.series.label else hardware.series.label,
                                color = if (hardware.isSnapdragon) tokens.stableColor else tokens.warningColor
                            )
                            TelemetryBadge(
                                text = if (hardware.isAndroid12Plus) "Android 12+ Ready" else "API ${hardware.apiLevel}",
                                color = if (hardware.isAndroid12Plus) MaterialTheme.colorScheme.primary else tokens.criticalColor
                            )
                        }
                        Column {
                            Text(
                                text = "SNAPSHIFT COMMAND",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                text = "${hardware.deviceModel} • ${hardware.adrenoGpu}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val thermalAccent = when {
                        thermal.thermalLevel.severityRank >= ThermalLevel.SEVERE.severityRank -> tokens.criticalColor
                        thermal.thermalLevel == ThermalLevel.MODERATE -> tokens.warningColor
                        else -> tokens.stableColor
                    }
                    MetricTile(
                        label = "Thermal",
                        value = "${String.format("%.1f", thermal.batteryTempCelsius)}°C",
                        subValue = thermal.thermalLevel.label,
                        accent = thermalAccent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Free RAM",
                        value = "${hardware.availableRamPercent}%",
                        subValue = "${hardware.availableRamMb} MB",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Shizuku",
                        value = if (shizukuState == ShizukuConnectionState.CONNECTED) "Active" else "Std Mode",
                        subValue = shizukuState.label,
                        accent = if (shizukuState == ShizukuConnectionState.CONNECTED) tokens.stableColor else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Active Stabilization Session Banner
        item {
            AnimatedVisibility(visible = activeSession != null) {
                activeSession?.let { session ->
                    val mm = session.elapsedSeconds / 60L
                    val ss = session.elapsedSeconds % 60L
                    SnapCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentBorder = tokens.stableColor
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                TelemetryBadge(
                                    text = "STABILIZING • ${decision.state.label}",
                                    color = tokens.stableColor
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = session.game.displayName,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Target ${session.game.targetFps} FPS • Elapsed ${String.format("%02d:%02d", mm, ss)} • Peak ${String.format("%.1f", session.peakTempC)}°C",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onEndSession,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.criticalColor),
                                modifier = Modifier.testTag("end_session_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "End session")
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("End & Restore")
                            }
                        }
                    }
                }
            }
        }

        // Game Library Header + Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Game Command Library",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Per-game 30–60 FPS stabilization profiles",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onScanApps()
                            showAddGameDialog = true
                        },
                        modifier = Modifier.testTag("add_game_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add game")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LibraryFilter.entries.forEach { itemFilter ->
                        FilterChip(
                            selected = filter == itemFilter,
                            onClick = { filter = itemFilter },
                            label = { Text(itemFilter.label) }
                        )
                    }
                }
            }
        }

        if (filteredGames.isEmpty()) {
            item {
                SnapCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No games in this view",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap Add to attach an installed game or switch filters to see hidden titles.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredGames, key = { it.id }) { game ->
                val isInstalled = installedMap[game.id] ?: false
                GameProfileCard(
                    game = game,
                    isInstalled = isInstalled,
                    isActive = activeSession?.game?.id == game.id,
                    onLaunchAndStabilize = { onStartSession(game, true) },
                    onMonitorOnly = { onStartSession(game, false) },
                    onConfigure = { editingGame = game },
                    onToggleFavorite = { onToggleFavorite(game) },
                    onToggleHidden = { onToggleHidden(game) },
                    onOpenStabilizer = onNavigateToStabilizer
                )
            }
        }
    }

    // Per-Game Profile Configuration Bottom Sheet
    editingGame?.let { current ->
        val latest = games.firstOrNull { it.id == current.id } ?: current
        ModalBottomSheet(
            onDismissRequest = { editingGame = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            GameProfileEditorSheet(
                game = latest,
                onSave = { updated ->
                    onUpdateProfile(updated)
                },
                onPickCover = {
                    photoPickerTarget.value = latest
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClose = { editingGame = null }
            )
        }
    }

    // Manual Add Installed Game Dialog
    if (showAddGameDialog) {
        val existingPkgs = games.map { it.packageName }.toSet()
        val candidates = launchableApps.filter { it.packageName !in existingPkgs }
        AlertDialog(
            onDismissRequest = { showAddGameDialog = false },
            title = { Text("Add Installed Game") },
            text = {
                if (candidates.isEmpty()) {
                    Text("No additional launchable apps discovered. Ensure games are installed on this device.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(candidates, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        onAddCustomGame(app)
                                        showAddGameDialog = false
                                    }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.isLikelyGame) {
                                    TelemetryBadge("Game", MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddGameDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun GameProfileCard(
    game: GameProfileEntity,
    isInstalled: Boolean,
    isActive: Boolean,
    onLaunchAndStabilize: () -> Unit,
    onMonitorOnly: () -> Unit,
    onConfigure: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleHidden: () -> Unit,
    onOpenStabilizer: () -> Unit
) {
    val tokens = LocalSnapShiftTokens.current
    SnapCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_card_${game.id}"),
        accentBorder = if (isActive) tokens.stableColor else null
    ) {
        // Cover Art Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            if (!game.customCoverUri.isNullOrBlank()) {
                AsyncImage(
                    model = game.customCoverUri,
                    contentDescription = "${game.displayName} custom cover",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                val resId = when (game.id) {
                    "game.efootball" -> R.drawable.img_game_efootball
                    "game.codm" -> R.drawable.img_game_codm
                    else -> R.drawable.img_hero_snapdragon
                }
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "${game.displayName} cover",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.2f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryBadge(
                    text = if (isInstalled) "Installed" else "Profile Ready",
                    color = if (isInstalled) tokens.stableColor else MaterialTheme.colorScheme.secondary
                )
                Row {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite ${game.displayName}",
                            tint = if (game.isFavorite) MaterialTheme.colorScheme.secondary else Color.White
                        )
                    }
                    IconButton(onClick = onToggleHidden) {
                        Icon(
                            imageVector = if (game.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle visibility ${game.displayName}",
                            tint = Color.White
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = game.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = "${game.category} • ${game.targetFps} FPS Target • ${game.totalPlaytimeSec / 60}m tracked",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = game.supportedSettingsNote,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = if (isInstalled) onLaunchAndStabilize else onMonitorOnly,
                modifier = Modifier
                    .weight(1f)
                    .testTag("launch_game_${game.id}")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isInstalled) "Boost & Launch" else "Activate Profile")
            }
            OutlinedButton(
                onClick = onConfigure,
                modifier = Modifier.testTag("configure_game_${game.id}")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Configure ${game.displayName}")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Profile")
            }
            IconButton(onClick = onOpenStabilizer) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Stabilizer",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameProfileEditorSheet(
    game: GameProfileEntity,
    onSave: (GameProfileEntity) -> Unit,
    onPickCover: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(game.displayName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    game.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        Text("Target FPS Budget", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to "30 FPS (33.3ms)", 45 to "45 FPS (22.2ms)", 60 to "60 FPS (16.7ms)").forEach { (fps, label) ->
                FilterChip(
                    selected = game.targetFps == fps,
                    onClick = { onSave(game.copy(targetFps = fps)) },
                    label = { Text(label) }
                )
            }
        }

        Text("Stabilizer Operating Mode", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StabilizerMode.entries.forEach { mode ->
                FilterChip(
                    selected = game.stabilizerMode == mode.name,
                    onClick = { onSave(game.copy(stabilizerMode = mode.name)) },
                    label = { Text(mode.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Thermostat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Smart Thermal Protection", style = MaterialTheme.typography.bodyLarge)
            }
            Switch(
                checked = game.thermalProtectionEnabled,
                onCheckedChange = { onSave(game.copy(thermalProtectionEnabled = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Network Diagnostic Monitor", style = MaterialTheme.typography.bodyLarge)
            }
            Switch(
                checked = game.networkMonitoringEnabled,
                onCheckedChange = { onSave(game.copy(networkMonitoringEnabled = it)) }
            )
        }

        OutlinedButton(
            onClick = onPickCover,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Choose Custom Cover via Photo Picker")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
