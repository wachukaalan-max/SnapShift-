package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.ThemePreferences
import kotlin.math.abs

@Immutable
data class SnapShiftTokens(
    val themeMode: ThemeMode,
    val stableColor: Color,
    val warningColor: Color,
    val criticalColor: Color,
    val cardAlpha: Float,
    val borderColor: Color,
    val glassHighlight: Color,
    val cornerRadius: Dp,
    val isLiquidGlass: Boolean
)

val LocalSnapShiftTokens = staticCompositionLocalOf {
    SnapShiftTokens(
        themeMode = ThemeMode.DEFAULT_TACTICAL,
        stableColor = EmeraldStable,
        warningColor = TacticalAmber,
        criticalColor = CoralCritical,
        cardAlpha = 0.94f,
        borderColor = ElectricCyan.copy(alpha = 0.24f),
        glassHighlight = Color.White.copy(alpha = 0.06f),
        cornerRadius = 18.dp,
        isLiquidGlass = false
    )
}

@Composable
fun SnapShiftTheme(
    themePrefs: ThemePreferences = ThemePreferences(),
    content: @Composable () -> Unit
) {
    val resolved = resolveTheme(themePrefs)
    val shapes = Shapes(
        small = RoundedCornerShape((themePrefs.customCornerRadiusDp * 0.6f).dp),
        medium = RoundedCornerShape(themePrefs.customCornerRadiusDp.dp),
        large = RoundedCornerShape((themePrefs.customCornerRadiusDp + 4).dp)
    )

    CompositionLocalProvider(LocalSnapShiftTokens provides resolved.second) {
        MaterialTheme(
            colorScheme = resolved.first,
            typography = SnapShiftTypography,
            shapes = shapes,
            content = content
        )
    }
}

