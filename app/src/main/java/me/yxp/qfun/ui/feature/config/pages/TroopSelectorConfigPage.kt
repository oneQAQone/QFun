package me.yxp.qfun.ui.feature.config.pages

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.conf.TroopSetConfig
import me.yxp.qfun.ui.designsystem.components.overlay.QFunMultiSelectorBody
import me.yxp.qfun.ui.designsystem.components.overlay.SelectionOption
import me.yxp.qfun.ui.designsystem.components.templates.ConfigPageScaffold
import me.yxp.qfun.utils.qq.TroopTool

@Composable
fun TroopSelectorConfigPage(
    title: String,
    currentConfig: TroopSetConfig,
    onSave: (TroopSetConfig) -> Unit,
    onBack: () -> Unit
) {
    var items by remember { mutableStateOf<List<SelectionOption>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selected by remember(currentConfig) { mutableStateOf(currentConfig.selectedSet) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                TroopTool.getGroupList()
                    .map { SelectionOption(id = it.group, title = it.groupName, subtitle = it.group) }
                    .sortedByDescending { it.id in currentConfig.selectedSet }
            }.getOrDefault(emptyList())
        }
        items = loaded
        isLoading = false
    }

    ConfigPageScaffold(
        title = title,
        scrollable = false,
        onBack = onBack,
        onSave = { onSave(TroopSetConfig(selected)) }
    ) {
        QFunMultiSelectorBody(
            items = items,
            isLoading = isLoading,
            selectedIds = selected,
            onSelectionChange = { selected = it },
            searchHint = "搜索群名称或群号",
            modifier = Modifier.fillMaxSize()
        )
    }
}
