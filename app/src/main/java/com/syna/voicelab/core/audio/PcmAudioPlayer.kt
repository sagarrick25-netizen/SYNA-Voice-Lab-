package com.syna.voicelab.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import com.syna.voicelab.domain.model.GeneratedSpeech
import kotlin.concurrent.thread

class PcmAudioPlayer {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var running = false
    private var playbackThread: Thread? = null

    @Synchronized fun play(speech: GeneratedSpeech, speed: Float = 1f) {
        stop()
        require(speech.samples.isNotEmpty()) { "There is no audio to play." }
        val pcm = ByteArray(speech.samples.size * 2)
        speech.samples.forEachIndexed { index, sample ->
            val value = (sample.coerceIn(-1f, 1f) * if (sample < 0f) 32768f else 32767f).toInt()
            pcm[index * 2] = value.toByte()
            pcm[index * 2 + 1] = (value shr 8).toByte()
        }
        val minBuffer = AudioTrack.getMinBufferSize(speech.sampleRateHz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minBuffer > 0) { "This device cannot initialize PCM playback at ${speech.sampleRateHz} Hz." }
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(speech.sampleRateHz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuffer * 2, 16 * 1024))
            .build()
        track = audioTrack
        if (Build.VERSION.SDK_INT >= 23) audioTrack.playbackParams = audioTrack.playbackParams.setSpeed(speed.coerceIn(0.7f, 1.4f))
        running = true
        audioTrack.play()
        playbackThread = thread(name = "syna-audio-playback", isDaemon = true) {
            var offset = 0
            try {
                while (running && offset < pcm.size) {
                    val count = audioTrack.write(pcm, offset, minOf(16 * 1024, pcm.size - offset), AudioTrack.WRITE_BLOCKING)
                    if (count <= 0) break
                    offset += count
                }
            } catch (_: IllegalStateException) {
                // The track may be released by stop() while the blocking writer is active.
            } finally {
                if (running && offset >= pcm.size) runCatching { audioTrack.stop() }
            }
        }
    }

    @Synchronized fun pause() { track?.pause() }
    @Synchronized fun resume() { track?.play() }
    @Synchronized fun setSpeed(speed: Float) {
        val current = track ?: return
        if (Build.VERSION.SDK_INT >= 23) runCatching {
            current.playbackParams = current.playbackParams.setSpeed(speed.coerceIn(0.7f, 1.4f))
        }
    }

    @Synchronized fun stop() {
        running = false
        val old = track
        track = null
        runCatching { old?.pause() }
        runCatching { old?.flush() }
        runCatching { old?.stop() }
        runCatching { old?.release() }
        playbackThread?.interrupt()
        playbackThread = null
    }
}
