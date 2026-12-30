package me.yxp.qfun.ui.feature.config.overlays

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.conf.ShortcutConfig
import me.yxp.qfun.ui.designsystem.components.lists.CheckmarkIcon
import me.yxp.qfun.ui.designsystem.components.templates.ConfigSheetScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress
import me.yxp.qfun.utils.qq.HostInfo

private data class ShortcutOption(
    val id: Int,
    val label: String,
    val conflictHint: String? = null
)

@Composable
fun ShortcutBarConfigSheet(
    currentConfig: ShortcutConfig,
    onSave: (ShortcutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedIds by remember(currentConfig) { mutableStateOf(currentConfig.visibleIds) }
    val hasBubblesSlot = HostInfo.versionCode >= 11310

    val options = remember(hasBubblesSlot) {
        buildList {
            add(ShortcutOption(1000, "语音"))
            add(ShortcutOption(1001, "表情"))
            add(ShortcutOption(1003, "相册"))
            add(ShortcutOption(1005, "相机"))
            add(ShortcutOption(1004, "红包", conflictHint = if (hasBubblesSlot) "与泡泡互斥" else null))
            if (hasBubblesSlot) add(ShortcutOption(1016, "泡泡", conflictHint = "与红包互斥"))
            add(ShortcutOption(1006, "加号"))
        }
    }

    ConfigSheetScaffold(
        title = "快捷栏精简",
        onDismiss = onDismiss,
        onSave = { onSave(ShortcutConfig(selectedIds)) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { option ->
                        val isSelected = option.id in selectedIds
                        ShortcutToggleTile(
                            option = option,
                            selected = isSelected,
                            onClick = {
                                val next = selectedIds.toMutableSet()
                                if (option.id in next) {
                                    next.remove(option.id)
                                } else {
                                    next.add(option.id)
                                    if (option.id == 1004) next.remove(1016)
                                    if (option.id == 1016) next.remove(1004)
                                }
                                selectedIds = next
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutToggleTile(
    option: ShortcutOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    val shape = QFunTheme.shapes.button
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.13f)
            colors.isDark -> Color.White.copy(alpha = 0.08f)
            else -> Color.Black.copy(alpha = 0.045f)
        },
        animationSpec = QFunMotion.fastTween(),
        label = "shortcutTileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> colors.accent.copy(alpha = if (colors.isDark) 0.55f else 0.40f)
            colors.isDark -> Color.White.copy(alpha = 0.12f)
            else -> Color.Black.copy(alpha = 0.08f)
        },
        animationSpec = QFunMotion.fastTween(),
        label = "shortcutTileBorder"
    )

    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .qfunSpatialPress(enabled = true, pressedScale = 0.96f, shape = shape)
            .clip(shape)
            .background(bgColor)
            .border(0.6.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.label,
                style = QFunTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) colors.accentContent else colors.textPrimary,
                maxLines = 1
            )
            if (option.conflictHint != null) {
                Text(
                    text = option.conflictHint,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    color = colors.textTertiary,
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) colors.accent else Color.Transparent)
                .border(
                    width = 1.3.dp,
                    color = if (selected) colors.accent else colors.textTertiary.copy(alpha = 0.48f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                CheckmarkIcon(tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    }
}
