package me.yxp.qfun.ui.feature.config.overlays

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.yxp.qfun.conf.IceBreakWelcomeConfig
import me.yxp.qfun.conf.OthersJoinMode
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SelectionRow
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.templates.ConfigSheetScaffold

@Composable
fun IceBreakWelcomeConfigSheet(
    currentConfig: IceBreakWelcomeConfig,
    onSave: (IceBreakWelcomeConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }

    ConfigSheetScaffold(
        title = "入群欢迎净化",
        onDismiss = onDismiss,
        onSave = { onSave(draft) }
    ) {
        QFunSection(title = "自己入群") {
            SwitchRow(
                title = "隐藏新人欢迎卡片",
                description = "进群后不再插入新人欢迎大卡片",
                checked = draft.hideSelfWelcomeCard,
                onCheckedChange = { draft = draft.copy(hideSelfWelcomeCard = it) }
            )
        }

        QFunSection(
            title = "他人入群",
            modifier = Modifier.selectableGroup()
        ) {
            SelectionRow(
                title = "完整保留",
                subtitle = "保留「欢迎」入口和自动弹开面板",
                isSelected = draft.othersJoinMode == OthersJoinMode.KEEP_ALL,
                onClick = { draft = draft.copy(othersJoinMode = OthersJoinMode.KEEP_ALL) }
            )
            QFunDivider(startIndent = 16.dp)
            SelectionRow(
                title = "仅禁止自动展开",
                subtitle = "点击灰条「欢迎」时才展开面板",
                isSelected = draft.othersJoinMode == OthersJoinMode.NO_AUTO_EXPAND,
                onClick = { draft = draft.copy(othersJoinMode = OthersJoinMode.NO_AUTO_EXPAND) }
            )
            QFunDivider(startIndent = 16.dp)
            SelectionRow(
                title = "彻底隐藏入口",
                subtitle = "灰条上不再显示「欢迎」按钮",
                isSelected = draft.othersJoinMode == OthersJoinMode.HIDE_ENTRY,
                onClick = { draft = draft.copy(othersJoinMode = OthersJoinMode.HIDE_ENTRY) }
            )
        }
    }
}
