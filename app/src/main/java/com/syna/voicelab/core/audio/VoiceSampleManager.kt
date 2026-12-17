package com.syna.voicelab.core.audio

import android.content.Context
import android.net.Uri
import com.syna.voicelab.domain.model.AppLanguageRoute
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.TtsEngineType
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
        ttsEngine: TtsEngineType? = null,
        modelVersion: String? = null,
    ): VoiceProfile {
        require(consentConfirmed) { "Confirm that you own this voice sample or have explicit permission to use it." }
        require(displayName.isNotBlank()) { "Enter a name for this voice profile." }
        val route = LanguageRouting.routeFor(languageCode)
            ?: error("Unsupported language '$languageCode'. Choose English, Hindi, Bengali or explicit experimental Hinglish.")
        val engine = ttsEngine ?: route.engine
        require(engine == route.engine) {
            "${route.shortLabel} profiles are validated for ${LanguageRouting.engineLabel(route)}, not $engine."
        }
        val requiresTranscript = route.engine == TtsEngineType.DHVAANI || route == AppLanguageRoute.HINGLISH ||
            LanguageRouting.requiresReferenceTranscript(languageCode)
        val cleanedTranscript = transcript?.trim()?.takeIf(String::isNotEmpty)
        if (requiresTranscript) {
            require(cleanedTranscript != null) {
                "${LanguageRouting.engineLabel(route)} requires the exact non-empty transcript of the reference audio."
            }
        }
        val decoded = decoder.decode(uri)
        // Preserve the existing PocketTTS import rule (3–30 s; clips over
        // 10 s are flagged and blocked at inference). DhVaani is stricter:
        // exactly 3–10 s of clean single-speaker reference audio.
        val maxReferenceMs = if (route.engine == TtsEngineType.DHVAANI) MAX_REFERENCE_MS else POCKET_IMPORT_MAX_REFERENCE_MS
        require(decoded.durationMs in MIN_REFERENCE_MS..maxReferenceMs) {
            "${LanguageRouting.engineLabel(route)} accepts reference audio between 3 and ${maxReferenceMs / 1000} seconds; " +
                "this clip is ${"%.1f".format(java.util.Locale.US, decoded.durationMs / 1000.0)} seconds."
        }
        val peak = decoded.monoSamples.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
        require(peak >= 0.01f) { "The reference sample appears to be silent. Use a clean single-speaker recording." }
        val id = UUID.randomUUID().toString()
        val root = File(context.filesDir, "voice_samples/$id").apply { mkdirs() }
        try {
            // Existing samples live in unique UUID directories and are never overwritten.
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
                transcript = cleanedTranscript,
                languageCode = route.code,
                consentConfirmed = true,
                createdAtEpochMs = System.currentTimeMillis(),
                ttsEngine = engine,
                modelVersion = modelVersion,
                validationState = VoiceProfile.VALIDATION_VALIDATED,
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

    companion object {
        const val TARGET_SAMPLE_RATE = 24_000
        const val MIN_REFERENCE_MS = 3_000L
        const val MAX_REFERENCE_MS = 10_000L
        const val POCKET_IMPORT_MAX_REFERENCE_MS = 30_000L
    }
}
