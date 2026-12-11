package com.syna.voicelab.core.audio

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import java.io.File

class VoiceRecorder(context: Context) {
    private val recordings = File(context.cacheDir, "syna/recordings").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    @Synchronized fun start(): File {
        check(recorder == null) { "A recording is already in progress." }
        val file = File(recordings, "reference-${System.currentTimeMillis()}.m4a")
        val active = MediaRecorder()
        try {
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioSamplingRate(48_000)
            active.setAudioEncodingBitRate(128_000)
            active.setOutputFile(file.absolutePath)
            active.prepare()
            active.start()
            recorder = active
            currentFile = file
            return file
        } catch (error: Throwable) {
            runCatching { active.release() }
            file.delete()
            throw error
        }
    }

    @Synchronized fun stop(): Uri {
        val active = recorder ?: error("No recording is active.")
        val file = currentFile ?: error("Recording output file is missing.")
        return try {
            active.stop()
            require(file.isFile && file.length() > 0) { "The recording is empty." }
            Uri.fromFile(file)
        } catch (error: Throwable) {
            file.delete()
            throw IllegalStateException("Recording could not be finalized. Hold the microphone steadily and try again.", error)
        } finally {
            runCatching { active.reset() }
            runCatching { active.release() }
            recorder = null
            currentFile = null
        }
    }

    @Synchronized fun cancel() {
        val active = recorder
        val file = currentFile
        recorder = null
        currentFile = null
        runCatching { active?.stop() }
        runCatching { active?.release() }
        file?.delete()
    }
}
