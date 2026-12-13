package com.syna.voicelab.domain

import com.syna.voicelab.core.model.SafeZip
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeZipTest {
    private val root: File = Files.createTempDirectory("syna-safe-zip").toFile()

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun extractsNestedFilesInsideTheDestination() {
        val archive = zipOf("nested/file.txt" to "hello")
        val destination = File(root, "extract")
        val summary = SafeZip.extract(ByteArrayInputStream(archive), destination)
        assertEquals(1, summary.entries)
        assertEquals("hello", File(destination, "nested/file.txt").readText())
    }

    @Test fun rejectsPathTraversalDuringInspection() {
        val archive = zipOf("../escape.txt" to "nope")
        val failure = runCatching { SafeZip.inspect(ByteArrayInputStream(archive)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun rejectsPathTraversalDuringExtraction() {
        val archive = zipOf("nested/../../escape.txt" to "nope")
        val failure = runCatching {
            SafeZip.extract(ByteArrayInputStream(archive), File(root, "extract"))
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(!File(root.parentFile, "escape.txt").exists())
    }

    @Test fun rejectsWindowsStyleTraversal() {
        val archive = zipOf("..\\escape.txt" to "nope")
        val failure = runCatching { SafeZip.inspect(ByteArrayInputStream(archive)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun enforcesTheEntryLimit() {
        val archive = zipOf("one.txt" to "1", "two.txt" to "2")
        val failure = runCatching { SafeZip.inspect(ByteArrayInputStream(archive), maxEntries = 1) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun enforcesTheUncompressedSizeLimit() {
        val archive = zipOf("large.txt" to "0123456789")
        val failure = runCatching {
            SafeZip.inspect(ByteArrayInputStream(archive), maxUncompressedBytes = 4)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
