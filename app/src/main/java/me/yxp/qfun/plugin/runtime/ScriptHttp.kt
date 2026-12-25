package me.yxp.qfun.plugin.runtime

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import me.yxp.qfun.utils.net.HttpUtils
import java.net.URI

/** Text requests use the module transport and the same cancellation and name rules as qfun.tasks. */
class ScriptHttp internal constructor(private val runtime: ScriptRuntime) {
    class Response internal constructor(
        @JvmField val code: Int,
        @JvmField val body: String,
        @JvmField val retryAfterSeconds: Int?,
        @JvmField val error: String?
    ) {
        fun ok(): Boolean = code in 200..299
        fun json(): Any? = ScriptJson.parse(body)
    }

    companion object {
        private const val MAX_BYTES = 2L * 1024 * 1024
        // Bound blocking network calls across scripts. Slow servers must not occupy the callback lane.
        private val network = Dispatchers.IO.limitedParallelism(4)
    }

    @JvmOverloads
    fun get(id: String, url: String, callback: String, headers: Map<String, String> = emptyMap()) =
        send(id, url, callback, headers, null, null)

    @JvmOverloads
    fun postJson(
        id: String, url: String, value: Any?, callback: String, headers: Map<String, String> = emptyMap()
    ) = send(id, url, callback, headers, ScriptJson.stringify(value), "application/json; charset=UTF-8")

    @JvmOverloads
    fun postForm(
        id: String, url: String, values: Map<String, String>, callback: String,
        headers: Map<String, String> = emptyMap()
    ) = send(id, url, callback, headers, HttpUtils.formBody(values), "application/x-www-form-urlencoded")

    private fun send(
        id: String, url: String, callback: String, headers: Map<String, String>, body: String?, type: String?
    ) {
        val uri = URI(url)
        require((uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            !uri.host.isNullOrBlank() && uri.userInfo == null) { "需要不含用户信息的 HTTP(S) 地址" }
        require(callback.isNotBlank()) { "请指定请求回调" }
        require(body == null || body.toByteArray().size <= MAX_BYTES) { "请求正文超过 2 MiB" }
        val snapshot = headers.toMutableMap()
        for ((name, value) in snapshot) {
            require(name.isNotBlank() && name.all { it in '!'..'~' && it != ':' } &&
                value.none { it == '\r' || it == '\n' || it == '\u0000' }) { "请求头无效" }
        }
        if (type != null && snapshot.keys.none { it.equals("Content-Type", true) }) {
            snapshot["Content-Type"] = type
        }
        runtime.tasks.submit(id) {
            val response = try {
                val result = runInterruptible(network) {
                    HttpUtils.requestWithStatus(
                        url, if (body == null) "GET" else "POST", snapshot, body,
                        maxBytes = MAX_BYTES, followRedirects = false
                    )
                }
                Response(result.code, result.body, result.retryAfterSeconds, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Do not copy a URL, query or private response into an error notification.
                Response(0, "", null, e.javaClass.simpleName)
            }
            ensureActive()
            runtime.call(callback, response, id)
        }
    }
}
