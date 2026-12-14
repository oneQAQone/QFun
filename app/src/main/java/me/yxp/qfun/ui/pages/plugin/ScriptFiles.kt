package me.yxp.qfun.ui.pages.plugin

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.ui.components.molecules.*

@Composable
internal fun ScriptLogs(id: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(id) { mutableStateOf<List<Pair<String, String>>?>(null) }
    var status by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val text = entries.orEmpty().joinToString("\n\n") { (name, log) -> "$name\n$log" }
            status = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(text) }
                    "已导出"
                }.getOrDefault("无法写入所选文件")
            }
        }
    }
    LaunchedEffect(id) {
        val sources = PluginManager.plugins.filter { id == null || it.id == id }
            .map { it.name to File(it.dirPath, "error.txt") }
        entries = withContext(Dispatchers.IO) {
            sources.mapNotNull { (name, file) ->
                if (!file.isFile || file.length() == 0L) return@mapNotNull null
                name to runCatching {
                    RandomAccessFile(file, "r").use { input ->
                        val length = input.length()
                        val tail = ByteArray(minOf(16384L, length).toInt())
                        input.seek(length - tail.size)
                        input.readFully(tail)
                        tail.toString(Charsets.UTF_8).trim()
                    }
                }.getOrDefault("读取失败")
            }
        }
    }
    GlassPage {
        GroupPanel {
            GroupRow("脚本错误日志", "每个脚本最多显示最近 16 KB。导出前请检查是否包含隐私信息。")
            if (entries.isNullOrEmpty()) {
                GroupRule()
                GroupRow(if (entries == null) "正在读取…" else "暂无错误记录")
            } else {
                GroupRule()
                GroupRow("导出当前记录", status, "文本文件", action = { export.launch("QFun-log.txt") })
            }
        }
        entries.orEmpty().forEach { (name, log) ->
            var expanded by remember { mutableStateOf(false) }
            GroupPanel {
                GroupRow(name, if (expanded) log else log.take(96),
                    if (expanded) "收起" else "详情", action = { expanded = !expanded })
            }
        }
    }
}

@Composable
internal fun ScriptImport(refresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<Uri?>(null) }
    var label by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = uri
            label = "ZIP"
            status = ""
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull()
                }
                if (file == uri) label = name ?: "ZIP"
            }
        }
    }
    GlassPage {
        GroupPanel {
            GroupRow("本地脚本", label.ifBlank { "ZIP 文件，最大 32 MB" }, "选择文件", enabled = !busy, action = {
                picker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
            })
            GroupRule()
            GroupRow("仅导入可信脚本", "脚本拥有宿主进程的访问能力。同 ID 脚本将被替换，原本运行中或自动加载的脚本可能立即启动。")
        }
        GroupPanel {
            GroupRow(if (busy) "正在导入…" else "确认导入", status,
                enabled = file != null && !busy, action = {
                    val uri = file
                    if (!busy && uri != null) scope.launch {
                        busy = true
                        try {
                            val error = withContext(Dispatchers.IO) {
                                runCatching { importArchive(context, uri) }
                                    .getOrElse { "无法导入，请检查文件格式和大小" }
                            }
                            status = error ?: "导入成功"
                            if (error == null) {
                                file = null
                                refresh()
                            }
                        } finally {
                            busy = false
                        }
                    }
                })
        }
    }
}

private fun importArchive(context: Context, uri: Uri): String? {
    val archive = File.createTempFile("qfun-", ".zip", context.cacheDir)
    try {
        val buffer = ByteArray(8192)
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            archive.outputStream().use { output ->
                var bytes = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    bytes += count
                    require(bytes <= 32L * 1024 * 1024)
                    output.write(buffer, 0, count)
                }
            }
        }
        validateScriptArchive(archive)
        return PluginManager.installPluginFromZip(archive)
    } finally {
        archive.delete()
    }
}

internal fun validateScriptArchive(archive: File) {
    val buffer = ByteArray(8192)
    // Bound decompression before passing the same private copy to the existing installer.
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
        var size = 0L
        val names = mutableSetOf<String>()
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.trimEnd('/')
            require(names.size < 2048 && names.add(name))
            require(name.split('/', '\\').none { it.isBlank() || it == ".." || it == "." })
            val metadata = if (name.substringAfterLast('/') == "info.prop") java.io.ByteArrayOutputStream() else null
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                if (metadata != null) {
                    require(metadata.size() + count <= 65536)
                    metadata.write(buffer, 0, count)
                }
                size += count
                require(size <= 64L * 1024 * 1024)
            }
            if (metadata != null) {
                val props = java.util.Properties()
                metadata.toByteArray().inputStream().reader(Charsets.UTF_8).use { props.load(it) }
                val id = props.getProperty("id").orEmpty()
                require(id.matches(Regex("[a-zA-Z0-9_-][a-zA-Z0-9._-]{0,127}")))
            }
        }
        val roots = names.filter { it == "info.prop" || it.endsWith("/info.prop") }
        val root = roots.single().removeSuffix("info.prop")
        require(root + "main.java" in names)
    }
}
