package me.yxp.qfun.plugin.ui

internal enum class Layout { DIALOG, SHEET, PAGE }
internal enum class ButtonStyle { PRIMARY, SUCCESS, DANGER, CONFIG }
internal enum class ButtonIcon { SETTINGS, REFRESH, ADD, IMPORT, EXPORT, SEARCH, QQ, GITHUB, TELEGRAM }
internal enum class InputKind { TEXT, MULTILINE, NUMBER, DECIMAL, PHONE, EMAIL, URL }

internal class DialogAction(
    val label: String,
    val callback: String,
    val close: Boolean = true,
    val changedKey: String? = null,
    val debounceMs: Long = 0
) {
    init {
        require(label.isNotBlank() && callback.isNotBlank()) { "按钮文字和回调方法名不能为空" }
        require(debounceMs >= 0) { "回调等待时间不能为负" }
    }
}

internal sealed interface DialogItem {
    val key: String? get() = null

    class Text(val message: String) : DialogItem
    class Section(val title: String) : DialogItem
    data object Divider : DialogItem
    class Input(
        override val key: String, val label: String, val hint: String, val kind: InputKind
    ) : DialogItem
    class Toggle(
        override val key: String, val label: String, val description: String?, val card: Boolean
    ) : DialogItem
    class Choice(
        override val key: String, val label: String, val options: List<String>, val multiple: Boolean
    ) : DialogItem
    class Slider(
        override val key: String, val label: String, val min: Int, val max: Int, val step: Int, val unit: String
    ) : DialogItem {
        val count: Int
        init {
            val length = max.toLong() - min
            require(length > 0 && step > 0 && length % step == 0L && length / step <= Int.MAX_VALUE) {
                "滑块 $key 的上下限或步长无效"
            }
            count = (length / step).toInt()
        }
        fun accepts(value: Int) = value in min..max && (value.toLong() - min) % step == 0L
    }
    class Progress(override val key: String, val label: String) : DialogItem
    class Status(override val key: String, val label: String) : DialogItem
    class Action(val button: DialogAction, val description: String?) : DialogItem
    class Card(val title: String, val description: String, val action: DialogAction?) : DialogItem
    class Button(val action: DialogAction, val style: ButtonStyle) : DialogItem
    class Icon(val action: DialogAction, val icon: ButtonIcon) : DialogItem
    class Loading(val message: String) : DialogItem
    class Empty(val message: String, val action: DialogAction?) : DialogItem

    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        fun String?.hit() = this?.contains(query, ignoreCase = true) == true
        return when (this) {
            is Text -> message.hit()
            is Section -> title.hit()
            is Input -> label.hit() || hint.hit()
            is Toggle -> label.hit() || description.hit()
            is Choice -> label.hit() || options.any { it.hit() }
            is Slider -> label.hit()
            is Status -> label.hit()
            is Progress -> label.hit()
            is Action -> button.label.hit() || description.hit()
            is Card -> title.hit() || description.hit()
            is Button -> action.label.hit()
            is Icon -> action.label.hit()
            is Empty -> message.hit()
            is Loading, Divider -> false
        }
    }
}

internal sealed interface UiSpec {
    val title: String
    val stacked: Boolean
    val window: PluginWindow
}

internal class SelectorSpec(
    override val title: String,
    val options: Map<String, String>,
    val selected: Set<String>,
    val confirm: DialogAction,
    val single: Boolean,
    val source: (suspend () -> Map<String, String>)?,
    override val stacked: Boolean
) : UiSpec {
    override val window = PluginWindow(this)

    fun result(ids: Set<String>, entries: Map<String, String> = options): Map<String, Any> {
        val selectedIds = entries.keys.filter { it in ids }
        return mapOf(
            "ids" to selectedIds.toTypedArray(),
            "names" to selectedIds.map { entries.getValue(it) }.toTypedArray()
        )
    }
}

internal class DialogSpec(
    override val title: String,
    val layout: Layout,
    val common: List<DialogItem>,
    val tabs: Map<String, List<DialogItem>>,
    val initialValues: Map<String, Any>,
    val confirm: DialogAction?,
    val cancel: String,
    val refresh: DialogAction?,
    val onOpen: DialogAction?,
    val changes: Map<String, DialogAction>,
    val menus: List<DialogItem.Icon>,
    val conditions: Map<String, Pair<String, Any>>,
    override val stacked: Boolean
) : UiSpec {
    val byKey = (common + tabs.values.flatten()).filter { it.key != null }.associateBy { it.key!! }
    override val window = PluginWindow(this)

    fun fields(tab: Int, query: String, values: Map<String, Any> = initialValues): List<DialogItem> {
        val items = if (tabs.isEmpty()) common else common + tabs.values.elementAt(tab)
        if (conditions.isEmpty() && query.isBlank()) return items
        return items.filter { item ->
            val rule = item.key?.let(conditions::get)
            (rule == null || values[rule.first] == rule.second) && item.matches(query)
        }
    }

    /** Detach edited values from Compose and expose typed arrays in a stable order. */
    fun result(values: Map<String, Any>): Map<String, Any> = values.mapValues { (_, value) ->
        if (value is Set<*>) value.map { it as Int }.sorted().toIntArray() else value
    }
}
