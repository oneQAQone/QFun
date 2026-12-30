package me.yxp.qfun.ui.feature.settings

import android.app.Activity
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
import kotlinx.coroutines.launch
import me.yxp.qfun.BuildConfig
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.hook.MainHook
import me.yxp.qfun.hook.base.BaseClickableHookItem
import me.yxp.qfun.hook.base.ConfigPresentation
import me.yxp.qfun.ui.feature.config.ConfigCatalog
import me.yxp.qfun.utils.dexkit.DexKitFinder
import me.yxp.qfun.utils.io.BackupManager
import me.yxp.qfun.utils.net.HttpUtils
import me.yxp.qfun.utils.net.SocialConfigManager
import me.yxp.qfun.utils.net.UpdateManager
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.Toasts
import org.json.JSONObject

@Immutable
data class FunctionItemUi(
    val id: String,
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val isAvailable: Boolean,
    val isConfigurable: Boolean,
    val isNeedRestart: Boolean = false,
    val showSwitch: Boolean = true
)

@Immutable
data class CategoryUi(
    val name: String,
    val items: List<FunctionItemUi>
)

@Immutable
data class UpdateLogState(
    val isLoading: Boolean = false,
    val logs: List<Pair<String, String>> = emptyList(),
    val error: String? = null
)

internal data class RestartHookSnapshot(
    val isEnable: Boolean,
    val config: Any? = null
)

internal fun isRestartRequiredForSnapshots(
    initial: Map<String, RestartHookSnapshot>,
    current: Map<String, RestartHookSnapshot>
): Boolean = current.any { (name, now) ->
    val before = initial[name] ?: return@any false
    val switchChanged = now.isEnable != before.isEnable
    val configChangedWhileEnabled = now.isEnable && now.config != before.config
    switchChanged || configChangedWhileEnabled
}

class SettingsViewModel : ViewModel() {

    var categories by mutableStateOf<List<CategoryUi>>(emptyList())
        private set

    var activeOverlay by mutableStateOf<SettingsOverlay?>(null)
        private set

    var updateLogState by mutableStateOf(UpdateLogState())
        private set

    var searchQuery by mutableStateOf("")

    var isRestartRequired by mutableStateOf(false)
        private set

    var repeatIconVersion by mutableIntStateOf(0)
        private set

    val searchResults by derivedStateOf {
        if (searchQuery.isEmpty()) {
            emptyList()
        } else {
            categories.flatMap { category ->
                category.items
                    .filter { item ->
                        item.name.contains(searchQuery, ignoreCase = true) ||
                            item.description.contains(searchQuery, ignoreCase = true)
                    }
                    .map { it to category.name }
            }
        }
    }

    private val allHookItems = MainHook.switchHookItemList
    private val initialRestartStates: Map<String, RestartHookSnapshot> =
        captureRestartSnapshots(initConfig = true)

    val versionInfo: String
        get() = "QFun v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${HostInfo.hostName} v${HostInfo.versionName} (${HostInfo.versionCode})"

    init {
        refreshCategories()
        checkUpdate()
        fetchSocialConfig()
    }

    private fun captureRestartSnapshots(initConfig: Boolean): Map<String, RestartHookSnapshot> =
        allHookItems
            .filter { it.isNeedRestart }
            .associate { hook ->
                if (initConfig && hook is BaseClickableHookItem<*>) {
                    try {
                        hook.initData()
                    } catch (_: Throwable) {
                    }
                }
                hook.name to RestartHookSnapshot(
                    isEnable = hook.isEnable,
                    config = (hook as? BaseClickableHookItem<*>)?.config
                )
            }

    fun refreshCategories() {
        categories = HookCategory.ORDER.mapNotNull { category ->
            val items = allHookItems
                .filter { it.category == category }
                .map { hook ->
                    FunctionItemUi(
                        id = hook.name,
                        name = hook.tag,
                        description = hook.desc,
                        isEnabled = hook.isEnable,
                        isAvailable = hook.isAvailable,
                        isConfigurable = hook is BaseClickableHookItem<*> && ConfigCatalog.exists(hook.name),
                        isNeedRestart = hook.isNeedRestart
                    )
                }
            if (items.isNotEmpty()) CategoryUi(category, items) else null
        }
        isRestartRequired = isRestartRequiredForSnapshots(
            initial = initialRestartStates,
            current = captureRestartSnapshots(initConfig = false)
        )
    }

