package me.yxp.qfun.utils.json

import me.yxp.qfun.utils.io.FileUtils
import org.json.JSONObject
import java.io.File

object JsonConfigUtils {

    fun putString(absoluteDir: String, configName: String, key: String, value: String) {
        putValue(absoluteDir, configName, key, value)
    }

    fun putInt(absoluteDir: String, configName: String, key: String, value: Int) {
        putValue(absoluteDir, configName, key, value)
    }

    fun putBoolean(absoluteDir: String, configName: String, key: String, value: Boolean) {
        putValue(absoluteDir, configName, key, value)
    }

    fun putLong(absoluteDir: String, configName: String, key: String, value: Long) {
        putValue(absoluteDir, configName, key, value)
    }

    fun getString(
        absoluteDir: String,
        configName: String,
        key: String,
        defaultValue: String
    ): String {
        val json = read(absoluteDir, configName)
        return json.optString(key, defaultValue)
    }

    fun getInt(absoluteDir: String, configName: String, key: String, defaultValue: Int): Int {
        val json = read(absoluteDir, configName)
        return json.optInt(key, defaultValue)
    }

    fun getBoolean(
        absoluteDir: String,
        configName: String,
        key: String,
        defaultValue: Boolean
    ): Boolean {
        val json = read(absoluteDir, configName)
        return json.optBoolean(key, defaultValue)
    }

    fun getLong(absoluteDir: String, configName: String, key: String, defaultValue: Long): Long {
        val json = read(absoluteDir, configName)
        return json.optLong(key, defaultValue)
    }

    private fun putValue(absoluteDir: String, configName: String, key: String, value: Any) {
        edit(absoluteDir, configName) { it.put(key, value) }
    }

    internal fun read(dir: String, name: String): JSONObject {
        val file = getConfigFile(dir, name)
        return FileUtils.locked(file) { readJson(file) }
    }

    internal fun <T> edit(dir: String, name: String, change: (JSONObject) -> T): T {
        val file = getConfigFile(dir, name)
        return FileUtils.locked(file) {
            val json = readJson(file)
            val result = change(json)
            FileUtils.replace(file, json.toString(4).toByteArray())
            result
        }
    }

    private fun readJson(file: File): JSONObject =
        if (file.exists()) JSONObject(file.readText()) else JSONObject()

    private fun getConfigFile(dir: String, name: String): File =
        FileUtils.child(File(dir), "$name.json")
}
