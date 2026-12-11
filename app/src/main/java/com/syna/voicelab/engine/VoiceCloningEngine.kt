package com.syna.voicelab.engine

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsZipVoiceModelConfig
import com.syna.voicelab.domain.model.GenerationRequest
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.usecase.TextProcessing
import com.syna.voicelab.core.audio.AudioResampler
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VoiceCloningEngine {
    private var activeEngine: OfflineTts? = null
    private var activeModelId: String? = null

    suspend fun generate(request: GenerationRequest): GeneratedSpeech = withContext(Dispatchers.Default) {
        val manifest = request.model.manifest
        val validation = com.syna.voicelab.domain.model.LanguageSupport.validateRequest(
            manifest, request.languageCode, request.referenceTranscript
        )
        require(validation == null) { validation ?: "Invalid generation request." }
        require(request.voice.consentConfirmed) { "This voice profile has no recorded consent confirmation." }
        require(request.text.isNotBlank()) { "Enter text before generating speech." }
        val root = File(request.model.directoryPath)
        require(root.isDirectory) { "The selected model directory is missing." }
        val engine = getOrLoad(request.model)
        val reference = readPcm16Wave(File(request.voice.samplePath))
        val modelRateReference = AudioResampler.resample(reference.samples, reference.sampleRateHz, manifest.sampleRateHz)
        val config = GenerationConfig(
            silenceScale = 0.2f,
            speed = request.speed.coerceIn(0.7f, 1.4f),
            referenceAudio = modelRateReference,
            referenceSampleRate = manifest.sampleRateHz,
            referenceText = request.referenceTranscript?.takeIf { manifest.requiresReferenceTranscript },
            numSteps = manifest.numSteps,
        )
        val sentences = TextProcessing.splitSentences(request.text)
        require(sentences.isNotEmpty()) { "Enter text before generating speech." }
        val chunks = sentences.chunked(MAX_SENTENCES_PER_CHUNK).map { it.joinToString(" ") }
        val combined = FloatAccumulator()
        var outputRate = 0
        chunks.forEachIndexed { index, chunk ->
            val result = engine.generateWithConfig(chunk, config)
            require(result.samples.isNotEmpty() && result.sampleRate > 0) { "The inference engine returned empty audio." }
            if (outputRate == 0) outputRate = result.sampleRate
            require(outputRate == result.sampleRate) { "The model changed its output sample rate during generation." }
            combined.addAll(result.samples)
            if (index < chunks.lastIndex) combined.addSilence(outputRate / INTER_CHUNK_SILENCE_DIVISOR)
        }
        val samples = combined.toArray()
        GeneratedSpeech(
            samples = samples,
            sampleRateHz = outputRate,
            durationMs = samples.size * 1_000L / outputRate,
        )
    }

    suspend fun unload() = withContext(Dispatchers.IO) {
        activeEngine?.release()
        activeEngine = null
        activeModelId = null
    }

    private fun getOrLoad(model: InstalledModel): OfflineTts {
        if (activeModelId == model.manifest.id && activeEngine != null) return activeEngine!!
        activeEngine?.release()
        val root = File(model.directoryPath)
        fun path(value: String?) = value?.let { File(root, it).absolutePath } ?: ""
        val modelConfig = when (model.manifest.engine) {
            TtsEngineType.POCKET -> OfflineTtsModelConfig(
                pocket = OfflineTtsPocketModelConfig(
                    lmFlow = path(model.manifest.files.pocketLmFlow),
                    lmMain = path(model.manifest.files.pocketLmMain),
                    encoder = path(model.manifest.files.pocketEncoder),
                    decoder = path(model.manifest.files.pocketDecoder),
                    textConditioner = path(model.manifest.files.pocketTextConditioner),
                    vocabJson = path(model.manifest.files.pocketVocabJson),
                    tokenScoresJson = path(model.manifest.files.pocketTokenScoresJson),
                ),
                numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
                provider = "cpu",
            )
            TtsEngineType.ZIPVOICE -> OfflineTtsModelConfig(
                zipvoice = OfflineTtsZipVoiceModelConfig(
                    tokens = path(model.manifest.files.zipvoiceTokens),
                    encoder = path(model.manifest.files.zipvoiceEncoder),
                    decoder = path(model.manifest.files.zipvoiceDecoder),
                    vocoder = path(model.manifest.files.zipvoiceVocoder),
                    lexicon = path(model.manifest.files.zipvoiceLexicon),
                ),
                numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
                provider = "cpu",
            )
        }
        val instance = OfflineTts(config = OfflineTtsConfig(model = modelConfig, maxNumSentences = 1))
        activeEngine = instance
        activeModelId = model.manifest.id
        return instance
    }

    private fun readPcm16Wave(file: File): ReferenceAudio {
        require(file.isFile && file.length() > 44) { "Voice sample file is missing or empty." }
        val bytes = file.readBytes()
        require(String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") {
            "Stored reference audio must be a normalized PCM WAV file."
        }
        val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var sampleRate = 0
        var channels = 0
        var bits = 0
        var dataOffset = -1
        var dataSize = 0
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = buffer.getInt(offset + 4).toLong() and 0xffff_ffffL
            val start = offset + 8
            if (size > Int.MAX_VALUE || start.toLong() + size > bytes.size) break
            when (id) {
                "fmt " -> { channels = buffer.getShort(start + 2).toInt() and 0xffff; sampleRate = buffer.getInt(start + 4); bits = buffer.getShort(start + 14).toInt() and 0xffff }
                "data" -> { dataOffset = start; dataSize = size.toInt(); break }
            }
            offset = start + size.toInt() + (size.toInt() and 1)
        }
        require(channels == 1 && bits == 16 && dataOffset >= 0) { "Reference sample must be normalized mono PCM16 WAV." }
        val count = dataSize / 2
        val samples = FloatArray(count) { index -> buffer.getShort(dataOffset + index * 2) / 32768f }
        return ReferenceAudio(samples, sampleRate)
    }

    private data class ReferenceAudio(val samples: FloatArray, val sampleRateHz: Int)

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
        private const val MAX_SENTENCES_PER_CHUNK = 1
        private const val INTER_CHUNK_SILENCE_DIVISOR = 5 // 200 ms at the output sample rate
    }
}
