package me.yxp.qfun.utils.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileUtilsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun zipAndUnzipRoundTripsNestedDirectory() {
        val sourceDir = tempFolder.newFolder("plugin_src")
        val nestedDir = File(sourceDir, "nested").apply { mkdirs() }
        File(sourceDir, "main.java").writeText("log(\"ok\");", Charsets.UTF_8)
        File(nestedDir, "info.prop").writeText("id=demo", Charsets.UTF_8)

        val zipFile = File(tempFolder.root, "bundle.zip")
        assertTrue(FileUtils.zip(sourceDir, zipFile))

        val extractDir = tempFolder.newFolder("extract_ok")
        assertTrue(FileUtils.unzip(zipFile, extractDir))

        assertEquals(
            "log(\"ok\");",
            File(extractDir, "plugin_src/main.java").readText(Charsets.UTF_8)
        )
        assertEquals(
            "id=demo",
            File(extractDir, "plugin_src/nested/info.prop").readText(Charsets.UTF_8)
        )
    }

    @Test
    fun unzipRejectsParentDirectoryTraversal() {
        val zipFile = createCraftedZip("../escaped.txt", "malicious")
        val extractDir = tempFolder.newFolder("extract_target")

        assertFalse(FileUtils.unzip(zipFile, extractDir))
        assertFalse(File(tempFolder.root, "escaped.txt").exists())
    }

    @Test
    fun unzipRejectsSiblingPrefixTraversal() {
        val extractDir = tempFolder.newFolder("extract")
        val siblingTarget = File(tempFolder.root, "extract_evil/pwn.txt")
        val zipFile = createCraftedZip("../extract_evil/pwn.txt", "malicious")

        assertFalse(FileUtils.unzip(zipFile, extractDir))
        assertFalse(siblingTarget.exists())
    }

    private fun createCraftedZip(entryName: String, content: String): File {
        val zipFile = File(tempFolder.root, "crafted_${System.nanoTime()}.zip")
        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            zos.putNextEntry(ZipEntry(entryName))
            zos.write(content.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return zipFile
    }
}
