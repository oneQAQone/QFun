package me.yxp.qfun.ui.feature.plugin

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.plugin.net.ScriptInfo
import me.yxp.qfun.plugin.net.ScriptService
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

enum class LocalPluginFilter(val label: String) {
    All("全部"),
    Running("运行中"),
    Updatable("可更新")
}

@Immutable
sealed interface PluginRoute {
    data object Browser : PluginRoute
    data object Manage : PluginRoute
    data object UiTuning : PluginRoute
}

@Immutable
data class LocalPluginUi(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val isRunning: Boolean,
    val isAutoLoad: Boolean,
    val hasUpdate: Boolean = false
)

sealed interface PluginInstallState {
    data object Install : PluginInstallState
    data object Update : PluginInstallState
    data object Installed : PluginInstallState
    data object Downloading : PluginInstallState
}

@Immutable
data class OnlinePluginUi(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val downloads: Int,
    val uploadTime: String,
    val installState: PluginInstallState
)

sealed interface OnlinePluginListState {
    data object Loading : OnlinePluginListState
    data class Success(val items: List<OnlinePluginUi>) : OnlinePluginListState
    data class Error(val message: String) : OnlinePluginListState
}

sealed interface PluginOverlay {
    data object CreatePlugin : PluginOverlay
    data class CreatedSuccess(val path: String) : PluginOverlay
    data class ConfirmDelete(val pluginId: String) : PluginOverlay
    data class ConfirmUpload(val pluginId: String) : PluginOverlay
    data class ConfirmUpdate(val pluginId: String, val message: String) : PluginOverlay
}

class PluginViewModel : ViewModel() {

    var localPlugins by mutableStateOf<List<LocalPluginUi>>(emptyList())
        private set

    var activeOverlay by mutableStateOf<PluginOverlay?>(null)
        private set

    var isLocalRefreshing by mutableStateOf(false)
        private set

    var isOnlineRefreshing by mutableStateOf(false)
        private set

    var searchQuery by mutableStateOf("")
    var localFilter by mutableStateOf(LocalPluginFilter.All)

    var customIconVersion by mutableIntStateOf(0)
        private set

    private var updateCheckJob: Job? = null
    private var rawOnlineScripts by mutableStateOf<List<ScriptInfo>>(emptyList())
    private var onlineFetchError by mutableStateOf<String?>(null)
    private var downloadingPlugins by mutableStateOf<Set<String>>(emptySet())
    private val scriptList = mutableListOf<ScriptInfo>()

    private val onlineListState by derivedStateOf {
        if (rawOnlineScripts.isEmpty()) {
            return@derivedStateOf onlineFetchError?.let { OnlinePluginListState.Error(it) }
                ?: OnlinePluginListState.Loading
        }
        val mapped = rawOnlineScripts.map { script ->
            val local = localPlugins.find { it.id == script.id }
            val state = when {
                script.id in downloadingPlugins -> PluginInstallState.Downloading
                local == null -> PluginInstallState.Install
                script.version != local.version -> PluginInstallState.Update
                else -> PluginInstallState.Installed
            }
            OnlinePluginUi(
                id = script.id,
                name = script.name,
                version = script.version,
                author = script.author,
                description = script.description,
                downloads = script.downloads,
                uploadTime = script.uploadTime,
                installState = state
            )
        }
        OnlinePluginListState.Success(mapped)
    }

    val filteredLocalPlugins by derivedStateOf {
        localPlugins
            .filter {
                when (localFilter) {
                    LocalPluginFilter.All -> true
                    LocalPluginFilter.Running -> it.isRunning
                    LocalPluginFilter.Updatable -> it.hasUpdate
                }
            }
            .filter {
                searchQuery.isEmpty() ||
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.author.contains(searchQuery, ignoreCase = true) ||
                    it.description.contains(searchQuery, ignoreCase = true)
            }
    }

    val filteredOnlineState by derivedStateOf {
        val current = onlineListState
        if (current !is OnlinePluginListState.Success) {
            current
        } else {
            val list = current.items.filter {
                searchQuery.isEmpty() ||
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.author.contains(searchQuery, ignoreCase = true) ||
                    it.description.contains(searchQuery, ignoreCase = true)
            }
            OnlinePluginListState.Success(list)
        }
    }

    init {
        PluginManager.loadAll()
        refreshLocalPlugins()
        fetchOnlinePlugins()
        startUpdateChecks(force = false)
    }

    override fun onCleared() {
        ScriptService.resetUpdateCooldown()
        super.onCleared()
    }

    fun dismissOverlay() {
        activeOverlay = null
    }

