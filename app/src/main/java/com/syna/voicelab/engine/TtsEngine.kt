package com.syna.voicelab.engine

import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File

/**
 * Common abstraction implemented by every offline TTS backend. Native handles
 * stay private to the engine implementation; callers only see immutable Kotlin
 * data and floats.
 */
interface TtsEngine {
    /** Load any runtime libraries / global resources needed by this backend. */
    suspend fun initialize()

    /** Load one model. Must release any previously loaded native model first. */
    suspend fun loadModel(request: TtsModelLoadRequest)

    /** Synthesize one bounded text chunk with the loaded model. */
    suspend fun generate(
        request: TtsEngineRequest,
        onProgress: (TtsProgress) -> Unit = {},
    ): TtsEngineAudio

    /** Release the loaded model, keeping the engine object reusable. */
    suspend fun unloadModel()

    /** Release all resources held by this engine. */
    suspend fun release() {
        unloadModel()
    }

    fun isReady(): Boolean

    fun getCapabilities(): TtsEngineCapabilities
}

data class TtsEngineCapabilities(
    val engineTypes: Set<TtsEngineType>,
    val transcriptRequiredFor: Set<TtsEngineType>,
    val minReferenceSeconds: Int,
    val maxReferenceSeconds: Int,
    val sampleRateHz: Int,
    val supportsLowMemoryMode: Boolean,
)

data class TtsModelLoadRequest(
    val manifest: ModelManifest,
    val root: File,
    val threadCount: Int,
    val lowMemory: Boolean,
)

data class TtsEngineRequest(
    val text: String,
    val languageCode: String,
    val referenceSamples: FloatArray,
    val referenceSampleRate: Int,
    val referenceTranscript: String?,
    val speed: Float,
    val numSteps: Int?,
    val lowMemoryMode: Boolean,
    val isCancelled: () -> Boolean = { false },
)

data class TtsEngineAudio(
    val samples: FloatArray,
    val sampleRateHz: Int,
)

data class TtsProgress(
    val stage: String,
    val current: Int,
    val total: Int,
    val message: String,
)
