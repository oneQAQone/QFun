package me.yxp.qfun.utils.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.utils.io.FileUtils
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class HttpResult(
    val code: Int,
    val body: String,
    val retryAfterSeconds: Int?
)

object HttpUtils {

    const val HOST = "http://127.0.0.1"
    private const val CONNECT_TIMEOUT = 10000
    private const val READ_TIMEOUT = 15000
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"

    suspend fun getSuspend(urlString: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            runCatching { doRequest(urlString, "GET", null, headers) }.getOrDefault("")
        }

    suspend fun getWithStatus(
        urlString: String,
        headers: Map<String, String> = emptyMap()
    ): HttpResult = withContext(Dispatchers.IO) {
        runCatching { requestWithStatus(urlString, "GET", headers) }.getOrElse { HttpResult(0, "", null) }
    }

    suspend fun postSuspend(
        urlString: String,
        body: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        runCatching { doRequest(urlString, "POST", body, headers) }.getOrDefault("")
    }

    suspend fun postJsonSuspend(urlString: String, json: String): String =
        withContext(Dispatchers.IO) {
            val headers = mapOf("Content-Type" to "application/json; charset=UTF-8")
            runCatching { doRequest(urlString, "POST", json, headers) }.getOrDefault("")
        }

    suspend fun postJsonSuspend(urlString: String, json: JSONObject): String =
        postJsonSuspend(urlString, json.toString())

    suspend fun postFormSuspend(urlString: String, params: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            val body = formBody(params)
            val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded")
            runCatching { doRequest(urlString, "POST", body, headers) }.getOrDefault("")
        }

    suspend fun downloadSuspend(urlString: String, savePath: String): Boolean =
        downloadSuspend(urlString, savePath, Long.MAX_VALUE)

    internal suspend fun downloadSuspend(urlString: String, savePath: String, maxBytes: Long): Boolean =
        withContext(Dispatchers.IO) { downloadSync(urlString, savePath, maxBytes) }

    suspend fun postMultipartSuspend(
        urlString: String,
        params: Map<String, String>,
        fileFieldName: String,
        file: File
    ): String = withContext(Dispatchers.IO) {
        runCatching { doMultipartRequest(urlString, params, fileFieldName, file) }
            .getOrDefault("{\"success\":false,\"message\":\"请求失败\"}")
    }

    fun getSync(urlString: String, headers: Map<String, String> = emptyMap()): String =
        runCatching { doRequest(urlString, "GET", null, headers) }.getOrDefault("")

    fun postSync(
        urlString: String,
        body: String,
        headers: Map<String, String> = emptyMap()
    ): String =
        runCatching { doRequest(urlString, "POST", body, headers) }.getOrDefault("")

    fun postJsonSync(urlString: String, json: String): String {
        val headers = mapOf("Content-Type" to "application/json; charset=UTF-8")
        return postSync(urlString, json, headers)
    }

    fun postJsonSync(urlString: String, json: JSONObject): String =
        postJsonSync(urlString, json.toString())

    fun postFormSync(urlString: String, params: Map<String, String>): String {
        val body = formBody(params)
        val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded")
        return postSync(urlString, body, headers)
    }

    fun downloadSync(urlString: String, savePath: String): Boolean =
        downloadSync(urlString, savePath, Long.MAX_VALUE)

    private fun downloadSync(urlString: String, savePath: String, maxBytes: Long): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("User-Agent", USER_AGENT)
                instanceFollowRedirects = true
                doInput = true
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val file = File(savePath)
                file.parentFile?.takeIf { !it.exists() }?.mkdirs()
                connection.inputStream.use { input ->
                    FileOutputStream(file).use { output ->
                        FileUtils.copyLimited(input, output, maxBytes)
                    }
                }
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    fun postMultipartSync(
        urlString: String,
        params: Map<String, String>,
        fileFieldName: String,
        file: File
    ): String = runCatching { doMultipartRequest(urlString, params, fileFieldName, file) }
        .getOrDefault("{\"success\":false,\"message\":\"请求失败\"}")

    private fun doMultipartRequest(
        urlString: String,
        params: Map<String, String>,
        fileFieldName: String,
        file: File
    ): String {
        val boundary = "----WebKitFormBoundary${System.currentTimeMillis()}"
        val connection = URL(urlString).openConnection() as HttpURLConnection
        try {
            connection.apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
                doOutput = true
                doInput = true
            }
            connection.outputStream.use { os ->
                params.forEach { (key, value) ->
                    os.write("--$boundary\r\n".toByteArray())
                    os.write("Content-Disposition: form-data; name=\"$key\"\r\n".toByteArray())
                    os.write("\r\n".toByteArray())
                    os.write("$value\r\n".toByteArray())
                }
                os.write("--$boundary\r\n".toByteArray())
                os.write("Content-Disposition: form-data; name=\"$fileFieldName\"; filename=\"${file.name}\"\r\n".toByteArray())
                os.write("Content-Type: application/zip\r\n".toByteArray())
                os.write("\r\n".toByteArray())
                file.inputStream().use { fis -> fis.copyTo(os) }
                os.write("\r\n".toByteArray())
                os.write("--$boundary--\r\n".toByteArray())
                os.flush()
            }
            val responseCode = connection.responseCode
            val stream =
                if (responseCode in 200..299) connection.inputStream else connection.errorStream
            return stream?.bufferedReader()?.use { it.readText() }
                ?: "{\"success\":false,\"message\":\"请求失败: $responseCode\"}"
        } finally {
            connection.disconnect()
        }
    }

    internal fun formBody(params: Map<String, String>): String =
        params.entries.joinToString("&") {
            "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
        }

    /** Shared transport. Script calls set a body limit and receive redirects as ordinary responses. */
    internal fun requestWithStatus(
        urlString: String,
        method: String,
        headers: Map<String, String>,
        body: String? = null,
        maxBytes: Long? = null,
        followRedirects: Boolean = true
    ): HttpResult {
        val conn = URL(urlString).openConnection() as HttpURLConnection
        try {
            conn.apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("User-Agent", USER_AGENT)
                instanceFollowRedirects = followRedirects
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.use { input ->
                if (maxBytes == null) {
                    input.bufferedReader().use(BufferedReader::readText)
                } else {
                    val buffer = ByteArrayOutputStream()
                    FileUtils.copyLimited(input, buffer, maxBytes)
                    buffer.toString("UTF-8")
                }
            }.orEmpty()
            return HttpResult(code, response, conn.retryAfterSeconds())
        } finally {
            conn.disconnect()
        }
    }

    private fun HttpURLConnection.retryAfterSeconds(): Int? =
        getHeaderField("Retry-After")?.trim()?.toIntOrNull()

    private fun doRequest(
        urlString: String, method: String, body: String?, headers: Map<String, String>
    ): String = requestWithStatus(urlString, method, headers, body).body
}
