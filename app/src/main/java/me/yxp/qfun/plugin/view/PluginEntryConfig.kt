package me.yxp.qfun.plugin.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import me.yxp.qfun.ui.components.atoms.DialogButton
import me.yxp.qfun.ui.components.dialogs.BaseDialogSurface
import me.yxp.qfun.ui.components.listitems.SwitchItem
import me.yxp.qfun.utils.qq.QQCurrentEnv

enum class PluginEntryMode(val preferenceValue: String, val title: String, val description: String) {
    FLOATING("floating", "悬浮窗", "使用可拖动悬浮图标"),
    PLUS_PANEL("plus_panel", "加号菜单", "在聊天加号面板中显示脚本菜单");

    companion object {
        val DEFAULT = setOf(FLOATING)

        /** 解析已启用的入口集合；空串表示全部关闭，无法识别时回退默认 */
        fun parse(value: String?): Set<PluginEntryMode> = when {
            value == null -> DEFAULT
            value.isEmpty() -> emptySet()
            else -> value.split(',')
                .mapNotNull { raw -> entries.firstOrNull { it.preferenceValue == raw } }
                .toSet()
                .ifEmpty { DEFAULT }
        }
    }
}

object PluginEntryConfig {
    const val KEY = "plugin_entry_mode"

    var modes: Set<PluginEntryMode>
        get() = PluginEntryMode.parse(QQCurrentEnv.globalPreference.getString(KEY, null))
        set(value) {
            QQCurrentEnv.globalPreference.edit {
                putString(KEY, value.joinToString(",") { it.preferenceValue })
            }
            PluginViewLoader.refreshEntry()
            PluginPlusPanelEntry.refreshPanels()
        }

    @Composable
    fun Content(onDismiss: () -> Unit) {
        var selected by remember { mutableStateOf(modes) }
        BaseDialogSurface(
            title = "脚本入口方式",
            bottomBar = { DialogButton("完成", onDismiss, true) }
        ) {
            PluginEntryMode.entries.forEach { entry ->
                SwitchItem(
                    title = entry.title,
                    description = entry.description,
                    checked = entry in selected,
                    onCheckedChange = { checked ->
                        selected = if (checked) selected + entry else selected - entry
                        modes = selected
                    }
                )
            }
        }
    }
}
