package com.syna.voicelab.domain

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.syna.voicelab.core.audio.WaveFile
import com.syna.voicelab.domain.model.GenerationRequest
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.engine.TtsSession
import com.syna.voicelab.engine.TtsSessionFactory
import com.syna.voicelab.engine.VoiceCloningEngine
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCloningEngineTest {
    private val root: File = Files.createTempDirectory("syna-engine").toFile()
    private val model = fixtureModel()
    private val voice = fixtureVoice()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun serializesReuseAndReleasesTheNativeSession() = runBlocking {
        val created = AtomicInteger(0)
        val released = AtomicInteger(0)
        val session = FakeSession(FloatArray(480) { 0.1f }, onRelease = { released.incrementAndGet() })
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory {
            created.incrementAndGet()
            session
        })

        val first = engine.generate(request())
        val second = engine.generate(request())

        assertEquals(480, first.samples.size)
        assertEquals(24_000, second.sampleRateHz)
        assertEquals(1, created.get())
        assertEquals(2, session.generateCount.get())
        assertEquals(0, released.get())

        engine.unload()
        assertEquals(1, released.get())

        engine.generate(request())
        assertEquals(2, created.get())
        engine.unload()
    }

    @Test fun rejectsEmptyNativeOutput() = runBlocking {
        val session = FakeSession(FloatArray(0))
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { session })
        val failure = runCatching { engine.generate(request()) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.message.orEmpty().contains("empty audio"))
    }

    @Test fun cancellationStopsGenerationWithoutReleasingTheSession() = runBlocking {
        val started = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val session = FakeSession(FloatArray(480) { 0.2f }, onGenerate = {
            started.countDown()
            proceed.await(10, TimeUnit.SECONDS)
        })
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { session })
        val job = launch(Dispatchers.Default) { engine.generate(request()) }
        assertTrue(started.await(10, TimeUnit.SECONDS))
        job.cancel()
        proceed.countDown()
        withTimeout(10_000) { job.join() }
        assertTrue(job.isCancelled)

        // Cancellation must not invalidate the cached session.
        assertEquals(0, session.releaseCount.get())
    }

    @Test fun rejectsPocketReferenceAudioLongerThanTenSeconds() = runBlocking {
        val longVoice = fixtureVoice(
            samples = FloatArray(24_000 * 10 + 24) { 0.1f },
            fileName = "long-reference.wav",
        )
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { FakeSession(FloatArray(10)) })
        val failure = runCatching { engine.generate(request().copy(voice = longVoice)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("at most 10 seconds"))
    }

    @Test fun acceptsExactlyTenSecondsOfPocketReferenceAudio() = runBlocking {
        val tenSecondVoice = fixtureVoice(
            samples = FloatArray(24_000 * 10) { 0.1f },
            fileName = "ten-second-reference.wav",
        )
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { FakeSession(FloatArray(480) { 0.1f }) })
        val speech = engine.generate(request().copy(voice = tenSecondVoice))
        assertEquals(480, speech.samples.size)
    }

    @Test fun passesTheEnglishPocketGenerationConfig() = runBlocking {
        val session = FakeSession(FloatArray(240) { 0.05f })
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { session })
        engine.generate(request())
        val config = session.lastConfig!!
        assertEquals(5, config.numSteps)
        assertEquals(24_000, config.referenceSampleRate)
        assertEquals("0.7", config.extra.orEmpty()["temperature"])
        assertEquals("15", config.extra.orEmpty()["chunk_size"])
        assertEquals("10", config.extra.orEmpty()["max_reference_audio_len"])
        assertEquals(null, config.referenceText)
        assertArrayEquals(FloatArray(1_200) { 0.25f }, config.referenceAudio, 0.0001f)
    }

    @Test fun rejectsAThreadCountOutsideTheSupportedRange() = runBlocking {
        val engine = VoiceCloningEngine(sessionFactory = TtsSessionFactory { FakeSession(FloatArray(10)) })
        val failure = runCatching { engine.generate(request().copy(threadCount = 9)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private fun request() = GenerationRequest(
        text = "A short test sentence.",
        languageCode = "en",
        model = model,
        voice = voice,
        speed = 1.0f,
        threadCount = 2,
    )

    private fun fixtureModel(): InstalledModel {
        val directory = File(root, "model").apply { mkdirs() }
        val files = ModelFiles(
            pocketLmFlow = "lm_flow.int8.onnx",
            pocketLmMain = "lm_main.int8.onnx",
            pocketEncoder = "encoder.onnx",
            pocketDecoder = "decoder.int8.onnx",
            pocketTextConditioner = "text_conditioner.onnx",
            pocketVocabJson = "vocab.json",
            pocketTokenScoresJson = "token_scores.json",
        )
        listOf(
            files.pocketLmFlow, files.pocketLmMain, files.pocketEncoder, files.pocketDecoder,
            files.pocketTextConditioner, files.pocketVocabJson, files.pocketTokenScoresJson,
        ).filterNotNull().forEach { name -> File(directory, name).writeText("fixture $name") }
        val manifest = ModelManifest(
            id = "pockettts-engine-test",
            displayName = "PocketTTS Engine Test",
            engine = TtsEngineType.POCKET,
            modelVersion = "test",
            license = "CC-BY-4.0",
            supportedLanguages = listOf("en"),
            requiresReferenceTranscript = false,
            sampleRateHz = 24_000,
            numSteps = 5,
            files = files,
        )
        return InstalledModel(manifest, directory.absolutePath, 0L, true)
    }

    private fun fixtureVoice(
        samples: FloatArray = FloatArray(1_200) { 0.25f },
        fileName: String = "reference.wav",
    ): VoiceProfile {
        val sample = File(root, fileName)
        sample.writeBytes(WaveFile.writePcm16(samples, 24_000))
        return VoiceProfile(
            id = "voice-test-$fileName",
            displayName = "Test Voice",
            samplePath = sample.absolutePath,
            originalSamplePath = null,
            sampleRateHz = 24_000,
            durationMs = samples.size * 1_000L / 24_000,
            transcript = null,
            languageCode = "en",
            consentConfirmed = true,
            createdAtEpochMs = 0L,
        )
    }

    private class FakeSession(
        private val samples: FloatArray,
        private val sampleRate: Int = 24_000,
        private val onGenerate: (() -> Unit)? = null,
        private val onRelease: () -> Unit = {},
    ) : TtsSession {
        val generateCount = AtomicInteger(0)
        val releaseCount = AtomicInteger(0)
        var lastConfig: GenerationConfig? = null

        override fun generate(text: String, config: GenerationConfig, callback: (FloatArray) -> Int): GeneratedAudio {
            generateCount.incrementAndGet()
            lastConfig = config
            onGenerate?.invoke()
            val keepGoing = callback(samples)
            return if (keepGoing == 0) GeneratedAudio(FloatArray(0), sampleRate) else GeneratedAudio(samples, sampleRate)
        }

        override fun release() {
            releaseCount.incrementAndGet()
            onRelease()
        }
    }
}
