package com.syna.voicelab.engine

import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * DhVaani-0.5 MNN backend. The JNI library is not thread-safe; a Kotlin
 * [Mutex] serializes initialize, load, prompt conditioning, synthesis and
 * unload. Low-memory mode is enabled explicitly by the orchestrator and lets
 * the native engine load/free the 119 MB fm_decoder per synthesis call.
 */
internal class DhVaaniMnnEngine(
    private val nativeFactory: DhVaaniNativeFactory = defaultDhvaaniNativeFactory(),
) : TtsEngine {
    private val mutex = Mutex()
    @Volatile private var native: DhVaaniNativeApi? = null
    @Volatile private var initialized = false
    @Volatile private var loadedManifest: ModelManifest? = null
    @Volatile private var loadedLowMemory = true
    private var cachedPromptSamples: FloatArray? = null
    private var cachedPromptRate = 0
    private var cachedPromptText: String? = null

    override suspend fun initialize() {
        if (initialized) return
        mutex.withLock {
            if (initialized) return
            try {
                nativeFactory.initialize()
                initialized = true
            } catch (outOfMemory: OutOfMemoryError) {
                throw IllegalStateException(
                    "Not enough memory to initialize the DhVaani native runtime. Close other apps and retry.",
                    outOfMemory,
                )
            } catch (error: Throwable) {
                throw IllegalStateException(
                    "DhVaani native runtime could not be loaded: ${error.message ?: "unknown native loader error"}",
                    error,
                )
            }
        }
    }

    override suspend fun loadModel(request: TtsModelLoadRequest) {
        val manifest = request.manifest
        require(manifest.engine == TtsEngineType.DHVAANI) {
            "DhVaaniMnnEngine cannot load ${manifest.engine} models."
        }
        requireValidPinnedFiles(request.root)
        initialize()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                closeNativeLocked()
                val api = try {
                    nativeFactory.create()
                } catch (outOfMemory: OutOfMemoryError) {
                    throw IllegalStateException(
                        "Not enough memory to allocate the DhVaani native engine. Close other apps, keep low-memory mode on, and retry.",
                        outOfMemory,
                    )
                } catch (error: Throwable) {
                    throw IllegalStateException(
                        "DhVaani could not create the native engine: ${error.message ?: "initialization failed"}",
                        error,
                    )
                }
                try {
                    api.open(
                        modelDir = request.root.absolutePath,
                        threads = request.threadCount.coerceIn(1, 4),
                        precision = DhvaaniPrecision.LOW,
                        useGpu = false,
                        lowMemory = request.lowMemory,
                    )
                } catch (outOfMemory: OutOfMemoryError) {
                    runCatching { api.close() }
                    throw IllegalStateException(
                        "Not enough memory to load DhVaani. Close other apps, keep low-memory mode enabled, use two CPU threads, and retry.",
                        outOfMemory,
                    )
                } catch (error: Throwable) {
                    runCatching { api.close() }
                    throw IllegalStateException(
                        "DhVaani could not initialize: ${error.message ?: "native model load failed"}",
                        error,
                    )
                }
                native = api
                loadedManifest = manifest
                loadedLowMemory = request.lowMemory
            }
        }
    }

    override suspend fun generate(
        request: TtsEngineRequest,
        onProgress: (TtsProgress) -> Unit,
    ): TtsEngineAudio = withContext(Dispatchers.Default) {
        mutex.withLock {
            val api = native ?: throw IllegalStateException("DhVaani is not loaded.")
            val manifest = loadedManifest ?: throw IllegalStateException("DhVaani model metadata is unavailable.")
            val transcript = request.referenceTranscript
            require(!transcript.isNullOrBlank()) {
                "DhVaani requires the exact non-empty transcript of the reference audio."
            }
            val steps = (request.numSteps ?: manifest.numSteps).coerceIn(1, 50)
            try {
                api.configure(
                    numStep = steps,
                    guidance = 1.0f,
                    speed = request.speed.coerceIn(0.7f, 1.4f),
                    seed = 666,
                )
                val promptText = transcript.trim()
                val promptUnchanged = cachedPromptText == promptText &&
                    cachedPromptRate == request.referenceSampleRate &&
                    cachedPromptSamples?.contentEquals(request.referenceSamples) == true
                if (!promptUnchanged) {
                    if (!api.setPrompt(request.referenceSamples, request.referenceSampleRate, promptText)) {
                        throw IllegalStateException(
                            "DhVaani rejected the reference prompt: ${api.lastError().ifBlank { "unknown error" }}",
                        )
                    }
                    cachedPromptSamples = request.referenceSamples.copyOf()
                    cachedPromptRate = request.referenceSampleRate
                    cachedPromptText = promptText
                }
                val listener = DhvaaniProgressListener { stage, current, total ->
                    onProgress(
                        TtsProgress(
                            stage = stage,
                            current = current,
                            total = total,
                            message = progressMessage(stage, current, total),
                        ),
                    )
                    !request.isCancelled()
                }
                val samples = api.synthesize(request.text, listener)
                if (request.isCancelled()) throw CancellationException("Speech generation was cancelled.")
                if (samples == null) {
                    val message = api.lastError().ifBlank { "native synthesis failed" }
                    val allocationFailure = message.contains("memory", ignoreCase = true) ||
                        message.contains("bad_alloc", ignoreCase = true) ||
                        message.contains("allocation", ignoreCase = true)
                    closeNativeLocked()
                    throw IllegalStateException(
                        if (allocationFailure) {
                            "DhVaani ran out of memory. Close other apps, keep low-memory mode enabled, and retry with a short sentence. ($message)"
                        } else {
                            "DhVaani synthesis failed: $message"
                        },
                    )
                }
                check(samples.isNotEmpty()) {
                    "The inference engine returned empty audio. Check the model files and try a shorter script."
                }
                TtsEngineAudio(samples = samples, sampleRateHz = SAMPLE_RATE_HZ)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (outOfMemory: OutOfMemoryError) {
                closeNativeLocked()
                throw IllegalStateException(
                    "DhVaani ran out of memory. Close other apps, keep low-memory mode enabled, and retry with a short sentence.",
                    outOfMemory,
                )
            } catch (error: Throwable) {
                // A failed native call is treated as an unhealthy instance. The
                // orchestrator notices isReady()==false and reloads cleanly on
                // the next request.
                closeNativeLocked()
                throw error
            }
        }
    }

    override suspend fun unloadModel() {
        mutex.withLock {
            withContext(Dispatchers.IO) { closeNativeLocked() }
        }
    }

    override suspend fun release() {
        unloadModel()
    }

    override fun isReady(): Boolean = native?.isReady() == true

    override fun getCapabilities(): TtsEngineCapabilities = TtsEngineCapabilities(
        engineTypes = setOf(TtsEngineType.DHVAANI),
        transcriptRequiredFor = setOf(TtsEngineType.DHVAANI),
        minReferenceSeconds = 3,
        maxReferenceSeconds = 10,
        sampleRateHz = SAMPLE_RATE_HZ,
        supportsLowMemoryMode = true,
    )

    private fun closeNativeLocked() {
        val old = native
        native = null
        loadedManifest = null
        cachedPromptSamples = null
        cachedPromptRate = 0
        cachedPromptText = null
        if (old != null) runCatching { old.close() }
    }

    private fun requireValidPinnedFiles(root: File) {
        require(root.isDirectory) { "The selected DhVaani model directory is missing." }
        DhvaaniModelSpec.PINNED_CHECKSUMS.keys.forEach { name ->
            val file = File(root, name)
            require(ModelPackageContract.safeRelativePath(name) && file.isFile && file.length() > 0) {
                "DhVaani model file is missing or empty: $name"
            }
        }
    }

    private fun progressMessage(stage: String, current: Int, total: Int): String = when (stage) {
        "text_encoder" -> "DhVaani: encoding text…"
        "fm_decoder" -> "DhVaani: synthesizing step ${current + 1}/$total…"
        "vocoder" -> "DhVaani: rendering waveform…"
        else -> "DhVaani: $stage"
    }

    companion object {
        const val SAMPLE_RATE_HZ = 24_000
        const val LOW_MEMORY_DEFAULT = true
    }
}
