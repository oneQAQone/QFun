package me.yxp.qfun.ui.designsystem.components.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.chrome.QFunEmptyState
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLoadingState
import me.yxp.qfun.ui.designsystem.components.lists.SelectionRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunChip
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCountPill
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

@Immutable
data class SelectionOption(
    val id: String,
    val title: String,
    val subtitle: String = id
)

/**
 * Reusable searchable multi-selector body with optional category filters (usable in full pages or sheets).
 */
@Composable
fun QFunMultiSelectorBody(
    items: List<SelectionOption>,
    isLoading: Boolean,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    searchHint: String = "搜索名称或 ID",
    horizontalPadding: Dp = 16.dp,
    categoryFilters: List<Pair<String, (SelectionOption) -> Boolean>> = emptyList()
) {
    val colors = QFunTheme.colors
    val inOverlay = LocalInGlassOverlay.current
    val listShape = QFunTheme.shapes.innerCard
    var searchQuery by remember { mutableStateOf("") }
    var activeFilterIndex by remember { mutableIntStateOf(0) }
    val selectedOnlyIndex = categoryFilters.size + 1
    var filtered by remember(items) { mutableStateOf(items) }

    LaunchedEffect(searchQuery, items, activeFilterIndex, selectedIds, categoryFilters) {
        filtered = withContext(Dispatchers.Default) {
            items.filter { item ->
                val matchesFilter = when {
                    activeFilterIndex == 0 -> true
                    activeFilterIndex == selectedOnlyIndex -> item.id in selectedIds
                    activeFilterIndex in 1..categoryFilters.size -> {
                        categoryFilters[activeFilterIndex - 1].second(item)
                    }
                    else -> true
                }
                if (!matchesFilter) return@filter false
                searchQuery.isEmpty() ||
                    item.title.contains(searchQuery, ignoreCase = true) ||
                    item.subtitle.contains(searchQuery, ignoreCase = true) ||
                    item.id.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    if (isLoading) {
        QFunLoadingState(message = "加载列表中...", modifier = modifier)
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        QFunTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            hint = searchHint,
            clearable = true,
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.padding(horizontal = horizontalPadding)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QFunChip(text = "全部", selected = activeFilterIndex == 0) {
                activeFilterIndex = 0
            }
            categoryFilters.forEachIndexed { idx, (label, _) ->
                val tabIndex = idx + 1
                QFunChip(text = label, selected = activeFilterIndex == tabIndex) {
                    activeFilterIndex = tabIndex
                }
            }
            QFunChip(
                text = if (selectedIds.isNotEmpty()) "已选 ${selectedIds.size}" else "已选",
                selected = activeFilterIndex == selectedOnlyIndex
            ) {
                activeFilterIndex = selectedOnlyIndex
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QFunChip(text = "全选") {
                    onSelectionChange(selectedIds + filtered.map { it.id })
                }
                QFunChip(text = "清空") {
                    onSelectionChange(emptySet())
                }
                QFunChip(text = "反选") {
                    val visibleIds = filtered.map { it.id }.toSet()
                    val next = selectedIds.toMutableSet()
                    visibleIds.forEach { id ->
                        if (id in next) next.remove(id) else next.add(id)
                    }
                    onSelectionChange(next)
                }
            }
            QFunCountPill(
                text = "${selectedIds.size}/${items.size}",
                active = selectedIds.isNotEmpty()
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            QFunEmptyState(
                message = when {
                    activeFilterIndex == selectedOnlyIndex -> "尚未选择任何项"
                    searchQuery.isEmpty() -> "暂无可选项"
                    else -> "未找到匹配项"
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            val listContent: @Composable () -> Unit = {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { index, item ->
                        val isSelected = item.id in selectedIds
                        if (index > 0) QFunDivider(startIndent = 16.dp)
                        SelectionRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            isSelected = isSelected,
                            onClick = {
                                val next = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                onSelectionChange(next)
                            }
                        )
                    }
                }
            }

            if (inOverlay) {
                val listBg = if (colors.isDark) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.30f)
                val listBorder = if (colors.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = horizontalPadding)
                        .clip(listShape)
                        .background(listBg)
                        .border(0.6.dp, listBorder, listShape)
                ) {
                    listContent()
                }
            } else {
                QFunCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = horizontalPadding),
                    shape = QFunTheme.shapes.card
                ) {
                    listContent()
                }
            }
        }
    }
}
