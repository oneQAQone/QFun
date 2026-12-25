package me.yxp.qfun.utils.io

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object FileUtils {

    fun ensureDir(dir: File): Boolean = dir.isDirectory || dir.mkdirs() || dir.isDirectory

    // Shared by script files and config. Limit locks without keeping a key for every file ever used.
    private val locks = Array(64) { Any() }

    internal fun child(root: File, name: String, allowRoot: Boolean = false): File {
        require(!File(name).isAbsolute && '\u0000' !in name) { "需要相对路径" }
        val base = root.canonicalFile
        val file = File(base, name).canonicalFile
        require((allowRoot && file == base) || file.path.startsWith(base.path + File.separator)) {
            "文件必须在当前目录内"
        }
        return file
    }

    internal fun <T> locked(file: File, action: () -> T): T =
        synchronized(locks[file.path.hashCode() and (locks.size - 1)], action)

    /** Write next to the target so a failed write leaves the previous contents intact. */
    internal fun replace(file: File, bytes: ByteArray) {
        val dir = requireNotNull(file.parentFile)
        check(ensureDir(dir)) { "无法创建目录 $dir" }
        val tmp = File.createTempFile(".qfun-", ".tmp", dir)
        try {
            FileOutputStream(tmp).use {
                it.write(bytes)
                it.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(), file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            tmp.delete()
        }
    }

    fun ensureFile(file: File): Boolean {
        if (file.exists()) return true
        return try {
            file.parentFile?.let { ensureDir(it) }
            file.createNewFile()
        } catch (_: IOException) {
            false
        }
    }

    fun writeText(file: File, text: String, append: Boolean = false): Boolean {
        if (!ensureFile(file)) return false
        return runCatching {
            if (append) {
                file.appendText(text, Charsets.UTF_8)
            } else {
                file.writeText(text, Charsets.UTF_8)
            }
            true
        }.getOrElse { false }
    }

    fun readText(file: File): String? {
        if (!file.exists()) return null
        return runCatching {
            file.readText(Charsets.UTF_8)
        }.getOrNull()
    }

    fun copy(src: File, dest: File, overwrite: Boolean = true): Boolean {
        if (!src.exists()) return false
        return runCatching {
            src.copyRecursively(dest, overwrite) { _, exception ->
                throw exception
            }
        }.getOrElse { false }
    }

    fun getDirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var size = 0L
        file.listFiles()?.forEach {
            size += getDirSize(it)
        }
        return size
    }

    fun move(src: File, dest: File, overwrite: Boolean = true): Boolean {
        if (!src.exists()) return false
        if (src.renameTo(dest)) return true
        if (copy(src, dest, overwrite)) {
            return delete(src)
        }
        return false
    }

    /** A link inside an old script directory never grants permission to delete its target. */
    fun delete(file: File): Boolean {
        if (!file.exists() && !Files.isSymbolicLink(file.toPath())) return true
        return try {
            Files.walkFileTree(file.toPath(), object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.deleteIfExists(file)
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    if (exc != null) throw exc
                    Files.deleteIfExists(dir)
                    return FileVisitResult.CONTINUE
                }
            })
            true
        } catch (_: IOException) {
            false
        }
    }

    fun clearDir(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        var success = true
        dir.listFiles()?.forEach {
            if (!it.deleteRecursively()) success = false
        }
        return success
    }

    @JvmOverloads
    fun zip(src: File, destZip: File, include: (File) -> Boolean = { true }): Boolean {
        if (!src.exists()) return false
        ensureFile(destZip)

        return runCatching {
            ZipOutputStream(destZip.outputStream().buffered()).use { zos ->
                val baseDir = src.parentFile
                src.walkTopDown().onEnter { dir ->
                    !Files.isSymbolicLink(dir.toPath()) && include(dir)
                }.forEach { file ->
                    if (file.isFile && !Files.isSymbolicLink(file.toPath()) && include(file)) {
                        val relativePath = file.relativeTo(baseDir ?: file).invariantSeparatorsPath
                        val entry = ZipEntry(relativePath)
                        zos.putNextEntry(entry)
                        file.inputStream().buffered().use { fis ->
                            fis.copyTo(zos)
                        }
                        zos.closeEntry()
                    }
                }
            }
            true
        }.getOrElse {
            delete(destZip)
            false
        }
    }

    /** Count actual decompressed bytes, including streams with no declared Content-Length. */
    internal fun copyLimited(input: InputStream, output: OutputStream, limit: Long): Long {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return total
            if (count > limit - total) throw IOException("数据超过允许的大小")
            output.write(buffer, 0, count)
            total += count
        }
    }

    @JvmOverloads
    fun unzip(
        zipFile: File, destDir: File, maxBytes: Long = Long.MAX_VALUE, maxEntries: Int = Int.MAX_VALUE
    ): Boolean {
        if (!zipFile.exists()) return false
        ensureDir(destDir)

        return runCatching {
            val destCanonicalPath = destDir.canonicalPath
            val destCanonicalPrefix = if (destCanonicalPath.endsWith(File.separator)) {
                destCanonicalPath
            } else {
                destCanonicalPath + File.separator
            }
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var remaining = maxBytes
                var count = 0
                var entry = zis.nextEntry
                while (entry != null) {
                    check(++count <= maxEntries) { "压缩包文件过多" }
                    val newFile = File(destDir, entry.name)
                    val entryCanonicalPath = newFile.canonicalPath
                    if (entryCanonicalPath != destCanonicalPath &&
                        !entryCanonicalPath.startsWith(destCanonicalPrefix)
                    ) {
                        throw SecurityException("Zip Slip vulnerability detected: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        check(zis.read() == -1) { "目录项不能包含文件内容" }
                        check(ensureDir(newFile))
                    } else {
                        newFile.parentFile?.mkdirs()
                        newFile.outputStream().buffered().use { fos ->
                            remaining -= copyLimited(zis, fos, remaining)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            true
        }.getOrElse { false }
    }
}