    fun toggleFunction(id: String, enabled: Boolean) {
        allHookItems.find { it.name == id }?.let { item ->
            item.isEnable = enabled
            refreshCategories()
        }
    }

    fun openFunctionConfig(id: String, onOpenPage: (String) -> Unit) {
        val item = allHookItems.find { it.name == id } as? BaseClickableHookItem<*> ?: return
        if (!ConfigCatalog.exists(item.name)) return
        item.initData()
        when (ConfigCatalog.presentationOf(item.name) ?: item.configPresentation) {
            ConfigPresentation.PAGE -> onOpenPage(item.name)
            ConfigPresentation.SHEET -> activeOverlay = SettingsOverlay.ConfigSheet(item.name)
            ConfigPresentation.DIALOG -> activeOverlay = SettingsOverlay.ConfigDialog(item.name)
        }
    }

    fun dismissOverlay() {
        val wasConfig = activeOverlay is SettingsOverlay.ConfigSheet ||
            activeOverlay is SettingsOverlay.ConfigDialog
        activeOverlay = null
        if (wasConfig) refreshCategories()
    }

    fun ignoreUpdate() {
        val update = activeOverlay as? SettingsOverlay.AppUpdate
        if (update != null) {
            ignoredVersion = update.latestVersion
        }
        activeOverlay = null
    }

    fun showDonate() {
        activeOverlay = SettingsOverlay.Donate
    }

    fun showRestartPrompt() {
        activeOverlay = SettingsOverlay.RestartPrompt
    }

    fun showUpdateLog() {
        activeOverlay = SettingsOverlay.UpdateLog
        loadUpdateLog()
    }

    fun notifyRepeatIconChanged() {
        repeatIconVersion += 1
    }

    fun findDexMethods(activity: Activity) {
        DexKitFinder.doFindManually(activity)
    }

    fun performExport(context: Context, uri: Uri) {
        viewModelScope.launch {
            BackupManager.performExport(context, uri).fold(
                onSuccess = { Toasts.qqToast(2, "备份导出成功") },
                onFailure = { Toasts.qqToast(1, "导出失败: ${it.message}") }
            )
        }
    }

    fun performImport(context: Context, uri: Uri) {
        viewModelScope.launch {
            BackupManager.performImport(context, uri).fold(
                onSuccess = {
                    refreshCategories()
                    Toasts.qqToast(2, "配置导入成功")
                },
                onFailure = { Toasts.qqToast(1, "导入失败: ${it.message}") }
            )
        }
    }

    private fun checkUpdate() {
        viewModelScope.launch(Dispatchers.IO) {
            UpdateManager.checkUpdateSuspend()?.let { info ->
                if (info.latestVersion != ignoredVersion) {
                    activeOverlay = SettingsOverlay.AppUpdate(
                        releaseDate = info.releaseDate,
                        latestVersion = info.latestVersion,
                        releaseNotes = info.releaseNotes,
                        downloadUrl = info.downloadUrl
                    )
                }
            }
        }
    }

    private fun loadUpdateLog() {
        if (updateLogState.logs.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            updateLogState = UpdateLogState(isLoading = true)
            val response = HttpUtils.getSuspend("${HttpUtils.HOST}/api/updatelog.php")
            updateLogState = if (response.isNotEmpty()) {
                runCatching {
                    val json = JSONObject(response)
                    val logs = mutableListOf<Pair<String, String>>()
                    json.keys().forEach { key -> logs.add(key to json.getString(key)) }
                    logs.sortByDescending { it.first }
                    UpdateLogState(logs = logs)
                }.getOrElse {
                    UpdateLogState(error = "解析数据失败")
                }
            } else {
                UpdateLogState(error = "获取数据失败")
            }
        }
    }

    private fun fetchSocialConfig() {
        viewModelScope.launch(Dispatchers.IO) {
            SocialConfigManager.fetchSocialConfig()
        }
    }

    companion object {
        private var ignoredVersion: String? = null
    }
}
