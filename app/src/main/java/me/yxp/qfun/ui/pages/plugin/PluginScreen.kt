package me.yxp.qfun.ui.pages.plugin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.components.atoms.DialogButton
import me.yxp.qfun.ui.components.atoms.DialogTextField
import me.yxp.qfun.ui.components.atoms.QFunCard
import me.yxp.qfun.ui.components.dialogs.BaseDialogSurface
import me.yxp.qfun.ui.components.dialogs.CenterDialog
import me.yxp.qfun.ui.components.molecules.*
import me.yxp.qfun.ui.core.theme.AccentGreen
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.ui.viewmodel.PluginListUiState
import me.yxp.qfun.utils.qq.Toasts

@Immutable
data class LocalPluginData(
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
data class OnlinePluginData(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val downloads: Int,
    val uploadTime: String,
    val installState: PluginInstallState
)

internal class ScriptRoute {
    var fromHome = false
    var page by mutableStateOf("local")
        private set
    var id by mutableStateOf<String?>(null)
        private set
    private var origin by mutableStateOf("local")

    fun open(next: String, pluginId: String? = null) {
        origin = if (next == "access" || next == "logs") page else "local"
        page = next
        id = pluginId
    }

    fun back() {
        page = origin
        origin = "local"
        if (page == "local") id = null
    }
}

@Composable
internal fun PluginScreen(
    route: ScriptRoute,
    localPlugins: List<LocalPluginData>,
    onlineUiState: PluginListUiState,
    isLocalRefreshing: Boolean,
    isOnlineRefreshing: Boolean,
    themeMode: Int,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onBackClick: () -> Unit,
    onCreatePlugin: () -> Unit,
    onDocsClick: () -> Unit,
    onRefreshLocal: () -> Unit,
    onRefreshOnline: () -> Unit,
    onPluginRunToggle: (String, Boolean) -> Unit,
    onPluginAutoLoadToggle: (String, Boolean) -> Unit,
    onPluginUpdate: (String) -> Unit,
    onPluginDelete: (String) -> Unit,
    onPluginReload: (String) -> Unit,
    onPluginUpload: (String) -> Unit,
    onPluginDownload: (String) -> Unit,
    onPickIcon: () -> Unit,
    onPluginEntryClick: () -> Unit,
    showCreateDialog: Boolean,
    onDismissCreateDialog: () -> Unit,
    onConfirmCreatePlugin: (String, String, String, String) -> Unit,
    showSuccessDialog: Boolean,
    createdPluginPath: String,
    onDismissSuccessDialog: () -> Unit,
    isSearchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    searchQuery: String,
    onQueryChange: (String) -> Unit
) {
    androidx.compose.runtime.LaunchedEffect(isSearchActive) {
        if (!isSearchActive && searchQuery.isNotEmpty()) onQueryChange("")
    }
    val selected = localPlugins.find { it.id == route.id }
    val back: () -> Unit = {
        when {
            isSearchActive && route.page in listOf("online", "local") -> {
                onQueryChange("")
                onSearchActiveChange(false)
            }
            route.fromHome -> {
                route.fromHome = false
                route.open("local")
                onBackClick()
            }
            route.page != "local" -> route.back()
            else -> onBackClick()
        }
    }
    BackHandler(onBack = back)
    val title = when (route.page) {
        "online" -> "在线脚本库"
        "logs" -> "运行日志"
        "settings" -> "脚本设置"
        "import" -> "导入脚本"
        "detail" -> selected?.name ?: "脚本详情"
        "access" -> "脚本权限"
        else -> "脚本"
    }
    Column(Modifier.fillMaxSize().background(QFunTheme.colors.background)
        .windowInsetsPadding(WindowInsets.statusBars)) {
        if (route.page == "local" || route.page == "online") {
            SearchTopBar(
                title, searchQuery, onQueryChange, isSearchActive, onSearchActiveChange,
                themeMode, isDarkTheme, onThemeToggle,
                menuItems = listOf(
                    TopBarMenuItem("创建脚本", R.drawable.ic_add_circle, onCreatePlugin),
                    TopBarMenuItem("设置图标", R.drawable.ic_settings_gear, onPickIcon),
                    TopBarMenuItem("开发文档", R.drawable.ic_update_log, onDocsClick),
                    TopBarMenuItem("脚本入口", R.drawable.ic_script_entry, onPluginEntryClick)
                ),
                showBackButton = route.page == "online", onBackClick = back,
                searchHint = "搜索脚本", compactSearch = true
            )
        } else {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) {
                GlassBack(back)
            }
            Box(Modifier.padding(horizontal = 20.dp)) { GlassTitle(title) }
        }
        key(route.page) {
            when (route.page) {
                "local" -> LocalPluginPage(localPlugins, isLocalRefreshing, searchQuery, onPluginRunToggle,
                    onRefreshLocal, route, onCreatePlugin)
                "online" -> OnlinePluginPage(onlineUiState, isOnlineRefreshing, searchQuery,
                    rememberLazyListState(), onPluginDownload, onRefreshOnline)
                "logs" -> ScriptLogs(route.id)
                "import" -> ScriptImport(onRefreshLocal)
                "settings" -> GlassPage {
                    GroupPanel {
                        GroupRow("脚本入口", action = onPluginEntryClick)
                        GroupRule()
                        GroupRow("设置图标", action = onPickIcon)
                        GroupRule()
                        GroupRow("开发文档", "BeanShell", action = onDocsClick)
                    }
                    GroupPanel {
                        GroupRow("启动时加载", "打开宿主时自动加载以下选中的脚本")
                        localPlugins.forEach { item ->
                            GroupRule()
                            GroupRow(item.name, checked = item.isAutoLoad,
                                change = { onPluginAutoLoadToggle(item.id, it) })
                        }
                    }
                }
                "access" -> GlassPage {
                    GroupPanel {
                        GroupRow("当前脚本", selected?.name.orEmpty())
                        GroupRule()
                        GroupRow("权限范围", "脚本在宿主进程中运行，目前无法逐项限制脚本权限。请只启用可信来源的脚本。")
                    }
                    selected?.let { item ->
                        GroupPanel {
                            GroupRow("启用脚本", checked = item.isRunning,
                                change = { onPluginRunToggle(item.id, it) })
                            GroupRule()
                            GroupRow("启动时加载", checked = item.isAutoLoad,
                                change = { onPluginAutoLoadToggle(item.id, it) })
                        }
                    }
                }
                "detail" -> GlassPage {
                    if (selected == null) GroupPanel { GroupRow("脚本已移除", action = back) }
                    else {
                        val id = selected.id
                        GroupPanel {
                            GroupRow(selected.name, selected.description, selected.version)
                            GroupRule()
                            GroupRow("作者", selected.author)
                            GroupRule()
                            GroupRow("脚本 ID", id)
                        }
                        GroupPanel {
                            GroupRow("脚本权限", action = { route.open("access", id) })
                            GroupRule()
                            GroupRow("运行日志", action = { route.open("logs", id) })
                            GroupRule()
                            GroupRow("启用脚本", checked = selected.isRunning,
                                change = { onPluginRunToggle(id, it) })
                            GroupRule()
                            GroupRow("启动时自动加载", checked = selected.isAutoLoad,
                                change = { onPluginAutoLoadToggle(id, it) })
                        }
                        GroupPanel {
                            if (selected.hasUpdate) {
                                GroupRow("更新脚本", action = { onPluginUpdate(id) })
                                GroupRule()
                            }
                            GroupRow("重载脚本", action = { onPluginReload(id) })
                            GroupRule()
                            GroupRow("上传脚本", action = { onPluginUpload(id) })
                            GroupRule()
                            GroupRow("删除脚本", action = { onPluginDelete(id) })
                        }
                    }
                }
            }
        }
    }

    CreatePluginDialog(
        visible = showCreateDialog,
        onDismiss = onDismissCreateDialog,
        onConfirm = onConfirmCreatePlugin
    )

    PluginCreatedDialog(
        visible = showSuccessDialog,
        path = createdPluginPath,
        onDismiss = onDismissSuccessDialog
    )
}

