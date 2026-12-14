package me.yxp.qfun.ui.pages.plugin

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.components.molecules.*

@Composable
internal fun LocalPluginPage(
    plugins: List<LocalPluginData>, refreshing: Boolean, query: String,
    toggle: (String, Boolean) -> Unit, refresh: () -> Unit,
    route: ScriptRoute, create: () -> Unit
) {
    PullRefreshBox(isRefreshing = refreshing, onRefresh = refresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (plugins.isEmpty()) item {
                GroupPanel { GroupRow(if (query.isEmpty()) "暂无本地脚本" else "未找到匹配的脚本") }
            }
            items(plugins.chunked(8), key = { it.first().id }) { group ->
                GroupPanel {
                    group.forEachIndexed { index, item ->
                        if (index > 0) GroupRule()
                        GroupRow(item.name, item.description.ifBlank { item.author },
                            if (item.hasUpdate) "可更新" else "",
                            action = { route.open("detail", item.id) },
                            checked = item.isRunning, change = { toggle(item.id, it) })
                    }
                }
            }
            item {
                GroupPanel {
                    GroupRow("在线脚本库", value = "浏览", action = { route.open("online") })
                    GroupRule()
                    GroupRow("运行日志", value = "查看", action = { route.open("logs") })
                    GroupRule()
                    GroupRow("导入本地脚本", value = "选择文件", action = { route.open("import") })
                    GroupRule()
                    GroupRow("脚本设置", value = "管理", action = { route.open("settings") })
                    GroupRule()
                    GroupRow("创建脚本", action = create)
                }
            }
        }
    }
}
