package com.example.hud

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.HudPosition
import com.example.data.preferences.HudPreferences
import com.example.data.preferences.HudSize
import com.example.data.preferences.HudSurfaceStyle
import com.example.data.preferences.ThemePreferences
import com.example.data.preferences.UserPreferencesStore
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SnapShiftTheme
import com.example.ui.theme.parseHexColorOrDefault
import kotlin.math.roundToInt

class FloatingHudService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private lateinit var prefsStore: UserPreferencesStore

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        prefsStore = UserPreferencesStore(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        if (Settings.canDrawOverlays(this)) {
            attachComposeOverlay()
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun attachComposeOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 28
            y = 120
        }
        layoutParams = params

        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@FloatingHudService)
            setViewTreeSavedStateRegistryOwner(this@FloatingHudService)
            setContent {
                val hudPrefs by prefsStore.hudPreferences.collectAsStateWithLifecycle(initialValue = HudPreferences())
                val themePrefs by prefsStore.themePreferences.collectAsStateWithLifecycle(initialValue = ThemePreferences())
                val liveState by SnapShiftLiveHudBridge.state.collectAsStateWithLifecycle()

                // Sync window gravity when position preference changes
                val targetGravity = when (hudPrefs.position) {
                    HudPosition.TOP_LEFT -> Gravity.TOP or Gravity.START
                    HudPosition.TOP_RIGHT -> Gravity.TOP or Gravity.END
                    HudPosition.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
                    HudPosition.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
                }
                if (params.gravity != targetGravity) {
                    params.gravity = targetGravity
                    windowManager?.updateViewLayout(this, params)
                }

                SnapShiftTheme(themePrefs = themePrefs) {
                    FloatingComposeHudOverlay(
                        hudPrefs = hudPrefs,
                        liveState = liveState,
                        onDrag = { dx, dy ->
                            val signX = if ((params.gravity and Gravity.END) == Gravity.END) -1 else 1
                            val signY = if ((params.gravity and Gravity.BOTTOM) == Gravity.BOTTOM) -1 else 1
                            params.x = (params.x + (dx * signX).roundToInt()).coerceAtLeast(0)
                            params.y = (params.y + (dy * signY).roundToInt()).coerceAtLeast(0)
                            windowManager?.updateViewLayout(this, params)
                        },
                        onClose = { stopSelf() }
                    )
                }
            }
        }

        composeView = view
        try {
            windowManager?.addView(view, params)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.hud_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingHudService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.hud_notification_title))
            .setContentText(getString(R.string.hud_notification_text))
            .setContentIntent(openIntent)
            .addAction(0, "Stop HUD", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        composeView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        composeView = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "snapshift_hud_channel"
        const val NOTIFICATION_ID = 7001
        const val ACTION_STOP = "com.example.hud.ACTION_STOP"
        const val EXTRA_TARGET_FPS = "extra_target_fps"
        const val EXTRA_OPACITY = "extra_opacity"
        const val EXTRA_ACCENT_HEX = "extra_accent_hex"
    }
}

