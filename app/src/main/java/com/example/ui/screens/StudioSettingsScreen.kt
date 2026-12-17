package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.model.FpsReading
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkSnapshot
import com.example.core.model.ThermalSnapshot
import com.example.data.preferences.HudPosition
import com.example.data.preferences.HudPreferences
import com.example.data.preferences.HudSize
import com.example.data.preferences.HudSurfaceStyle
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import com.example.ui.components.HudPreviewCard
import com.example.ui.components.SnapCard
import com.example.ui.components.TelemetryBadge
import com.example.ui.theme.parseHexColorOrDefault

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsScreen(
    themePrefs: ThemePreferences,
    hudPrefs: HudPreferences,
    hardware: HardwareProfile,
    thermal: ThermalSnapshot,
    fpsReading: FpsReading,
    network: NetworkSnapshot,
    onUpdateTheme: ((ThemePreferences) -> ThemePreferences) -> Unit,
    onUpdateHud: ((HudPreferences) -> HudPreferences) -> Unit,
    onTestOverlayNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateHud { it.copy(floatingOverlayOptIn = true) }
        }
    }

    val accentSwatches = listOf(
        "#00E5FF" to "Cyan",
        "#00E676" to "Emerald",
        "#FFB300" to "Amber",
        "#FF3D57" to "Crimson",
        "#B388FF" to "Violet",
        "#38BDF8" to "Sky"
    )

    val surfaceSwatches = listOf(
        "#0D1117" to "Obsidian",
        "#08110E" to "Pitch",
        "#121A2B" to "Frost",
        "#16111D" to "Nebula",
        "#000000" to "OLED Black"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("HUD & Theme Studio", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Customize your live gaming telemetry HUD and build your own custom theme palette.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Dedicated Theme & Personalization Studio Section
        item {
            SnapCard(
                modifier = Modifier.fillMaxWidth(),
                accentBorder = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Theme & Accent Studio", style = MaterialTheme.typography.titleLarge)
                    }
                    TelemetryBadge(text = themePrefs.themeMode.label, color = MaterialTheme.colorScheme.primary)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = themePrefs.themeMode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (themePrefs.themeMode == ThemeMode.MATERIAL_LAST_GAME) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Synced to last played game: ${themePrefs.lastPlayedGameId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themePrefs.themeMode == mode,
                            onClick = { onUpdateTheme { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text("Custom Theme Creator", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Pick or type your own accent and surface colors to auto-activate Custom Studio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Primary Accent Color", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accentSwatches.forEach { (hex, label) ->
                        ColorSwatchCircle(
                            color = parseHexColorOrDefault(hex, Color.Cyan),
                            selected = themePrefs.customPrimaryHex.equals(hex, ignoreCase = true),
                            contentDescription = "Primary accent $label",
                            onClick = {
                                onUpdateTheme {
                                    it.copy(
                                        themeMode = ThemeMode.CUSTOM,
                                        customPrimaryHex = hex
                                    )
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                var primaryHexInput by remember(themePrefs.customPrimaryHex) {
                    mutableStateOf(themePrefs.customPrimaryHex)
                }
                OutlinedTextField(
                    value = primaryHexInput,
                    onValueChange = { next ->
                        primaryHexInput = next
                        if (Regex("^#[0-9A-Fa-f]{6}$").matches(next.trim())) {
                            onUpdateTheme {
                                it.copy(themeMode = ThemeMode.CUSTOM, customPrimaryHex = next.trim())
                            }
                        }
                    },
                    label = { Text("Custom Primary Hex (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text("Secondary Accent Color", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accentSwatches.forEach { (hex, label) ->
                        ColorSwatchCircle(
                            color = parseHexColorOrDefault(hex, Color.Yellow),
                            selected = themePrefs.customSecondaryHex.equals(hex, ignoreCase = true),
                            contentDescription = "Secondary accent $label",
                            onClick = {
                                onUpdateTheme {
                                    it.copy(
                                        themeMode = ThemeMode.CUSTOM,
                                        customSecondaryHex = hex
                                    )
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Surface Tone", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    surfaceSwatches.forEach { (hex, name) ->
                        FilterChip(
                            selected = themePrefs.customSurfaceHex.equals(hex, ignoreCase = true) && themePrefs.themeMode == ThemeMode.CUSTOM,
                            onClick = {
                                onUpdateTheme {
                                    it.copy(
                                        themeMode = ThemeMode.CUSTOM,
                                        customSurfaceHex = hex
                                    )
                                }
                            },
                            label = { Text(name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pure AMOLED #000000 Backdrop", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = themePrefs.customPureBlackBg,
                        onCheckedChange = { checked ->
                            onUpdateTheme { it.copy(themeMode = ThemeMode.CUSTOM, customPureBlackBg = checked) }
                        }
                    )
                }

                Text(
                    text = "Liquid Glass Translucency: ${(themePrefs.customGlassAlpha * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = themePrefs.customGlassAlpha,
                    onValueChange = { alpha ->
                        onUpdateTheme { it.copy(themeMode = ThemeMode.CUSTOM, customGlassAlpha = alpha) }
                    },
                    valueRange = 0.45f..1.0f
                )

                Text(
                    text = "Card Corner Radius: ${themePrefs.customCornerRadiusDp} dp",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = themePrefs.customCornerRadiusDp.toFloat(),
                    onValueChange = { radius ->
                        onUpdateTheme { it.copy(themeMode = ThemeMode.CUSTOM, customCornerRadiusDp = radius.toInt()) }
                    },
                    valueRange = 8f..28f
                )
            }
        }

        // Customizable Gaming HUD Studio
        item {
            SnapCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DashboardCustomize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gaming HUD Customizer", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(modifier = Modifier.height(10.dp))

                HudPreviewCard(
                    hudPrefs = hudPrefs,
                    targetFps = 60,
                    fpsReading = fpsReading,
                    hardware = hardware,
                    thermal = thermal,
                    network = network,
                    elapsedSeconds = 0L
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Optional Floating Overlay", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (canDrawOverlays) "Overlay permission granted" else "Requires Draw Over Apps permission",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hudPrefs.floatingOverlayOptIn,
                        onCheckedChange = { enabled ->
                            canDrawOverlays = Settings.canDrawOverlays(context)
                            if (enabled && !canDrawOverlays) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } else if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onUpdateHud { it.copy(floatingOverlayOptIn = enabled) }
                            }
                        },
                        modifier = Modifier.testTag("floating_overlay_switch")
                    )
                }

                if (canDrawOverlays && hudPrefs.floatingOverlayOptIn) {
                    OutlinedButton(
                        onClick = onTestOverlayNow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preview Floating HUD Service")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("HUD Position", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = hudPrefs.position == pos,
                            onClick = { onUpdateHud { it.copy(position = pos) } },
                            label = { Text(pos.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("HUD Size & Surface", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudSize.entries.forEach { sz ->
                        FilterChip(
                            selected = hudPrefs.size == sz,
                            onClick = { onUpdateHud { it.copy(size = sz) } },
                            label = { Text(sz.label) }
                        )
                    }
                    HudSurfaceStyle.entries.forEach { style ->
                        FilterChip(
                            selected = hudPrefs.surfaceStyle == style,
                            onClick = { onUpdateHud { it.copy(surfaceStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("HUD Opacity: ${(hudPrefs.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = hudPrefs.opacity,
                    onValueChange = { op -> onUpdateHud { it.copy(opacity = op) } },
                    valueRange = 0.35f..1.0f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rounded HUD Corners", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = hudPrefs.roundedCorners,
                        onCheckedChange = { r -> onUpdateHud { it.copy(roundedCorners = r) } }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Visible HUD Telemetry", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = hudPrefs.showFps,
                        onClick = { onUpdateHud { it.copy(showFps = !it.showFps) } },
                        label = { Text("FPS") }
                    )
                    FilterChip(
                        selected = hudPrefs.showThermal,
                        onClick = { onUpdateHud { it.copy(showThermal = !it.showThermal) } },
                        label = { Text("Thermal") }
                    )
                    FilterChip(
                        selected = hudPrefs.showNetwork,
                        onClick = { onUpdateHud { it.copy(showNetwork = !it.showNetwork) } },
                        label = { Text("Ping") }
                    )
                    FilterChip(
                        selected = hudPrefs.showCpu,
                        onClick = { onUpdateHud { it.copy(showCpu = !it.showCpu) } },
                        label = { Text("CPU") }
                    )
                    FilterChip(
                        selected = hudPrefs.showGpu,
                        onClick = { onUpdateHud { it.copy(showGpu = !it.showGpu) } },
                        label = { Text("GPU") }
                    )
                    FilterChip(
                        selected = hudPrefs.showRam,
                        onClick = { onUpdateHud { it.copy(showRam = !it.showRam) } },
                        label = { Text("RAM") }
                    )
                    FilterChip(
                        selected = hudPrefs.showTimer,
                        onClick = { onUpdateHud { it.copy(showTimer = !it.showTimer) } },
                        label = { Text("Timer") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchCircle(
    color: Color,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = contentDescription,
                tint = Color.Black,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
