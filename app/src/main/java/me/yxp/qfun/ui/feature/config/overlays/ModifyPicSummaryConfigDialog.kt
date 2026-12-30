package me.yxp.qfun.ui.feature.config.overlays

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import me.yxp.qfun.conf.SummaryConfig
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.components.templates.ConfigDialogScaffold

@Composable
fun ModifyPicSummaryConfigDialog(
    currentConfig: SummaryConfig,
    onSave: (SummaryConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var summaryOrUrl by remember(currentConfig) { mutableStateOf(currentConfig.summaryOrUrl) }
    var keyText by remember(currentConfig) { mutableStateOf(currentConfig.key) }
    val trimmed = summaryOrUrl.trim()
    val showJsonKey = trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        keyText.isNotEmpty()

    ConfigDialogScaffold(
        title = "图片外显文本",
        onDismiss = onDismiss,
        onSave = { onSave(SummaryConfig(key = keyText, summaryOrUrl = summaryOrUrl)) }
    ) {
        QFunTextField(
            value = summaryOrUrl,
            onValueChange = { summaryOrUrl = it },
            label = "外显文本或 API 链接",
            hint = "输入文本或 http(s)://...",
            clearable = true
        )
        AnimatedVisibility(
            visible = showJsonKey,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            QFunTextField(
                value = keyText,
                onValueChange = { keyText = it },
                label = "JSON 字段 Key（可选）",
                hint = "留空则显示整个响应",
                clearable = true
            )
        }
    }
}
