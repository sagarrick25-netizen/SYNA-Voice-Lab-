package com.syna.voicelab.engine

import android.app.ActivityManager
import android.content.Context
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType

data class DeviceMemorySnapshot(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val appHeapLimitMb: Int,
    val lowRamDevice: Boolean,
    val lowMemory: Boolean,
)

/** Pure planning/warning policy so JVM tests can exercise the real logic without Android Context. */
object DeviceMemoryPolicy {
    const val DHVAANI_MIN_ABSOLUTE_FREE_RAM_MB = 512

    fun warningFor(
        memory: DeviceMemorySnapshot,
        manifest: ModelManifest? = null,
        lowMemory: Boolean = true,
    ): String? {
        if (memory.lowMemory) return "Memory pressure is high right now. Close other apps and unload the engine before generating."
        if (memory.lowRamDevice) return "Android classifies this as a low-RAM device. Use two CPU threads, low-memory mode and short scripts."
        val minimum = manifest?.minimumRamMb
        if (minimum != null && memory.totalRamMb < minimum) {
            return "This model declares $minimum MB minimum RAM; the device reports ${memory.totalRamMb} MB."
        }
        if (manifest?.engine == TtsEngineType.DHVAANI) {
            val estimate = EngineMemoryEstimator.estimatedPeakMb(manifest, 0L, lowMemory)
            if (memory.availableRamMb < DHVAANI_MIN_ABSOLUTE_FREE_RAM_MB) {
                return "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading DhVaani."
            }
            if (memory.availableRamMb < estimate) {
                return "DhVaani's upstream Linux reference peaks at ~$estimate MB " +
                    "(lowMemory=$lowMemory). This device reports ${memory.availableRamMb} MB free; " +
                    "this is a planning estimate, not an Android measurement. Close other apps and keep generation short."
            }
        } else if (memory.availableRamMb < 512) {
            return "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading the model."
        }
        return null
    }
}

object EngineMemoryEstimator {
    // Published upstream Linux x86 CPU measurements for a 4 s utterance
    // (Bbkblo/DhVaani-0.5-MNN README): default peak RSS 1433 MB, lowMemory
    // peak RSS 1154 MB. These are planning estimates, not Android measurements.
    const val DHVAANI_DEFAULT_PEAK_MB = 1433
    const val DHVAANI_LOW_MEMORY_PEAK_MB = 1154

    fun estimatedPeakMb(manifest: ModelManifest?, modelBytes: Long, lowMemory: Boolean): Int =
        when (manifest?.engine) {
            TtsEngineType.DHVAANI ->
                if (lowMemory) DHVAANI_LOW_MEMORY_PEAK_MB else DHVAANI_DEFAULT_PEAK_MB
            TtsEngineType.POCKET, TtsEngineType.ZIPVOICE -> legacyEstimateMb(modelBytes)
            null -> legacyEstimateMb(modelBytes)
        }

    fun legacyEstimateMb(modelBytes: Long): Int =
        ((modelBytes * 2) / BYTES_PER_MB).toInt().coerceAtLeast(384) + 256

    private const val BYTES_PER_MB = 1024L * 1024L
}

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

    fun requireHeadroom(
        manifest: ModelManifest?,
        modelBytes: Long,
        lowMemory: Boolean = true,
    ) {
        val memory = snapshot()
        val estimatedPeakMb = EngineMemoryEstimator.estimatedPeakMb(manifest, modelBytes, lowMemory)
        require(!memory.lowMemory) {
            "Android reports memory pressure. Close other apps and try again before loading the model."
        }
        val minAbsoluteFree = when (manifest?.engine) {
            TtsEngineType.DHVAANI -> DeviceMemoryPolicy.DHVAANI_MIN_ABSOLUTE_FREE_RAM_MB
            else -> MIN_ABSOLUTE_FREE_RAM_MB
        }
        require(memory.availableRamMb >= minAbsoluteFree) {
            "Only ${memory.availableRamMb} MB of RAM is currently available; at least " +
                "$minAbsoluteFree MB is required to load a local TTS model. Close other apps and retry."
        }
        require(memory.totalRamMb >= MIN_TOTAL_RAM_MB) {
            "This device reports ${memory.totalRamMb} MB total RAM; local neural TTS requires a higher-memory device."
        }
        manifest?.minimumRamMb?.let { minimum ->
            require(memory.totalRamMb >= minimum) {
                "${manifest.displayName} declares ${minimum} MB minimum RAM; this device reports ${memory.totalRamMb} MB."
            }
        }
        require(estimatedPeakMb <= memory.totalRamMb) {
            "The engine-specific estimated working set (~$estimatedPeakMb MB) exceeds this device's total RAM."
        }
    }

    fun requireHeadroom(modelBytes: Long) {
        requireHeadroom(null, modelBytes, lowMemory = true)
    }

    fun warningFor(
        memory: DeviceMemorySnapshot,
        manifest: ModelManifest? = null,
        lowMemory: Boolean = true,
    ): String? = DeviceMemoryPolicy.warningFor(memory, manifest, lowMemory)

    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val MIN_TOTAL_RAM_MB = 1500
        private const val MIN_ABSOLUTE_FREE_RAM_MB = 192
    }
}
