package me.yxp.qfun.utils.json

import android.util.LruCache
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime

object JsonConfigUtils {
    private const val MAX_FILE_BYTES = 256 * 1024L
    private const val CACHE_BYTES = 2 * 1024 * 1024
    private val locks = Array(64) { Any() }

    private class CachedConfig(val modified: FileTime, val length: Long, val json: JSONObject)

    private val cache = object : LruCache<String, CachedConfig>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: CachedConfig) = value.length.toInt().coerceAtLeast(16 * 1024)
    }

    fun clearDirectory(absoluteDir: String) {
        val prefix = File(absoluteDir).absolutePath + File.separator
        for (path in cache.snapshot().keys) {
            if (path.startsWith(prefix)) cache.remove(path)
        }
    }

    fun clearAll() = cache.evictAll()

    fun putString(absoluteDir: String, configName: String, key: String, value: String) =
        putValue(absoluteDir, configName, key, value)

    fun putInt(absoluteDir: String, configName: String, key: String, value: Int) =
        putValue(absoluteDir, configName, key, value)

    fun putBoolean(absoluteDir: String, configName: String, key: String, value: Boolean) =
        putValue(absoluteDir, configName, key, value)

    fun putLong(absoluteDir: String, configName: String, key: String, value: Long) =
        putValue(absoluteDir, configName, key, value)

    fun getString(absoluteDir: String, configName: String, key: String, defaultValue: String): String =
        withConfig(absoluteDir, configName) { _, json -> json.optString(key, defaultValue) }

    fun getInt(absoluteDir: String, configName: String, key: String, defaultValue: Int): Int =
        withConfig(absoluteDir, configName) { _, json -> json.optInt(key, defaultValue) }

    fun getBoolean(absoluteDir: String, configName: String, key: String, defaultValue: Boolean): Boolean =
        withConfig(absoluteDir, configName) { _, json -> json.optBoolean(key, defaultValue) }

    fun getLong(absoluteDir: String, configName: String, key: String, defaultValue: Long): Long =
        withConfig(absoluteDir, configName) { _, json -> json.optLong(key, defaultValue) }

    private inline fun <T> withConfig(dir: String, name: String, block: (File, JSONObject) -> T): T {
        val file = File(dir, "$name.json").absoluteFile
        val hash = file.path.hashCode()
        return synchronized(locks[(hash xor (hash ushr 16)) and (locks.size - 1)]) {
            block(file, loadConfig(file))
        }
    }

    private fun putValue(dir: String, name: String, key: String, value: Any) {
        withConfig(dir, name) { file, json ->
            if (json.opt(key) == value) return@withConfig
            cache.remove(file.path)
            json.put(key, value)
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            file.writeText(json.toString(4))
            remember(file, Files.readAttributes(file.toPath(), BasicFileAttributes::class.java), json)
        }
    }

    private fun loadConfig(file: File): JSONObject {
        val cached = cache.get(file.path)
        if (cached == null && !file.exists()) return JSONObject()
        val attributes = try {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        } catch (_: NoSuchFileException) {
            cache.remove(file.path)
            return JSONObject()
        }
        if (cached != null && cached.modified == attributes.lastModifiedTime() && cached.length == attributes.size()) {
            return cached.json
        }
        cache.remove(file.path)
        return JSONObject(file.readText()).also { remember(file, attributes, it) }
    }

    private fun remember(file: File, attributes: BasicFileAttributes, json: JSONObject) {
        if (attributes.size() <= MAX_FILE_BYTES) {
            cache.put(file.path, CachedConfig(attributes.lastModifiedTime(), attributes.size(), json))
        }
    }
}
