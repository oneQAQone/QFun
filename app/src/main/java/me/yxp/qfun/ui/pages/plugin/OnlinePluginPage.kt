package me.yxp.qfun.ui.pages.plugin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.components.atoms.LoadingIndicator
import me.yxp.qfun.ui.components.molecules.*
import me.yxp.qfun.ui.viewmodel.PluginListUiState

@Composable
fun OnlinePluginPage(
    uiState: PluginListUiState,
    isOnlineRefreshing: Boolean,
    searchQuery: String,
    listState: LazyListState,
    onDownload: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val showScrollToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 1
        }
    }

    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        PullRefreshBox(
            isRefreshing = isOnlineRefreshing,
            onRefresh = onRefresh
        ) {
            when (uiState) {
                is PluginListUiState.Loading -> {
                    LoadingIndicator(
                        message = "正在获取在线脚本..."
                    )
                }

                is PluginListUiState.Error -> {
                    EmptyStateView(
                        message = "获取失败: ${uiState.message}\n点击重试",
                        onClick = onRefresh
                    )
                }

                is PluginListUiState.Success -> {
                    OnlinePluginList(
                        plugins = uiState.data,
                        searchQuery = searchQuery,
                        onDownload = onDownload,
                        onRefresh = onRefresh,
                        listState = listState
                    )
                }
            }
        }

        ScrollToTopButton(
            visible = showScrollToTop && uiState is PluginListUiState.Success,
            onClick = {
                scope.launch {
                    listState.animateScrollToItem(index = 0)
                }
            },
            modifier = Modifier
                .align(
                    alignment = Alignment.BottomEnd
                )
                .padding(
                    end = 16.dp,
                    bottom = 100.dp
                )
        )
    }
}

@Composable
private fun OnlinePluginList(
    plugins: List<OnlinePluginData>,
    searchQuery: String,
    onDownload: (String) -> Unit,
    onRefresh: () -> Unit,
    listState: LazyListState
) {

    if (plugins.isEmpty()) {
        EmptyStateView(
            message = if (searchQuery.isEmpty()) {
                "暂无在线脚本\n点击刷新"
            } else {
                "未找到匹配的在线脚本"
            },
            onClick = onRefresh
        )
    } else {
        LazyColumn(
            state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            items(plugins.chunked(8), key = { it.first().id }) { group ->
                GroupPanel {
                    group.forEachIndexed { index, plugin ->
                        if (index > 0) GroupRule()
                        var expanded by remember(plugin.id) { mutableStateOf(false) }
                        val label = when (plugin.installState) {
                            PluginInstallState.Install -> "获取"
                            PluginInstallState.Update -> "更新"
                            PluginInstallState.Installed -> "已安装"
                            PluginInstallState.Downloading -> "下载中"
                        }
                        GroupRow(plugin.name, plugin.description.lineSequence().first().take(64),
                            label, action = { expanded = !expanded })
                        if (expanded) {
                            GroupRow("版本 ${plugin.version} · ${plugin.author}",
                                "${plugin.description}\n${plugin.uploadTime} · ${plugin.downloads} 次下载")
                            if (plugin.installState == PluginInstallState.Install ||
                                plugin.installState == PluginInstallState.Update) {
                                androidx.compose.material3.TextButton(onClick = { onDownload(plugin.id) }) {
                                    Text("$label ${plugin.name}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
