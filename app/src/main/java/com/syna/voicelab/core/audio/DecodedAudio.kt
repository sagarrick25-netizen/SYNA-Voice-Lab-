package com.syna.voicelab.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class DecodedAudio(val monoSamples: FloatArray, val sampleRateHz: Int) {
    val durationMs: Long get() = monoSamples.size * 1_000L / sampleRateHz
}

object AudioResampler {
    /** Windowed-sinc resampler with anti-alias filtering when reducing sample rate. */
    fun resample(input: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        require(sourceRate > 0 && targetRate > 0)
        if (input.isEmpty() || sourceRate == targetRate) return input.copyOf()
        val outputLength = (input.size.toLong() * targetRate / sourceRate).coerceAtLeast(1).toInt()
        val ratio = sourceRate.toDouble() / targetRate
        val cutoff = minOf(1.0, targetRate.toDouble() / sourceRate) * 0.94
        val radius = 12
        return FloatArray(outputLength) { outputIndex ->
            val center = outputIndex * ratio
            val first = kotlin.math.floor(center).toInt() - radius + 1
            val last = kotlin.math.floor(center).toInt() + radius
            var weighted = 0.0
            var weightTotal = 0.0
            for (sourceIndex in first..last) {
                if (sourceIndex !in input.indices) continue
                val distance = center - sourceIndex
                val windowPosition = abs(distance) / radius
                if (windowPosition >= 1.0) continue
                val x = distance * cutoff
                val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
                val window = 0.5 + 0.5 * cos(PI * windowPosition)
                val weight = cutoff * sinc * window
                weighted += input[sourceIndex] * weight
                weightTotal += weight
            }
            if (abs(weightTotal) < 1e-9) 0f else (weighted / weightTotal).toFloat().coerceIn(-1f, 1f)
        }
    }

    fun downmixToMono(interleaved: FloatArray, channels: Int): FloatArray {
        require(channels > 0 && interleaved.size % channels == 0)
        if (channels == 1) return interleaved.copyOf()
        return FloatArray(interleaved.size / channels) { frame ->
            var sum = 0f
            repeat(channels) { channel -> sum += interleaved[frame * channels + channel] }
            (sum / channels).coerceIn(-1f, 1f)
        }
    }
}
