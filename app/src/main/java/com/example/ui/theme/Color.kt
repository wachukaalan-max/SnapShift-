package com.example.ui.theme

import androidx.compose.ui.graphics.Color

val TacticalBlack = Color(0xFF05070A)
val PureAmoledBlack = Color(0xFF000000)
val TacticalSurface = Color(0xFF0D1117)
val TacticalSurfaceElevated = Color(0xFF141B24)
val ElectricCyan = Color(0xFF00E5FF)
val TacticalAmber = Color(0xFFFFB300)
val EmeraldStable = Color(0xFF00E676)
val CoralCritical = Color(0xFFFF3D57)
val VioletPrism = Color(0xFFB388FF)
val TextPrimaryDark = Color(0xFFF3F6FA)
val TextSecondaryDark = Color(0xFF94A3B8)

fun parseHexColorOrDefault(hex: String, fallback: Color): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLong(16)
        when (clean.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
