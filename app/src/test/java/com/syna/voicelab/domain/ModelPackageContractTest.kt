package com.syna.voicelab.domain

import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File
import java.nio.file.Files
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPackageContractTest {
    private val root: File = Files.createTempDirectory("syna-model-contract").toFile()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun acceptsAValidPocketPackage() {
        val manifest = pocketManifest()
        writeRequiredFiles(manifest, root)
        ModelPackageContract.validateFileSet(manifest, root)
        assertEquals(7, ModelPackageContract.requiredPaths(manifest).size)
        assertTrue(ModelPackageContract.totalBytes(manifest, root) > 0)
    }

    @Test fun rejectsAChecksumMismatch() {
        val manifest = pocketManifest().copy(
            checksums = mapOf("lm_flow.int8.onnx" to "0".repeat(64)),
        )
        writeRequiredFiles(manifest, root)
        val failure = runCatching { ModelPackageContract.validateFileSet(manifest, root) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("SHA-256 mismatch"))
    }

    @Test fun rejectsAMissingRequiredFile() {
        val manifest = pocketManifest()
        writeRequiredFiles(manifest, root)
        File(root, "token_scores.json").delete()
        val failure = runCatching { ModelPackageContract.validateFileSet(manifest, root) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun rejectsAnInvalidTranscriptContract() {
        val manifest = pocketManifest().copy(requiresReferenceTranscript = true)
        val failure = runCatching { ModelPackageContract.validateMetadata(manifest) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun rejectsAnInvalidSchemaOrLanguage() {
        assertTrue(
            runCatching { ModelPackageContract.validateMetadata(pocketManifest().copy(schemaVersion = 2)) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { ModelPackageContract.validateMetadata(pocketManifest().copy(supportedLanguages = listOf("english"))) }
                .exceptionOrNull() is IllegalArgumentException,
        )
    }

    @Test fun decodesThePreparedManifestShape() {
        val manifest = Json { ignoreUnknownKeys = true }.decodeFromString<ModelManifest>(
            """
            {
              "schemaVersion": 1,
              "id": "pockettts-english-int8-2026-01-26",
              "displayName": "PocketTTS English INT8",
              "engine": "pocket",
              "modelVersion": "int8-2026-01-26",
              "license": "CC-BY-4.0 (model weights); Apache-2.0 (export code)",
              "sourceArchiveSha256": "f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293",
              "checksums": { "vocab.json": "${"a".repeat(64)}" },
              "supportedLanguages": ["en"],
              "requiresReferenceTranscript": false,
              "sampleRateHz": 24000,
              "numSteps": 5,
              "minimumRamMb": 3072,
              "files": {
                "pocketLmFlow": "lm_flow.int8.onnx",
                "pocketLmMain": "lm_main.int8.onnx",
                "pocketEncoder": "encoder.onnx",
                "pocketDecoder": "decoder.int8.onnx",
                "pocketTextConditioner": "text_conditioner.onnx",
                "pocketVocabJson": "vocab.json",
                "pocketTokenScoresJson": "token_scores.json"
              }
            }
            """.trimIndent(),
        )
        assertEquals(TtsEngineType.POCKET, manifest.engine)
        assertEquals(5, manifest.numSteps)
        assertEquals(1, manifest.checksums.size)
        ModelPackageContract.validateMetadata(manifest)
    }

    @Test fun rejectsUnsafeRelativePaths() {
        listOf("../secret", "/tmp/secret", "a/../../b", "C:/secret", "a//b", "a/./b").forEach { path ->
            assertFalse("expected rejection for $path", ModelPackageContract.safeRelativePath(path))
        }
        assertTrue(ModelPackageContract.safeRelativePath("nested/model.onnx"))
    }

    private fun pocketManifest() = ModelManifest(
        id = "pockettts-english-int8-test",
        displayName = "PocketTTS English INT8 Test",
        engine = TtsEngineType.POCKET,
        modelVersion = "int8-test",
        license = "CC-BY-4.0",
        supportedLanguages = listOf("en"),
        requiresReferenceTranscript = false,
        sampleRateHz = 24_000,
        numSteps = 5,
        files = ModelFiles(
            pocketLmFlow = "lm_flow.int8.onnx",
            pocketLmMain = "lm_main.int8.onnx",
            pocketEncoder = "encoder.onnx",
            pocketDecoder = "decoder.int8.onnx",
            pocketTextConditioner = "text_conditioner.onnx",
            pocketVocabJson = "vocab.json",
            pocketTokenScoresJson = "token_scores.json",
        ),
    )

    private fun writeRequiredFiles(manifest: ModelManifest, destination: File) {
        destination.mkdirs()
        ModelPackageContract.requiredPaths(manifest).forEach { relative ->
            File(destination, relative).apply {
                parentFile?.mkdirs()
                writeText("test payload for $relative")
            }
        }
    }
}
