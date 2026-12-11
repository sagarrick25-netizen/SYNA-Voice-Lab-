package com.syna.voicelab.domain

import com.syna.voicelab.core.audio.AudioResampler
import com.syna.voicelab.core.audio.WaveFile
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveFileTest {
    @Test fun pcm16WaveRoundTripsMonoAudio() {
        val source = FloatArray(2_400) { index -> kotlin.math.sin(index * 0.03).toFloat() * 0.6f }
        val bytes = WaveFile.writePcm16(source, 24_000)
        val decoded = WaveFile.read(ByteArrayInputStream(bytes))
        assertEquals(24_000, decoded.sampleRateHz)
        assertEquals(source.size, decoded.monoSamples.size)
        assertTrue(kotlin.math.abs(source[500] - decoded.monoSamples[500]) < 0.0001f)
    }

    @Test fun resamplerKeepsApproximateDuration() {
        val input = FloatArray(48_000) { 0.25f }
        val output = AudioResampler.resample(input, 48_000, 24_000)
        assertEquals(24_000, output.size)
        assertTrue(output.all { kotlin.math.abs(it - 0.25f) < 0.0001f })
    }
}
