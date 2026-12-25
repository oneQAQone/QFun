package me.yxp.qfun.plugin.loader

import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.utils.reflect.TAG
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.io.ObjectStore
import me.yxp.qfun.utils.log.PluginError
import me.yxp.qfun.utils.qq.QQCurrentEnv
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

object PluginManager {
    @Volatile
    var plugins: List<PluginInfo> = emptyList()
        private set
    @Volatile
    var autoLoadList = CopyOnWriteArrayList<String>()
        private set
    @Volatile private var autoLoadJob: Job? = null
    // Distinct from the manager lock. An account change must never wait behind script evaluation.
    private val accountLock = Any()
    @Volatile private var generation = 0L
    private val listSerializer = ListSerializer(String.serializer())

    private val pluginDir: File
        get() = File(QQCurrentEnv.currentDir, "plugin").apply { mkdirs() }

    internal const val MAX_PACKAGE_BYTES = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 8192
    private const val DEFAULT_DESC = "这是一个自动生成的示例脚本。"
    private val DEFAULT_CODE = """
        addItem("脚本设置", "openSettings");

        void openSettings(int chatType, String peerUin, String peerName) {
            Object cfg = qfun.config("settings");
            uiDialog("脚本设置")
                .toggle("enabled", "保存后显示问候", cfg.get("enabled", true))
                .input("word", "问候语", cfg.get("word", "Hello World!"), "填写问候语")
                .visibleWhen("word", "enabled", true)
                .confirm("保存", "saveSettings", false)
                .show();
        }

        void saveSettings(Map form, Object window) {
            if (form.get("enabled") && form.get("word").trim().isEmpty()) {
                window.error("word", "请填写问候语");
                return;
            }
            qfun.config("settings").putAll(form);
            window.dismiss();
            if (form.get("enabled")) qqToast(2, form.get("word"));
        }
    """.trimIndent()

    @Synchronized
    fun loadAll() {
        val old = plugins.associateBy { it.id }
        val found = linkedMapOf<String, PluginInfo>()
        val root = pluginDir
        val dirs = root.listFiles() ?: if (old.values.any { File(it.dirPath).parentFile != root }) {
            emptyArray()
        } else return
        for (dir in dirs) {
            if (!dir.isDirectory || Files.isSymbolicLink(dir.toPath())) continue
            val info = PluginInfo.fromDir(dir) ?: continue
            if (info.id in found) continue
            val existing = old[info.id]?.takeIf { it.dirPath == info.dirPath }
            existing?.copyMetadata(info)
            found[info.id] = existing ?: info
        }
        if (root != File(QQCurrentEnv.currentDir, "plugin")) return
        plugins = found.values.toList()
        old.values.filter { it !== found[it.id] }.forEach(::retire)
        autoLoadList = CopyOnWriteArrayList(ObjectStore.load("data", "AutoLoadList", listSerializer).orEmpty())
    }

    /** A failed evaluation leaves the previous session and its listeners intact. */
    fun startPlugin(plugin: PluginInfo): Boolean = synchronized(plugin) {
        val epoch = generation
        val account = QQCurrentEnv.currentDir
        if (plugin.retired || File(plugin.dirPath).parentFile != File(account, "plugin")) return false
        var next: PluginCompiler? = null
        try {
            next = PluginCompiler(plugin)
            next.prepare()
            if (epoch != generation || account != QQCurrentEnv.currentDir || !next.activate(epoch)) {
                next.stop(false)
                return false
            }
            plugin.updateFromDisk()
            true
        } catch (failure: Throwable) {
            next?.stop(false)
            if (failure !is Exception && failure !is LinkageError) throw failure
            PluginError.evalError(failure, plugin)
            false
        }
    }

    internal fun publish(compiler: PluginCompiler, expected: Long): Boolean = synchronized(accountLock) {
        if (generation != expected) return false
        compiler.info.compiler = compiler
        true
    }

