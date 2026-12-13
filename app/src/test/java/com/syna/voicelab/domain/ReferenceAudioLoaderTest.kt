package com.syna.voicelab.domain

import com.syna.voicelab.core.audio.ReferenceAudioLoader
import com.syna.voicelab.core.audio.WaveFile
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceAudioLoaderTest {
    private val root: File = Files.createTempDirectory("syna-reference-audio").toFile()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun loadsNormalizedMonoPcm16ReferenceAudio() {
        val samples = FloatArray(24_000) { index -> kotlin.math.sin(index * 0.01).toFloat() * 0.4f }
        val file = File(root, "reference.wav")
        file.writeBytes(WaveFile.writePcm16(samples, 24_000))
        val loaded = ReferenceAudioLoader.load(file)
        assertEquals(24_000, loaded.sampleRateHz)
        assertEquals(samples.size, loaded.samples.size)
        assertTrue(kotlin.math.abs(samples[100] - loaded.samples[100]) < 0.0001f)
    }

    @Test fun rejectsNonWaveFiles() {
        val file = File(root, "reference.wav")
        file.writeText("not a wave file at all")
        val failure = runCatching { ReferenceAudioLoader.load(file) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun rejectsMissingFiles() {
        val failure = runCatching { ReferenceAudioLoader.load(File(root, "missing.wav")) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun rejectsStereoReferenceAudio() {
        val file = File(root, "stereo.wav")
        file.writeBytes(stereoWav(frames = 1_200))
        val failure = runCatching { ReferenceAudioLoader.load(file) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("mono PCM16"))
    }

    private fun stereoWav(frames: Int, sampleRate: Int = 24_000): ByteArray {
        val dataSize = frames * 4
        val output = java.io.ByteArrayOutputStream(44 + dataSize)
        fun ascii(value: String) = output.write(value.toByteArray(Charsets.US_ASCII))
        fun i32(value: Int) {
            output.write(value and 0xff)
            output.write((value shr 8) and 0xff)
            output.write((value shr 16) and 0xff)
            output.write((value shr 24) and 0xff)
        }
        fun i16(value: Int) {
            output.write(value and 0xff)
            output.write((value shr 8) and 0xff)
        }
        ascii("RIFF"); i32(36 + dataSize); ascii("WAVE")
        ascii("fmt "); i32(16); i16(1); i16(2); i32(sampleRate)
        i32(sampleRate * 4); i16(4); i16(16)
        ascii("data"); i32(dataSize)
        repeat(frames) { i16(1_000); i16(1_000) }
        return output.toByteArray()
    }
}
