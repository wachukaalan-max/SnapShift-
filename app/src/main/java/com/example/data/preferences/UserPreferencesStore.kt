package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "snapshift_prefs")

enum class ThemeMode(val label: String, val description: String) {
    DEFAULT_TACTICAL("Default Tactical", "AMOLED tactical dark with signature electric cyan"),
    MATERIAL_LAST_GAME("Game-Adaptive Material", "Dynamic Material palette synced to your last played game"),
    LIQUID_GLASS("Liquid Glass", "Translucent frosted glass layers with luminous edge highlights"),
    AMOLED_BLACK("AMOLED Pure Black", "True #000000 pitch-black OLED surfaces for power efficiency"),
    CUSTOM("Custom Studio", "Your own custom primary, secondary, surface, and glass palette")
}

enum class HudPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right")
}

enum class HudSize(val label: String) {
    COMPACT("Compact"),
    NORMAL("Normal"),
    LARGE("Large")
}

enum class HudSurfaceStyle(val label: String) {
    TRANSPARENT("Transparent"),
    SOLID("Solid"),
    LIQUID_GLASS("Liquid Glass")
}

data class ThemePreferences(
    val themeMode: ThemeMode = ThemeMode.DEFAULT_TACTICAL,
    val lastPlayedGameId: String = "game.efootball",
    val customPrimaryHex: String = "#00E5FF",
    val customSecondaryHex: String = "#FFB300",
    val customSurfaceHex: String = "#0D1117",
    val customPureBlackBg: Boolean = true,
    val customGlassAlpha: Float = 0.72f,
    val customCornerRadiusDp: Int = 18
)

data class HudPreferences(
    val position: HudPosition = HudPosition.TOP_LEFT,
    val size: HudSize = HudSize.NORMAL,
    val opacity: Float = 0.85f,
    val surfaceStyle: HudSurfaceStyle = HudSurfaceStyle.LIQUID_GLASS,
    val roundedCorners: Boolean = true,
    val accentHex: String = "#00E5FF",
    val showFps: Boolean = true,
    val showCpu: Boolean = true,
    val showGpu: Boolean = true,
    val showRam: Boolean = true,
    val showThermal: Boolean = true,
    val showNetwork: Boolean = true,
    val showTimer: Boolean = true,
    val floatingOverlayOptIn: Boolean = false
)

class UserPreferencesStore(private val context: Context) {

    val themePreferences: Flow<ThemePreferences> = context.dataStore.data.map { prefs ->
        ThemePreferences(
            themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DEFAULT_TACTICAL,
            lastPlayedGameId = prefs[KEY_LAST_GAME_ID] ?: "game.efootball",
            customPrimaryHex = prefs[KEY_CUSTOM_PRIMARY] ?: "#00E5FF",
            customSecondaryHex = prefs[KEY_CUSTOM_SECONDARY] ?: "#FFB300",
            customSurfaceHex = prefs[KEY_CUSTOM_SURFACE] ?: "#0D1117",
            customPureBlackBg = prefs[KEY_CUSTOM_PURE_BLACK] ?: true,
            customGlassAlpha = prefs[KEY_CUSTOM_GLASS_ALPHA] ?: 0.72f,
            customCornerRadiusDp = prefs[KEY_CUSTOM_CORNER_RADIUS] ?: 18
        )
    }

