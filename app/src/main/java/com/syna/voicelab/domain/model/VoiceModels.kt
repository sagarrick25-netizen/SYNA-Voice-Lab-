package com.syna.voicelab.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TtsEngineType {
    @SerialName("pocket") POCKET,
    @SerialName("zipvoice") ZIPVOICE,
    @SerialName("dhvaani") DHVAANI,
}

@Serializable
data class ModelManifest(
    val schemaVersion: Int = 1,
    val id: String,
    val displayName: String,
    val engine: TtsEngineType,
    val modelVersion: String,
    val license: String,
    val attribution: String? = null,
    val sourceUrl: String? = null,
    val sourceArchiveSha256: String? = null,
    val checksums: Map<String, String> = emptyMap(),
    val supportedLanguages: List<String>,
    val requiresReferenceTranscript: Boolean,
    val sampleRateHz: Int = 24_000,
    val numSteps: Int = 2,
    val files: ModelFiles,
    val minimumRamMb: Int? = null,
    val notes: String? = null,
)

@Serializable
data class ModelFiles(
    val pocketLmFlow: String? = null,
    val pocketLmMain: String? = null,
    val pocketEncoder: String? = null,
    val pocketDecoder: String? = null,
    val pocketTextConditioner: String? = null,
    val pocketVocabJson: String? = null,
    val pocketTokenScoresJson: String? = null,
    val zipvoiceTokens: String? = null,
    val zipvoiceEncoder: String? = null,
    val zipvoiceDecoder: String? = null,
    val zipvoiceVocoder: String? = null,
    val zipvoiceLexicon: String? = null,
    val dhvaaniTextEncoder: String? = null,
    val dhvaaniFmDecoder: String? = null,
    val dhvaaniVocoderBackbone: String? = null,
    val dhvaaniMelFb: String? = null,
    val dhvaaniVocosHead: String? = null,
    val dhvaaniTokens: String? = null,
)

data class InstalledModel(
    val manifest: ModelManifest,
    val directoryPath: String,
    val installedAtEpochMs: Long,
    val isActive: Boolean,
)

data class VoiceProfile(
    val id: String,
    val displayName: String,
    val samplePath: String,
    val originalSamplePath: String?,
    val sampleRateHz: Int,
    val durationMs: Long,
    val transcript: String?,
    val languageCode: String,
    val consentConfirmed: Boolean,
    val createdAtEpochMs: Long,
    /** Engine this language-specific profile was validated for. */
    val ttsEngine: TtsEngineType? = null,
    /** Model revision active when the profile was created, when available. */
    val modelVersion: String? = null,
    /** Local validation state recorded when the profile was saved. */
    val validationState: String = VALIDATION_VALIDATED,
) {
    companion object {
        const val VALIDATION_VALIDATED = "validated"
        const val VALIDATION_NEEDS_TRANSCRIPT = "needs_transcript"
        const val VALIDATION_UNVALIDATED = "unvalidated"
    }
}

data class GenerationRequest(
    val text: String,
    val languageCode: String,
    val model: InstalledModel,
    val voice: VoiceProfile,
    val referenceTranscript: String? = null,
    val speed: Float = 1.0f,
    val threadCount: Int = 2,
    /** Explicit opt-in for the experimental Hinglish mode. Never set automatically. */
    val experimentalHinglish: Boolean = false,
    /** Optional per-request denoising step override (DhVaani default is 8). */
    val numSteps: Int? = null,
    /** Low-memory native execution (default true for the 4 GB target device). */
    val lowMemoryMode: Boolean = true,
)

data class GeneratedSpeech(
    val samples: FloatArray,
    val sampleRateHz: Int,
    val durationMs: Long,
) {
    override fun equals(other: Any?): Boolean = other is GeneratedSpeech &&
        sampleRateHz == other.sampleRateHz && samples.contentEquals(other.samples)
    override fun hashCode(): Int = 31 * sampleRateHz + samples.contentHashCode()
}

sealed interface GenerationResult {
    data class Success(val speech: GeneratedSpeech) : GenerationResult
    data class Failure(val reason: String, val cause: Throwable? = null) : GenerationResult
}
