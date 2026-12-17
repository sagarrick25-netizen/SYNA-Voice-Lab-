package com.syna.voicelab.engine

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsZipVoiceModelConfig
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Test seam around the native sherpa-onnx OfflineTts instance. */
internal interface TtsSession {
    fun generate(text: String, config: GenerationConfig, callback: (FloatArray) -> Int): GeneratedAudio
    fun release()
}

internal fun interface TtsSessionFactory {
    fun create(config: OfflineTtsConfig): TtsSession
}

internal fun defaultTtsSessionFactory(): TtsSessionFactory = TtsSessionFactory { config ->
    object : TtsSession {
        private val tts = OfflineTts(config = config)
        override fun generate(text: String, config: GenerationConfig, callback: (FloatArray) -> Int): GeneratedAudio =
            tts.generateWithConfigAndCallback(text, config, callback)
        override fun release() = tts.release()
    }
}

/**
 * sherpa-onnx adapter for the existing PocketTTS and ZipVoice model contracts.
 * The native session is not thread-safe, so all access is serialized with a
 * Kotlin [Mutex]; the native handle never escapes this class.
 */
internal class PocketTtsEngine(
    private val sessionFactory: TtsSessionFactory = defaultTtsSessionFactory(),
) : TtsEngine {
    private val mutex = Mutex()
    @Volatile private var session: TtsSession? = null
    @Volatile private var loadedManifest: ModelManifest? = null
    @Volatile private var initialized = false

    override suspend fun initialize() {
        initialized = true
    }

    override suspend fun loadModel(request: TtsModelLoadRequest) {
        val manifest = request.manifest
        require(manifest.engine == TtsEngineType.POCKET || manifest.engine == TtsEngineType.ZIPVOICE) {
            "PocketTtsEngine cannot load ${manifest.engine} models."
        }
        if (!initialized) initialize()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                unloadLocked()
                val modelConfig = when (manifest.engine) {
                    TtsEngineType.POCKET -> OfflineTtsModelConfig(
                        pocket = OfflineTtsPocketModelConfig(
                            lmFlow = path(request.root, manifest.files.pocketLmFlow),
                            lmMain = path(request.root, manifest.files.pocketLmMain),
                            encoder = path(request.root, manifest.files.pocketEncoder),
                            decoder = path(request.root, manifest.files.pocketDecoder),
                            textConditioner = path(request.root, manifest.files.pocketTextConditioner),
                            vocabJson = path(request.root, manifest.files.pocketVocabJson),
                            tokenScoresJson = path(request.root, manifest.files.pocketTokenScoresJson),
                        ),
                        numThreads = request.threadCount.coerceIn(1, 4),
                        provider = "cpu",
                    )
                    TtsEngineType.ZIPVOICE -> OfflineTtsModelConfig(
                        zipvoice = OfflineTtsZipVoiceModelConfig(
                            tokens = path(request.root, manifest.files.zipvoiceTokens),
                            encoder = path(request.root, manifest.files.zipvoiceEncoder),
                            decoder = path(request.root, manifest.files.zipvoiceDecoder),
                            vocoder = path(request.root, manifest.files.zipvoiceVocoder),
                            lexicon = path(request.root, manifest.files.zipvoiceLexicon),
                        ),
                        numThreads = request.threadCount.coerceIn(1, 4),
                        provider = "cpu",
                    )
                    TtsEngineType.DHVAANI -> error("PocketTtsEngine cannot load DhVaani models.")
                }
                val instance = try {
                    sessionFactory.create(OfflineTtsConfig(model = modelConfig, maxNumSentences = 1))
                } catch (outOfMemory: OutOfMemoryError) {
                    throw IllegalStateException(
                        "Not enough memory to load PocketTTS. Close other apps, lower the CPU thread count, and retry.",
                        outOfMemory,
                    )
                } catch (error: Throwable) {
                    throw IllegalStateException(
                        "PocketTTS could not initialize. Verify the imported model files and available memory" +
                            (error.message?.let { ": $it" } ?: "."),
                        error,
                    )
                }
                session = instance
                loadedManifest = manifest
            }
        }
    }

    override suspend fun generate(
        request: TtsEngineRequest,
        onProgress: (TtsProgress) -> Unit,
    ): TtsEngineAudio = withContext(Dispatchers.Default) {
        mutex.withLock {
            val current = session ?: error("PocketTTS is not loaded.")
            val manifest = loadedManifest ?: error("PocketTTS model metadata is unavailable.")
            val config = GenerationConfig(
                silenceScale = 0.2f,
                speed = request.speed.coerceIn(0.7f, 1.4f),
                referenceAudio = request.referenceSamples,
                referenceSampleRate = request.referenceSampleRate,
                referenceText = request.referenceTranscript?.takeIf { manifest.requiresReferenceTranscript },
                numSteps = request.numSteps ?: manifest.numSteps,
                extra = if (manifest.engine == TtsEngineType.POCKET) {
                    mapOf(
                        "temperature" to "0.7",
                        "chunk_size" to "15",
                        // Pin the runtime limit to the value the app validates.
                        "max_reference_audio_len" to MAX_REFERENCE_SECONDS.toString(),
                    )
                } else {
                    emptyMap()
                },
            )
            try {
                val result: GeneratedAudio = current.generate(request.text, config) { _ ->
                    if (request.isCancelled()) 0 else 1
                }
                if (request.isCancelled()) throw CancellationException("Speech generation was cancelled.")
                onProgress(TtsProgress("sherpa", 1, 1, "Generated chunk"))
                TtsEngineAudio(result.samples, result.sampleRate)
            } catch (cancelled: CancellationException) {
                // Cancellation leaves the session reusable; generation can retry.
                throw cancelled
            } catch (outOfMemory: OutOfMemoryError) {
                unloadLocked()
                throw IllegalStateException(
                    "PocketTTS ran out of memory. The engine was unloaded; close other apps and retry with a short sentence.",
                    outOfMemory,
                )
            } catch (error: Throwable) {
                // Native sherpa-onnx sessions can become unhealthy after failure.
                unloadLocked()
                throw IllegalStateException(
                    "PocketTTS generation failed: ${error.message ?: "native error"}. " +
                        "The engine was unloaded and will reload on the next attempt.",
                    error,
                )
            }
        }
    }

    override suspend fun unloadModel() {
        mutex.withLock {
            withContext(Dispatchers.IO) { unloadLocked() }
        }
    }

    override suspend fun release() {
        unloadModel()
    }

    override fun isReady(): Boolean = session != null

    override fun getCapabilities(): TtsEngineCapabilities = TtsEngineCapabilities(
        engineTypes = setOf(TtsEngineType.POCKET, TtsEngineType.ZIPVOICE),
        transcriptRequiredFor = setOf(TtsEngineType.ZIPVOICE),
        minReferenceSeconds = 3,
        maxReferenceSeconds = 10,
        sampleRateHz = 24_000,
        supportsLowMemoryMode = false,
    )

    private fun unloadLocked() {
        val old = session
        session = null
        loadedManifest = null
        if (old != null) runCatching { old.release() }
    }

    private fun path(root: File, value: String?): String =
        value?.let { File(root, it).absolutePath } ?: ""

    companion object {
        private const val MAX_REFERENCE_SECONDS = 10
    }
}
