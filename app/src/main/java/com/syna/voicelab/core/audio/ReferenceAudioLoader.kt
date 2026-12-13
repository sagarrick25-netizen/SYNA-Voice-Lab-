package com.syna.voicelab.core.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Loads the app-normalized reference sample without involving the UI or native runtime. */
object ReferenceAudioLoader {
    data class ReferenceAudio(val samples: FloatArray, val sampleRateHz: Int)

    fun load(file: File): ReferenceAudio {
        require(file.isFile && file.length() > 44) { "Reference voice sample is missing or empty." }
        require(file.length() <= MAX_FILE_BYTES) { "Reference voice sample is larger than the 50 MB safety limit." }
        val bytes = file.readBytes()
        require(ascii(bytes, 0, 4) == "RIFF" && ascii(bytes, 8, 4) == "WAVE") {
            "Stored reference audio must be a PCM WAV file."
        }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var format = -1
        var sampleRate = 0
        var channels = 0
        var bits = 0
        var dataOffset = -1
        var dataSize = 0
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val id = ascii(bytes, offset, 4)
            val size = buffer.getInt(offset + 4).toLong() and 0xffff_ffffL
            val start = offset + 8
            if (size > Int.MAX_VALUE || start.toLong() + size > bytes.size) break
            when (id) {
                "fmt " -> if (size >= 16) {
                    format = buffer.getShort(start).toInt() and 0xffff
                    channels = buffer.getShort(start + 2).toInt() and 0xffff
                    sampleRate = buffer.getInt(start + 4)
                    bits = buffer.getShort(start + 14).toInt() and 0xffff
                }
                "data" -> {
                    dataOffset = start
                    dataSize = size.toInt()
                    break
                }
            }
            offset = start + size.toInt() + (size.toInt() and 1)
        }
        require(format == 1) { "Reference sample must use uncompressed PCM WAV." }
        require(channels == 1 && bits == 16 && dataOffset >= 0) {
            "Reference sample must be normalized mono PCM16 WAV."
        }
        require(sampleRate in 8_000..96_000) { "Reference sample has an unsupported sample rate." }
        val count = dataSize / 2
        require(count > 0) { "Reference sample contains no audio frames." }
        require(count <= sampleRate * 60) { "Reference sample must be 60 seconds or shorter." }
        val samples = FloatArray(count) { index -> buffer.getShort(dataOffset + index * 2) / 32768f }
        return ReferenceAudio(samples, sampleRate)
    }

    private fun ascii(bytes: ByteArray, offset: Int, count: Int) =
        String(bytes, offset, count, Charsets.US_ASCII)

    private const val MAX_FILE_BYTES = 50L * 1024 * 1024
}
