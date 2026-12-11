package com.syna.voicelab.core.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import java.nio.ByteOrder

class AndroidAudioDecoder(private val context: Context) {
    fun decode(uri: Uri): DecodedAudio {
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.equals("audio/wav", true) || mime.equals("audio/x-wav", true) || uri.lastPathSegment.orEmpty().endsWith(".wav", true)) {
            val stream = if (uri.scheme == "file") uri.path?.let { java.io.FileInputStream(it) }
                else context.contentResolver.openInputStream(uri)
            return stream?.use { WaveFile.read(it) } ?: error("Unable to open the selected WAV file.")
        }
        return decodeWithMediaCodec(uri)
    }

    private fun decodeWithMediaCodec(uri: Uri): DecodedAudio {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (uri.scheme == "file") extractor.setDataSource(uri.path ?: error("Invalid local audio path."))
            else extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio stream was found in this file.")
            extractor.selectTrack(track)
            val inputFormat = extractor.getTrackFormat(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Unknown audio codec.")
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = 2 // PCM_16BIT
            var inputEos = false
            var outputEos = false
            val info = MediaCodec.BufferInfo()
            val mono = FloatAccumulator(sampleRate * 20)

            while (!outputEos) {
                if (!inputEos) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex) ?: error("Decoder input buffer unavailable.")
                        inputBuffer.clear()
                        val size = extractor.readSampleData(inputBuffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = codec.outputFormat
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (Build.VERSION.SDK_INT >= 24 && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else 2
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        if (info.size > 0) {
                            val buffer = codec.getOutputBuffer(outputIndex) ?: error("Decoder output buffer unavailable.")
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.LITTLE_ENDIAN)
                            val bytesPerSample = when (pcmEncoding) {
                                4 -> 4 // PCM_FLOAT
                                3 -> 1 // PCM_8BIT
                                2 -> 2 // PCM_16BIT
                                else -> error("Unsupported decoded PCM encoding: $pcmEncoding")
                            }
                            require(channels in 1..8) { "Unsupported audio channel count: $channels" }
                            require(sampleRate in 8_000..96_000) { "Unsupported decoded sample rate: $sampleRate Hz" }
                            val sampleCount = buffer.remaining() / bytesPerSample
                            val frameCount = sampleCount / channels
                            require(mono.size.toLong() + frameCount <= sampleRate * 120L) { "Audio must not exceed 2 minutes." }
                            repeat(frameCount) {
                                var sum = 0f
                                repeat(channels) {
                                    val value = when (pcmEncoding) {
                                        4 -> buffer.float
                                        3 -> ((buffer.get().toInt() and 0xff) - 128) / 128f
                                        else -> buffer.short / 32768f
                                    }
                                    sum += value.takeIf(Float::isFinite)?.coerceIn(-1f, 1f) ?: 0f
                                }
                                mono.add((sum / channels).coerceIn(-1f, 1f))
                            }
                        }
                        outputEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            require(mono.size > 0) { "The selected audio file decoded to an empty stream." }
            return DecodedAudio(mono.toArray(), sampleRate)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private class FloatAccumulator(initialCapacity: Int) {
        private var values = FloatArray(initialCapacity.coerceAtLeast(1))
        var size: Int = 0
            private set
        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }
        fun toArray() = values.copyOf(size)
    }

    companion object { private const val TIMEOUT_US = 10_000L }
}