    private fun current(plugin: PluginInfo): Boolean =
        File(plugin.dirPath).parentFile == File(QQCurrentEnv.currentDir, "plugin") && plugins.any { it === plugin }

    fun stopPlugin(plugin: PluginInfo) = synchronized(plugin) {
        try {
            plugin.compiler?.stop()
        } catch (e: Exception) {
            PluginError.callError(e, plugin)
        }
        Unit
    }

    fun reloadPlugin(plugin: PluginInfo): Boolean {
        val previous = plugin.compiler
        return synchronized(plugin) {
            // A concurrent reload already did this work, or a stop superseded our request.
            if (plugin.compiler !== previous) plugin.isRunning else startPlugin(plugin)
        }
    }

    private fun retire(plugin: PluginInfo) = synchronized(plugin) {
        plugin.retired = true
        stopPlugin(plugin)
    }

    @Synchronized
    fun deletePlugin(plugin: PluginInfo) {
        if (!current(plugin)) return
        retire(plugin)
        plugins = plugins.filterNot { it === plugin }
        autoLoadList.remove(plugin.id)
        FileUtils.delete(File(plugin.dirPath))
        FileUtils.delete(plugin.dataDirectory)
        saveConfig()
    }

    @Synchronized
    fun setAutoLoad(plugin: PluginInfo, isAuto: Boolean) {
        if (!current(plugin)) return
        if (isAuto) {
            autoLoadList.addIfAbsent(plugin.id)
        } else {
            autoLoadList.remove(plugin.id)
        }
        saveConfig()
    }

    @Synchronized
    fun startAutoLoadPlugins() {
        autoLoadJob?.cancel()
        val pending = plugins.filter { it.id in autoLoadList && !it.isRunning }
        if (pending.isEmpty()) return
        autoLoadJob = ModuleScope.launchIO(TAG) {
            for (plugin in pending) {
                synchronized(plugin) {
                    ensureActive()
                    if (!plugin.isRunning && plugin.id in autoLoadList) startPlugin(plugin)
                }
                yield()
            }
        }
    }

    /** Drop callbacks immediately. Waiting for a slow unload or an in-flight load belongs on IO. */
    internal fun pauseForAccountChange() {
        val sessions = synchronized(accountLock) {
            generation++
            plugins.mapNotNull { it.compiler }
        }
        autoLoadJob?.cancel()
        sessions.forEach { it.pause() }
    }

    @Synchronized
    fun stopAllPlugins() {
        autoLoadJob?.cancel()
        autoLoadJob = null
        // Also wait for a prepare() in flight, which has not published a compiler yet.
        plugins.forEach(::stopPlugin)
    }

    fun saveConfig() {
        ObjectStore.save("data", "AutoLoadList", autoLoadList.toList(), listSerializer)
    }

    fun autoStart() {
        startAutoLoadPlugins()
    }

    @Synchronized
    fun createPlugin(
        id: String,
        name: String,
        version: String,
        author: String
    ): File? {
        if (id.isBlank() || name.isBlank() || plugins.any { it.id == id }) return null
        if (listOf(id, name, version, author).any { '\n' in it || '\r' in it }) return null

        val safeFolderName = name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        if (safeFolderName == "." || safeFolderName == "..") return null
        val targetDir = try {
            FileUtils.child(pluginDir, safeFolderName)
        } catch (_: Exception) {
            return null
        }

        if (targetDir.exists()) {
            return null
        }

        if (!targetDir.mkdirs()) return null

        try {
            val propFile = File(targetDir, "info.prop")
            val propContent = """
                id=$id
                pluginName=$name
                versionCode=$version
                author=$author
            """.trimIndent()
            check(FileUtils.writeText(propFile, propContent))

            val descFile = File(targetDir, "desc.txt")
            check(FileUtils.writeText(descFile, DEFAULT_DESC))

            val mainFile = File(targetDir, "main.java")
            check(FileUtils.writeText(mainFile, DEFAULT_CODE))

            val created = requireNotNull(PluginInfo.fromDir(targetDir))
            check(created.id == id)
            plugins = plugins + created
            return targetDir
        } catch (_: Exception) {
            FileUtils.delete(targetDir)
            return null
        }
    }

