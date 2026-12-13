package com.syna.voicelab.core.model

import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.File
import java.security.MessageDigest

/**
 * The package contract is shared by the installer, the model preparation script
 * documentation, and JVM tests. Keep this object free of Android dependencies.
 */
object ModelPackageContract {
    const val SCHEMA_VERSION = 1
    const val MANIFEST_FILE_NAME = "syna-model.json"

    private val idPattern = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}")
    private val languagePattern = Regex("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*")
    private val sha256Pattern = Regex("[a-fA-F0-9]{64}")

    fun requiredPaths(manifest: ModelManifest): List<String> = when (manifest.engine) {
        TtsEngineType.POCKET -> listOfNotNull(
            manifest.files.pocketLmFlow,
            manifest.files.pocketLmMain,
            manifest.files.pocketEncoder,
            manifest.files.pocketDecoder,
            manifest.files.pocketTextConditioner,
            manifest.files.pocketVocabJson,
            manifest.files.pocketTokenScoresJson,
        )
        TtsEngineType.ZIPVOICE -> listOfNotNull(
            manifest.files.zipvoiceTokens,
            manifest.files.zipvoiceEncoder,
            manifest.files.zipvoiceDecoder,
            manifest.files.zipvoiceVocoder,
            manifest.files.zipvoiceLexicon,
        )
    }

    fun validateMetadata(manifest: ModelManifest) {
        require(manifest.schemaVersion == SCHEMA_VERSION) {
            "Unsupported model manifest schema ${manifest.schemaVersion}."
        }
        require(manifest.id.matches(idPattern)) { "Invalid model id." }
        require(manifest.displayName.isNotBlank() && manifest.license.isNotBlank()) {
            "Model name and license are required."
        }
        require(manifest.modelVersion.isNotBlank()) { "Model version is required." }
        require(manifest.supportedLanguages.isNotEmpty()) { "At least one declared language is required." }
        require(manifest.supportedLanguages.all { it.matches(languagePattern) }) {
            "Invalid language code in model manifest."
        }
        require(manifest.sampleRateHz in 8_000..96_000) { "Invalid model sample rate." }
        require(manifest.numSteps in 1..50) { "Invalid inference step count." }
        require(manifest.requiresReferenceTranscript == (manifest.engine == TtsEngineType.ZIPVOICE)) {
            "The transcript requirement does not match the selected engine contract."
        }
        manifest.minimumRamMb?.let { require(it in 512..32_768) { "Invalid minimum RAM declaration." } }
        manifest.sourceArchiveSha256?.let { require(it.matches(sha256Pattern)) { "Invalid source archive SHA-256." } }
        manifest.checksums.forEach { (path, checksum) ->
            require(safeRelativePath(path)) { "Unsafe checksum path: $path" }
            require(checksum.matches(sha256Pattern)) { "Invalid SHA-256 for $path." }
        }
        val requiredCount = if (manifest.engine == TtsEngineType.POCKET) 7 else 5
        require(requiredPaths(manifest).size == requiredCount) {
            "Manifest is missing required ${manifest.engine} model file paths."
        }
    }

    fun validateFileSet(manifest: ModelManifest, root: File) {
        validateMetadata(manifest)
        val canonicalRoot = root.canonicalFile
        requiredPaths(manifest).forEach { relative ->
            validateFile(canonicalRoot, relative)
        }
        manifest.checksums.forEach { (relative, checksum) ->
            val file = validateFile(canonicalRoot, relative)
            require(sha256(file).equals(checksum, ignoreCase = true)) {
                "SHA-256 mismatch for $relative. Re-import a verified model package."
            }
        }
    }

    fun totalBytes(manifest: ModelManifest, root: File): Long =
        requiredPaths(manifest).distinct().sumOf { relative -> File(root, relative).length() }

    fun safeRelativePath(value: String): Boolean {
        val normalized = value.replace('\\', '/').trimEnd('/')
        if (normalized.isBlank() || normalized.startsWith('/') || normalized.contains(':')) return false
        return normalized.split('/').none { it == ".." || it == "." || it.isBlank() }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    private fun validateFile(root: File, relative: String): File {
        require(safeRelativePath(relative)) { "Unsafe model file path: $relative" }
        val file = File(root, relative).canonicalFile
        require(file.canonicalPath.startsWith(root.canonicalPath + File.separator) && file.isFile && file.length() > 0) {
            "Model file is missing or empty: $relative"
        }
        return file
    }
}