@Composable
internal fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            initialScale = 0.8f
        ),
        exit = fadeOut() + scaleOut(
            targetScale = 0.8f
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape
                )
                .clip(
                    shape = CircleShape
                )
                .background(
                    color = QFunTheme.colors.cardBackground
                )
                .size(
                    size = 48.dp
                )
                .clickable(
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(
                    id = R.drawable.ic_arrow_up
                ),
                contentDescription = null,
                modifier = Modifier.size(
                    size = 22.dp
                ),
                tint = QFunTheme.colors.textSecondary
            )
        }
    }
}

@Composable
private fun CreatePluginDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    if (!visible) return

    var id by remember {
        mutableStateOf(value = "example_${System.currentTimeMillis()}")
    }

    var name by remember {
        mutableStateOf(value = "示例脚本")
    }

    var version by remember {
        mutableStateOf(value = "1.0")
    }

    var author by remember {
        mutableStateOf(value = "QFunDeveloper")
    }

    CenterDialog(
        visible = visible,
        onDismiss = onDismiss
    ) {
        BaseDialogSurface(
            title = "创建脚本",
            bottomBar = {
                DialogButton(
                    text = "取消",
                    onClick = onDismiss,
                    isPrimary = false
                )

                Spacer(
                    modifier = Modifier.width(
                        width = 12.dp
                    )
                )

                DialogButton(
                    text = "创建",
                    onClick = {
                        onConfirm(id, name, version, author)
                    },
                    isPrimary = true
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(
                        state = rememberScrollState()
                    )
            ) {
                DialogTextField(
                    value = id,
                    onValueChange = { id = it },
                    label = "脚本ID",
                    hint = "唯一标识"
                )

                Spacer(
                    modifier = Modifier.height(
                        height = 16.dp
                    )
                )

                DialogTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "脚本名称",
                    hint = "文件夹名"
                )

                Spacer(
                    modifier = Modifier.height(
                        height = 16.dp
                    )
                )

                DialogTextField(
                    value = version,
                    onValueChange = { version = it },
                    label = "版本号",
                    hint = "1.0"
                )

                Spacer(
                    modifier = Modifier.height(
                        height = 16.dp
                    )
                )

                DialogTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = "作者",
                    hint = "作者名称"
                )
            }
        }
    }
}

