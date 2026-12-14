package me.yxp.qfun.ui.pages.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.components.atoms.SocialButton
import me.yxp.qfun.ui.components.dialogs.BaseDialogSurface
import me.yxp.qfun.ui.components.dialogs.CenterDialog
import me.yxp.qfun.ui.components.molecules.*
import me.yxp.qfun.ui.core.theme.AccentBlue
import me.yxp.qfun.ui.core.theme.Dimens
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.ui.pages.configs.ConfigUiRegistry
import me.yxp.qfun.ui.viewmodel.UpdateLogState

@Immutable
data class CategoryData(val name: String, val items: List<FunctionData>)

@Immutable
data class FunctionData(
    val id: String,
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val isAvailable: Boolean,
    val isClickable: Boolean,
    val configKey: String? = null,
    val showSwitch: Boolean = true
)

@Composable
fun SettingsScreen(
    categories: List<CategoryData>,
    searchResults: List<Pair<FunctionData, String>>,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    isSearchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    versionInfo: String,
    themeMode: Int,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onImportConfig: () -> Unit,
    onExportConfig: () -> Unit,
    onDexRefindClick: () -> Unit,
    onFunctionToggle: (String, Boolean) -> Unit,
    onFunctionClick: (String) -> Unit,
    onGithubClick: () -> Unit,
    onTelegramClick: () -> Unit,
    onGroupClick: () -> Unit,
    onDonateClick: () -> Unit,
    activeConfigKey: String?,
    onDismissDialog: () -> Unit,
    showUpdateLogDialog: Boolean,
    updateLogState: UpdateLogState,
    onUpdateLogClick: () -> Unit,
    onDismissUpdateLog: () -> Unit,
    isNeedRestart: Boolean,
    onRestartStateChange: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    val mainListState = rememberLazyListState()

    val handleBack = {
        when {
            activeConfigKey != null -> onDismissDialog()
            isSearchActive -> {
                onQueryChange("")
                onSearchActiveChange(false)
            }
            isNeedRestart -> onRestartStateChange()
            else -> onBackClick()
        }
    }

    BackHandler(onBack = handleBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SearchTopBar(
                title = "功能",
                searchQuery = searchQuery,
                onQueryChange = onQueryChange,
                isSearchActive = isSearchActive,
                onSearchActiveChange = onSearchActiveChange,
                showBackButton = false,
                onBackClick = handleBack,
                themeMode = themeMode,
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                searchHint = "搜索功能名称或描述...",
                menuItems = listOf(
                    TopBarMenuItem(
                        "导入配置",
                        R.drawable.ic_file_import,
                        onImportConfig
                    ),
                    TopBarMenuItem(
                        "导出配置",
                        R.drawable.ic_file_export,
                        onExportConfig
                    ),
                    TopBarMenuItem(
                        "更新日志",
                        R.drawable.ic_update_log,
                        onUpdateLogClick
                    ),
                    TopBarMenuItem(
                        "重新查找dex",
                        R.drawable.ic_dex_refresh,
                        onDexRefindClick
                    )
                )
            )

            val groups = if (isSearchActive && searchQuery.isNotBlank()) {
                searchResults.groupBy({ it.second }, { it.first }).map { CategoryData(it.key, it.value) }
            } else categories
            LazyColumn(
                state = if (isSearchActive) rememberLazyListState() else mainListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (groups.isEmpty()) item { Text("未找到相关功能", color = colors.textSecondary) }
                items(groups, key = { it.name }) { category ->
                    Column {
                        Text(category.name, Modifier.padding(start = 16.dp, bottom = 6.dp),
                            color = colors.textSecondary, fontSize = 14.sp)
                        GroupPanel {
                            category.items.forEachIndexed { index, item ->
                                if (index > 0) GroupRule()
                                GroupRow(
                                    title = item.name,
                                    detail = if (item.isAvailable) item.description else "当前环境不可用",
                                    enabled = item.isAvailable,
                                    checked = item.isEnabled.takeIf { item.showSwitch },
                                    change = { onFunctionToggle(item.id, it) },
                                    action = if (item.isClickable) ({ onFunctionClick(item.id) }) else null
                                )
                            }
                        }
                    }
                }
                if (!isSearchActive) item {
                    AboutSection(versionInfo, onGithubClick, onTelegramClick, onGroupClick, onDonateClick)
                }
            }
        }

        ConfigDialogOverlay(activeConfigKey, onDismissDialog)
    }

    UpdateLogDialogContent(
        visible = showUpdateLogDialog,
        state = updateLogState,
        onDismiss = onDismissUpdateLog
    )
}

