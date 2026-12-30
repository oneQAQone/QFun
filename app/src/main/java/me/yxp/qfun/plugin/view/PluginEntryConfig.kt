package me.yxp.qfun.plugin.view

import androidx.core.content.edit
import me.yxp.qfun.utils.qq.QQCurrentEnv

enum class PluginEntryMode(val preferenceValue: String, val title: String, val description: String) {
    FLOATING("floating", "悬浮窗", "使用可拖动悬浮图标"),
    PLUS_PANEL("plus_panel", "加号菜单", "在聊天加号面板中显示脚本菜单");

    companion object {
        val DEFAULT = setOf(FLOATING)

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
        }
}
