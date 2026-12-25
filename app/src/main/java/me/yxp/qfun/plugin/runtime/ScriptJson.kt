package me.yxp.qfun.plugin.runtime

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.lang.reflect.Array as JavaArray

/** One representation for HTTP, configuration and script values. Android's org.json does the parsing. */
object ScriptJson {
    fun parse(text: String): Any? {
        val input = JSONTokener(text)
        val decoded = decode(input.nextValue())
        require(input.nextClean() == '\u0000') { "JSON 后存在多余内容" }
        return decoded
    }

    fun stringify(value: Any?): String = when (val encoded = encode(value)) {
        is String -> JSONObject.quote(encoded)
        else -> encoded.toString()
    }

    internal fun encode(value: Any?, depth: Int = 0): Any {
        require(depth <= 64) { "JSON 嵌套过深或存在循环引用" }
        return when (value) {
            null -> JSONObject.NULL
            is String, is Boolean, is Int, is Long -> value
            is Short, is Byte -> (value as Number).toInt()
            is Double, is Float -> (value as Number).toDouble().also { require(it.isFinite()) }
            is Map<*, *> -> JSONObject().apply {
                for ((key, item) in value) {
                    require(key is String) { "JSON 对象的键必须是字符串" }
                    put(key, encode(item, depth + 1))
                }
            }
            is Iterable<*> -> JSONArray().apply { value.forEach { put(encode(it, depth + 1)) } }
            else -> {
                require(value.javaClass.isArray) { "JSON 不支持 ${value.javaClass.simpleName}" }
                JSONArray().apply {
                    repeat(JavaArray.getLength(value)) { put(encode(JavaArray.get(value, it), depth + 1)) }
                }
            }
        }
    }

    internal fun decodeObject(json: JSONObject, depth: Int = 0): Map<String, Any?> =
        json.keys().asSequence().associateWith { key -> decode(json.opt(key), depth + 1) }

    internal fun decode(value: Any?, depth: Int = 0): Any? {
        require(depth <= 64) { "JSON 嵌套过深" }
        return when {
            value === JSONObject.NULL -> null
            value is JSONObject -> decodeObject(value, depth)
            value is JSONArray -> List(value.length()) { decode(value.opt(it), depth + 1) }
            value is Number && value !is Int && value !is Long -> value.toDouble()
            else -> value
        }
    }
}
