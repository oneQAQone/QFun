package me.yxp.qfun.plugin.ui

import me.yxp.qfun.utils.qq.FriendTool
import me.yxp.qfun.utils.qq.TroopTool

/** IDs are stable across duplicate names, filtering and sorting. Load contacts only on presentation. */
class PluginSelector internal constructor(
    private val title: String,
    callback: String,
    private val present: (UiSpec) -> Unit
) {
    private val confirm = DialogAction("确定", callback)
    private val options = linkedMapOf<String, String>()
    private val selected = linkedSetOf<String>()
    private var single = false
    private var source: (suspend () -> Map<String, String>)? = null

    init {
        require(title.isNotBlank()) { "选择器标题不能为空" }
    }

    @JvmOverloads
    fun option(id: String, name: String, checked: Boolean = false) = apply {
        require(source == null) { "不能混用通讯录与自定义选项" }
        require(id.isNotBlank() && id !in options) { "选项 ID 为空或重复: $id" }
        options[id] = name
        if (checked) selected += id
    }

    fun options(entries: Map<String, String>) = apply {
        require(source == null && entries.keys.all { it.isNotBlank() && it !in options }) {
            "选项 ID 为空、重复或已使用通讯录"
        }
        options.putAll(entries)
    }

    fun single() = apply { single = true }

    fun selected(vararg ids: String) = apply {
        require(ids.none { it.isBlank() }) { "默认选项 ID 不能为空" }
        selected.clear()
        selected.addAll(ids)
    }

    fun groups() = load {
        TroopTool.getGroupList().associate { it.group to it.groupName.ifBlank { it.group } }
    }

    fun friends() = load {
        FriendTool.getAllFriend().associate { friend ->
            friend.uin to friend.remark.ifBlank { friend.name.ifBlank { friend.uin } }
        }
    }

    fun members(group: String) = apply {
        require(group.isNotBlank()) { "群号不能为空" }
        load {
            TroopTool.getGroupMemberList(group).associate { it.uin to it.uinName.ifBlank { it.uin } }
        }
    }

    internal fun load(loader: suspend () -> Map<String, String>) = apply {
        require(options.isEmpty() && source == null) { "一个选择器只能使用一个数据源" }
        source = loader
    }

    fun show(): PluginWindow = open(false)

    fun push(): PluginWindow = open(true)

    private fun open(stacked: Boolean): PluginWindow {
        require(!single || selected.size <= 1) { "单选模式最多预选一项" }
        val spec = SelectorSpec(title, options.toMap(), selected.toSet(), confirm, single, source, stacked)
        present(spec)
        return spec.window
    }
}
