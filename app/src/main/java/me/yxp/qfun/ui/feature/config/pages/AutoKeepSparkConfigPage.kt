package me.yxp.qfun.ui.feature.config.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.yxp.qfun.conf.SparkConfig
import me.yxp.qfun.ui.designsystem.components.lists.ActionRow
import me.yxp.qfun.ui.designsystem.components.lists.InputRow
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassSheetHost
import me.yxp.qfun.ui.designsystem.components.overlay.QFunMultiSelectorBody
import me.yxp.qfun.ui.designsystem.components.overlay.QFunSheetSurface
import me.yxp.qfun.ui.designsystem.components.overlay.SelectionOption
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.components.templates.ConfigPageScaffold
import me.yxp.qfun.utils.qq.FriendTool
import me.yxp.qfun.utils.qq.TroopTool

@Composable
fun AutoKeepSparkConfigPage(
    currentConfig: SparkConfig,
    onSave: (SparkConfig) -> Unit,
    onBack: () -> Unit
) {
    var messageText by remember(currentConfig) { mutableStateOf(currentConfig.message) }
    var hourText by remember(currentConfig) {
        mutableStateOf(currentConfig.hour.toString().padStart(2, '0'))
    }
    var minuteText by remember(currentConfig) {
        mutableStateOf(currentConfig.minute.toString().padStart(2, '0'))
    }
    var secondText by remember(currentConfig) {
        mutableStateOf(currentConfig.second.toString().padStart(2, '0'))
    }
    var contacts by remember(currentConfig) { mutableStateOf(currentConfig.contacts) }
    var showTargetSheet by remember { mutableStateOf(false) }

    val hourVal = hourText.toIntOrNull()
    val minuteVal = minuteText.toIntOrNull()
    val secondVal = secondText.toIntOrNull()
    val hourValid = hourVal != null && hourVal in 0..23
    val minuteValid = minuteVal != null && minuteVal in 0..59
    val secondValid = secondVal != null && secondVal in 0..59
    val timeValid = hourValid && minuteValid && secondValid

    fun buildConfig(): SparkConfig = SparkConfig(
        contacts = contacts,
        message = messageText,
        hour = (hourVal ?: 0).coerceIn(0, 23),
        minute = (minuteVal ?: 0).coerceIn(0, 59),
        second = (secondVal ?: 0).coerceIn(0, 59)
    )

    ConfigPageScaffold(
        title = "自动续火",
        saveText = "保存并生效",
        saveEnabled = timeValid,
        onBack = onBack,
        onSave = { onSave(buildConfig()) },
        overlays = {
            QFunGlassSheetHost(
                state = if (showTargetSheet) Unit else null,
                onDismiss = { showTargetSheet = false }
            ) {
                SparkTargetSelectorSheet(
                    currentSelection = contacts,
                    onDismiss = { showTargetSheet = false },
                    onConfirm = {
                        contacts = it
                        showTargetSheet = false
                    }
                )
            }
        }
    ) {
        QFunSection {
            InputRow(
                title = "发送内容",
                value = messageText,
                onValueChange = { messageText = it },
                placeholder = "续火",
                singleLine = false
            )
        }

        QFunSection(title = "每日发送时间") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QFunTextField(
                    value = hourText,
                    onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                    label = "时",
                    hint = "00",
                    isError = !hourValid,
                    supportingText = if (!hourValid) "0~23" else null,
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                QFunTextField(
                    value = minuteText,
                    onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                    label = "分",
                    hint = "00",
                    isError = !minuteValid,
                    supportingText = if (!minuteValid) "0~59" else null,
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                QFunTextField(
                    value = secondText,
                    onValueChange = { secondText = it.filter(Char::isDigit).take(2) },
                    label = "秒",
                    hint = "00",
                    isError = !secondValid,
                    supportingText = if (!secondValid) "0~59" else null,
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        QFunSection(title = "目标列表") {
            ActionRow(
                title = "续火目标",
                valueText = if (contacts.isEmpty()) "未选择" else "已选 ${contacts.size} 个",
                onClick = { showTargetSheet = true }
            )
        }
    }
}

@Composable
private fun SparkTargetSelectorSheet(
    currentSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    var items by remember { mutableStateOf<List<SelectionOption>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selected by remember(currentSelection) { mutableStateOf(currentSelection) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val groups = TroopTool.getGroupList().map {
                    SelectionOption("${it.group}(群聊)", it.groupName, "群聊 · ${it.group}")
                }
                val friends = FriendTool.getAllFriend().map {
                    SelectionOption(
                        "${it.uin}(好友)",
                        it.remark.ifEmpty { it.name },
                        "好友 · ${it.uin}"
                    )
                }
                (groups + friends).sortedByDescending { it.id in currentSelection }
            }.getOrDefault(emptyList())
        }
        items = loaded
        isLoading = false
    }

    QFunSheetSurface(
        title = "选择续火目标",
        scrollable = false,
        bottomBar = {
            QFunButton(
                text = "取消",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
            QFunButton(
                text = "确定",
                onClick = { onConfirm(selected) },
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        QFunMultiSelectorBody(
            items = items,
            isLoading = isLoading,
            selectedIds = selected,
            onSelectionChange = { selected = it },
            horizontalPadding = 0.dp,
            categoryFilters = listOf(
                "群聊" to { it.id.endsWith("(群聊)") },
                "好友" to { it.id.endsWith("(好友)") }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
        )
    }
}