    val hudPreferences: Flow<HudPreferences> = context.dataStore.data.map { prefs ->
        HudPreferences(
            position = prefs[KEY_HUD_POS]?.let { runCatching { HudPosition.valueOf(it) }.getOrNull() }
                ?: HudPosition.TOP_LEFT,
            size = prefs[KEY_HUD_SIZE]?.let { runCatching { HudSize.valueOf(it) }.getOrNull() }
                ?: HudSize.NORMAL,
            opacity = prefs[KEY_HUD_OPACITY] ?: 0.85f,
            surfaceStyle = prefs[KEY_HUD_STYLE]?.let { runCatching { HudSurfaceStyle.valueOf(it) }.getOrNull() }
                ?: HudSurfaceStyle.LIQUID_GLASS,
            roundedCorners = prefs[KEY_HUD_ROUNDED] ?: true,
            accentHex = prefs[KEY_HUD_ACCENT] ?: "#00E5FF",
            showFps = prefs[KEY_HUD_SHOW_FPS] ?: true,
            showCpu = prefs[KEY_HUD_SHOW_CPU] ?: true,
            showGpu = prefs[KEY_HUD_SHOW_GPU] ?: true,
            showRam = prefs[KEY_HUD_SHOW_RAM] ?: true,
            showThermal = prefs[KEY_HUD_SHOW_THERMAL] ?: true,
            showNetwork = prefs[KEY_HUD_SHOW_NET] ?: true,
            showTimer = prefs[KEY_HUD_SHOW_TIMER] ?: true,
            floatingOverlayOptIn = prefs[KEY_FLOATING_OVERLAY] ?: false
        )
    }

    suspend fun updateThemePreferences(transform: (ThemePreferences) -> ThemePreferences) {
        context.dataStore.edit { prefs ->
            val current = ThemePreferences(
                themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DEFAULT_TACTICAL,
                lastPlayedGameId = prefs[KEY_LAST_GAME_ID] ?: "game.efootball",
                customPrimaryHex = prefs[KEY_CUSTOM_PRIMARY] ?: "#00E5FF",
                customSecondaryHex = prefs[KEY_CUSTOM_SECONDARY] ?: "#FFB300",
                customSurfaceHex = prefs[KEY_CUSTOM_SURFACE] ?: "#0D1117",
                customPureBlackBg = prefs[KEY_CUSTOM_PURE_BLACK] ?: true,
                customGlassAlpha = prefs[KEY_CUSTOM_GLASS_ALPHA] ?: 0.72f,
                customCornerRadiusDp = prefs[KEY_CUSTOM_CORNER_RADIUS] ?: 18
            )
            val next = transform(current)
            prefs[KEY_THEME_MODE] = next.themeMode.name
            prefs[KEY_LAST_GAME_ID] = next.lastPlayedGameId
            prefs[KEY_CUSTOM_PRIMARY] = next.customPrimaryHex
            prefs[KEY_CUSTOM_SECONDARY] = next.customSecondaryHex
            prefs[KEY_CUSTOM_SURFACE] = next.customSurfaceHex
            prefs[KEY_CUSTOM_PURE_BLACK] = next.customPureBlackBg
            prefs[KEY_CUSTOM_GLASS_ALPHA] = next.customGlassAlpha
            prefs[KEY_CUSTOM_CORNER_RADIUS] = next.customCornerRadiusDp
        }
    }

