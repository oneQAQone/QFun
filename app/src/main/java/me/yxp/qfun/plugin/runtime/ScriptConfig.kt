package me.yxp.qfun.plugin.runtime

import me.yxp.qfun.utils.json.JsonConfigUtils

/** Reads and merges the same config/name.json files as the legacy getters. */
class ScriptConfig internal constructor(private val dir: String, private val name: String) {
    init { require(name.isNotBlank()) { "配置名不能为空" } }

    private fun read() = JsonConfigUtils.read(dir, name)

    fun contains(key: String) = read().has(key)

    fun keys(): Array<String> = read().keys().asSequence().sorted().toList().toTypedArray()

    fun get(key: String): Any? = ScriptJson.decode(read().opt(key))

    fun get(key: String, fallback: Any): Any = get(key) ?: fallback

    fun all(): Map<String, Any?> = ScriptJson.decodeObject(read())

    fun put(key: String, value: Any?) = putAll(mapOf(key to value))

    /** Apply a complete form as one read/modify/write, preserving all unrelated keys. */
    fun putAll(values: Map<String, *>): ScriptConfig = apply {
        val encoded = values.mapValues { ScriptJson.encode(it.value) }
        JsonConfigUtils.edit(dir, name) { json ->
            for ((key, value) in encoded) json.put(key, value)
        }
    }

    fun remove(key: String): Boolean = JsonConfigUtils.edit(dir, name) { it.remove(key) != null }

    @JvmOverloads
    fun increment(key: String, delta: Long = 1): Long = JsonConfigUtils.edit(dir, name) { json ->
        val old = json.opt(key)
        require(old == null || old is Int || old is Long) { "$key 不是整数" }
        val next = Math.addExact((old as? Number)?.toLong() ?: 0L, delta)
        json.put(key, next)
        next
    }
}
