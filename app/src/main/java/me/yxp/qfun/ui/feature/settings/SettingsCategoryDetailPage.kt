package me.yxp.qfun.ui.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.chrome.QFunEmptyState
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.lists.GroupedFeatureRow
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.utils.ui.HighlightUtils

@Composable
internal fun SettingsCategoryDetailPage(
    title: String,
    items: List<FunctionItemUi>,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onConfigClick: (String) -> Unit,
    overlays: @Composable () -> Unit
) {
    val listState = rememberLazyListState()
    val collapseProgress by rememberCollapseProgress(listState)
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val colors = QFunTheme.colors

    val enabledCount = items.count { it.isEnabled }
    val filteredItems = remember(items, searchQuery) {
        items.filter { item ->
            searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true)
        }
    }

    val handleDetailBack: () -> Unit = {
        if (isSearchExpanded || searchQuery.isNotEmpty()) {
            isSearchExpanded = false
            searchQuery = ""
        } else {
            onBack()
        }
    }

    BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty(), onBack = handleDetailBack)

    QFunLargeTitleScaffold(
        title = title,
        collapseProgress = collapseProgress,
        showBackButton = true,
        onBackClick = handleDetailBack,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        isSearchExpanded = isSearchExpanded,
        onSearchExpandedChange = { isSearchExpanded = it },
        searchHint = "搜索「$title」功能...",
        overlays = { overlays() }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            item(key = "detail_large_title") {
                QFunLargeTitleHeader(
                    title = title,
                    badgeText = if (items.isNotEmpty()) "$enabledCount/${items.size}" else null,
                    collapseProgress = collapseProgress
                )
            }

            if (filteredItems.isEmpty()) {
                item(key = "detail_empty") {
                    QFunEmptyState(
                        iconRes = R.drawable.ic_search,
                        message = "没有匹配的功能",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )
                }
            } else {
                item(key = "detail_group") {
                    QFunSection {
                        filteredItems.forEachIndexed { index, item ->
                            if (index > 0) QFunDivider(startIndent = 16.dp)
                            val titleText = if (searchQuery.isNotBlank()) {
                                HighlightUtils.highlightText(item.name, searchQuery, colors.accent, colors.textPrimary)
                            } else {
                                AnnotatedString(item.name)
                            }
                            val subtitleText = item.description.takeIf { it.isNotEmpty() }?.let { desc ->
                                if (searchQuery.isNotBlank()) {
                                    HighlightUtils.highlightText(desc, searchQuery, colors.accent, colors.textSecondary)
                                } else {
                                    AnnotatedString(desc)
                                }
                            }
                            GroupedFeatureRow(
                                title = titleText,
                                subtitle = subtitleText,
                                isChecked = item.isEnabled,
                                onCheckedChange = { onToggle(item.id, it) },
                                isAvailable = item.isAvailable,
                                isNeedRestart = item.isNeedRestart,
                                isConfigurable = item.isConfigurable,
                                onConfigClick = if (item.isConfigurable) { { onConfigClick(item.id) } } else null
                            )
                        }
                    }
                }
            }
        }
    }
}
