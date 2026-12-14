package me.yxp.qfun.ui.pages.plugin

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScriptNavigationTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun nestedPagesReturnToSelectedScript() {
        val route = ScriptRoute()
        route.open("detail", "test")
        for (page in listOf("access", "logs")) {
            route.open(page, "test")
            route.back()
            check(route.id == "test" && route.page == "detail")
        }
        route.back()
        check(route.page == "local" && route.id == null)
    }

    @Test
    fun archiveMustHaveMetadataAndMatchingEntryPoint() {
        fun checkZip(root: String, id: String, script: Boolean, ok: Boolean) {
            val file = temp.newFile()
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry(root + "info.prop"))
                zip.write("id=$id".toByteArray())
                zip.closeEntry()
                if (script) {
                    zip.putNextEntry(ZipEntry(root + "main.java"))
                    zip.closeEntry()
                }
            }
            check(runCatching { validateScriptArchive(file) }.isSuccess == ok)
        }
        checkZip("", "abc", true, true)
        checkZip("demo/", "test.1", true, true)
        checkZip("demo/", "", true, false)
        checkZip("demo/", "abc", false, false)
        checkZip("../", "abc", true, false)
    }
}
