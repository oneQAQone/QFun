package me.yxp.qfun.plugin.runtime

import me.yxp.qfun.utils.io.FileUtils
import java.io.File

/** Script-owned data directory. Never treat a path supplied by a message as an absolute path. */
class ScriptFiles internal constructor(private val root: File) {
    private fun file(name: String) = FileUtils.child(root, name)

    fun path(name: String): String = file(name).absolutePath
    fun exists(name: String): Boolean = file(name).exists()
    fun size(name: String): Long = FileUtils.getDirSize(file(name))
    fun readText(name: String): String = FileUtils.readText(file(name)) ?: error("无法读取文件 $name")
    fun readBytes(name: String): ByteArray = file(name).readBytes()

    fun writeText(name: String, text: String): String = writeBytes(name, text.toByteArray())
    fun writeBytes(name: String, data: ByteArray): String {
        val target = file(name)
        FileUtils.locked(target) { FileUtils.replace(target, data) }
        return target.absolutePath
    }

    fun appendText(name: String, text: String): String {
        val target = file(name)
        FileUtils.locked(target) {
            check(FileUtils.writeText(target, text, append = true)) { "无法写入文件 $name" }
        }
        return target.absolutePath
    }

    fun mkdir(name: String): String = file(name).apply { check(FileUtils.ensureDir(this)) }.absolutePath

    @JvmOverloads
    fun list(directory: String = ""): Array<String> {
        val dir = FileUtils.child(root, directory, allowRoot = true)
        return dir.list().orEmpty().sorted().toTypedArray()
    }

    fun deleteFile(name: String): Boolean {
        val target = file(name)
        return FileUtils.locked(target) { target.isFile && target.delete() }
    }
}
