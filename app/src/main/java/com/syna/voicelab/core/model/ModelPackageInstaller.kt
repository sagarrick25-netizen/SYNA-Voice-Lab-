package com.syna.voicelab.core.model

import android.content.Context
import android.net.Uri
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class ModelPackageInstaller(context: Context, private val json: Json) {
    private val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
    private val resolver = context.contentResolver

    fun install(uri: Uri): InstalledModel {
        val staging = File(modelsRoot, ".import-${System.nanoTime()}").apply { mkdirs() }
        try {
            resolver.openInputStream(uri)?.use { input ->
                require(staging.usableSpace > 256L * 1024 * 1024) { "Not enough free storage to safely import a model package." }
                ZipInputStream(BufferedInputStream(input)).use { zip ->
                    var totalBytes = 0L
                    var entries = 0
                    val extractedPaths = HashSet<String>()
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entries += 1
                        require(entries <= MAX_ENTRIES) { "Model package contains too many files." }
                        val name = entry.name.replace('\\', '/')
                        require(!entry.isDirectory || safeRelativePath(name)) { "Unsafe model package path." }
                        require(safeRelativePath(name)) { "Unsafe model package path: $name" }
                        require(extractedPaths.add(name.trimEnd('/'))) { "Model package contains a duplicate path: $name" }
                        val target = File(staging, name).canonicalFile
                        require(target.canonicalPath.startsWith(staging.canonicalPath + File.separator)) { "Model package path escapes its install directory." }
                        if (entry.isDirectory) target.mkdirs() else {
                            target.parentFile?.mkdirs()
                            target.outputStream().buffered().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    val count = zip.read(buffer)
                                    if (count < 0) break
                                    totalBytes += count
                                    require(totalBytes <= MAX_UNCOMPRESSED_BYTES) { "Model package exceeds the 2.5 GB safety limit." }
                                    require(totalBytes <= staging.usableSpace - 128L * 1024 * 1024) { "Not enough free storage to finish importing this model." }
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                        zip.closeEntry()
                    }
                }
            } ?: error("Unable to open the selected model package.")

            val manifestFile = File(staging, "syna-model.json")
            require(manifestFile.isFile) { "Package is missing syna-model.json at its root." }
            val manifest = json.decodeFromString<ModelManifest>(manifestFile.readText())
            validateManifest(manifest, staging)
            val destination = File(modelsRoot, manifest.id)
            require(!destination.exists()) { "A model with id '${manifest.id}' is already installed. Remove it before replacing." }
            check(staging.renameTo(destination)) { "Could not finalize the model installation." }
            return InstalledModel(manifest, destination.absolutePath, System.currentTimeMillis(), false)
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun validateManifest(manifest: ModelManifest, root: File) {
        require(manifest.schemaVersion == 1) { "Unsupported model manifest schema ${manifest.schemaVersion}." }
        require(manifest.id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}"))) { "Invalid model id." }
        require(manifest.displayName.isNotBlank() && manifest.license.isNotBlank()) { "Model name and license are required." }
        require(manifest.supportedLanguages.isNotEmpty()) { "At least one declared language is required." }
        require(manifest.supportedLanguages.all { it.matches(Regex("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*")) }) { "Invalid language code in model manifest." }
        require(manifest.sampleRateHz in 8_000..96_000) { "Invalid model sample rate." }
        require(manifest.numSteps in 1..50) { "Invalid inference step count." }
        require(manifest.requiresReferenceTranscript == (manifest.engine == TtsEngineType.ZIPVOICE)) {
            "The transcript requirement does not match the selected engine contract."
        }
        val paths = when (manifest.engine) {
            TtsEngineType.POCKET -> listOfNotNull(
                manifest.files.pocketLmFlow, manifest.files.pocketLmMain, manifest.files.pocketEncoder,
                manifest.files.pocketDecoder, manifest.files.pocketTextConditioner,
                manifest.files.pocketVocabJson, manifest.files.pocketTokenScoresJson,
            )
            TtsEngineType.ZIPVOICE -> listOfNotNull(
                manifest.files.zipvoiceTokens, manifest.files.zipvoiceEncoder,
                manifest.files.zipvoiceDecoder, manifest.files.zipvoiceVocoder, manifest.files.zipvoiceLexicon,
            )
        }
        val requiredCount = if (manifest.engine == TtsEngineType.POCKET) 7 else 5
        require(paths.size == requiredCount) { "Manifest is missing required ${manifest.engine} model file paths." }
        paths.forEach { relative ->
            require(safeRelativePath(relative)) { "Unsafe model file path: $relative" }
            val file = File(root, relative).canonicalFile
            require(file.canonicalPath.startsWith(root.canonicalPath + File.separator) && file.isFile && file.length() > 0) {
                "Model file is missing or empty: $relative"
            }
        }
    }

    private fun safeRelativePath(value: String): Boolean {
        val normalized = value.trimEnd('/')
        if (normalized.isBlank() || normalized.startsWith('/') || normalized.contains(':')) return false
        return normalized.split('/').none { it == ".." || it == "." || it.isBlank() }
    }

    companion object {
        private const val MAX_ENTRIES = 2_000
        private const val MAX_UNCOMPRESSED_BYTES = 2_684_354_560L
    }
}
