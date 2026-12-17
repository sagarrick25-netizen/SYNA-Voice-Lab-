package com.syna.voicelab.domain

import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DhvaaniPackageContractTest {
    private val root: File = Files.createTempDirectory("syna-dhvaani-contract").toFile()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun acceptsThePinnedV11DhvaaniManifest() {
        val manifest = dhvaaniManifest()
        ModelPackageContract.validateMetadata(manifest)
        assertEquals(6, ModelPackageContract.requiredPaths(manifest).size)
        assertEquals(145_643_949L, DhvaaniModelSpec.REQUIRED_TOTAL_BYTES)
        assertEquals(145_643_949L, DhvaaniModelSpec.expectedTotalBytes(withModelJson = false))
        assertEquals(145_643_949L + 697L, DhvaaniModelSpec.expectedTotalBytes(withModelJson = true))
        assertTrue(DhvaaniModelSpec.pinnedChecksumsMatch(manifest.checksums))
    }

    @Test fun rejectsTheV10ConversionThatProducedSilence() {
        val failure = runCatching {
            ModelPackageContract.validateMetadata(dhvaaniManifest().copy(modelVersion = "1.0-mnn-3.6.1"))
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("v1.1"))
    }

    @Test fun rejectsNonCommercialLicenseMisrepresentation() {
        listOf("Apache-2.0", "MIT", "CC-BY-4.0").forEach { license ->
            val failure = runCatching {
                ModelPackageContract.validateMetadata(dhvaaniManifest().copy(license = license))
            }.exceptionOrNull()
            assertTrue("expected rejection for $license", failure is IllegalArgumentException)
            assertTrue(failure?.message.orEmpty().contains("CC-BY-NC"))
        }
    }

    @Test fun requiresHindiAndBengaliSupport() {
        listOf(listOf("hi"), listOf("bn")).forEach { languages ->
            val failure = runCatching {
                ModelPackageContract.validateMetadata(dhvaaniManifest().copy(supportedLanguages = languages))
            }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
        }
    }

    @Test fun requiresTheReferenceTranscriptContractAnd24kMono() {
        assertTrue(
            runCatching {
                ModelPackageContract.validateMetadata(dhvaaniManifest().copy(requiresReferenceTranscript = false))
            }.exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching {
                ModelPackageContract.validateMetadata(dhvaaniManifest().copy(sampleRateHz = 16_000))
            }.exceptionOrNull() is IllegalArgumentException,
        )
    }

    @Test fun rejectsMissingPinnedFilesOrWrongChecksums() {
        val missing = dhvaaniManifest().copy(
            files = dhvaaniManifest().files.copy(dhvaaniTokens = null),
        )
        assertTrue(runCatching { ModelPackageContract.validateMetadata(missing) }.exceptionOrNull() is IllegalArgumentException)

        val changedChecksum = dhvaaniManifest().copy(
            checksums = DhvaaniModelSpec.PINNED_CHECKSUMS + ("tokens.txt" to "0".repeat(64)),
        )
        val failure = runCatching { ModelPackageContract.validateMetadata(changedChecksum) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("does not match the pinned v1.1 conversion"))
    }

    @Test fun validatesOptionalModelJsonChecksumOnlyWhenDeclared() {
        val withGoodJson = dhvaaniManifest().copy(
            checksums = DhvaaniModelSpec.PINNED_CHECKSUMS + (
                DhvaaniModelSpec.OPTIONAL_MODEL_JSON to DhvaaniModelSpec.OPTIONAL_MODEL_JSON_SHA256
                ),
        )
        ModelPackageContract.validateMetadata(withGoodJson)

        val withBadJson = dhvaaniManifest().copy(
            checksums = DhvaaniModelSpec.PINNED_CHECKSUMS + (
                DhvaaniModelSpec.OPTIONAL_MODEL_JSON to "f".repeat(64)
                ),
        )
        assertTrue(runCatching { ModelPackageContract.validateMetadata(withBadJson) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun rejectsFileSetWhoseBytesDoNotMatchThePinnedChecksums() {
        val manifest = dhvaaniManifest()
        root.mkdirs()
        // Create six required files with EXACT pinned sizes but WRONG content.
        // Using RandomAccessFile.setLength() to avoid allocating 145 MB.
        val pinnedSizes = mapOf(
            "text_encoder_int8.mnn" to 6_059_280L,
            "fm_decoder_int8.mnn" to 123_923_996L,
            "vocoder_backbone.mnn" to 13_333_808L,
            "mel_fb.bin" to 209_324L,
            "vocos_head.bin" to 2_109_476L,
            "tokens.txt" to 8_065L,
        )
        pinnedSizes.forEach { (name, size) ->
            File(root, name).apply {
                parentFile?.mkdirs()
                RandomAccessFile(this, "rw").use { raf ->
                    raf.setLength(size)
                    // Write a few bytes of wrong content at the start so SHA-256 differs.
                    raf.seek(0)
                    raf.write("wrong content for $name".toByteArray())
                }
            }
        }
        val failure = runCatching { ModelPackageContract.validateFileSet(manifest, root) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("SHA-256 mismatch"))
    }

    @Test fun pinnedDhvaaniChecksumsCoverSixDistinctFilesWithValidSha256() {
        val pattern = Regex("[a-f0-9]{64}")
        assertEquals(6, DhvaaniModelSpec.PINNED_CHECKSUMS.size)
        assertEquals(setOf(
            "text_encoder_int8.mnn",
            "fm_decoder_int8.mnn",
            "vocoder_backbone.mnn",
            "mel_fb.bin",
            "vocos_head.bin",
            "tokens.txt",
        ), DhvaaniModelSpec.PINNED_CHECKSUMS.keys)
        DhvaaniModelSpec.PINNED_CHECKSUMS.values.forEach { assertTrue(pattern.matches(it)) }
        assertTrue(pattern.matches(DhvaaniModelSpec.OPTIONAL_MODEL_JSON_SHA256))
    }

    private fun dhvaaniManifest() = ModelManifest(
        id = "dhvaani-0.5-hi-bn-mnn-3.6.1-v1.1",
        displayName = "DhVaani-0.5 Hindi / Bengali MNN (Experimental)",
        engine = TtsEngineType.DHVAANI,
        modelVersion = DhvaaniModelSpec.PINNED_MODEL_VERSION,
        license = "CC-BY-NC-4.0 (upstream DhVaani-0.5 weights, non-commercial); Apache-2.0 (MNN runtime and conversion metadata)",
        supportedLanguages = listOf("hi", "bn"),
        requiresReferenceTranscript = true,
        sampleRateHz = 24_000,
        numSteps = 8,
        files = ModelFiles(
            dhvaaniTextEncoder = "text_encoder_int8.mnn",
            dhvaaniFmDecoder = "fm_decoder_int8.mnn",
            dhvaaniVocoderBackbone = "vocoder_backbone.mnn",
            dhvaaniMelFb = "mel_fb.bin",
            dhvaaniVocosHead = "vocos_head.bin",
            dhvaaniTokens = "tokens.txt",
        ),
        checksums = DhvaaniModelSpec.PINNED_CHECKSUMS,
        minimumRamMb = 3_072,
    )
}
