package com.saudilive.autopilot.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

data class DeviceHealthSnapshot(
    val batteryPercent: Int,
    val temperatureCelsius: Float,
    val isCharging: Boolean
) {
    fun safetyAlertReason(): String? {
        if (temperatureCelsius >= 42.0f) {
            return "Device overheating (${String.format("%.1f", temperatureCelsius)}°C >= 42.0°C)"
        }
        if (!isCharging && batteryPercent in 1..15) {
            return "Battery critically low ($batteryPercent% while unplugged)"
        }
        return null
    }
}

object DeviceHealthMonitor {
    fun read(context: Context): DeviceHealthSnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return DeviceHealthSnapshot(
            batteryPercent = pct,
            temperatureCelsius = tempTenths / 10f,
            isCharging = charging
        )
    }
}
