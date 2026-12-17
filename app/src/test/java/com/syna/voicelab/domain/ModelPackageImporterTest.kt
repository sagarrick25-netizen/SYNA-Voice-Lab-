package com.syna.voicelab.domain

import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.core.model.ModelPackageImporter
import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end JVM tests for the shared package import pipeline. The pinned
 * 145 MB DhVaani weights are intentionally not stored in the repository or CI,
 * so the archive/manifest success path injects the file-set validator; all
 * rejection paths run through the production default validator.
 */
class ModelPackageImporterTest {
    private val root: File = Files.createTempDirectory("syna-model-import").toFile()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val encodeJson = Json { encodeDefaults = true; explicitNulls = false }

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun importsAValidDhvaaniZipWithRootManifest() {
        val manifest = dhvaaniManifest()
        val zip = zipOf(dhvaaniEntries(encodeJson.encodeToString(manifest)))
        val staging = File(root, "valid-dhvaani")
        var validated = false
        val imported = ModelPackageImporter.import(
            ByteArrayInputStream(zip),
            staging,
            json,
        ) { parsed, directory ->
            ModelPackageContract.validateMetadata(parsed)
            ModelPackageContract.requiredPaths(parsed).forEach { relative ->
                assertTrue("Expected $relative to be extracted", File(directory, relative).isFile)
            }
            validated = true
        }
        assertTrue(validated)
        assertEquals(TtsEngineType.DHVAANI, imported.engine)
        assertEquals(DhvaaniModelSpec.PINNED_MODEL_VERSION, imported.modelVersion)
        assertEquals(DhvaaniModelSpec.PINNED_CHECKSUMS, imported.checksums)
    }

    @Test fun importsAValidPocketTtsZipWithRootManifest() {
        val contents = linkedMapOf(
            "lm_flow.int8.onnx" to "pocket lm flow".toByteArray(),
            "lm_main.int8.onnx" to "pocket lm main".toByteArray(),
            "encoder.onnx" to "pocket encoder".toByteArray(),
            "decoder.int8.onnx" to "pocket decoder".toByteArray(),
            "text_conditioner.onnx" to "pocket conditioner".toByteArray(),
            "vocab.json" to "{}".toByteArray(),
            "token_scores.json" to "{}".toByteArray(),
        )
        val manifest = ModelManifest(
            id = "pockettts-english-int8-importer-test",
            displayName = "PocketTTS English INT8",
            engine = TtsEngineType.POCKET,
            modelVersion = "int8-importer-test",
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
            checksums = contents.mapValues { sha256Hex(it.value) },
            minimumRamMb = 3_072,
        )
        val entries = linkedMapOf<String, ByteArray>(
            ModelPackageContract.MANIFEST_FILE_NAME to encodeJson.encodeToString(manifest).toByteArray(),
        )
        entries.putAll(contents)

        val imported = ModelPackageImporter.import(
            ByteArrayInputStream(zipOf(entries)),
            File(root, "valid-pocket"),
            json,
        )

        assertEquals(TtsEngineType.POCKET, imported.engine)
        assertEquals(7, ModelPackageContract.requiredPaths(imported).size)
        assertEquals(manifest.checksums, imported.checksums)
    }

    @Test fun rejectsDhvaaniZipMissingRootManifest() {
        val zip = zipOf(dhvaaniEntries(manifestJson = null))
        val failure = runCatching {
            ModelPackageImporter.import(ByteArrayInputStream(zip), File(root, "missing-manifest"), json)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("Package is missing syna-model.json at its root."))
    }

    @Test fun rejectsDhvaaniZipWhoseManifestIsOnlyInANestedDirectory() {
        val zip = zipOf(dhvaaniEntries(encodeJson.encodeToString(dhvaaniManifest()), nestedManifest = true))
        val failure = runCatching {
            ModelPackageImporter.import(ByteArrayInputStream(zip), File(root, "nested-manifest"), json)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("Package is missing syna-model.json at its root."))
    }

    @Test fun rejectsDhvaaniZipWithInvalidManifest() {
        listOf("{not-json", """{"engine":"dhvaani"}""").forEachIndexed { index, manifestJson ->
            val zip = zipOf(dhvaaniEntries(manifestJson))
            val failure = runCatching {
                ModelPackageImporter.import(ByteArrayInputStream(zip), File(root, "invalid-manifest-$index"), json)
            }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            assertTrue(failure?.message.orEmpty().contains("Invalid syna-model.json"))
        }
    }

    @Test fun rejectsDhvaaniZipWithWrongChecksums() {
        val wrongChecksums = DhvaaniModelSpec.PINNED_CHECKSUMS + ("tokens.txt" to "0".repeat(64))
        val zip = zipOf(dhvaaniEntries(encodeJson.encodeToString(dhvaaniManifest(wrongChecksums))))
        val failure = runCatching {
            ModelPackageImporter.import(ByteArrayInputStream(zip), File(root, "wrong-checksum"), json)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("does not match the pinned v1.1 conversion"))
    }

    @Test fun rejectsDhvaaniZipWithWrongPackageSize() {
        val zip = zipOf(dhvaaniEntries(encodeJson.encodeToString(dhvaaniManifest())))
        val failure = runCatching {
            ModelPackageImporter.import(ByteArrayInputStream(zip), File(root, "wrong-size"), json)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("model files total"))
        assertTrue(failure?.message.orEmpty().contains("requires ${DhvaaniModelSpec.REQUIRED_TOTAL_BYTES} bytes"))
    }

    @Test fun rejectsCorruptedZip() {
        val zip = zipOf(dhvaaniEntries(encodeJson.encodeToString(dhvaaniManifest())))
        val corrupted = zip.copyOf(zip.size / 2)
        val failure = runCatching {
            ModelPackageImporter.import(ByteArrayInputStream(corrupted), File(root, "corrupted"), json)
        }.exceptionOrNull()
        assertTrue(failure != null)
    }

    private fun dhvaaniEntries(
        manifestJson: String?,
        nestedManifest: Boolean = false,
    ): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        DhvaaniModelSpec.PINNED_CHECKSUMS.keys.forEach { name ->
            entries[name] = "dummy fixture for $name".toByteArray()
        }
        if (manifestJson != null) {
            val path = if (nestedManifest) "nested/syna-model.json" else ModelPackageContract.MANIFEST_FILE_NAME
            entries[path] = manifestJson.toByteArray()
        }
        return entries
    }

    private fun dhvaaniManifest(
        checksums: Map<String, String> = DhvaaniModelSpec.PINNED_CHECKSUMS,
    ) = ModelManifest(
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
        checksums = checksums,
        minimumRamMb = 3_072,
    )

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
