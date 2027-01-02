package me.yxp.qfun.utils.log

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.qq.HostInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

object LogExportManager {
    private const val EXPORT_DIRECTORY_NAME = "qfun_log_exports"
    private const val MAX_ARCHIVES = 3
    private const val STALE_TEMP_RETENTION_MILLIS = 24 * 60 * 60 * 1000L
    private const val LOGCAT_TIMEOUT_SECONDS = 10L
    private val logcatTags = listOf("QFun", "QFunZygisk", "QFunHook", "QFun-Zygisk")
    private val logFileNames = setOf("log.txt", "error.txt", "error_log.txt", "environment_info.txt")

    suspend fun createArchive(context: Context): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val moduleDataPath = HostInfo.moduleDataPath.takeIf { it.isNotBlank() }
                ?: error("QFun 数据目录未初始化")
            val exportDirectory = File(context.cacheDir, EXPORT_DIRECTORY_NAME)
            if (!FileUtils.ensureDir(exportDirectory)) error("无法创建日志导出目录")
            cleanupArchives(exportDirectory)

            val exportId = buildString {
                append(SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date()))
                append("_")
                append(UUID.randomUUID())
            }
            val root = File(exportDirectory, "tmp_$exportId")
            val archive = File(exportDirectory, "QFun_logs_$exportId.zip")
            var archiveReady = false

            try {
                FileUtils.delete(root)
                FileUtils.delete(archive)
                if (!FileUtils.ensureDir(root)) error("无法创建日志临时目录")
                copySelected(File(moduleDataPath), File(root, "qfun"))
                if (!FileUtils.writeText(File(root, "logcat.txt"), captureLogcat(context.cacheDir))) {
                    error("无法写入 logcat")
                }
                if (!FileUtils.zip(root, archive)) error("无法创建日志压缩包")
                archiveReady = true
                cleanupArchives(exportDirectory)
                archive
            } finally {
                FileUtils.delete(root)
                if (!archiveReady) FileUtils.delete(archive)
            }
        }
    }

    private fun cleanupArchives(exportDirectory: File) {
        val now = System.currentTimeMillis()
        exportDirectory.listFiles()?.forEach { file ->
            if (file.isDirectory &&
                file.name.startsWith("tmp_") &&
                now - file.lastModified() > STALE_TEMP_RETENTION_MILLIS
            ) {
                FileUtils.delete(file)
            }
        }
        exportDirectory.listFiles { file ->
            file.isFile && file.name.startsWith("QFun_logs_")
        }?.sortedByDescending { it.lastModified() }?.drop(MAX_ARCHIVES - 1)?.forEach(FileUtils::delete)
    }

    private fun copySelected(source: File, target: File) {
        if (!source.isDirectory) return
        source.walkTopDown()
            .onEnter { directory -> !isPluginDirectory(directory) }
            .filter { it.isFile && shouldInclude(it, source) }
            .forEach { file ->
                val destination = File(target, file.relativeTo(source).path)
                destination.parentFile?.mkdirs()
                file.copyTo(destination, true)
            }
    }

    private fun isPluginDirectory(directory: File): Boolean {
        val name = directory.name.lowercase(Locale.ROOT)
        if (name == "plugin" || name == "plugins") return true
        return directory.parentFile?.name == "cache" &&
            (name.startsWith("temp_install_") || name.startsWith("config_backup_"))
    }

    private fun shouldInclude(file: File, root: File): Boolean {
        val relative = file.relativeTo(root).path.lowercase(Locale.ROOT)
        val fileName = file.name.lowercase(Locale.ROOT)
        val directoryName = relative.split(File.separatorChar).firstOrNull {
            it == "log" || it == "logs" || it == "crash"
        }
        val knownLogFile = fileName in logFileNames ||
            fileName.endsWith(".log") ||
            fileName.endsWith("_log")
        val textLogFile = directoryName in setOf("log", "logs") &&
            file.extension.lowercase(Locale.ROOT) in setOf("log", "txt")
        val crashArchive = directoryName == "crash" &&
            fileName.startsWith("crash_") &&
            fileName.endsWith(".zip")
        return knownLogFile || textLogFile || crashArchive
    }

    private fun captureLogcat(cacheDirectory: File): String {
        val outputFile = File.createTempFile("qfun_logcat_", ".txt", cacheDirectory)
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime")
            .redirectErrorStream(true)
            .redirectOutput(outputFile)
            .start()
        try {
            if (!process.waitFor(LOGCAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("Logcat capture timed out")
            }
            if (process.exitValue() != 0) error("Logcat capture failed")
            return outputFile.useLines { lines ->
                lines.filter { line -> logcatTags.any(line::contains) }.joinToString("\n")
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
            FileUtils.delete(outputFile)
        }
    }
}
