package com.phoneuse.app

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Snapshot of detected device memory and optimization status. */
data class RamOptimizationStatus(
    val totalRamMb: Long = 0L,
    val isLowRam: Boolean = false,
    val autoAppliedSlowMode: Boolean = false,
)

/**
 * Low-RAM Multi-Device Auto-Optimization:
 * detects physical device RAM on startup and auto-recommends / enables [ControlSpeed.SLOW]
 * (longer settle waits, lighter screenshots, reduced animations) on <= 4 GB RAM devices.
 */
object LowRamOptimizer {
    const val LOW_RAM_THRESHOLD_MB = 4096L

    private val _status = MutableStateFlow(RamOptimizationStatus())
    val status: StateFlow<RamOptimizationStatus> = _status.asStateFlow()

    fun isLowRam(totalRamMb: Long, thresholdMb: Long = LOW_RAM_THRESHOLD_MB): Boolean =
        totalRamMb in 1..thresholdMb

    fun recommendedSpeed(totalRamMb: Long): ControlSpeed =
        if (isLowRam(totalRamMb)) ControlSpeed.SLOW else ControlSpeed.NORMAL

    fun detectTotalRamMb(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem / (1024L * 1024L)
    }

    suspend fun evaluateAndApply(context: Context, settings: SettingsStore): RamOptimizationStatus {
        val totalMb = detectTotalRamMb(context)
        val low = isLowRam(totalMb)
        var autoApplied = false
        if (low && !settings.isLowRamAutoApplied()) {
            settings.setControlSpeed(ControlSpeed.SLOW)
            settings.setLowRamAutoApplied(true)
            settings.setHeyKairoWakeEnabled(false)
            autoApplied = true
        }
        val snapshot = RamOptimizationStatus(
            totalRamMb = totalMb,
            isLowRam = low,
            autoAppliedSlowMode = autoApplied,
        )
        _status.value = snapshot
        return snapshot
    }
}