@Composable
internal fun HostOverview(
    categories: List<CategoryData>,
    runningScripts: Int,
    onToggle: (String, Boolean) -> Unit,
    onConfigure: (String) -> Unit,
    activeConfigKey: String?,
    dismiss: () -> Unit,
    features: () -> Unit,
    scripts: (Boolean) -> Unit
) {
    val items = categories.flatMap { it.items }.filter { it.showSwitch && it.isAvailable }
    val quick = items.sortedBy { item ->
        listOf("复读", "精确", "防撤回", "打卡", "续火")
            .indexOfFirst { item.name.contains(it) }.let { if (it < 0) 5 else it }
    }.take(5)
    Box(Modifier.fillMaxSize().background(QFunTheme.colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        GlassPage {
            GlassTitle("QFun", logo = true)
            GroupPanel { GroupRow("模块已激活", "当前宿主账号", "✓") }
            GroupPanel {
                GroupRow("全部功能", value = "已开启 ${items.count { it.isEnabled }} 项", action = features)
                GroupRule()
                GroupRow("本地脚本", value = "运行中 ${runningScripts} 个",
                    action = { scripts(false) })
                GroupRule()
                GroupRow("运行日志", value = "查看", action = { scripts(true) })
            }
            if (quick.isNotEmpty()) GroupPanel {
                quick.forEachIndexed { index, item ->
                    if (index > 0) GroupRule()
                    GroupRow(item.name, checked = item.isEnabled,
                        change = { onToggle(item.id, it) },
                        action = if (item.isClickable) ({ onConfigure(item.id) }) else null)
                }
            }
        }
        ConfigDialogOverlay(activeConfigKey, dismiss)
    }
}

@Composable
private fun UpdateLogDialogContent(
    visible: Boolean,
    state: UpdateLogState,
    onDismiss: () -> Unit
) {
    CenterDialog(visible = visible, onDismiss = onDismiss) {
        BaseDialogSurface(title = "更新日志") {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(scrollState)
            ) {
                when {
                    state.isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(32.dp),
                            color = AccentBlue
                        )
                    }
                    state.error != null -> {
                        Text(
                            text = state.error,
                            fontSize = 14.sp,
                            color = QFunTheme.colors.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    else -> {
                        state.logs.forEach { (version, log) ->
                            Text(
                                text = version,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentBlue
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = log,
                                fontSize = 14.sp,
                                color = QFunTheme.colors.textSecondary,
                                lineHeight = 20.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSection(
    versionInfo: String,
    onGithubClick: () -> Unit,
    onTelegramClick: () -> Unit,
    onGroupClick: () -> Unit,
    onDonateClick: () -> Unit
) {
    val colors = QFunTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "关于",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            letterSpacing = 0.5.sp
        )
        Spacer(modifier = Modifier.height(Dimens.PaddingMedium))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SocialButton(
                R.drawable.ic_logo_github,
                "Github",
                onGithubClick
            )
            SocialButton(
                R.drawable.ic_logo_telegram,
                "Channel",
                onTelegramClick
            )
            SocialButton(
                R.drawable.ic_logo_qq,
                "Group",
                onGroupClick
            )
            SocialButton(
                R.drawable.ic_logo_donate,
                "Donate",
                onDonateClick
            )
        }
        Spacer(modifier = Modifier.height(Dimens.PaddingLarge))
        Text(
            text = versionInfo,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun ConfigDialogOverlay(activeConfigKey: String?, onDismiss: () -> Unit) {
    val configUi = activeConfigKey?.let { ConfigUiRegistry.getConfigUi(it) }
    CenterDialog(visible = activeConfigKey != null && configUi != null, onDismiss = onDismiss) {
        configUi?.invoke(onDismiss)
    }
}
