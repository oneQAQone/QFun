package me.yxp.qfun.plugin.bean

import me.yxp.qfun.plugin.loader.PluginCompiler
import me.yxp.qfun.utils.qq.HostInfo
import java.util.Base64
import java.io.File
import java.io.InputStreamReader
import java.util.Properties

data class PluginInfo(
    val id: String,
    var name: String,
    var version: String,
    var author: String,
    val dirPath: String
) {
    @Volatile
    var compiler: PluginCompiler? = null
        internal set
    val isRunning: Boolean get() = compiler != null
    // Accessed under this plugin's lifecycle lock. A queued action must not restart a removed script.
    internal var retired = false
    var desc: String = ""

    /** Runtime data must never be bundled with code, or lost during an ordinary package update. */
    internal val dataDirectory: File by lazy {
        val account = File(dirPath).parentFile?.parentFile?.name.orEmpty()
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val user = encoder.encodeToString(account.toByteArray())
        val plugin = encoder.encodeToString(id.toByteArray())
        File(HostInfo.hostContext.filesDir, "qfun/scripts/$user/$plugin")
    }

    fun updateFromDisk() {
        val dir = File(dirPath)
        runCatching { readProperties(File(dir, "info.prop")) }.getOrNull()?.let { props ->
            name = props.getProperty("pluginName", name)
            version = props.getProperty("versionCode", version)
            author = props.getProperty("author", author)
        }
        desc = readDescription(dir)
    }

    internal fun copyMetadata(from: PluginInfo) {
        name = from.name
        version = from.version
        author = from.author
        desc = from.desc
    }

    companion object {
        private fun readProperties(file: File) = Properties().apply {
            InputStreamReader(file.inputStream(), Charsets.UTF_8).use { load(it) }
        }

        private fun readDescription(dir: File) = runCatching {
            File(dir, "desc.txt").takeIf { it.isFile }?.readText().orEmpty()
        }.getOrDefault("")

        fun fromDir(dir: File): PluginInfo? {
            val propFile = File(dir, "info.prop")
            if (!propFile.isFile) return null
            val props = runCatching { readProperties(propFile) }.getOrNull() ?: return null
            val id = props.getProperty("id")?.takeIf { it.isNotBlank() } ?: return null
            return PluginInfo(
                id = id, name = props.getProperty("pluginName", "Unknown"),
                version = props.getProperty("versionCode", "1.0"),
                author = props.getProperty("author", "Unknown"), dirPath = dir.absolutePath
            ).also { it.desc = readDescription(dir) }
        }
    }
}