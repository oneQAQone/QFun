package me.yxp.qfun.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import me.yxp.qfun.plugin.view.PluginEntryConfig
import me.yxp.qfun.ui.components.dialogs.CenterDialog
import me.yxp.qfun.ui.components.dialogs.ConfirmDialog
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.ui.pages.plugin.PluginScreen
import me.yxp.qfun.ui.viewmodel.PluginViewModel
import me.yxp.qfun.utils.net.HttpUtils

@Suppress("DEPRECATION")
class PluginActivity : BaseComposeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val vm: PluginViewModel = viewModel()
            var showPluginEntryDialog by remember { mutableStateOf(false) }
            val appMetrics = applicationContext.resources.displayMetrics
            val stableDensity = Density(
                density = appMetrics.density,
                fontScale = appMetrics.scaledDensity / appMetrics.density
            )

            CompositionLocalProvider(LocalDensity provides stableDensity) {
                QFunTheme(isDarkTheme) {
                    PluginScreen(
                        localPlugins = vm.filteredLocalPlugins,
                        onlineUiState = vm.filteredOnlineUiState,
                        isLocalRefreshing = vm.isLocalRefreshing,
                        isOnlineRefreshing = vm.isOnlineRefreshing,
                        themeMode = themeMode,
                        isDarkTheme = isDarkTheme,
                        onThemeToggle = ::toggleTheme,
                        onBackClick = ::finish,
                        onCreatePlugin = vm::showCreatePluginDialog,
                        onDocsClick = ::openDocs,
                        onRefreshLocal = vm::reloadLocalPlugins,
                        onRefreshOnline = vm::reloadOnlinePlugins,
                        onPluginRunToggle = vm::togglePluginRun,
                        onPluginAutoLoadToggle = vm::togglePluginAutoLoad,
                        onPluginUpdate = vm::showUpdateConfirm,
                        onPluginDelete = vm::showDeleteConfirm,
                        onPluginReload = vm::reloadPlugin,
                        onPluginUpload = vm::showUploadConfirm,
                        onPluginDownload = vm::downloadPlugin,
                        onPickIcon = ::openPickIcon,
                        onPluginEntryClick = { showPluginEntryDialog = true },
                        showCreateDialog = vm.showCreateDialog,
                        onDismissCreateDialog = vm::dismissCreatePluginDialog,
                        onConfirmCreatePlugin = vm::createPlugin,
                        showSuccessDialog = vm.showSuccessDialog,
                        createdPluginPath = vm.createdPluginPath,
                        onDismissSuccessDialog = vm::dismissSuccessDialog,
                        isSearchActive = vm.isSearchActive,
                        onSearchActiveChange = { vm.isSearchActive = it },
                        searchQuery = vm.searchQuery,
                        onQueryChange = { vm.searchQuery = it }
                    )

                    ConfirmDialog(
                        visible = vm.showDeleteDialog,
                        title = "删除脚本",
                        message = "要删除此脚本及其配置、本地文件和数据库吗？",
                        confirmText = "确定",
                        dismissText = "取消",
                        onDismiss = vm::dismissDeleteDialog,
                        onConfirm = vm::confirmDelete
                    )

                    ConfirmDialog(
                        visible = vm.showUploadDialog,
                        title = "上传脚本",
                        message = "确定要上传此脚本到在线脚本库吗？\n已排除配置和默认日志。请确认脚本目录内其他文件可公开下载。",
                        confirmText = "确定上传",
                        dismissText = "取消",
                        onDismiss = vm::dismissUploadDialog,
                        onConfirm = vm::confirmUpload
                    )

                    ConfirmDialog(
                        visible = vm.showUpdateDialog,
                        title = "更新脚本",
                        message = vm.pendingUpdateMessage,
                        confirmText = "下载并安装",
                        dismissText = "取消",
                        onDismiss = vm::dismissUpdateDialog,
                        onConfirm = vm::confirmUpdate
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
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: return

        if (requestCode == REQUEST_CODE_PICK_ICON) {
            val vm = ViewModelProvider(this)[PluginViewModel::class.java]
            vm.handleIconSelection(this, uri)
        }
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
        const val REQUEST_CODE_PICK_ICON = 1004
    }
}
