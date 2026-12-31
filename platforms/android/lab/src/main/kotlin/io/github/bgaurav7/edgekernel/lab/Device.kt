package io.github.bgaurav7.edgekernel.lab

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.PowerManager

/** Facts about the phone, taken at the start of a run. Plain strings so they go straight into the report. */
object Device {
    fun snapshot(context: Context): Map<String, String> {
        val memory = ActivityManager.MemoryInfo().also {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
        }
        return linkedMapOf(
            "manufacturer" to Build.MANUFACTURER,
            "model" to Build.MODEL,
            "os" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "chip" to chip(),
            "architecture" to (Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"),
            "ram_mb" to (memory.totalMem / 1_048_576).toString(),
            "cores" to Runtime.getRuntime().availableProcessors().toString(),
            "thermal" to thermal(context),
        )
    }

    /** Thermal state by name: NONE is cool, anything above means the phone may be throttling. */
    fun thermal(context: Context): String = thermalName(Build.VERSION.SDK_INT) {
        // Checked again here because lint does not follow the guard inside thermalName.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        } else {
            -1
        }
    }

    /** [status] is read only from Android 10 (API 29) on, where the call exists. */
    internal fun thermalName(sdkInt: Int, status: () -> Int): String {
        if (sdkInt < Build.VERSION_CODES.Q) return "UNKNOWN"
        return when (status()) {
            PowerManager.THERMAL_STATUS_NONE -> "NONE"
            PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
            PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
            PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
            PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
            else -> "UNKNOWN"
        }
    }

    /** Proportional set size of this app in MB: native and mapped model memory included. */
    fun memoryMb(): Double = Debug.getPss() / 1024.0

    private fun chip(): String =
        if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank() && Build.SOC_MODEL != Build.UNKNOWN) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}"
        } else {
            Build.HARDWARE
        }
}

object Prompts {
    const val SHORT = "Explain the water cycle in detail."
    const val LONG = "You are a senior software engineer. Write a detailed technical design document for a " +
        "distributed rate-limiter service that operates at 100k RPS. Cover: architecture, data structures, " +
        "failure modes, consistency guarantees, and monitoring strategy. Be thorough."
}
