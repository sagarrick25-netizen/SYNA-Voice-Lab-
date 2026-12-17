package com.syna.voicelab.core.model

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Android-independent ZIP inspection and extraction with path-traversal,
 * duplicate-entry, entry-count, size and free-space guards.
 */
object SafeZip {
    const val MAX_ENTRIES = 2_000
    const val MAX_UNCOMPRESSED_BYTES = 2_684_354_560L
    /** At least 512 MB free internal storage is required before installing any model package. */
    const val INSTALL_RESERVE_BYTES = 512L * 1024 * 1024

    data class Summary(
        val entries: Int,
        val totalUncompressedBytes: Long,
        val unknownUncompressedSizes: Boolean,
    )

    fun inspect(
        input: InputStream,
        maxEntries: Int = MAX_ENTRIES,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
    ): Summary {
        var entries = 0
        var totalBytes = 0L
        val seen = HashSet<String>()
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries += 1
                require(entries <= maxEntries) { "Model package contains too many files." }
                val name = normalizedName(entry.name)
                require(safeName(name)) { "Unsafe model package path: ${entry.name}" }
                require(seen.add(name.trimEnd('/'))) { "Model package contains a duplicate path: ${entry.name}" }
                if (!entry.isDirectory) {
                    // Streamed ZIP entries often report size = -1 in the local
                    // header. Count the decompressed bytes so the preview cannot
                    // be fooled by a header and a ZIP bomb is rejected early.
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        require(totalBytes <= maxUncompressedBytes) {
                            "Model package exceeds the size safety limit."
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        return Summary(entries, totalBytes, false)
    }

    fun extract(
        input: InputStream,
        destination: File,
        reserveBytes: Long = INSTALL_RESERVE_BYTES,
        maxEntries: Int = MAX_ENTRIES,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
    ): Summary {
        require(destination.isDirectory || destination.mkdirs()) { "Could not create the model staging directory." }
        val root = destination.canonicalFile
        var entries = 0
        var totalBytes = 0L
        val seen = HashSet<String>()
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries += 1
                require(entries <= maxEntries) { "Model package contains too many files." }
                val name = normalizedName(entry.name)
                require(safeName(name)) { "Unsafe model package path: ${entry.name}" }
                require(seen.add(name.trimEnd('/'))) { "Model package contains a duplicate path: ${entry.name}" }

                val target = File(root, name).canonicalFile
                require(target.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
                    "Model package path escapes its install directory."
                }
                if (entry.isDirectory) {
                    require(target.mkdirs() || target.isDirectory) { "Could not create model package directory." }
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            require(totalBytes <= maxUncompressedBytes) {
                                "Model package exceeds the size safety limit."
                            }
                            require(totalBytes <= root.usableSpace - reserveBytes) {
                                "Not enough free storage to finish importing this model."
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        return Summary(entries, totalBytes, false)
    }

    private fun normalizedName(value: String): String = value.replace('\\', '/')

    private fun safeName(value: String): Boolean {
        if (value.isBlank() || value.startsWith('/') || value.contains(':')) return false
        if (value.contains('\u0000')) return false
        return value.trimEnd('/').split('/').none { it == ".." || it == "." || it.isBlank() }
    }
}
