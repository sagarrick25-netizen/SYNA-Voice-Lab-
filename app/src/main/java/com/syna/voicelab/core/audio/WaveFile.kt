package com.syna.voicelab.core.audio

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WaveFile {
    fun read(input: InputStream, maxBytes: Int = 100 * 1024 * 1024): DecodedAudio {
        val output = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(chunk)
            if (count < 0) break
            require(output.size().toLong() + count <= maxBytes) { "Audio file is larger than the 100 MB import limit." }
            output.write(chunk, 0, count)
        }
        val bytes = output.toByteArray()
        require(bytes.size >= 44) { "WAV file is too small." }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(ascii(bytes, 0, 4) == "RIFF" && ascii(bytes, 8, 4) == "WAVE") { "Unsupported WAV container." }
        var format = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = ascii(bytes, offset, 4)
            val size = buffer.getInt(offset + 4).toLong() and 0xffff_ffffL
            val start = offset + 8
            if (size > Int.MAX_VALUE || start.toLong() + size > bytes.size) break
            when (chunkId) {
                "fmt " -> if (size >= 16) {
                    format = buffer.getShort(start).toInt() and 0xffff
                    channels = buffer.getShort(start + 2).toInt() and 0xffff
                    sampleRate = buffer.getInt(start + 4)
                    bitsPerSample = buffer.getShort(start + 14).toInt() and 0xffff
                }
                "data" -> { dataOffset = start; dataSize = size.toInt(); break }
            }
            offset = start + size.toInt() + (size.toInt() and 1)
        }
        require(format == 1 || format == 3) { "Only PCM or IEEE float WAV files are supported." }
        require(channels in 1..8 && sampleRate in 8_000..96_000 && dataOffset >= 0) { "Invalid WAV format." }
        require(bitsPerSample in setOf(8, 16, 24, 32)) { "Unsupported WAV bit depth: $bitsPerSample." }
        require(format != 3 || bitsPerSample == 32) { "IEEE float WAV must be 32-bit." }
        val bytesPerSample = bitsPerSample / 8
        val frames = dataSize / (bytesPerSample * channels)
        require(frames > 0 && frames <= sampleRate * 120) { "Audio must be between a fraction of a second and 2 minutes." }
        val interleaved = FloatArray(frames * channels)
        var cursor = dataOffset
        for (i in interleaved.indices) {
            val sample = when {
                format == 3 -> buffer.getFloat(cursor)
                bitsPerSample == 8 -> ((bytes[cursor].toInt() and 0xff) - 128) / 128f
                bitsPerSample == 16 -> buffer.getShort(cursor) / 32768f
                bitsPerSample == 24 -> {
                    var value = (bytes[cursor].toInt() and 0xff) or
                        ((bytes[cursor + 1].toInt() and 0xff) shl 8) or
                        ((bytes[cursor + 2].toInt() and 0xff) shl 16)
                    if ((value and 0x800000) != 0) value = value or -0x1000000
                    value / 8_388_608f
                }
                else -> buffer.getInt(cursor) / 2_147_483_648f
            }
            interleaved[i] = sample.takeIf(Float::isFinite)?.coerceIn(-1f, 1f) ?: 0f
            cursor += bytesPerSample
        }
        return DecodedAudio(AudioResampler.downmixToMono(interleaved, channels), sampleRate)
    }

    fun writePcm16(samples: FloatArray, sampleRateHz: Int): ByteArray {
        require(sampleRateHz > 0)
        val dataSize = samples.size * 2
        val output = ByteArrayOutputStream(44 + dataSize)
        fun writeAscii(value: String) = output.write(value.toByteArray(Charsets.US_ASCII))
        fun writeInt(value: Int) { output.write(value and 0xff); output.write((value shr 8) and 0xff); output.write((value shr 16) and 0xff); output.write((value shr 24) and 0xff) }
        fun writeShort(value: Int) { output.write(value and 0xff); output.write((value shr 8) and 0xff) }
        writeAscii("RIFF"); writeInt(36 + dataSize); writeAscii("WAVE")
        writeAscii("fmt "); writeInt(16); writeShort(1); writeShort(1); writeInt(sampleRateHz)
        writeInt(sampleRateHz * 2); writeShort(2); writeShort(16)
        writeAscii("data"); writeInt(dataSize)
        samples.forEach { sample ->
            val pcm = (sample.coerceIn(-1f, 1f) * if (sample < 0f) 32768f else 32767f).toInt()
            writeShort(pcm)
        }
        return output.toByteArray()
    }

    private fun ascii(bytes: ByteArray, offset: Int, count: Int) = String(bytes, offset, count, Charsets.US_ASCII)
}
