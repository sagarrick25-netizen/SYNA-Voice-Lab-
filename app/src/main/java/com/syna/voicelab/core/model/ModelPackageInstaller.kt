package com.syna.voicelab.core.model

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.ModelManifest
import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

data class ModelImportPreview(
    val sourceName: String,
    val sourceBytes: Long,
    val estimatedInternalBytes: Long,
    val availableInternalBytes: Long,
    val entryCount: Int,
) {
    val hasEnoughSpace: Boolean get() = availableInternalBytes >= estimatedInternalBytes
}

class ModelPackageInstaller(context: Context, private val json: Json) {
    private val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
    private val resolver = context.contentResolver

    /**
     * Inspect the selected SAF document without installing it. The ZIP is read
     * once to estimate extracted size; the user must explicitly confirm before
     * [install] copies anything into app-private storage.
     */
    fun preview(uri: Uri): ModelImportPreview {
        val sourceName = queryDisplayName(uri) ?: "selected model package"
        val sourceBytes = querySize(uri)
        val summary = resolver.openInputStream(uri)?.use { input ->
            SafeZip.inspect(input)
        } ?: error("Unable to open the selected model package.")
        val estimatedExtracted = when {
            !summary.unknownUncompressedSizes && summary.totalUncompressedBytes > 0 -> summary.totalUncompressedBytes
            sourceBytes > 0 -> sourceBytes * 4
            else -> 256L * 1024 * 1024
        }
        val required = maxOf(estimatedExtracted + SafeZip.INSTALL_RESERVE_BYTES, MIN_FREE_INTERNAL_BYTES)
        val available = StatFs(modelsRoot.absolutePath).availableBytes
        return ModelImportPreview(
            sourceName = sourceName,
            sourceBytes = sourceBytes,
            estimatedInternalBytes = required,
            availableInternalBytes = available,
            entryCount = summary.entries,
        )
    }

    fun install(uri: Uri): InstalledModel {
        val available = StatFs(modelsRoot.absolutePath).availableBytes
        require(available >= MIN_FREE_INTERNAL_BYTES) {
            "At least 512 MB of free internal storage is required before installing a model package; " +
                "this device has ${available / (1024 * 1024)} MB available."
        }
        val staging = File(modelsRoot, ".import-${System.nanoTime()}").apply { mkdirs() }
        try {
            resolver.openInputStream(uri)?.use { input ->
                require(staging.usableSpace > SafeZip.INSTALL_RESERVE_BYTES) {
                    "Not enough free internal storage to safely import a model package. At least 512 MB of working space is required."
                }
                SafeZip.extract(input, staging)
            } ?: error("Unable to open the selected model package.")

            val manifestFile = File(staging, ModelPackageContract.MANIFEST_FILE_NAME)
            require(manifestFile.isFile) { "Package is missing ${ModelPackageContract.MANIFEST_FILE_NAME} at its root." }
            val manifest = json.decodeFromString<ModelManifest>(manifestFile.readText())
            ModelPackageContract.validateFileSet(manifest, staging)
            val destination = File(modelsRoot, manifest.id)
            require(!destination.exists()) {
                "A model with id '${manifest.id}' is already installed. Remove it before replacing."
            }
            check(staging.renameTo(destination)) { "Could not finalize the model installation." }
            return InstalledModel(manifest, destination.absolutePath, System.currentTimeMillis(), false)
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
    }

    private fun queryDisplayName(uri: Uri): String? = resolver.query(
        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }

    private fun querySize(uri: Uri): Long = resolver.query(
        uri, arrayOf(OpenableColumns.SIZE), null, null, null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getLong(index) else -1L
    } ?: -1L

    companion object {
        const val MIN_FREE_INTERNAL_BYTES = 512L * 1024 * 1024
    }
}
