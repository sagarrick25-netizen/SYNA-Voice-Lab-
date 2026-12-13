package com.syna.voicelab.engine

import android.app.ActivityManager
import android.content.Context
import com.syna.voicelab.domain.model.ModelManifest

data class DeviceMemorySnapshot(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val appHeapLimitMb: Int,
    val lowRamDevice: Boolean,
    val lowMemory: Boolean,
)

class DeviceMemoryGuard(context: Context) {
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    fun snapshot(): DeviceMemorySnapshot {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return DeviceMemorySnapshot(
            totalRamMb = (info.totalMem / BYTES_PER_MB).toInt(),
            availableRamMb = (info.availMem / BYTES_PER_MB).toInt(),
            appHeapLimitMb = (Runtime.getRuntime().maxMemory() / BYTES_PER_MB).toInt(),
            lowRamDevice = activityManager.isLowRamDevice,
            lowMemory = info.lowMemory,
        )
    }

    fun requireHeadroom(modelBytes: Long) {
        val memory = snapshot()
        val estimatedPeakMb = estimatedPeakMb(modelBytes)
        require(!memory.lowMemory) {
            "Android reports memory pressure. Close other apps and try again before loading the model."
        }
        require(memory.availableRamMb >= MIN_ABSOLUTE_FREE_RAM_MB) {
            "Only ${memory.availableRamMb} MB of RAM is currently available; at least " +
                "$MIN_ABSOLUTE_FREE_RAM_MB MB is required to load a local TTS model. Close other apps and retry."
        }
        require(memory.totalRamMb >= 1_500) {
            "This device reports ${memory.totalRamMb} MB total RAM; PocketTTS requires a higher-memory device."
        }
        require(estimatedPeakMb <= memory.totalRamMb) {
            "The estimated model working set (~$estimatedPeakMb MB) exceeds this device's total RAM."
        }
    }

    fun warningFor(memory: DeviceMemorySnapshot, manifest: ModelManifest?): String? {
        if (memory.lowMemory) return "Memory pressure is high right now. Close other apps before generating."
        if (memory.lowRamDevice) return "Android classifies this as a low-RAM device. Use one or two CPU threads and short scripts."
        val minimum = manifest?.minimumRamMb
        if (minimum != null && memory.totalRamMb < minimum) {
            return "This model declares ${minimum} MB minimum RAM; the device reports ${memory.totalRamMb} MB."
        }
        if (memory.availableRamMb < 512) {
            return "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading the model."
        }
        return null
    }

    fun estimatedPeakMb(modelBytes: Long): Int =
        ((modelBytes * 2) / BYTES_PER_MB).toInt().coerceAtLeast(384) + 256

    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val MIN_ABSOLUTE_FREE_RAM_MB = 192
    }
}
