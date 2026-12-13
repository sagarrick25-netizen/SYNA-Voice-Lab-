package com.syna.voicelab.engine

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsZipVoiceModelConfig
import com.syna.voicelab.core.audio.ReferenceAudioLoader
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.GenerationRequest
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.LanguageSupport
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.usecase.TextProcessing
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.coroutineContext

/** Test seam around the native OfflineTts instance. */
internal interface TtsSession {
    fun generate(text: String, config: GenerationConfig, callback: (FloatArray) -> Int): GeneratedAudio
    fun release()
}

internal fun interface TtsSessionFactory {
    fun create(config: OfflineTtsConfig): TtsSession
}

private fun defaultTtsSessionFactory(): TtsSessionFactory = TtsSessionFactory { config ->
    object : TtsSession {
        private val tts = OfflineTts(config = config)
        override fun generate(text: String, config: GenerationConfig, callback: (FloatArray) -> Int): GeneratedAudio =
            tts.generateWithConfigAndCallback(text, config, callback)
        override fun release() = tts.release()
    }
}

class VoiceCloningEngine internal constructor(
    private val memoryGuard: DeviceMemoryGuard? = null,
    private val sessionFactory: TtsSessionFactory = defaultTtsSessionFactory(),
) {
    private val engineMutex = Mutex()
    private var activeEngine: TtsSession? = null
    private var activeModelId: String? = null
    private var activeThreadCount = 0

    suspend fun generate(request: GenerationRequest): GeneratedSpeech = withContext(Dispatchers.Default) {
        val manifest = request.model.manifest
        val validation = LanguageSupport.validateRequest(manifest, request.languageCode, request.referenceTranscript)
        require(validation == null) { validation ?: "Invalid generation request." }
        require(request.voice.consentConfirmed) { "This voice profile has no recorded consent confirmation." }
        require(request.text.isNotBlank()) { "Enter text before generating speech." }
        require(request.text.length <= MAX_TEXT_CHARS) { "Limit each generation to $MAX_TEXT_CHARS characters." }
        require(request.threadCount in 1..4) { "CPU thread count must be between 1 and 4." }
        val root = File(request.model.directoryPath)
        require(root.isDirectory) { "The selected model directory is missing." }
        val reference = ReferenceAudioLoader.load(File(request.voice.samplePath))
        if (manifest.engine == TtsEngineType.POCKET) {
            // sherpa-onnx silently keeps only the first 10 seconds of reference
            // audio for PocketTTS. Reject longer clips here so the app never
            // discards part of the user's reference sample without telling them.
            require(reference.samples.size <= reference.sampleRateHz * POCKET_MAX_REFERENCE_SECONDS) {
                val seconds = "%.1f".format(
                    java.util.Locale.US,
                    reference.samples.size.toDouble() / reference.sampleRateHz,
                )
                "PocketTTS accepts at most $POCKET_MAX_REFERENCE_SECONDS seconds of reference audio; " +
                    "this clip is $seconds seconds. Import a shorter English reference sample."
            }
        }
        val config = GenerationConfig(
            silenceScale = 0.2f,
            speed = request.speed.coerceIn(0.7f, 1.4f),
            referenceAudio = reference.samples,
            referenceSampleRate = reference.sampleRateHz,
            referenceText = request.referenceTranscript?.takeIf { manifest.requiresReferenceTranscript },
            numSteps = manifest.numSteps,
            extra = if (manifest.engine == TtsEngineType.POCKET) {
                mapOf(
                    "temperature" to "0.7",
                    "chunk_size" to "15",
                    // Pin the runtime limit to the value the app validates above.
                    "max_reference_audio_len" to POCKET_MAX_REFERENCE_SECONDS.toString(),
                )
            } else {
                emptyMap()
            },
        )
        val sentences = TextProcessing.splitSentences(request.text)
        require(sentences.isNotEmpty()) { "Enter text before generating speech." }
        val chunks = sentences.chunked(MAX_SENTENCES_PER_CHUNK).map { it.joinToString(" ") }

        // The native engine is not thread-safe. Serialize load, generation and
        // release so a second request can never overlap the active session.
        engineMutex.withLock {
            coroutineContext.ensureActive()
            val engine = getOrLoadLocked(request.model, request.threadCount, root)
            val job = coroutineContext[Job]
            val combined = FloatAccumulator()
            var outputRate = 0
            chunks.forEachIndexed { index, chunk ->
                var cancelled = false
                val result = try {
                    engine.generate(chunk, config) { _ ->
                        if (job?.isActive == false) {
                            cancelled = true
                            0
                        } else {
                            1
                        }
                    }
                } catch (outOfMemory: OutOfMemoryError) {
                    releaseLocked()
                    throw IllegalStateException(
                        "PocketTTS ran out of memory. Use fewer CPU threads, close other apps, and retry with a short sentence.",
                        outOfMemory,
                    )
                }
                coroutineContext.ensureActive()
                if (cancelled) throw CancellationException("Speech generation was cancelled.")
                check(result.samples.isNotEmpty() && result.sampleRate > 0) {
                    "The inference engine returned empty audio. Check the model files and try a shorter script."
                }
                if (outputRate == 0) outputRate = result.sampleRate
                require(outputRate == result.sampleRate) {
                    "The model changed its output sample rate during generation."
                }
                combined.addAll(result.samples)
                if (index < chunks.lastIndex) combined.addSilence(outputRate / INTER_CHUNK_SILENCE_DIVISOR)
            }
            val samples = combined.toArray()
            check(samples.isNotEmpty()) { "The inference engine returned empty audio." }
            GeneratedSpeech(
                samples = samples,
                sampleRateHz = outputRate,
                durationMs = samples.size * 1_000L / outputRate,
            )
        }
    }

    suspend fun unload() = withContext(Dispatchers.IO) {
        engineMutex.withLock { releaseLocked() }
    }

    /** Used only when the owning ViewModel is cleared. */
    fun releaseNow() {
        runBlocking(Dispatchers.IO) { unload() }
    }

    fun memorySnapshot(): DeviceMemorySnapshot? = memoryGuard?.snapshot()

    fun memoryWarning(manifest: com.syna.voicelab.domain.model.ModelManifest? = null): String? =
        memoryGuard?.warningFor(memoryGuard.snapshot(), manifest)

    private fun getOrLoadLocked(model: InstalledModel, threads: Int, root: File): TtsSession {
        if (activeModelId == model.manifest.id && activeThreadCount == threads && activeEngine != null) {
            return activeEngine!!
        }
        releaseLocked()
        val manifest = model.manifest
        ModelPackageContract.validateFileSet(manifest, root)
        memoryGuard?.requireHeadroom(ModelPackageContract.totalBytes(manifest, root))
        fun path(value: String?) = value?.let { File(root, it).absolutePath } ?: ""
        val modelConfig = when (manifest.engine) {
            TtsEngineType.POCKET -> OfflineTtsModelConfig(
                pocket = OfflineTtsPocketModelConfig(
                    lmFlow = path(manifest.files.pocketLmFlow),
                    lmMain = path(manifest.files.pocketLmMain),
                    encoder = path(manifest.files.pocketEncoder),
                    decoder = path(manifest.files.pocketDecoder),
                    textConditioner = path(manifest.files.pocketTextConditioner),
                    vocabJson = path(manifest.files.pocketVocabJson),
                    tokenScoresJson = path(manifest.files.pocketTokenScoresJson),
                ),
                numThreads = threads.coerceIn(1, 4),
                provider = "cpu",
            )
            TtsEngineType.ZIPVOICE -> OfflineTtsModelConfig(
                zipvoice = OfflineTtsZipVoiceModelConfig(
                    tokens = path(manifest.files.zipvoiceTokens),
                    encoder = path(manifest.files.zipvoiceEncoder),
                    decoder = path(manifest.files.zipvoiceDecoder),
                    vocoder = path(manifest.files.zipvoiceVocoder),
                    lexicon = path(manifest.files.zipvoiceLexicon),
                ),
                numThreads = threads.coerceIn(1, 4),
                provider = "cpu",
            )
        }
        val instance = try {
            sessionFactory.create(OfflineTtsConfig(model = modelConfig, maxNumSentences = 1))
        } catch (outOfMemory: OutOfMemoryError) {
            releaseLocked()
            throw IllegalStateException(
                "Not enough memory to load PocketTTS. Close other apps, lower the CPU thread count, and retry.",
                outOfMemory,
            )
        } catch (error: Throwable) {
            releaseLocked()
            throw IllegalStateException(
                "PocketTTS could not initialize. Verify the imported model files and available memory" +
                    (error.message?.let { ": $it" } ?: "."),
                error,
            )
        }
        activeEngine = instance
        activeModelId = manifest.id
        activeThreadCount = threads
        return instance
    }

    private fun releaseLocked() {
        val engine = activeEngine
        activeEngine = null
        activeModelId = null
        activeThreadCount = 0
        if (engine != null) runCatching { engine.release() }
    }

    private class FloatAccumulator {
        private var values = FloatArray(16_384)
        private var size = 0
        fun addAll(input: FloatArray) {
            ensureCapacity(size + input.size)
            input.copyInto(values, size)
            size += input.size
        }
        fun addSilence(count: Int) {
            ensureCapacity(size + count)
            values.fill(0f, size, size + count)
            size += count
        }
        fun toArray() = values.copyOf(size)
        private fun ensureCapacity(required: Int) {
            if (required > values.size) values = values.copyOf(maxOf(required, values.size * 2))
        }
    }

    companion object {
        private const val MAX_TEXT_CHARS = 5_000
        private const val MAX_SENTENCES_PER_CHUNK = 1
        private const val INTER_CHUNK_SILENCE_DIVISOR = 5 // 200 ms at the output sample rate
        private const val POCKET_MAX_REFERENCE_SECONDS = 10
    }
}
