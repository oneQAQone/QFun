package me.yxp.qfun.ui.feature.hostui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.yxp.qfun.ui.designsystem.components.lists.ChevronRightIcon
import me.yxp.qfun.ui.designsystem.components.overlay.QFunSheetSurface
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCompactButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTone
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam
import me.yxp.qfun.ui.host.PluginMenuActionUi
import me.yxp.qfun.ui.host.PluginMenuBlockUi
import me.yxp.qfun.utils.ui.sanitizeDisplayName
import kotlin.math.roundToInt

@Composable
internal fun PluginMenuSheetContent(
    initialBlocks: List<PluginMenuBlockUi>,
    onDismiss: () -> Unit,
    onReloadPlugin: (String) -> Unit,
    onOrderChanged: (List<String>) -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    var blocks by remember(initialBlocks) { mutableStateOf(initialBlocks) }
    var isSorting by remember { mutableStateOf(false) }

    val cardShape = QFunTheme.shapes.innerCard
    val cardFill = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
    val cardBorder = if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    QFunSheetSurface(
        title = if (isSorting) "排序脚本" else "脚本菜单",
        subtitle = if (isSorting) "拖动左侧手柄调整顺序" else null,
        scrollable = false,
        trailingHeader = if (isSorting || blocks.size > 1) {
            {
                QFunCompactButton(
                    text = if (isSorting) "完成" else "排序",
                    onClick = { isSorting = !isSorting },
                    tone = if (isSorting) QFunTone.Success else QFunTone.Accent
                )
            }
        } else {
            null
        }
    ) {
        when {
            blocks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无运行中的脚本菜单",
                        style = typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }

            isSorting -> {
                PluginSortList(
                    blocks = blocks,
                    onMove = { from, to ->
                        blocks = blocks.toMutableList().apply { add(to, removeAt(from)) }
                        onOrderChanged(blocks.map { it.pluginId })
                    }
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(blocks, key = { it.pluginId }) { block ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(cardFill)
                                .border(0.6.dp, cardBorder, cardShape)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sanitizeDisplayName(block.name),
                                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                QFunCompactButton(
                                    text = "重载",
                                    onClick = {
                                        onDismiss()
                                        onReloadPlugin(block.pluginId)
                                    },
                                    tone = QFunTone.Neutral
                                )
                            }

                            block.actions.forEach { action ->
                                QFunDivider(startIndent = 16.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .qfunRowGleam()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                action.onClick()
                                                onDismiss()
                                            }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = action.name,
                                        style = typography.bodyMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ChevronRightIcon(tint = colors.textTertiary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSortList(
    blocks: List<PluginMenuBlockUi>,
    onMove: (Int, Int) -> Unit
) {
    val colors = QFunTheme.colors
    val rowHeight = 48.dp
    val gap = 10.dp
    val density = LocalDensity.current
    val stride = with(density) { (rowHeight + gap).toPx() }
    val edgeThreshold = with(density) { 48.dp.toPx() }
    val scrollState = rememberScrollState()
    var viewportHeight by remember { mutableIntStateOf(0) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var grabY by remember { mutableFloatStateOf(0f) }
    val target = if (dragIndex < 0) -1
    else (dragIndex + (dragOffset / stride).roundToInt()).coerceIn(0, blocks.lastIndex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 400.dp)
            .onGloballyPositioned { viewportHeight = it.size.height }
            .verticalScroll(scrollState)
    ) {
        blocks.forEachIndexed { index, block ->
            val shift = when {
                index == dragIndex -> dragOffset
                index > dragIndex && index <= target -> -stride
                index < dragIndex && index >= target -> stride
                else -> 0f
            }
            val shape = QFunTheme.shapes.button
            val rowBg = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
            val rowBorder = if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .zIndex(if (index == dragIndex) 1f else 0f)
                    .graphicsLayer { translationY = shift }
                    .clip(shape)
                    .background(rowBg)
                    .border(0.6.dp, rowBorder, shape),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(48.dp)
                        .pointerInput(blocks.size, index) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragIndex = index
                                    dragOffset = 0f
                                    grabY = offset.y
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val pointerY = index * stride + grabY + dragOffset - scrollState.value
                                    val step = when {
                                        pointerY < edgeThreshold && amount.y < 0 -> amount.y
                                        pointerY > viewportHeight - edgeThreshold && amount.y > 0 -> amount.y
                                        else -> 0f
                                    }
                                    if (step != 0f) dragOffset += scrollState.dispatchRawDelta(step)
                                },
                                onDragCancel = {
                                    dragIndex = -1
                                    dragOffset = 0f
                                },
                                onDragEnd = {
                                    val from = dragIndex
                                    val to = (from + (dragOffset / stride).roundToInt())
                                        .coerceIn(0, blocks.lastIndex)
                                    dragIndex = -1
                                    dragOffset = 0f
                                    if (from in blocks.indices && to != from) onMove(from, to)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(2.dp)
                                    .background(colors.textSecondary, QFunTheme.shapes.pill)
                            )
                        }
                    }
                }
                Text(
                    text = sanitizeDisplayName(block.name),
                    modifier = Modifier.padding(end = 16.dp),
                    color = colors.textPrimary,
                    style = QFunTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (index != blocks.lastIndex) Spacer(modifier = Modifier.height(gap))
        }
    }
}
