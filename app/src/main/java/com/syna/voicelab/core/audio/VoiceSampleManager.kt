package com.syna.voicelab.core.audio

import android.content.Context
import android.net.Uri
import com.syna.voicelab.domain.model.VoiceProfile
import java.io.File
import java.util.UUID

class VoiceSampleManager(private val context: Context, private val decoder: AndroidAudioDecoder) {
    suspend fun import(
        uri: Uri,
        displayName: String,
        languageCode: String,
        transcript: String?,
        consentConfirmed: Boolean,
    ): VoiceProfile {
        require(consentConfirmed) { "Confirm that you own this voice sample or have explicit permission to use it." }
        require(displayName.isNotBlank()) { "Enter a name for this voice profile." }
        val decoded = decoder.decode(uri)
        require(decoded.durationMs in 3_000L..30_000L) { "Use a clear reference sample between 3 and 30 seconds." }
        val peak = decoded.monoSamples.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
        require(peak >= 0.01f) { "The reference sample appears to be silent." }
        val id = UUID.randomUUID().toString()
        val root = File(context.filesDir, "voice_samples/$id").apply { mkdirs() }
        try {
            val original = File(root, "original${safeExtension(uri)}")
            val sourceStream = if (uri.scheme == "file") uri.path?.let { java.io.FileInputStream(it) }
                else context.contentResolver.openInputStream(uri)
            sourceStream?.use { input -> original.outputStream().use { output -> input.copyTo(output) } }
                ?: error("Unable to read the selected voice sample.")
            val normalized = AudioResampler.resample(decoded.monoSamples, decoded.sampleRateHz, TARGET_SAMPLE_RATE)
            val processed = File(root, "reference-mono-24k-pcm16.wav")
            processed.writeBytes(WaveFile.writePcm16(normalized, TARGET_SAMPLE_RATE))
            return VoiceProfile(
                id = id,
                displayName = displayName.trim(),
                samplePath = processed.absolutePath,
                originalSamplePath = original.absolutePath,
                sampleRateHz = TARGET_SAMPLE_RATE,
                durationMs = normalized.size * 1_000L / TARGET_SAMPLE_RATE,
                transcript = transcript?.trim()?.takeIf(String::isNotEmpty),
                languageCode = languageCode,
                consentConfirmed = true,
                createdAtEpochMs = System.currentTimeMillis(),
            )
        } catch (error: Throwable) {
            root.deleteRecursively()
            throw error
        }
    }

    fun delete(profile: VoiceProfile) {
        File(profile.samplePath).parentFile?.deleteRecursively()
    }

    private fun safeExtension(uri: Uri): String {
        val extension = uri.lastPathSegment?.substringAfterLast('.', "bin")?.lowercase()
        return if (extension?.matches(Regex("[a-z0-9]{1,8}")) == true) ".$extension" else ".bin"
    }

    companion object { const val TARGET_SAMPLE_RATE = 24_000 }
}