    private val localFiles = setOf("config", "log.txt", "error.txt")

    internal fun zipForUpload(dir: File, target: File): Boolean = FileUtils.zip(dir, target) {
        (it.parentFile != dir || it.name !in localFiles) && !it.name.startsWith(".qfun-")
    }

    @Synchronized
    fun installPluginFromZip(zipFile: File, expectedId: String? = null): String? {
        val account = QQCurrentEnv.currentDir
        val cache = File(account, "cache")
        if (!FileUtils.ensureDir(cache)) return "无法创建临时目录"
        val temp = try {
            Files.createTempDirectory(cache.toPath(), "install-").toFile()
        } catch (_: Exception) {
            return "无法创建安装临时目录"
        }
        val staged = File(temp, "contents")
        val backup = File(temp, "previous")
        try {
            if (!FileUtils.unzip(zipFile, staged, MAX_PACKAGE_BYTES, MAX_ENTRIES)) {
                return "解压失败，请检查脚本包是否完整或超过 256 MiB、8192 项的限制"
            }
            val source = staged.listFiles()?.singleOrNull()?.takeIf { it.isDirectory } ?: staged
            val info = PluginInfo.fromDir(source) ?: return "无效的脚本包，缺少有效的 info.prop"
            if (expectedId != null && info.id != expectedId) return "脚本包 ID 与所选脚本不一致"
            if (!File(source, "main.java").isFile) return "无效的脚本包，缺少 main.java"

            val old = plugins.find { it.id == info.id }
            val root = File(account, "plugin")
            if (QQCurrentEnv.currentDir != account || (old != null && File(old.dirPath).parentFile != root)) {
                return "账号已切换，已取消安装"
            }
            if (!FileUtils.ensureDir(root)) return "无法创建脚本目录"
            val folder = if (source == staged) info.name.replace(Regex("""[\\/:*?"<>|]"""), "_") else source.name
            if (folder.isBlank() || folder == "." || folder == "..") return "脚本目录名无效"
            val target = old?.let { File(it.dirPath) } ?: FileUtils.child(root, folder).let {
                if (it.exists()) File(root, "${folder}_${temp.name}") else it
            }
            val previous = old?.let { File(target, "config") }
            if (previous?.isDirectory == true && !FileUtils.copy(previous, File(source, "config"))) {
                return "保留原配置失败，已取消更新"
            }

            val installed = old ?: info.copy(dirPath = target.absolutePath).also { it.desc = info.desc }
            synchronized(installed) {
                if (QQCurrentEnv.currentDir != account) return "账号已切换，已取消安装"
                val run = installed.isRunning || autoLoadList.contains(installed.id)
                if (old != null && !target.renameTo(backup)) return "备份旧版本失败，已取消更新"
                var moved = false
                var accepted = false
                try {
                    moved = source.renameTo(target)
                    if (!moved) return "无法写入脚本目录"
                    if (run && !startPlugin(installed)) return "脚本加载失败，已取消安装"
                    if (!run) installed.copyMetadata(info)
                    if (old == null) plugins = plugins + installed
                    accepted = true
                } finally {
                    if (accepted) {
                        FileUtils.delete(backup)
                    } else {
                        if (moved && !target.renameTo(File(temp, "failed"))) {
                            throw IllegalStateException("退回新版失败，请保留 ${temp.absolutePath}")
                        }
                        if (backup.exists() && !backup.renameTo(target)) {
                            throw IllegalStateException("请从 ${backup.absolutePath} 恢复旧版")
                        }
                    }
                }
            }
            return null
        } catch (e: Exception) {
            return "安装异常: ${e.message}"
        } finally {
            // Never erase the only remaining copy if restoring the old directory failed.
            if (!backup.exists()) FileUtils.delete(temp)
        }
    }
}