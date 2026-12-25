package me.yxp.qfun.plugin.ui

/** BeanShell sees ordinary Java methods. No Activity or Compose state is held by the builder. */
class PluginDialog internal constructor(
    private val title: String,
    private val layout: Layout,
    private val present: (UiSpec) -> Unit
) {
    private val common = mutableListOf<DialogItem>()
    private val tabs = linkedMapOf<String, MutableList<DialogItem>>()
    private val items get() = tabs.values.lastOrNull() ?: common
    private val values = linkedMapOf<String, Any>()
    private var confirm: DialogAction? = null
    private var cancel: String? = null
    private var refresh: DialogAction? = null
    private var onOpen: DialogAction? = null
    private val changes = linkedMapOf<String, DialogAction>()
    private val menus = mutableListOf<DialogItem.Icon>()
    private val conditions = linkedMapOf<String, Pair<String, Any>>()

    init {
        require(title.isNotBlank()) { "界面标题不能为空" }
    }

    fun text(message: String) = apply { items += DialogItem.Text(message) }

    fun section(title: String) = apply { items += DialogItem.Section(title) }

    fun divider() = apply { items += DialogItem.Divider }

    /** Carry context such as a peer ID without sharing mutable globals between menu clicks. */
    fun data(key: String, value: String) = apply { addValue(key, value) }

    @JvmOverloads
    fun input(key: String, label: String, value: String = "", hint: String = "") = apply {
        addValue(key, value)
        items += DialogItem.Input(key, label, hint, InputKind.TEXT)
    }

    @JvmOverloads
    fun textArea(key: String, label: String, value: String = "", hint: String = "") =
        field(key, label, "multiline", value, hint)

    @JvmOverloads
    fun field(key: String, label: String, type: String, value: String = "", hint: String = "") = apply {
        val kind = InputKind.entries.firstOrNull { it.name.equals(type, true) }
        requireNotNull(kind) { "输入类型可选 text、multiline、number、decimal、phone、email、url" }
        addValue(key, value)
        items += DialogItem.Input(key, label, hint, kind)
    }

    @JvmOverloads
    fun slider(
        key: String, label: String, min: Int, max: Int, value: Int, step: Int = 1, unit: String = ""
    ) = apply {
        val slider = DialogItem.Slider(key, label, min, max, step, unit)
        require(slider.accepts(value)) { "滑块 $key 的初始值不符合范围或步长" }
        addValue(key, value)
        items += slider
    }

    @JvmOverloads
    fun progress(key: String, label: String, percent: Int = 0) = apply {
        require(percent in 0..100) { "进度应为 0 到 100 的整数" }
        addValue(key, percent)
        items += DialogItem.Progress(key, label)
    }

    @JvmOverloads
    fun status(key: String, label: String, value: String = "") = apply {
        addValue(key, value)
        items += DialogItem.Status(key, label)
    }

    @JvmOverloads
    fun toggle(key: String, label: String, checked: Boolean, description: String? = null) = apply {
        addValue(key, checked)
        items += DialogItem.Toggle(key, label, description, card = false)
    }

    @JvmOverloads
    fun toggleCard(key: String, label: String, checked: Boolean, description: String? = null) = apply {
        addValue(key, checked)
        items += DialogItem.Toggle(key, label, description, card = true)
    }

    @JvmOverloads
    fun singleChoice(key: String, label: String, options: Array<String>, selected: Int = 0) = apply {
        require(selected in options.indices) { "单选项 $key 的默认下标无效" }
        val labels = options.toList().requireNoNulls()
        addValue(key, selected)
        items += DialogItem.Choice(key, label, labels, multiple = false)
    }

    @JvmOverloads
    fun multiChoice(
        key: String, label: String, options: Array<String>, selected: IntArray = intArrayOf()
    ) = apply {
        require(options.isNotEmpty() && selected.all { it in options.indices }) {
            "多选项 $key 的选项或默认下标无效"
        }
        val labels = options.toList().requireNoNulls()
        addValue(key, selected.toSet())
        items += DialogItem.Choice(key, label, labels, multiple = true)
    }

    @JvmOverloads
    fun action(label: String, callback: String, description: String? = null, close: Boolean = true) = apply {
        items += DialogItem.Action(DialogAction(label, callback, close), description)
    }

    @JvmOverloads
    fun card(title: String, description: String, callback: String? = null, close: Boolean = true) = apply {
        items += DialogItem.Card(title, description, callback?.let { DialogAction(title, it, close) })
    }

    @JvmOverloads
    fun button(label: String, callback: String, style: String = "primary", close: Boolean = true) = apply {
        val kind = ButtonStyle.entries.firstOrNull { it.name.equals(style, ignoreCase = true) }
        requireNotNull(kind) { "按钮样式请使用 primary、success、danger 或 config" }
        items += DialogItem.Button(DialogAction(label, callback, close), kind)
    }

    fun button(label: String, callback: String, close: Boolean) = button(label, callback, "primary", close)

    @JvmOverloads
    fun iconButton(label: String, icon: String, callback: String, close: Boolean = true) = apply {
        items += icon(label, icon, callback, close)
    }

    @JvmOverloads
    fun menu(label: String, icon: String, callback: String, close: Boolean = false) = apply {
        require(layout == Layout.PAGE) { "menu 仅适用于 uiPage" }
        menus += icon(label, icon, callback, close)
    }

    private fun icon(label: String, icon: String, callback: String, close: Boolean): DialogItem.Icon {
        val symbol = ButtonIcon.entries.firstOrNull { it.name.equals(icon, ignoreCase = true) }
        requireNotNull(symbol) { "未知的模块图标: $icon" }
        return DialogItem.Icon(DialogAction(label, callback, close), symbol)
    }

    @JvmOverloads
    fun loading(message: String = "") = apply { items += DialogItem.Loading(message) }

    @JvmOverloads
    fun empty(message: String, callback: String? = null) = apply {
        items += DialogItem.Empty(message, callback?.let { DialogAction(message, it) })
    }

    fun tab(title: String) = apply {
        require(layout == Layout.PAGE) { "tab 仅适用于 uiPage" }
        require(title.isNotBlank() && title !in tabs) { "标签名为空或重复: $title" }
        tabs[title] = mutableListOf()
    }

    fun refresh(callback: String) = apply {
        require(layout == Layout.PAGE) { "refresh 仅适用于 uiPage" }
        refresh = DialogAction("刷新", callback, close = false)
    }

    fun onOpen(callback: String) = apply {
        onOpen = DialogAction("打开", callback, close = false)
    }

    @JvmOverloads
    fun onChange(key: String, callback: String, debounceMs: Long = 0) = apply {
        changes[key] = DialogAction(key, callback, close = false, changedKey = key, debounceMs = debounceMs)
    }

    /** Only controls visibility. Hidden fields retain their values, like fields on other tabs. */
    fun visibleWhen(key: String, controller: String, expected: Any) = apply {
        require(key != controller) { "字段不能控制自身显示" }
        conditions[key] = controller to expected
    }

    @JvmOverloads
    fun confirm(label: String, callback: String, close: Boolean = true) = apply {
        confirm = DialogAction(label, callback, close)
    }

    fun cancel(label: String) = apply {
        require(label.isNotBlank()) { "取消按钮文字不能为空" }
        cancel = label
    }

    fun show(): PluginWindow = open(false)

    fun push(): PluginWindow = open(true)

    private fun open(stacked: Boolean): PluginWindow {
        val spec = DialogSpec(
            title, layout, common.toList(), tabs.mapValues { it.value.toList() },
            values.toMap(), confirm, cancel ?: if (confirm == null) "关闭" else "取消",
            refresh, onOpen, changes.toMap(), menus.toList(), conditions.toMap(), stacked
        )
        for (key in changes.keys) {
            val field = spec.byKey[key]
            require(field is DialogItem.Input || field is DialogItem.Toggle ||
                    field is DialogItem.Choice || field is DialogItem.Slider) {
                "onChange 需要一个用户可编辑的字段: $key"
            }
        }
        for ((key, rule) in conditions) {
            val (controller, expected) = rule
            require(key in spec.byKey && controller in values && expected !is Set<*> &&
                values.getValue(controller).javaClass.isInstance(expected)) { "显示条件无效: $key / $controller" }
        }
        present(spec)
        return spec.window
    }

    private fun addValue(key: String, value: Any) {
        require(key.isNotBlank() && key !in values) { "表单字段名为空或重复: $key" }
        values[key] = value
    }
}