private fun resolveTheme(prefs: ThemePreferences): Pair<androidx.compose.material3.ColorScheme, SnapShiftTokens> {
    return when (prefs.themeMode) {
        ThemeMode.DEFAULT_TACTICAL -> {
            val scheme = darkColorScheme(
                primary = ElectricCyan,
                onPrimary = Color(0xFF002026),
                primaryContainer = Color(0xFF003640),
                onPrimaryContainer = Color(0xFFA6F4FF),
                secondary = TacticalAmber,
                onSecondary = Color(0xFF281900),
                secondaryContainer = Color(0xFF3E2900),
                onSecondaryContainer = Color(0xFFFFDF9E),
                tertiary = EmeraldStable,
                background = TacticalBlack,
                onBackground = TextPrimaryDark,
                surface = TacticalSurface,
                onSurface = TextPrimaryDark,
                surfaceVariant = TacticalSurfaceElevated,
                onSurfaceVariant = TextSecondaryDark,
                error = CoralCritical,
                outline = ElectricCyan.copy(alpha = 0.26f)
            )
            scheme to SnapShiftTokens(
                themeMode = prefs.themeMode,
                stableColor = EmeraldStable,
                warningColor = TacticalAmber,
                criticalColor = CoralCritical,
                cardAlpha = 0.96f,
                borderColor = ElectricCyan.copy(alpha = 0.22f),
                glassHighlight = ElectricCyan.copy(alpha = 0.06f),
                cornerRadius = 18.dp,
                isLiquidGlass = false
            )
        }

        ThemeMode.MATERIAL_LAST_GAME -> {
            val (primary, secondary, bg, surf) = when (prefs.lastPlayedGameId) {
                "game.efootball" -> Quad(
                    Color(0xFF00E676),
                    Color(0xFFFFD54F),
                    Color(0xFF050B08),
                    Color(0xFF0B1611)
                )
                "game.codm" -> Quad(
                    Color(0xFFFF9800),
                    Color(0xFF00E5FF),
                    Color(0xFF090705),
                    Color(0xFF16120D)
                )
                else -> {
                    val palette = listOf(
                        Color(0xFF38BDF8) to Color(0xFFA855F7),
                        Color(0xFF34D399) to Color(0xFF60A5FA),
                        Color(0xFFF472B6) to Color(0xFF22D3EE)
                    )
                    val idx = abs(prefs.lastPlayedGameId.hashCode()) % palette.size
                    val (p, s) = palette[idx]
                    Quad(p, s, Color(0xFF06080D), Color(0xFF0F141E))
                }
            }
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = Color(0xFF04130D),
                primaryContainer = primary.copy(alpha = 0.20f),
                onPrimaryContainer = primary,
                secondary = secondary,
                onSecondary = Color(0xFF1A1200),
                secondaryContainer = secondary.copy(alpha = 0.20f),
                onSecondaryContainer = secondary,
                tertiary = ElectricCyan,
                background = bg,
                onBackground = TextPrimaryDark,
                surface = surf,
                onSurface = TextPrimaryDark,
                surfaceVariant = surf.copy(alpha = 0.85f),
                onSurfaceVariant = TextSecondaryDark,
                error = CoralCritical,
                outline = primary.copy(alpha = 0.30f)
            )
            scheme to SnapShiftTokens(
                themeMode = prefs.themeMode,
                stableColor = EmeraldStable,
                warningColor = TacticalAmber,
                criticalColor = CoralCritical,
                cardAlpha = 0.95f,
                borderColor = primary.copy(alpha = 0.28f),
                glassHighlight = primary.copy(alpha = 0.08f),
                cornerRadius = 20.dp,
                isLiquidGlass = false
            )
        }

        ThemeMode.LIQUID_GLASS -> {
            val primary = Color(0xFF5CE1E6)
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = Color(0xFF001F24),
                primaryContainer = primary.copy(alpha = 0.22f),
                onPrimaryContainer = Color(0xFFD6FCFF),
                secondary = VioletPrism,
                onSecondary = Color(0xFF1F0047),
                secondaryContainer = VioletPrism.copy(alpha = 0.20f),
                onSecondaryContainer = Color(0xFFEDE0FF),
                tertiary = EmeraldStable,
                background = Color(0xFF050811),
                onBackground = Color(0xFFF6FAFF),
                surface = Color(0xFF121A2B),
                onSurface = Color(0xFFF6FAFF),
                surfaceVariant = Color(0xFF1A253C),
                onSurfaceVariant = Color(0xFFB5C4DC),
                error = CoralCritical,
                outline = Color.White.copy(alpha = 0.26f)
            )
            scheme to SnapShiftTokens(
                themeMode = prefs.themeMode,
                stableColor = EmeraldStable,
                warningColor = TacticalAmber,
                criticalColor = CoralCritical,
                cardAlpha = 0.56f,
                borderColor = Color.White.copy(alpha = 0.24f),
                glassHighlight = Color.White.copy(alpha = 0.14f),
                cornerRadius = 24.dp,
                isLiquidGlass = true
            )
        }

        ThemeMode.AMOLED_BLACK -> {
            val scheme = darkColorScheme(
                primary = ElectricCyan,
                onPrimary = Color.Black,
                primaryContainer = Color(0xFF002A33),
                onPrimaryContainer = Color(0xFFAEF6FF),
                secondary = TacticalAmber,
                onSecondary = Color.Black,
                secondaryContainer = Color(0xFF2D1E00),
                onSecondaryContainer = Color(0xFFFFE099),
                tertiary = EmeraldStable,
                background = PureAmoledBlack,
                onBackground = Color.White,
                surface = PureAmoledBlack,
                onSurface = Color.White,
                surfaceVariant = Color(0xFF0A0C10),
                onSurfaceVariant = Color(0xFF9CA3AF),
                error = CoralCritical,
                outline = Color(0xFF1E293B)
            )
            scheme to SnapShiftTokens(
                themeMode = prefs.themeMode,
                stableColor = EmeraldStable,
                warningColor = TacticalAmber,
                criticalColor = CoralCritical,
                cardAlpha = 1.0f,
                borderColor = Color(0xFF1F2937),
                glassHighlight = Color.White.copy(alpha = 0.03f),
                cornerRadius = 14.dp,
                isLiquidGlass = false
            )
        }

        ThemeMode.CUSTOM -> {
            val primary = parseHexColorOrDefault(prefs.customPrimaryHex, ElectricCyan)
            val secondary = parseHexColorOrDefault(prefs.customSecondaryHex, TacticalAmber)
            val surface = parseHexColorOrDefault(prefs.customSurfaceHex, TacticalSurface)
            val bg = if (prefs.customPureBlackBg) PureAmoledBlack else surface.copy(
                red = surface.red * 0.55f,
                green = surface.green * 0.55f,
                blue = surface.blue * 0.55f
            )
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = Color(0xFF041014),
                primaryContainer = primary.copy(alpha = 0.22f),
                onPrimaryContainer = primary,
                secondary = secondary,
                onSecondary = Color(0xFF191200),
                secondaryContainer = secondary.copy(alpha = 0.22f),
                onSecondaryContainer = secondary,
                tertiary = EmeraldStable,
                background = bg,
                onBackground = TextPrimaryDark,
                surface = surface,
                onSurface = TextPrimaryDark,
                surfaceVariant = surface.copy(alpha = 0.88f),
                onSurfaceVariant = TextSecondaryDark,
                error = CoralCritical,
                outline = primary.copy(alpha = 0.30f)
            )
            val isGlass = prefs.customGlassAlpha < 0.85f
            scheme to SnapShiftTokens(
                themeMode = prefs.themeMode,
                stableColor = EmeraldStable,
                warningColor = TacticalAmber,
                criticalColor = CoralCritical,
                cardAlpha = prefs.customGlassAlpha.coerceIn(0.40f, 1.0f),
                borderColor = if (isGlass) Color.White.copy(alpha = 0.22f) else primary.copy(alpha = 0.28f),
                glassHighlight = primary.copy(alpha = 0.10f),
                cornerRadius = prefs.customCornerRadiusDp.dp,
                isLiquidGlass = isGlass
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