    fun showCreateDialog() {
        activeOverlay = PluginOverlay.CreatePlugin
    }

    fun showDeleteConfirm(id: String) {
        activeOverlay = PluginOverlay.ConfirmDelete(id)
    }

    fun showUploadConfirm(id: String) {
        activeOverlay = PluginOverlay.ConfirmUpload(id)
    }

    fun showUpdateConfirm(id: String) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        val update = ScriptService.cachedUpdate(plugin.id, plugin.version)
            ?.takeIf { it.isUpdatableFor(plugin) } ?: return
        val message = "本地版本 ${plugin.version} → 在线版本 ${update.version}\n\n" +
            "将下载并覆盖安装，本地修改可能丢失"
        activeOverlay = PluginOverlay.ConfirmUpdate(id, message)
    }

    fun createPlugin(id: String, name: String, version: String, author: String) {
        val file = PluginManager.createPlugin(id, name, version, author)
        if (file != null) {
            refreshLocalPlugins()
            activeOverlay = PluginOverlay.CreatedSuccess(file.absolutePath)
        } else {
            Toasts.qqToast(1, "创建失败: ID 重复或文件夹已存在")
        }
    }

    fun confirmDelete(id: String) {
        activeOverlay = null
        PluginManager.plugins.find { it.id == id }?.let { plugin ->
            PluginManager.deletePlugin(plugin)
            refreshLocalPlugins()
        }
    }

    fun confirmUpload(id: String) {
        activeOverlay = null
        uploadPlugin(id)
    }

    fun confirmUpdate(id: String) {
        activeOverlay = null
        installUpdate(id)
    }

    fun reloadLocalPlugins() {
        if (isLocalRefreshing) return
        isLocalRefreshing = true
        viewModelScope.launch(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            PluginManager.loadAll()
            val diff = System.currentTimeMillis() - start
            if (diff < 500L) delay((500L - diff).milliseconds)
            withContext(Dispatchers.Main) {
                refreshLocalPlugins()
                isLocalRefreshing = false
            }
            startUpdateChecks(force = true)
            Toasts.qqToast(2, "刷新成功")
        }
    }

    fun reloadOnlinePlugins() {
        if (isOnlineRefreshing) return
        isOnlineRefreshing = true
        onlineFetchError = null
        viewModelScope.launch(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                withTimeout(10_000L.milliseconds) {
                    ScriptService.fetchScriptList().fold(
                        onSuccess = { list ->
                            scriptList.clear()
                            scriptList.addAll(list)
                            rawOnlineScripts = list
                            Toasts.qqToast(2, "刷新成功")
                        },
                        onFailure = { e ->
                            onlineFetchError = e.message ?: "刷新失败"
                            Toasts.qqToast(1, e.message ?: "刷新失败")
                        }
                    )
                }
            } catch (_: TimeoutCancellationException) {
                onlineFetchError = "请求超时"
                Toasts.qqToast(1, "请求超时")
            } finally {
                val diff = System.currentTimeMillis() - start
                if (diff < 500L) delay((500L - diff).milliseconds)
                isOnlineRefreshing = false
            }
        }
    }

    fun togglePluginRun(id: String, run: Boolean) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        if (run) {
            if (PluginManager.startPlugin(plugin)) refreshLocalPlugins()
        } else {
            PluginManager.stopPlugin(plugin)
            refreshLocalPlugins()
        }
    }

    fun togglePluginAutoLoad(id: String, autoLoad: Boolean) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        PluginManager.setAutoLoad(plugin, autoLoad)
        refreshLocalPlugins()
    }

    fun reloadPlugin(id: String) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        if (PluginManager.reloadPlugin(plugin)) {
            refreshLocalPlugins()
            Toasts.qqToast(2, "重载成功")
        }
    }

    fun downloadPlugin(id: String) {
        val script = scriptList.find { it.id == id } ?: return
        if (id in downloadingPlugins) return
        downloadingPlugins = downloadingPlugins + id
        Toasts.qqToast(0, "开始下载: ${script.name}")

        viewModelScope.launch(Dispatchers.IO) {
            ScriptService.downloadAndInstall(script).fold(
                onSuccess = {
                    downloadingPlugins = downloadingPlugins - id
                    Toasts.qqToast(2, "安装成功")
                    withContext(Dispatchers.Main) { refreshLocalPlugins() }
                    startUpdateChecks(force = true)
                },
                onFailure = { e ->
                    downloadingPlugins = downloadingPlugins - id
                    Toasts.qqToast(1, e.message ?: "安装失败")
                }
            )
        }
    }

    fun handleIconSelection(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                val targetFile = File("${QQCurrentEnv.currentDir}data/plugin")
                FileUtils.ensureFile(targetFile)
                inputStream?.use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                }
                withContext(Dispatchers.Main) { customIconVersion += 1 }
                Toasts.qqToast(2, "悬浮图标已更新，下次显示生效")
            }.onFailure {
                Toasts.qqToast(1, "图标设置失败: ${it.message}")
            }
        }
    }

    private fun refreshLocalPlugins() {
        publishLocalPlugins { plugin -> ScriptService.cachedUpdate(plugin.id, plugin.version) }
    }

    private fun publishLocalPlugins(resolveUpdate: (PluginInfo) -> ScriptInfo?) {
        localPlugins = PluginManager.plugins.map { plugin ->
            val update = resolveUpdate(plugin)?.takeIf { it.isUpdatableFor(plugin) }
            LocalPluginUi(
                id = plugin.id,
                name = plugin.name,
                version = plugin.version,
                author = plugin.author,
                description = plugin.desc,
                isRunning = plugin.isRunning,
                isAutoLoad = PluginManager.autoLoadList.contains(plugin.id),
                hasUpdate = update != null
            )
        }
    }

    private fun startUpdateChecks(force: Boolean) {
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch(Dispatchers.IO) {
            val targets = PluginManager.plugins.distinctBy { it.id }.map { it.id to it.version }
            if (targets.isEmpty()) return@launch

            val permits = Semaphore(MAX_PARALLEL_UPDATE_CHECKS)
            val results = HashMap<String, ScriptInfo?>()
            targets.forEach { (id, version) ->
                ScriptService.cachedUpdate(id, version)?.let { results[id] = it }
            }

            coroutineScope {
                targets.forEach { (id, version) ->
                    launch {
                        val script = permits.withPermit {
                            ScriptService.checkUpdate(id, version, force).getOrNull()
                        }
                        val snapshot = synchronized(results) {
                            results[id] = script
                            results.toMap()
                        }
                        withContext(Dispatchers.Main) {
                            publishLocalPlugins { snapshot[it.id] }
                        }
                    }
                }
            }
        }
    }

    private fun ScriptInfo.isUpdatableFor(plugin: PluginInfo): Boolean =
        id == plugin.id && version.trim() != plugin.version.trim() && hasArtifact

    private fun installUpdate(id: String) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        val update = ScriptService.cachedUpdate(plugin.id, plugin.version) ?: return
        if (id in downloadingPlugins) return
        downloadingPlugins = downloadingPlugins + id
        Toasts.qqToast(0, "开始更新: ${update.name}")

        viewModelScope.launch(Dispatchers.IO) {
            ScriptService.downloadAndInstall(update).fold(
                onSuccess = {
                    downloadingPlugins = downloadingPlugins - id
                    Toasts.qqToast(2, "更新成功")
                    withContext(Dispatchers.Main) { refreshLocalPlugins() }
                    startUpdateChecks(force = true)
                },
                onFailure = { e ->
                    downloadingPlugins = downloadingPlugins - id
                    Toasts.qqToast(1, e.message ?: "更新失败")
                }
            )
        }
    }

    private fun uploadPlugin(id: String) {
        val plugin = PluginManager.plugins.find { it.id == id } ?: return
        val scriptZip = File(QQCurrentEnv.currentDir + "cache", "${plugin.name}.zip")
        if (!FileUtils.zip(File(plugin.dirPath), scriptZip)) {
            Toasts.qqToast(1, "打包失败")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val result = ScriptService.uploadScript(
                plugin.id,
                plugin.author,
                plugin.desc,
                plugin.version,
                plugin.name,
                scriptZip
            )
            FileUtils.delete(scriptZip)
            result.fold(
                onSuccess = { Toasts.qqToast(2, "上传成功: ${it.status}") },
                onFailure = { Toasts.qqToast(1, it.message ?: "上传失败") }
            )
        }
    }

    private fun fetchOnlinePlugins() {
        if (rawOnlineScripts.isNotEmpty()) return
        onlineFetchError = null
        viewModelScope.launch(Dispatchers.IO) {
            ScriptService.fetchScriptList().fold(
                onSuccess = { list ->
                    scriptList.clear()
                    scriptList.addAll(list)
                    rawOnlineScripts = list
                },
                onFailure = { e ->
                    val message = e.message ?: "获取失败"
                    onlineFetchError = message
                    Toasts.qqToast(1, message)
                }
            )
        }
    }

    companion object {
        private const val MAX_PARALLEL_UPDATE_CHECKS = 8
    }
}
