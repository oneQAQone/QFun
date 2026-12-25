package me.yxp.qfun.plugin.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.net.HttpResult
import me.yxp.qfun.utils.net.HttpUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.util.Collections

object ScriptService {

    private const val API_URL = "${HttpUtils.HOST}/api/store.php"
    private const val CHECK_UPDATE_QUERY = "$API_URL?action=check_update"
    private const val DEFAULT_UPDATE_COOLDOWN_SECONDS = 30

    private val updateCache = Collections.synchronizedMap(HashMap<String, ScriptInfo?>())

    @Volatile
    private var updateCooldownUntil = 0L

    suspend fun fetchScriptList(): Result<List<ScriptInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val response = HttpUtils.getSuspend("$API_URL?action=get_uploads")

            if (response.isEmpty()) {
                return@runCatching Result.failure<List<ScriptInfo>>(
                    ScriptException("服务器响应为空")
                )
            }

            val jsonArr = JSONArray(response)
            val list = ArrayList<ScriptInfo>()

            for (i in jsonArr.length() - 1 downTo 0) {
                val item = jsonArr.getJSONObject(i)
                val info = ScriptInfo.parse(item)
                if (info.status == "approved") {
                    list.add(info)
                }
            }

            if (list.isEmpty()) {
                Result.failure(ScriptException("暂无可用脚本"))
            } else {
                Result.success(list)
            }
        }.getOrElse { e ->
            val errorMsg = when {
                e.message?.contains("timeout", true) == true -> "网络超时，请检查网络连接"
                e.message?.contains("connection", true) == true -> "网络连接失败"
                e.message?.contains("json", true) == true -> "数据格式错误"
                else -> "数据解析失败: ${e.message}"
            }
            Result.failure(ScriptException(errorMsg))
        }
    }

    suspend fun checkUpdate(
        id: String,
        version: String,
        force: Boolean = false
    ): Result<ScriptInfo?> = withContext(Dispatchers.IO) {
        val scriptId = id.trim()
        val scriptVersion = version.trim()
        if (scriptId.isEmpty()) {
            return@withContext Result.success(null)
        }

        val cacheKey = updateCacheKey(scriptId, scriptVersion)
        if (!force && updateCache.containsKey(cacheKey)) {
            return@withContext Result.success(updateCache[cacheKey])
        }
        if (System.currentTimeMillis() < updateCooldownUntil) {
            return@withContext Result.failure<ScriptInfo?>(
                ScriptCheckException("查新冷却中")
            )
        }

        val encodedId = encodeQueryValue(scriptId)
        val encodedVersion = encodeQueryValue(scriptVersion)
        val requestUrl = "$CHECK_UPDATE_QUERY&id=$encodedId&version=$encodedVersion"
        val response = HttpUtils.getWithStatus(
            requestUrl,
            mapOf("Accept" to "application/json")
        )

        if (response.code != HttpURLConnection.HTTP_OK) {
            val failure = checkFailure(response)
            if (failure.throttled) {
                val seconds = failure.retryAfterSeconds ?: DEFAULT_UPDATE_COOLDOWN_SECONDS
                updateCooldownUntil =
                    System.currentTimeMillis() + seconds.coerceAtLeast(1) * 1000L
            }
            return@withContext Result.failure(failure)
        }

        runCatching {
            val json = JSONObject(response.body)
            require(json.has("hasUpdate")) { "缺少 hasUpdate 字段" }
            if (!json.optBoolean("hasUpdate")) {
                null
            } else {
                ScriptInfo.parse(json.getJSONObject("script")).also {
                    require(it.id == scriptId) { "脚本标识不匹配" }
                }
            }
        }.fold(
            onSuccess = { script ->
                updateCache.put(cacheKey, script)
                Result.success(script)
            },
            onFailure = {
                Result.failure<ScriptInfo?>(
                    ScriptCheckException("查新结果解析失败: ${it.message}")
                )
            }
        )
    }

    fun cachedUpdate(id: String, version: String): ScriptInfo? =
        updateCache[updateCacheKey(id.trim(), version.trim())]

    fun resetUpdateCooldown() {
        updateCooldownUntil = 0L
    }

    private fun updateCacheKey(id: String, version: String): String = "$id\u0000$version"

    private fun checkFailure(response: HttpResult): ScriptCheckException = when (response.code) {
        0 -> ScriptCheckException("网络异常，无法检查更新")
        400 -> ScriptCheckException("查新参数不被接受")
        403 -> ScriptCheckException("查新访问受限")
        405 -> ScriptCheckException("查新请求方式不被支持")
        429 -> ScriptCheckException(
            message = "查新请求过于频繁",
            retryAfterSeconds = response.retryAfterSeconds,
            throttled = true
        )
        503 -> ScriptCheckException(
            message = "商店繁忙，请稍后再试",
            retryAfterSeconds = response.retryAfterSeconds,
            throttled = true
        )
        else -> ScriptCheckException("商店返回异常状态: ${response.code}")
    }

    private fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    suspend fun downloadAndInstall(script: ScriptInfo): Result<Unit> = withContext(Dispatchers.IO) {
        if (script.filename.isEmpty()) {
            return@withContext Result.failure(ScriptException("文件名无效"))
        }

        val accountDir = QQCurrentEnv.currentDir
        var tempZip: File? = null
        try {
            val cacheDir = File(accountDir, "cache")
            check(FileUtils.ensureDir(cacheDir)) { "无法创建下载目录" }
            val archive = File.createTempFile("download-", ".zip", cacheDir)
            tempZip = archive
            if (!HttpUtils.downloadSuspend(script.downloadUrl, archive.absolutePath, PluginManager.MAX_PACKAGE_BYTES)) {
                return@withContext Result.failure(ScriptException("下载请求失败或脚本包超过 256 MiB"))
            }
            if (accountDir != QQCurrentEnv.currentDir) {
                return@withContext Result.failure(ScriptException("账号已切换，已取消安装"))
            }
            val error = PluginManager.installPluginFromZip(archive, script.id)
            if (error == null) Result.success(Unit) else Result.failure(ScriptException(error))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(ScriptException("安装失败: ${e.message}"))
        } finally {
            tempZip?.delete()
        }
    }

    suspend fun uploadScript(
        id: String,
        author: String,
        desc: String,
        version: String,
        name: String,
        zipFile: File
    ): Result<UploadResult> = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.name.endsWith(".zip", true)) {
            return@withContext Result.failure(ScriptException("无效的脚本文件"))
        }

        val params = mapOf(
            "id" to id,
            "qq" to QQCurrentEnv.currentUin,
            "version" to version,
            "name" to name,
            "description" to desc,
            "author" to author
        )

        try {
            val response = HttpUtils.postMultipartSuspend(API_URL, params, "file", zipFile)
            val json = JSONObject(response)

            if (json.optBoolean("success")) {
                val result = UploadResult(
                    id = json.optString("id") ?: "",
                    status = json.optString("message")
                )
                Result.success(result)
            } else {
                val msg = json.optString("message", "上传失败")
                Result.failure(ScriptException(msg))
            }
        } catch (e: Exception) {
            Result.failure(ScriptException("响应解析错误: ${e.message}"))
        }
    }
}

class ScriptException(message: String) : Exception(message)

class ScriptCheckException(
    message: String,
    val retryAfterSeconds: Int? = null,
    val throttled: Boolean = false
) : Exception(message)
