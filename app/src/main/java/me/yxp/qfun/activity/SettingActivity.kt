package me.yxp.qfun.activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import me.yxp.qfun.hook.MainHook
import me.yxp.qfun.hook.chat.RepeatMsg
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.plugin.view.PluginEntryConfig
import me.yxp.qfun.ui.components.dialogs.CenterDialog
import me.yxp.qfun.ui.components.dialogs.ConfirmDialog
import me.yxp.qfun.ui.components.molecules.*
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.ui.pages.plugin.PluginScreen
import me.yxp.qfun.ui.pages.plugin.ScriptRoute
import me.yxp.qfun.ui.pages.settings.HostOverview
import me.yxp.qfun.ui.pages.settings.SettingsScreen
import me.yxp.qfun.ui.viewmodel.PluginViewModel
import me.yxp.qfun.ui.viewmodel.SettingViewModel
import me.yxp.qfun.utils.net.HttpUtils
import me.yxp.qfun.utils.net.SocialConfigManager
import me.yxp.qfun.utils.qq.AppRestartUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts

@Suppress("DEPRECATION")
open class SettingActivity : BaseComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        MainHook.initAllConfigUI()

        setContent {
            val vm: SettingViewModel = viewModel()
            val appMetrics = applicationContext.resources.displayMetrics
            val stableDensity = Density(
                density = appMetrics.density,
                fontScale = appMetrics.scaledDensity / appMetrics.density
            )

            CompositionLocalProvider(LocalDensity provides stableDensity) {
                QFunTheme(isDarkTheme) {
                    var tab by rememberSaveable { mutableIntStateOf(if (this@SettingActivity is PluginActivity) 2 else 0) }
                    val route = remember { ScriptRoute() }
                    val backdrop = rememberLayerBackdrop()
                    BackHandler {
                        if (tab != 0) tab = 0
                        else if (vm.isRestartRequired) vm.showRestartDialog = true
                        else finish()
                    }
                    Box(Modifier.fillMaxSize().background(QFunTheme.colors.background).navigationBarsPadding()) {
                        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)
                            .background(QFunTheme.colors.background).padding(bottom = 80.dp).clipToBounds()) {
                            when (tab) {
                                0 -> HostOverview(
                                    categories = vm.categories,
                                    runningScripts = PluginManager.plugins.count { it.isRunning },
                                    onToggle = vm::toggleFunction,
                                    onConfigure = vm::handleFunctionClick,
                                    activeConfigKey = vm.activeConfigKey,
                                    dismiss = vm::dismissDialog,
                                    features = { tab = 1 },
                                    scripts = { logs ->
                                        route.open(if (logs) "logs" else "local")
                                        route.fromHome = logs
                                        tab = 2
                                    }
                                )
                                1 -> SettingsScreen(
                                    categories = vm.categories,
                                    searchResults = vm.searchResults,
                                    searchQuery = vm.searchQuery,
                                    onQueryChange = { vm.searchQuery = it },
                                    isSearchActive = vm.isSearchActive,
                                    onSearchActiveChange = { vm.isSearchActive = it },
                                    versionInfo = vm.buildVersionInfo(),
                                    themeMode = themeMode,
                                    isDarkTheme = isDarkTheme,
                                    onThemeToggle = ::toggleTheme,
                                    onImportConfig = ::startImportConfig,
                                    onExportConfig = ::startExportConfig,
                                    onDexRefindClick = { vm.findDexMethods(this@SettingActivity) },
                                    onFunctionToggle = vm::toggleFunction,
                                    onFunctionClick = vm::handleFunctionClick,
                                    onGithubClick = { openUrl(SocialConfigManager.githubRepo) },
                                    onTelegramClick = { openUrl(SocialConfigManager.telegramUrl) },
                                    onGroupClick = { openUrl(SocialConfigManager.qqGroupUrl) },
                                    onDonateClick = vm::showDonate,
                                    activeConfigKey = vm.activeConfigKey,
                                    onDismissDialog = vm::dismissDialog,
                                    showUpdateLogDialog = vm.showUpdateLogDialog,
                                    updateLogState = vm.updateLogState,
                                    onUpdateLogClick = vm::showUpdateLog,
                                    onDismissUpdateLog = vm::dismissUpdateLog,
                                    isNeedRestart = vm.isRestartRequired,
                                    onRestartStateChange = { vm.showRestartDialog = true },
                                    onBackClick = { tab = 0 }
                                )

                                2 -> {
                                    val scripts: PluginViewModel = viewModel()
                                    var showPluginEntryDialog by remember { mutableStateOf(false) }
                                    PluginScreen(
                                        route = route,
                                        localPlugins = if (route.page == "local") scripts.filteredLocalPlugins else scripts.localPlugins,
                                        onlineUiState = scripts.filteredOnlineUiState,
                                        isLocalRefreshing = scripts.isLocalRefreshing,
                                        isOnlineRefreshing = scripts.isOnlineRefreshing,
                                        themeMode = themeMode,
                                        isDarkTheme = isDarkTheme,
                                        onThemeToggle = ::toggleTheme,
                                        onBackClick = { tab = 0 },
                                        onCreatePlugin = scripts::showCreatePluginDialog,
                                        onDocsClick = ::openDocs,
                                        onRefreshLocal = scripts::reloadLocalPlugins,
                                        onRefreshOnline = scripts::reloadOnlinePlugins,
                                        onPluginRunToggle = scripts::togglePluginRun,
                                        onPluginAutoLoadToggle = scripts::togglePluginAutoLoad,
                                        onPluginUpdate = scripts::showUpdateConfirm,
                                        onPluginDelete = scripts::showDeleteConfirm,
                                        onPluginReload = scripts::reloadPlugin,
                                        onPluginUpload = scripts::showUploadConfirm,
                                        onPluginDownload = scripts::downloadPlugin,
                                        onPickIcon = ::openPickIcon,
                                        onPluginEntryClick = { showPluginEntryDialog = true },
                                        showCreateDialog = scripts.showCreateDialog,
                                        onDismissCreateDialog = scripts::dismissCreatePluginDialog,
                                        onConfirmCreatePlugin = scripts::createPlugin,
                                        showSuccessDialog = scripts.showSuccessDialog,
                                        createdPluginPath = scripts.createdPluginPath,
                                        onDismissSuccessDialog = scripts::dismissSuccessDialog,
                                        isSearchActive = scripts.isSearchActive,
                                        onSearchActiveChange = { scripts.isSearchActive = it },
                                        searchQuery = scripts.searchQuery,
                                        onQueryChange = { scripts.searchQuery = it }
                                    )

                                    ConfirmDialog(
                                        visible = scripts.showDeleteDialog,
                                        title = "删除脚本",
                                        message = "确定要删除此脚本吗？",
                                        confirmText = "确定",
                                        dismissText = "取消",
                                        onDismiss = scripts::dismissDeleteDialog,
                                        onConfirm = scripts::confirmDelete
                                    )

                                    ConfirmDialog(
                                        visible = scripts.showUploadDialog,
                                        title = "上传脚本",
                                        message = "确定要上传此脚本到在线脚本库吗？\n上传后其他用户可以下载使用。",
                                        confirmText = "确定上传",
                                        dismissText = "取消",
                                        onDismiss = scripts::dismissUploadDialog,
                                        onConfirm = scripts::confirmUpload
                                    )

                                    ConfirmDialog(
                                        visible = scripts.showUpdateDialog,
                                        title = "更新脚本",
                                        message = scripts.pendingUpdateMessage,
                                        confirmText = "下载并安装",
                                        dismissText = "取消",
                                        onDismiss = scripts::dismissUpdateDialog,
                                        onConfirm = scripts::confirmUpdate
                                    )

                                    CenterDialog(
                                        visible = showPluginEntryDialog,
                                        onDismiss = { showPluginEntryDialog = false }
                                    ) {
                                        PluginEntryConfig.Content(onDismiss = { showPluginEntryDialog = false })
                                    }
                                }
                            }
                        }
                        FloatingLiquidTabs(
                            options = listOf("首页", "功能", "脚本"),
                            selectedIndex = tab,
                            onOptionSelected = { next ->
                                route.fromHome = false
                                route.open("local")
                                tab = next
                            },
                            backdrop = backdrop,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        )
                    }

                    ConfirmDialog(
                        visible = vm.showDonateDialog,
                        title = "支持作者",
                        message = "如果您觉得这个模块好用，可以请作者喝一杯咖啡☕\n您的支持是我更新的动力！",
                        confirmText = "前往支持",
                        dismissText = "下次一定",
                        onDismiss = vm::dismissDonate,
                        onConfirm = {
                            vm.dismissDonate()
                            openUrl("http://127.0.0.1/")
                        }
                    )

                    ConfirmDialog(
                        visible = vm.showRestartDialog,
                        title = "保存并重启",
                        message = "检测到需要重启生效的配置已修改，是否立即重启宿主？",
                        confirmText = "立即重启",
                        dismissText = "稍后重启",
                        onDismiss = ::finish,
                        onConfirm = ::confirmRestart
                    )

                    vm.updateInfo?.let { info ->
                        ConfirmDialog(
                            visible = vm.showUpdateDialog,
                            title = "${info.releaseDate} ${info.latestVersion}",
                            message = info.releaseNotes,
                            confirmText = "立即更新",
                            dismissText = "稍后再说",
                            onDismiss = vm::ignoreUpdate,
                            onConfirm = {
                                vm.dismissUpdateDialog()
                                openUrl(info.downloadUrl)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        MainHook.processDataForCurrent("save")
        super.onDestroy()
    }

    private fun startExportConfig() {
        val dateStr = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val fileName = "QFun_Backup_${QQCurrentEnv.currentUin}_$dateStr.zip"

        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        startActivityForResult(intent, REQUEST_CODE_EXPORT)
    }

    private fun startImportConfig() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_CODE_IMPORT)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: return

        when (requestCode) {
            REQUEST_CODE_EXPORT -> performExport(uri)
            REQUEST_CODE_IMPORT -> performImport(uri)
            REQUEST_CODE_PICK_ICON -> ViewModelProvider(this)[PluginViewModel::class.java]
                .handleIconSelection(this, uri)
            REQUEST_CODE_IMAGE -> handleImagePick(uri)
        }
    }

    private fun handleImagePick(uri: Uri) {
        runCatching {
            RepeatMsg.bitmap = MediaStore.Images.Media.getBitmap(contentResolver, uri)
            Toasts.qqToast(2, "加一图标导入成功")
        }.onFailure { Toasts.qqToast(1, "加一图标导入失败") }
    }

    private fun performExport(uri: Uri) {
        val vm = ViewModelProvider(this)[SettingViewModel::class.java]
        vm.performExport(this, uri)
    }

    private fun performImport(uri: Uri) {
        val vm = ViewModelProvider(this)[SettingViewModel::class.java]
        vm.performImport(this, uri)
    }

    private fun openUrl(url: String) =
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }

    private fun confirmRestart() {
        AppRestartUtils.restartApp(this)
    }

    private fun openPickIcon() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, REQUEST_CODE_PICK_ICON)
    }

    private fun openDocs() = runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, "${HttpUtils.HOST}/doc.php".toUri()))
    }

    companion object {
        private const val REQUEST_CODE_PICK_ICON = 1004
        private const val REQUEST_CODE_EXPORT = 1001
        private const val REQUEST_CODE_IMPORT = 1002
        const val REQUEST_CODE_IMAGE = 1003
    }
}
