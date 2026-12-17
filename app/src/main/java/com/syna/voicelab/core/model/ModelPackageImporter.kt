package com.syna.voicelab.core.model

import com.syna.voicelab.domain.model.ModelManifest
import java.io.File
import java.io.InputStream
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Android-independent package import pipeline shared by the SAF installer and
 * JVM unit tests: safely extract the ZIP, require the package manifest at the
 * staging root, decode it and validate the complete file set.
 */
object ModelPackageImporter {
    fun import(input: InputStream, staging: File, json: Json): ModelManifest =
        import(input, staging, json, ModelPackageContract::validateFileSet)

    internal fun import(
        input: InputStream,
        staging: File,
        json: Json,
        validateFileSet: (ModelManifest, File) -> Unit,
    ): ModelManifest {
        require(staging.isDirectory || staging.mkdirs()) {
            "Could not create the model staging directory."
        }
        SafeZip.extract(input, staging)
        val manifest = readRootManifest(staging, json)
        validateFileSet(manifest, staging)
        return manifest
    }

    fun readRootManifest(root: File, json: Json): ModelManifest {
        val manifestFile = File(root, ModelPackageContract.MANIFEST_FILE_NAME)
        require(manifestFile.isFile) {
            "Package is missing ${ModelPackageContract.MANIFEST_FILE_NAME} at its root."
        }
        return try {
            json.decodeFromString<ModelManifest>(manifestFile.readText())
        } catch (error: Exception) {
            throw IllegalArgumentException(
                "Invalid ${ModelPackageContract.MANIFEST_FILE_NAME} in model package: ${error.message}",
                error,
            )
        }
    }
}