@Composable
private fun PluginCreatedDialog(
    visible: Boolean,
    path: String,
    onDismiss: () -> Unit
) {
    if (!visible) return

    val context = LocalContext.current

    CenterDialog(
        visible = visible,
        onDismiss = onDismiss
    ) {
        BaseDialogSurface(
            title = "创建成功",
            bottomBar = {
                DialogButton(
                    text = "关闭",
                    onClick = onDismiss,
                    isPrimary = false
                )
            }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    painter = painterResource(
                        id = R.drawable.ic_logo_check
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(
                        size = 60.dp
                    ),
                    tint = AccentGreen
                )

                Spacer(
                    modifier = Modifier.height(
                        height = 16.dp
                    )
                )

                Text(
                    text = "脚本文件夹已创建",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = QFunTheme.colors.textPrimary
                )

                Spacer(
                    modifier = Modifier.height(
                        height = 24.dp
                    )
                )

                QFunCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(
                                ClipData.newPlainText(
                                    "Plugin Path",
                                    path
                                )
                            )
                            Toasts.qqToast(2, "路径已复制")
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                all = 16.dp
                            )
                    ) {
                        Text(
                            text = "存储路径 (点击复制)",
                            fontSize = 12.sp,
                            color = QFunTheme.colors.textSecondary
                        )

                        Spacer(
                            modifier = Modifier.height(
                                height = 4.dp
                            )
                        )

                        Text(
                            text = path,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = QFunTheme.colors.textPrimary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}
