package me.yxp.qfun.ui.feature.storage

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.components.chrome.QFunEmptyState
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.lists.CheckmarkIcon
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.overlay.QFunConfirmDialog
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunChip
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCompactButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSpinner
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSquircleBadge
import me.yxp.qfun.ui.designsystem.components.primitives.QFunStatusCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTone
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.glass.GlassTier
import me.yxp.qfun.ui.designsystem.glass.QFunGlassSurface
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam
import me.yxp.qfun.utils.ui.HighlightUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageCleanScreen(
    viewModel: StorageCleanViewModel,
    onBackClick: () -> Unit
) {
    val listState = rememberLazyListState()
    val collapseProgress by rememberCollapseProgress(listState)
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }

    val handleBack: () -> Unit = {
        when {
            viewModel.confirmAction != null -> viewModel.dismissConfirm()
            viewModel.isMultiSelectMode -> viewModel.exitMultiSelectMode()
            isSearchExpanded || viewModel.searchQuery.isNotEmpty() -> {
                isSearchExpanded = false
                viewModel.searchQuery = ""
            }
            else -> onBackClick()
        }
    }

    BackHandler(onBack = handleBack)

    QFunLargeTitleScaffold(
        title = "存储空间",
        collapseProgress = collapseProgress,
        showBackButton = true,
        onBackClick = handleBack,
        searchQuery = viewModel.searchQuery,
        onSearchQueryChange = { viewModel.searchQuery = it },
        isSearchExpanded = isSearchExpanded,
        onSearchExpandedChange = { isSearchExpanded = it },
        searchHint = "搜索缓存目录...",
        topBarActions = {
            QFunCompactButton(
                text = if (viewModel.isMultiSelectMode) "完成" else "多选",
                onClick = {
                    QFunHaptics.tick(haptic)
                    viewModel.toggleMultiSelectMode()
                },
                tone = if (viewModel.isMultiSelectMode) QFunTone.Accent else QFunTone.Neutral
            )
        },
        floatingBottomContent = if (viewModel.isMultiSelectMode) {
            {
                AnimatedVisibility(
                    visible = viewModel.isMultiSelectMode,
                    enter = slideInVertically(QFunMotion.emphasizedTween()) { it } + fadeIn(),
                    exit = slideOutVertically(QFunMotion.standardTween()) { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                ) {
                    BatchCleanGlassBar(
                        selectedCount = viewModel.selectedNames.size,
                        selectedSizeText = viewModel.formatSize(viewModel.selectedBytes),
                        isCleaning = viewModel.isBatchCleaning,
                        onSelectAllNonEmpty = viewModel::selectAllNonEmpty,
                        onCleanSelected = viewModel::requestBatchClean
                    )
                }
            }
        } else {
            null
        },
        overlays = {
            when (val action = viewModel.confirmAction) {
                is StorageConfirmAction.Single -> {
                    QFunConfirmDialog(
                        visible = true,
                        title = "确认清理",
                        message = "确定清理「${action.name}」？清理后相关缓存数据将丢失。",
                        confirmText = "清理",
                        dismissText = "取消",
                        confirmStyle = QFunButtonStyle.Danger,
                        onDismiss = viewModel::dismissConfirm,
                        onConfirm = viewModel::executeConfirmedClean
                    )
                }

                is StorageConfirmAction.Batch -> {
                    QFunConfirmDialog(
                        visible = true,
                        title = "批量清理 ${action.names.size} 项",
                        message = "预计释放 ${viewModel.formatSize(action.estimatedBytes)}，清理后相关缓存数据将丢失。",
                        confirmText = "开始清理",
                        dismissText = "取消",
                        confirmStyle = QFunButtonStyle.Danger,
                        onDismiss = viewModel::dismissConfirm,
                        onConfirm = viewModel::executeConfirmedClean
                    )
                }

                null -> Unit
            }
        }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "storage_title") {
                QFunLargeTitleHeader(
                    title = "存储空间",
                    collapseProgress = collapseProgress
                )
            }

            item(key = "storage_summary_card") {
                IosStorageOverviewCard(
                    totalSizeText = viewModel.formatSize(viewModel.totalScannedBytes),
                    totalBytes = viewModel.totalScannedBytes,
                    summaries = viewModel.categorySummaries,
                    scannedCount = viewModel.scannedCount,
                    totalCount = viewModel.totalItemCount
                )
            }

            item(key = "storage_controls") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QFunChip(
                        text = "按大小排序",
                        selected = viewModel.sortBySize
                    ) {
                        QFunHaptics.tick(haptic)
                        viewModel.sortBySize = !viewModel.sortBySize
                    }
                    QFunChip(
                        text = "隐藏空项",
                        selected = viewModel.hideEmpty
                    ) {
                        QFunHaptics.tick(haptic)
                        viewModel.hideEmpty = !viewModel.hideEmpty
                    }
                }
            }

            val groups = viewModel.groupedEntries
            if (groups.isEmpty()) {
                item(key = "storage_empty") {
                    QFunEmptyState(
                        message = if (viewModel.searchQuery.isNotEmpty()) {
                            "未找到匹配缓存目录"
                        } else {
                            "当前筛选条件下无缓存项"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )
                }
            } else {
                groups.forEach { (category, items) ->
                    item(key = "group_${category.name}") {
                        QFunSection(
                            title = category.title,
                            modifier = Modifier.animateItem()
                        ) {
                            items.forEachIndexed { index, entry ->
                                if (index > 0) QFunDivider(startIndent = 58.dp)
                                StorageEntryRow(
                                    entry = entry,
                                    sizeBytes = viewModel.sizeMap[entry.name],
                                    formattedSize = viewModel.sizeMap[entry.name]?.let(viewModel::formatSize),
                                    searchQuery = viewModel.searchQuery,
                                    isMultiSelect = viewModel.isMultiSelectMode,
                                    isSelected = entry.name in viewModel.selectedNames,
                                    isCleaning = viewModel.cleaningItem == entry.name,
                                    busy = viewModel.cleaningItem != null || viewModel.isBatchCleaning,
                                    onToggleSelect = {
                                        QFunHaptics.tick(haptic)
                                        viewModel.toggleSelect(entry.name)
                                    },
                                    onCleanClick = { viewModel.requestSingleClean(entry.name) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IosStorageOverviewCard(
    totalSizeText: String,
    totalBytes: Long,
    summaries: List<StorageCategorySummary>,
    scannedCount: Int,
    totalCount: Int
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val isScanning = scannedCount < totalCount

    QFunStatusCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = totalSizeText,
                        style = typography.displayLarge,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isScanning) "已扫描 $scannedCount / $totalCount 项" else "共 $totalCount 个缓存目录",
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (isScanning) {
                    QFunSpinner(size = 24.dp, strokeWidth = 2.6.dp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // iOS-style proportional colored storage bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(QFunTheme.shapes.pill)
                    .background(colors.surfaceSubtle),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (totalBytes > 0L) {
                    summaries
                        .filter { it.bytes > 0L }
                        .forEach { summary ->
                            val rawFraction = (summary.bytes.toFloat() / totalBytes.toFloat())
                                .coerceAtLeast(0.025f)
                            val animatedFraction by animateFloatAsState(
                                targetValue = rawFraction,
                                animationSpec = QFunMotion.emphasizedTween(),
                                label = "storageBar_${summary.category.name}"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(animatedFraction.coerceAtLeast(0.01f))
                                    .fillMaxHeight()
                                    .background(summary.category.barColor)
                            )
                        }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                summaries.forEach { summary ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(summary.category.barColor)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = summary.category.title,
                            style = typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageEntryRow(
    entry: StorageCleanEntry,
    sizeBytes: Long?,
    formattedSize: String?,
    searchQuery: String,
    isMultiSelect: Boolean,
    isSelected: Boolean,
    isCleaning: Boolean,
    busy: Boolean,
    onToggleSelect: () -> Unit,
    onCleanClick: () -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val highlightedName = HighlightUtils.highlightText(
        text = entry.name,
        query = searchQuery,
        highlightColor = colors.accent,
        baseColor = colors.textPrimary
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isMultiSelect) {
                    Modifier
                        .qfunRowGleam()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleSelect
                        )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QFunSquircleBadge(glyph = entry.category.glyph)
        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = highlightedName, style = typography.titleSmall)
            Spacer(modifier = Modifier.height(2.dp))
            if (formattedSize == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QFunSpinner(size = 12.dp, strokeWidth = 1.6.dp, color = colors.textSecondary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "计算中...",
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            } else {
                Text(
                    text = formattedSize,
                    style = typography.bodySmall,
                    color = if ((sizeBytes ?: 0L) > 50L * 1024 * 1024) colors.warning else colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        if (isMultiSelect) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accent else colors.surfaceSubtle),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    CheckmarkIcon(tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        } else {
            QFunCompactButton(
                text = if (isCleaning) "清理中" else "清理",
                onClick = onCleanClick,
                tone = if ((sizeBytes ?: 0L) > 0L) QFunTone.Success else QFunTone.Neutral,
                enabled = !busy
            )
        }
    }
}

@Composable
private fun BatchCleanGlassBar(
    selectedCount: Int,
    selectedSizeText: String,
    isCleaning: Boolean,
    onSelectAllNonEmpty: () -> Unit,
    onCleanSelected: () -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    QFunGlassSurface(
        tier = GlassTier.FloatingBar,
        shape = QFunTheme.shapes.cardLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "已选 $selectedCount 项",
                    style = typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = selectedSizeText,
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QFunCompactButton(
                    text = "选非空",
                    onClick = onSelectAllNonEmpty,
                    tone = QFunTone.Neutral,
                    enabled = !isCleaning
                )
                QFunCompactButton(
                    text = if (isCleaning) "清理中..." else "清理所选",
                    onClick = onCleanSelected,
                    tone = QFunTone.Danger,
                    enabled = selectedCount > 0 && !isCleaning
                )
            }
        }
    }
}