@Composable
private fun FloatingComposeHudOverlay(
    hudPrefs: HudPreferences,
    liveState: LiveHudState,
    onDrag: (Float, Float) -> Unit,
    onClose: () -> Unit
) {
    var collapsed by remember { mutableStateOf(false) }
    val accent = parseHexColorOrDefault(hudPrefs.accentHex, MaterialTheme.colorScheme.primary)
    val corner = if (hudPrefs.roundedCorners) 16.dp else 4.dp
    val shape = RoundedCornerShape(corner)
    val bgAlpha = when (hudPrefs.surfaceStyle) {
        HudSurfaceStyle.TRANSPARENT -> (hudPrefs.opacity * 0.55f).coerceIn(0.22f, 0.85f)
        HudSurfaceStyle.SOLID -> hudPrefs.opacity.coerceIn(0.75f, 1.0f)
        HudSurfaceStyle.LIQUID_GLASS -> (hudPrefs.opacity * 0.72f).coerceIn(0.35f, 0.90f)
    }
    val paddingDp = when (hudPrefs.size) {
        HudSize.COMPACT -> 8.dp
        HudSize.NORMAL -> 12.dp
        HudSize.LARGE -> 16.dp
    }
    val maxWidthDp = when (hudPrefs.size) {
        HudSize.COMPACT -> 210.dp
        HudSize.NORMAL -> 256.dp
        HudSize.LARGE -> 300.dp
    }

    val mm = liveState.elapsedSeconds / 60L
    val ss = liveState.elapsedSeconds % 60L
    val timerText = String.format("%02d:%02d", mm, ss)
    val actualFps = liveState.fpsReading.actualFps

    Column(
        modifier = Modifier
            .widthIn(min = 180.dp, max = maxWidthDp)
            .clip(shape)
            .background(
                if (hudPrefs.surfaceStyle == HudSurfaceStyle.LIQUID_GLASS) {
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0E1624).copy(alpha = bgAlpha),
                            Color(0xFF060A12).copy(alpha = (bgAlpha - 0.10f).coerceAtLeast(0.25f))
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF070B12).copy(alpha = bgAlpha),
                            Color(0xFF070B12).copy(alpha = bgAlpha)
                        )
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (hudPrefs.surfaceStyle == HudSurfaceStyle.LIQUID_GLASS) {
                    Color.White.copy(alpha = 0.28f)
                } else accent.copy(alpha = 0.65f),
                shape = shape
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(paddingDp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (collapsed) {
                    actualFps?.let { "${it.toInt()} FPS" } ?: "FPS unavailable"
                } else {
                    "SNAPSHIFT • ${liveState.targetFps} TARGET"
                },
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { collapsed = !collapsed }) {
                Icon(
                    imageVector = if (collapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                    contentDescription = if (collapsed) "Expand HUD" else "Collapse HUD",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close HUD overlay",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (!collapsed) {
            if (hudPrefs.showFps) {
                val fpsLabel = actualFps?.let { "${it.toInt()} FPS (${liveState.fpsReading.source.label})" }
                    ?: "FPS unavailable"
                OverlayMetricLine(
                    label = "FPS",
                    value = fpsLabel,
                    valueColor = if (actualFps != null) Color.White else Color(0xFFFFB300)
                )
            }
            if (hudPrefs.showThermal) {
                OverlayMetricLine(
                    label = "THERMAL",
                    value = "${liveState.thermal.thermalLevel.label} ${String.format("%.1f", liveState.thermal.batteryTempCelsius)}°C",
                    valueColor = accent
                )
            }
            if (hudPrefs.showNetwork) {
                val ping = liveState.network.rttMs?.let { "${it.toInt()} ms" } ?: "Unmeasured"
                OverlayMetricLine("PING (TEST)", ping, accent)
            }
            if (hudPrefs.showCpu) {
                val cpu = liveState.hardware.cpuFrequenciesMhz.maxOrNull()?.let { "$it MHz" }
                    ?: "${liveState.hardware.cpuCores} cores"
                OverlayMetricLine("CPU", cpu, accent)
            }
            if (hudPrefs.showGpu) {
                val gpu = if (liveState.hardware.isAdrenoDetected) {
                    "Adreno ${liveState.hardware.adrenoGpu.substringAfter("Adreno", "").trim().take(10)}"
                } else "Unavailable"
                OverlayMetricLine("GPU", gpu, accent)
            }
            if (hudPrefs.showRam) {
                OverlayMetricLine("RAM FREE", "${liveState.hardware.availableRamMb} MB", accent)
            }
            if (hudPrefs.showTimer) {
                OverlayMetricLine("SESSION", timerText, Color.White)
            }
        }
    }
}

@Composable
private fun OverlayMetricLine(label: String, value: String, valueColor: Color) {
    Row(horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = Color(0xFF94A3B8)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
