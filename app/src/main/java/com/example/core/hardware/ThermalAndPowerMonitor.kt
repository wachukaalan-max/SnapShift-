package com.example.core.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.core.model.ThermalLevel
import com.example.core.model.ThermalSnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ThermalAndPowerMonitor(private val context: Context) {

    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    fun readCurrentSnapshot(): ThermalSnapshot {
        val statusInt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        } else {
            PowerManager.THERMAL_STATUS_NONE
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                powerManager?.getThermalHeadroom(10)?.takeIf { !it.isNaN() && it >= 0f }
            } catch (_: Exception) {
                null
            }
        } else null

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return ThermalSnapshot(
            thermalLevel = mapThermalStatus(statusInt),
            thermalHeadroom = headroom,
            batteryTempCelsius = tempTenths / 10f,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isPowerSaveMode = powerManager?.isPowerSaveMode ?: false
        )
    }

    fun observeTelemetry(intervalMs: Long = 2000L): Flow<ThermalSnapshot> = callbackFlow {
        trySend(readCurrentSnapshot())

        val thermalListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PowerManager.OnThermalStatusChangedListener {
                trySend(readCurrentSnapshot())
            }
        } else null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null) {
            try {
                powerManager?.addThermalStatusListener(thermalListener)
            } catch (_: Exception) {
                // Fallback to polling only
            }
        }

        val pollJob = launch {
            while (isActive) {
                delay(intervalMs)
                trySend(readCurrentSnapshot())
            }
        }

        awaitClose {
            pollJob.cancel()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null) {
                try {
                    powerManager?.removeThermalStatusListener(thermalListener)
                } catch (_: Exception) {
                }
            }
        }
    }

    companion object {
        fun mapThermalStatus(status: Int): ThermalLevel = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL -> ThermalLevel.CRITICAL
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalLevel.EMERGENCY
            else -> ThermalLevel.NONE
        }
    }
}
