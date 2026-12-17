package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.FpsReading
import com.example.core.model.HardwareProfile
import com.example.core.model.NetworkSnapshot
import com.example.core.model.ThermalSnapshot
import com.example.data.preferences.HudPreferences
import com.example.data.preferences.HudSize
import com.example.data.preferences.HudSurfaceStyle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSnapShiftTokens
import com.example.ui.theme.parseHexColorOrDefault

@Composable
fun SnapCard(
    modifier: Modifier = Modifier,
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalSnapShiftTokens.current
    val shape = RoundedCornerShape(tokens.cornerRadius)
    val surfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = tokens.cardAlpha)
    val border = accentBorder?.copy(alpha = 0.45f) ?: tokens.borderColor

    val containerModifier = if (tokens.isLiquidGlass) {
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        surfaceColor.copy(alpha = (tokens.cardAlpha + 0.14f).coerceAtMost(0.92f)),
                        surfaceColor.copy(alpha = (tokens.cardAlpha - 0.08f).coerceAtLeast(0.35f))
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.32f),
                        border,
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = shape
            )
    } else {
        modifier
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, border, shape)
    }

    Column(
        modifier = containerModifier.padding(16.dp),
        content = content
    )
}

@Composable
fun TelemetryBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    subValue: String? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalSnapShiftTokens.current
    val shape = RoundedCornerShape((tokens.cornerRadius * 0.72f))
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = tokens.cardAlpha))
            .border(1.dp, tokens.borderColor.copy(alpha = 0.6f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subValue.isNullOrBlank()) {
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TelemetryGaugeRing(
    progress: Float,
    centerLabel: String,
    caption: String,
    accent: Color,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 220f),
        label = "gaugeSweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun HudPreviewCard(
    hudPrefs: HudPreferences,
    targetFps: Int,
    fpsReading: FpsReading,
    hardware: HardwareProfile,
    thermal: ThermalSnapshot,
    network: NetworkSnapshot,
    elapsedSeconds: Long,
    modifier: Modifier = Modifier
) {
    val accent = parseHexColorOrDefault(hudPrefs.accentHex, MaterialTheme.colorScheme.primary)
    val corner = if (hudPrefs.roundedCorners) 16.dp else 4.dp
    val bgAlpha = when (hudPrefs.surfaceStyle) {
        HudSurfaceStyle.TRANSPARENT -> (hudPrefs.opacity * 0.55f).coerceIn(0.20f, 0.85f)
        HudSurfaceStyle.SOLID -> hudPrefs.opacity.coerceIn(0.75f, 1.0f)
        HudSurfaceStyle.LIQUID_GLASS -> (hudPrefs.opacity * 0.72f).coerceIn(0.35f, 0.90f)
    }
    val paddingDp = when (hudPrefs.size) {
        HudSize.COMPACT -> 10.dp
        HudSize.NORMAL -> 14.dp
        HudSize.LARGE -> 18.dp
    }
    val shape = RoundedCornerShape(corner)
    val mm = elapsedSeconds / 60L
    val ss = elapsedSeconds % 60L
    val timerStr = String.format("%02d:%02d", mm, ss)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0A0F18).copy(alpha = bgAlpha))
            .border(
                width = 1.dp,
                color = if (hudPrefs.surfaceStyle == HudSurfaceStyle.LIQUID_GLASS) {
                    Color.White.copy(alpha = 0.28f)
                } else accent.copy(alpha = 0.55f),
                shape = shape
            )
            .padding(paddingDp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SNAPSHIFT HUD • ${hudPrefs.position.label.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
            if (hudPrefs.showTimer) {
                Text(
                    text = timerStr,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = Color.White
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hudPrefs.showFps) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${targetFps} FPS TARGET",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    Text(
                        text = fpsReading.actualFps?.let { "${it.toInt()} FPS" } ?: "FPS unavailable",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (fpsReading.actualFps != null && hudPrefs.size == HudSize.LARGE) 20.sp else 15.sp,
                        color = if (fpsReading.actualFps != null) Color.White else Color(0xFFFFB300),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${fpsReading.source.label} (${fpsReading.confidence.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1.4f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (hudPrefs.showThermal) {
                    HudLine("THERMAL", "${thermal.thermalLevel.label} • ${String.format("%.1f", thermal.batteryTempCelsius)}°C", accent)
                }
                if (hudPrefs.showNetwork) {
                    val pingText = network.rttMs?.let { "${it.toInt()} ms" } ?: "-- ms"
                    HudLine("PING (TEST)", pingText, accent)
                }
                if (hudPrefs.showCpu) {
                    val freqText = hardware.cpuFrequenciesMhz.maxOrNull()?.let { "${it} MHz" } ?: "${hardware.cpuCores} Cores"
                    HudLine("CPU", freqText, accent)
                }
                if (hudPrefs.showGpu) {
                    val gpuShort = if (hardware.isAdrenoDetected) {
                        hardware.adrenoGpu.substringAfter("Adreno", "Adreno").trim().take(12).let { "Adreno $it" }
                    } else "Unavailable"
                    HudLine("GPU", gpuShort, accent)
                }
                if (hudPrefs.showRam) {
                    HudLine("FREE RAM", "${hardware.availableRamMb} MB", accent)
                }
            }
        }
    }
}

@Composable
private fun HudLine(label: String, value: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