    suspend fun setLastPlayedGame(gameId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_GAME_ID] = gameId
        }
    }

    suspend fun updateHudPreferences(transform: (HudPreferences) -> HudPreferences) {
        context.dataStore.edit { prefs ->
            val current = HudPreferences(
                position = prefs[KEY_HUD_POS]?.let { runCatching { HudPosition.valueOf(it) }.getOrNull() }
                    ?: HudPosition.TOP_LEFT,
                size = prefs[KEY_HUD_SIZE]?.let { runCatching { HudSize.valueOf(it) }.getOrNull() }
                    ?: HudSize.NORMAL,
                opacity = prefs[KEY_HUD_OPACITY] ?: 0.85f,
                surfaceStyle = prefs[KEY_HUD_STYLE]?.let { runCatching { HudSurfaceStyle.valueOf(it) }.getOrNull() }
                    ?: HudSurfaceStyle.LIQUID_GLASS,
                roundedCorners = prefs[KEY_HUD_ROUNDED] ?: true,
                accentHex = prefs[KEY_HUD_ACCENT] ?: "#00E5FF",
                showFps = prefs[KEY_HUD_SHOW_FPS] ?: true,
                showCpu = prefs[KEY_HUD_SHOW_CPU] ?: true,
                showGpu = prefs[KEY_HUD_SHOW_GPU] ?: true,
                showRam = prefs[KEY_HUD_SHOW_RAM] ?: true,
                showThermal = prefs[KEY_HUD_SHOW_THERMAL] ?: true,
                showNetwork = prefs[KEY_HUD_SHOW_NET] ?: true,
                showTimer = prefs[KEY_HUD_SHOW_TIMER] ?: true,
                floatingOverlayOptIn = prefs[KEY_FLOATING_OVERLAY] ?: false
            )
            val next = transform(current)
            prefs[KEY_HUD_POS] = next.position.name
            prefs[KEY_HUD_SIZE] = next.size.name
            prefs[KEY_HUD_OPACITY] = next.opacity
            prefs[KEY_HUD_STYLE] = next.surfaceStyle.name
            prefs[KEY_HUD_ROUNDED] = next.roundedCorners
            prefs[KEY_HUD_ACCENT] = next.accentHex
            prefs[KEY_HUD_SHOW_FPS] = next.showFps
            prefs[KEY_HUD_SHOW_CPU] = next.showCpu
            prefs[KEY_HUD_SHOW_GPU] = next.showGpu
            prefs[KEY_HUD_SHOW_RAM] = next.showRam
            prefs[KEY_HUD_SHOW_THERMAL] = next.showThermal
            prefs[KEY_HUD_SHOW_NET] = next.showNetwork
            prefs[KEY_HUD_SHOW_TIMER] = next.showTimer
            prefs[KEY_FLOATING_OVERLAY] = next.floatingOverlayOptIn
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LAST_GAME_ID = stringPreferencesKey("last_played_game_id")
        private val KEY_CUSTOM_PRIMARY = stringPreferencesKey("custom_primary_hex")
        private val KEY_CUSTOM_SECONDARY = stringPreferencesKey("custom_secondary_hex")
        private val KEY_CUSTOM_SURFACE = stringPreferencesKey("custom_surface_hex")
        private val KEY_CUSTOM_PURE_BLACK = booleanPreferencesKey("custom_pure_black")
        private val KEY_CUSTOM_GLASS_ALPHA = floatPreferencesKey("custom_glass_alpha")
        private val KEY_CUSTOM_CORNER_RADIUS = intPreferencesKey("custom_corner_radius")

        private val KEY_HUD_POS = stringPreferencesKey("hud_position")
        private val KEY_HUD_SIZE = stringPreferencesKey("hud_size")
        private val KEY_HUD_OPACITY = floatPreferencesKey("hud_opacity")
        private val KEY_HUD_STYLE = stringPreferencesKey("hud_surface_style")
        private val KEY_HUD_ROUNDED = booleanPreferencesKey("hud_rounded")
        private val KEY_HUD_ACCENT = stringPreferencesKey("hud_accent_hex")
        private val KEY_HUD_SHOW_FPS = booleanPreferencesKey("hud_show_fps")
        private val KEY_HUD_SHOW_CPU = booleanPreferencesKey("hud_show_cpu")
        private val KEY_HUD_SHOW_GPU = booleanPreferencesKey("hud_show_gpu")
        private val KEY_HUD_SHOW_RAM = booleanPreferencesKey("hud_show_ram")
        private val KEY_HUD_SHOW_THERMAL = booleanPreferencesKey("hud_show_thermal")
        private val KEY_HUD_SHOW_NET = booleanPreferencesKey("hud_show_network")
        private val KEY_HUD_SHOW_TIMER = booleanPreferencesKey("hud_show_timer")
        private val KEY_FLOATING_OVERLAY = booleanPreferencesKey("hud_floating_overlay_opt_in")
    }
}
