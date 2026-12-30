package me.yxp.qfun.ui.feature.config.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import me.yxp.qfun.conf.CrashConfig
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.templates.ConfigSheetScaffold

@Composable
fun CrashDialogConfigSheet(
    currentConfig: CrashConfig,
    onSave: (CrashConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }

    ConfigSheetScaffold(
        title = "崩溃提示",
        onDismiss = onDismiss,
        onSave = { onSave(draft) }
    ) {
        QFunSection(title = "弹窗触发") {
            SwitchRow(
                title = "前台崩溃弹窗",
                description = "在前台崩溃时弹出提示窗口",
                checked = draft.foregroundDialog,
                onCheckedChange = { draft = draft.copy(foregroundDialog = it) }
            )
        }

        QFunSection(title = "静默过滤") {
            SwitchRow(
                title = "后台崩溃静默",
                description = "后台崩溃时不弹窗，仅记录日志",
                checked = draft.backgroundSilent,
                onCheckedChange = { draft = draft.copy(backgroundSilent = it) }
            )
            QFunDivider(startIndent = 16.dp)
            SwitchRow(
                title = "仅主进程弹窗",
                description = "子进程崩溃仅静默记录",
                checked = draft.mainProcessOnly,
                onCheckedChange = { draft = draft.copy(mainProcessOnly = it) }
            )
            QFunDivider(startIndent = 16.dp)
            SwitchRow(
                title = "子线程异常静默",
                description = "子线程异常不触发崩溃弹窗",
                checked = draft.childThreadSilent,
                onCheckedChange = { draft = draft.copy(childThreadSilent = it) }
            )
        }
    }
}
