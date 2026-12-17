package com.syna.voicelab.engine

import com.syna.voicelab.core.audio.ReferenceAudioLoader
import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.GenerationRequest
import com.syna.voicelab.domain.model.LanguageSupport
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.usecase.TextProcessing
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EngineStatus(
    val loaded: Boolean = false,
    val engine: TtsEngineType? = null,
    val modelId: String? = null,
    val lowMemory: Boolean = false,
    val description: String = "Engine unloaded",
)

/**
 * Hybrid orchestrator for the offline TTS engines.
 *
 * Routes by the manifest's explicit engine type: PocketTTS/ZipVoice through
 * sherpa-onnx, DhVaani through the MNN JNI backend. Only one engine/model is
 * ever loaded at a time and the non-thread-safe native backends are serialized
 * by a Kotlin Mutex. Unsupported combinations are rejected by the domain
 * language router instead of silently switching engines.
 */
class VoiceCloningEngine internal constructor(
    private val memoryGuard: DeviceMemoryGuard? = null,
    private val sessionFactory: TtsSessionFactory = defaultTtsSessionFactory(),
    private val dhvaaniNativeFactory: DhVaaniNativeFactory = defaultDhvaaniNativeFactory(),
    private val fileValidator: (ModelManifest, File) -> Unit = { manifest, root ->
        ModelPackageContract.validateFileSet(manifest, root)
    },
) {
    private val engineMutex = Mutex()
    private val pocketEngine = PocketTtsEngine(sessionFactory)
    private val dhvaaniEngine = DhVaaniMnnEngine(dhvaaniNativeFactory)
    private var activeModelId: String? = null
    private var activeModelDisplayName: String? = null
    private var activeEngineType: TtsEngineType? = null
    private var activeThreadCount = 0
    private var activeLowMemory = true
    private var activeAdapter: TtsEngine? = null

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    suspend fun generate(
        request: GenerationRequest,
        onProgress: (String) -> Unit = {},
    ): GeneratedSpeech = withContext(Dispatchers.Default) {
        val manifest = request.model.manifest
        val validation = LanguageSupport.validateRequest(
            manifest = manifest,
            languageCode = request.languageCode,
            transcript = request.referenceTranscript,
            experimentalHinglish = request.experimentalHinglish,
        )
        require(validation == null) { validation ?: "Invalid generation request." }
        require(request.voice.consentConfirmed) { "This voice profile has no recorded consent confirmation." }
        require(request.text.isNotBlank()) { "Enter text before generating speech." }
        require(request.text.length <= MAX_TEXT_CHARS) { "Limit each generation to $MAX_TEXT_CHARS characters." }
        require(request.threadCount in 1..4) { "CPU thread count must be between 1 and 4." }
        require(request.numSteps == null || request.numSteps in 1..50) { "Inference step count must be between 1 and 50." }
        val root = File(request.model.directoryPath)
        require(root.isDirectory) { "The selected model directory is missing." }
        val reference = ReferenceAudioLoader.load(File(request.voice.samplePath))
        validateReferenceForEngine(manifest, reference)
        if (manifest.engine == TtsEngineType.DHVAANI) {
            require(reference.sampleRateHz == DhVaaniMnnEngine.SAMPLE_RATE_HZ) {
                "DhVaani reference audio must be normalized mono PCM16 at 24 kHz."
            }
            require(!request.referenceTranscript.isNullOrBlank()) {
                "DhVaani requires the exact non-empty transcript of the reference audio."
            }
        }
        val chunks = TextProcessing.splitForInference(request.text)
        require(chunks.isNotEmpty()) { "Enter text before generating speech." }

        // The native engines are not thread-safe. Serialize load, generation and
        // release so a second request can never overlap the active session.
        engineMutex.withLock {
            coroutineContext.ensureActive()
            if (memoryGuard?.snapshot()?.lowMemory == true) {
                // Drop native weights immediately when Android signals pressure.
                releaseLocked()
                throw IllegalStateException(
                    "Android reports memory pressure. The engine was unloaded; close other apps before generating again.",
                )
            }
            onProgress("Preparing offline speech generation…")
            val engine = getOrLoadLocked(request, root)
            val job = coroutineContext[Job]
            val combined = FloatAccumulator()
            var outputRate = 0
            chunks.forEachIndexed { index, chunk ->
                coroutineContext.ensureActive()
                onProgress("Generating sentence ${index + 1}/${chunks.size}…")
                val audio = try {
                    engine.generate(
                        TtsEngineRequest(
                            text = chunk,
                            languageCode = request.languageCode,
                            referenceSamples = reference.samples,
                            referenceSampleRate = reference.sampleRateHz,
                            referenceTranscript = request.referenceTranscript?.takeIf { manifest.requiresReferenceTranscript },
                            speed = request.speed,
                            numSteps = request.numSteps,
                            lowMemoryMode = request.lowMemoryMode,
                            isCancelled = { job?.isActive == false },
                        ),
                        onProgress = { progress -> onProgress(progress.message) },
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (outOfMemory: OutOfMemoryError) {
                    releaseLocked()
                    throw IllegalStateException(
                        "${engineDisplayName(manifest)} ran out of memory. Use fewer CPU threads, close other apps, and retry with a short sentence.",
                        outOfMemory,
                    )
                } catch (error: Throwable) {
                    if (!engine.isReady()) {
                        // The adapter released an unhealthy native handle so the
                        // next request performs a clean reload.
                        releaseLocked()
                    }
                    throw error
                }
                coroutineContext.ensureActive()
                if (audio.samples.isEmpty() || audio.sampleRateHz <= 0) {
                    throw IllegalStateException(
                        "The inference engine returned empty audio. Check the model files and try a shorter script.",
                    )
                }
                if (outputRate == 0) outputRate = audio.sampleRateHz
                require(outputRate == audio.sampleRateHz) {
                    "The model changed its output sample rate during generation."
                }
                combined.addAll(audio.samples)
                if (index < chunks.lastIndex) combined.addSilence(outputRate / INTER_CHUNK_SILENCE_DIVISOR)
            }
            val samples = combined.toArray()
            check(samples.isNotEmpty()) { "The inference engine returned empty audio." }
            onProgress("Finalizing local audio…")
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

    /** Used only when the owning ViewModel is cleared or memory pressure hits. */
    fun releaseNow() {
        runBlocking(Dispatchers.IO) { unload() }
    }

    fun memorySnapshot(): DeviceMemorySnapshot? = memoryGuard?.snapshot()

    fun memoryWarning(
        manifest: ModelManifest? = null,
        lowMemory: Boolean = true,
    ): String? = memoryGuard?.warningFor(memoryGuard.snapshot(), manifest, lowMemory)

    private suspend fun getOrLoadLocked(request: GenerationRequest, root: File): TtsEngine {
        val manifest = request.model.manifest
        val desired = adapterFor(manifest.engine)
        val canReuse = activeAdapter === desired &&
            activeModelId == manifest.id &&
            activeEngineType == manifest.engine &&
            activeThreadCount == request.threadCount &&
            activeLowMemory == request.lowMemoryMode &&
            desired.isReady()
        if (canReuse) return desired

        releaseLocked()
        // Never hold the old engine while checking headroom/loading another.
        fileValidator(manifest, root)
        val modelBytes = ModelPackageContract.totalBytes(manifest, root)
        memoryGuard?.requireHeadroom(manifest, modelBytes, request.lowMemoryMode)
        desired.loadModel(
            TtsModelLoadRequest(
                manifest = manifest,
                root = root,
                threadCount = request.threadCount,
                lowMemory = request.lowMemoryMode,
            ),
        )
        activeAdapter = desired
        activeModelId = manifest.id
        activeModelDisplayName = manifest.displayName
        activeEngineType = manifest.engine
        activeThreadCount = request.threadCount
        activeLowMemory = request.lowMemoryMode
        val mode = if (manifest.engine == TtsEngineType.DHVAANI) {
            if (request.lowMemoryMode) " · low-memory mode" else " · standard memory mode"
        } else {
            ""
        }
        _status.value = EngineStatus(
            loaded = true,
            engine = manifest.engine,
            modelId = manifest.id,
            lowMemory = request.lowMemoryMode,
            description = "${engineDisplayName(manifest)} loaded · ${manifest.displayName}$mode",
        )
        return desired
    }

    private fun adapterFor(engine: TtsEngineType): TtsEngine = when (engine) {
        TtsEngineType.POCKET, TtsEngineType.ZIPVOICE -> pocketEngine
        TtsEngineType.DHVAANI -> dhvaaniEngine
    }

    private suspend fun releaseLocked() {
        activeAdapter = null
        activeModelId = null
        activeModelDisplayName = null
        activeEngineType = null
        activeThreadCount = 0
        try {
            pocketEngine.unloadModel()
        } catch (_: Throwable) {
        }
        try {
            dhvaaniEngine.unloadModel()
        } catch (_: Throwable) {
        }
        publishUnloadedStatus()
    }

    private fun publishUnloadedStatus() {
        _status.value = EngineStatus(description = "Engine unloaded")
    }

    private fun validateReferenceForEngine(
        manifest: ModelManifest,
        reference: ReferenceAudioLoader.ReferenceAudio,
    ) {
        val durationSeconds = reference.samples.size.toDouble() / reference.sampleRateHz
        when (manifest.engine) {
            TtsEngineType.POCKET -> {
                // sherpa-onnx silently keeps only the first 10 seconds of reference
                // audio for PocketTTS. Reject longer clips instead of trimming them.
                require(reference.samples.size <= reference.sampleRateHz * POCKET_MAX_REFERENCE_SECONDS) {
                    val seconds = "%.1f".format(Locale.US, durationSeconds)
                    "PocketTTS accepts at most $POCKET_MAX_REFERENCE_SECONDS seconds of reference audio; " +
                        "this clip is $seconds seconds. Import a shorter English reference sample."
                }
            }
            TtsEngineType.DHVAANI -> {
                val seconds = "%.1f".format(Locale.US, durationSeconds)
                require(
                    reference.samples.size >= reference.sampleRateHz * DHVAANI_MIN_REFERENCE_SECONDS &&
                        reference.samples.size <= reference.sampleRateHz * DHVAANI_MAX_REFERENCE_SECONDS,
                ) {
                    "DhVaani accepts reference audio between $DHVAANI_MIN_REFERENCE_SECONDS and " +
                        "$DHVAANI_MAX_REFERENCE_SECONDS seconds; this clip is $seconds seconds. " +
                        "Import a clean single-speaker sample in that range."
                }
            }
            TtsEngineType.ZIPVOICE -> Unit
        }
    }

    private fun engineDisplayName(manifest: ModelManifest): String = when (manifest.engine) {
        TtsEngineType.POCKET -> "PocketTTS"
        TtsEngineType.ZIPVOICE -> "ZipVoice"
        TtsEngineType.DHVAANI -> "DhVaani"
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
        private const val INTER_CHUNK_SILENCE_DIVISOR = 5 // 200 ms at the output sample rate
        private const val POCKET_MAX_REFERENCE_SECONDS = 10
        private const val DHVAANI_MIN_REFERENCE_SECONDS = 3
        private const val DHVAANI_MAX_REFERENCE_SECONDS = 10
    }
}
