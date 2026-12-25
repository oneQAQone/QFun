package me.yxp.qfun.utils.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import me.yxp.qfun.plugin.loader.PluginManager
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

    @Test
    fun archiveBudgetsCountAllEntriesAndExpandedBytes() {
        val zip = tempFolder.newFile("budget.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            for (name in listOf("one", "two")) {
                out.putNextEntry(ZipEntry(name))
                out.write(ByteArray(4096))
                out.closeEntry()
            }
        }
        assertFalse(FileUtils.unzip(zip, tempFolder.newFolder("bytes"), 8191, 2))
        assertFalse(FileUtils.unzip(zip, tempFolder.newFolder("entries"), 8192, 1))
        assertTrue(FileUtils.unzip(zip, tempFolder.newFolder("exact"), 8192, 2))
    }

    @Test
    fun uploadOmitsRuntimeDataWhileKeepingScriptAssets() {
        val dir = tempFolder.newFolder("sample")
        for (name in listOf("main.java", "info.prop", "config/secret.json", "log.txt", "error.txt",
            ".qfun-123.tmp", "assets/icon.png", "assets/config/example.txt")) {
            File(dir, name).apply { parentFile?.mkdirs(); writeText(name) }
        }
        val zip = tempFolder.newFile("public.zip")
        assertTrue(PluginManager.zipForUpload(dir, zip))
        java.util.zip.ZipFile(zip).use { input ->
            val paths = input.entries().asSequence().map { it.name }.toSet()
            assertEquals(setOf("sample/main.java", "sample/info.prop", "sample/assets/icon.png",
                "sample/assets/config/example.txt"), paths)
        }
    }

    @Test
    fun deletionHandlesNestedFilesAndIsIdempotent() {
        val dir = tempFolder.newFolder("old")
        val keep = tempFolder.newFile("keep.txt")
        File(dir, "subfolder").mkdirs()
        File(dir, "subfolder/note.txt").writeText("old")
        assertTrue(FileUtils.delete(dir))
        assertFalse(dir.exists())
        assertTrue(FileUtils.delete(dir))
        assertTrue(keep.isFile)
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
