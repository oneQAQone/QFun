package me.yxp.qfun.ui.feature.config.pages

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.conf.RepeatConfig
import me.yxp.qfun.ui.designsystem.components.lists.ActionRow
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCompactButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTone
import me.yxp.qfun.ui.designsystem.components.templates.ConfigPageScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

@Composable
fun RepeatMsgConfigPage(
    currentConfig: RepeatConfig,
    bitmap: Bitmap?,
    bitmapVersion: Int,
    onPickIcon: () -> Unit,
    onResetIcon: () -> Unit = {},
    onSave: (RepeatConfig) -> Unit,
    onBack: () -> Unit
) {
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }
    val colors = QFunTheme.colors
    val previewShape = QFunTheme.shapes.small
    val previewBg = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
    val previewBorder = if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    ConfigPageScaffold(
        title = "消息复读",
        onBack = onBack,
        onSave = { onSave(draft) }
    ) {
        QFunSection(title = "气泡快捷图标") {
            SwitchRow(
                title = "显示快捷图标",
                description = "在消息气泡旁显示复读按钮",
                checked = draft.enableIcon,
                onCheckedChange = { draft = draft.copy(enableIcon = it) }
            )

            AnimatedVisibility(
                visible = draft.enableIcon,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column {
                    QFunDivider(startIndent = 16.dp)
                    SwitchRow(
                        title = "双击触发",
                        description = "防止误触，需双击图标复读",
                        checked = draft.doubleClick,
                        onCheckedChange = { draft = draft.copy(doubleClick = it) }
                    )
                    QFunDivider(startIndent = 16.dp)
                    val currentBitmap = remember(bitmap, bitmapVersion) { bitmap }
                    ActionRow(
                        title = "自定义图标",
                        description = if (currentBitmap != null) "已设置自定义图标" else "当前使用默认图标",
                        onClick = onPickIcon,
                        trailingContent = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentBitmap != null) {
                                    QFunCompactButton(
                                        text = "恢复默认",
                                        onClick = onResetIcon,
                                        tone = QFunTone.Neutral
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(previewShape)
                                        .background(previewBg)
                                        .border(0.6.dp, previewBorder, previewShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (currentBitmap != null) {
                                        Icon(
                                            bitmap = currentBitmap.asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(QFunTheme.shapes.scaled(6.dp)),
                                            tint = Color.Unspecified
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_action_repeat),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }

        QFunSection(title = "其他触发方式") {
            SwitchRow(
                title = "长按菜单",
                description = "长按消息在菜单中显示复读选项",
                checked = draft.enableMenu,
                onCheckedChange = { draft = draft.copy(enableMenu = it) }
            )
            QFunDivider(startIndent = 16.dp)
            SwitchRow(
                title = "右滑复读",
                description = "向右拖动消息气泡，进度环填满后松手即可复读",
                checked = draft.enableSwipe,
                onCheckedChange = { draft = draft.copy(enableSwipe = it) }
            )
        }
    }
}
