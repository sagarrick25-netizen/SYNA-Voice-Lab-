package com.syna.voicelab.domain

import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.engine.DeviceMemoryPolicy
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.engine.EngineMemoryEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineMemoryEstimatorTest {
    @Test fun dhvaaniUsesPublishedEngineSpecificEstimatesNotGenericModelSize() {
        val manifest = dhvaaniManifest()
        assertEquals(1154, EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB)
        assertEquals(1433, EngineMemoryEstimator.DHVAANI_DEFAULT_PEAK_MB)
        assertEquals(1154, EngineMemoryEstimator.estimatedPeakMb(manifest, 0L, lowMemory = true))
        assertEquals(1154, EngineMemoryEstimator.estimatedPeakMb(manifest, 145_643_949L, lowMemory = true))
        assertEquals(1433, EngineMemoryEstimator.estimatedPeakMb(manifest, 0L, lowMemory = false))
        assertEquals(1433, EngineMemoryEstimator.estimatedPeakMb(manifest, 999_999_999L, lowMemory = false))
    }

    @Test fun pocketKeepsTheExistingGenericEstimate() {
        val pocket = ModelManifest(
            id = "pocket-test",
            displayName = "PocketTTS Test",
            engine = TtsEngineType.POCKET,
            modelVersion = "int8-test",
            license = "CC-BY-4.0",
            supportedLanguages = listOf("en"),
            requiresReferenceTranscript = false,
            files = ModelFiles(
                pocketLmFlow = "a",
                pocketLmMain = "b",
                pocketEncoder = "c",
                pocketDecoder = "d",
                pocketTextConditioner = "e",
                pocketVocabJson = "f",
                pocketTokenScoresJson = "g",
            ),
        )
        val expected = EngineMemoryEstimator.legacyEstimateMb(198_313_229L)
        assertEquals(expected, EngineMemoryEstimator.estimatedPeakMb(pocket, 198_313_229L, lowMemory = false))
        assertEquals(expected, EngineMemoryEstimator.estimatedPeakMb(pocket, 198_313_229L, lowMemory = true))
        assertNotEquals(EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB, expected)
    }

    @Test fun lowMemoryEstimateIsLowerThanDefaultAndFitsWithinAFourGbPhoneBudget() {
        assertTrue(EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB < EngineMemoryEstimator.DHVAANI_DEFAULT_PEAK_MB)
        assertTrue(EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB < 4096)
        assertEquals(
            "Memory pressure is high right now. Close other apps and unload the engine before generating.",
            DeviceMemoryPolicy.warningFor(
                DeviceMemorySnapshot(4096, 900, 256, lowRamDevice = false, lowMemory = true),
                dhvaaniManifest(),
                lowMemory = true,
            ),
        )
    }

    @Test fun deviceMemoryPolicyWarnsUsingDhvaaniPlanningEstimate() {
        val manifest = dhvaaniManifest()
        val lowRam = DeviceMemorySnapshot(4096, 2_048, 256, lowRamDevice = true, lowMemory = false)
        assertTrue(DeviceMemoryPolicy.warningFor(lowRam, manifest, lowMemory = true)!!.contains("low-RAM"))

        val belowDeclaredMinimum = DeviceMemorySnapshot(2_048, 2_000, 256, lowRamDevice = false, lowMemory = false)
        assertTrue(DeviceMemoryPolicy.warningFor(belowDeclaredMinimum, manifest, lowMemory = true)!!.contains("minimum RAM"))

        val lowMemoryFree = DeviceMemorySnapshot(4_096, 600, 256, lowRamDevice = false, lowMemory = false)
        val lowMemWarning = DeviceMemoryPolicy.warningFor(lowMemoryFree, manifest, lowMemory = true)
        assertTrue(lowMemWarning!!.contains("~1154 MB"))
        assertTrue(lowMemWarning.contains("lowMemory=true"))
        assertTrue(lowMemWarning.contains("planning estimate"))

        val defaultWarning = DeviceMemoryPolicy.warningFor(lowMemoryFree, manifest, lowMemory = false)
        assertTrue(defaultWarning!!.contains("~1433 MB"))
        assertTrue(defaultWarning.contains("lowMemory=false"))

        val pressureFree = DeviceMemorySnapshot(4_096, 2_000, 256, lowRamDevice = false, lowMemory = false)
        assertNull(DeviceMemoryPolicy.warningFor(pressureFree, manifest, lowMemory = true))

        val tinyFree = DeviceMemorySnapshot(4_096, 100, 256, lowRamDevice = false, lowMemory = false)
        assertTrue(DeviceMemoryPolicy.warningFor(tinyFree, manifest, lowMemory = true)!!.contains("100 MB RAM"))
        assertTrue(DeviceMemoryPolicy.warningFor(tinyFree, null, lowMemory = true)!!.contains("100 MB RAM"))
    }

    private fun dhvaaniManifest() = ModelManifest(
        id = "dhvaani-test",
        displayName = "DhVaani Test",
        engine = TtsEngineType.DHVAANI,
        modelVersion = "1.1-mnn-3.6.1",
        license = "CC-BY-NC-4.0",
        supportedLanguages = listOf("hi", "bn"),
        requiresReferenceTranscript = true,
        files = ModelFiles(
            dhvaaniTextEncoder = "text_encoder_int8.mnn",
            dhvaaniFmDecoder = "fm_decoder_int8.mnn",
            dhvaaniVocoderBackbone = "vocoder_backbone.mnn",
            dhvaaniMelFb = "mel_fb.bin",
            dhvaaniVocosHead = "vocos_head.bin",
            dhvaaniTokens = "tokens.txt",
        ),
        minimumRamMb = 3_072,
    )
}
