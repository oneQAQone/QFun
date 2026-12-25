package me.yxp.qfun.plugin.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal data class FormState(
    val values: Map<String, Any>,
    val errors: Map<String, String> = emptyMap()
)

/** A handle belongs to one presentation. No View, Activity or Composable escapes to scripts. */
class PluginWindow internal constructor(private val spec: UiSpec) {
    private val form = spec as? DialogSpec
    private val initial = FormState(form?.initialValues.orEmpty())
    private val current = MutableStateFlow(initial)
    internal val state: StateFlow<FormState> get() = current
    @Volatile private var closed = false
    @Volatile private var previous: PluginWindow? = null
    @Volatile private var requestClose: (() -> Unit)? = null

    fun isOpen(): Boolean = !closed
    fun parent(): PluginWindow? = previous
    fun dismiss() { requestClose?.invoke() }

    fun values(): Map<String, Any> = form?.result(current.value.values).orEmpty()

    fun getValue(key: String): Any = values().getValue(key)

    fun setValue(key: String, value: Any): Boolean = update(mapOf(key to value))

    /** Validate the entire change first. A failed update never publishes half a form. */
    @Synchronized
    fun update(values: Map<String, Any>): Boolean {
        if (closed) return false
        val changes = values.mapValues { (key, value) -> normalize(key, value) }
        val old = current.value
        current.value = FormState(old.values + changes, old.errors - changes.keys)
        return true
    }

    @Synchronized
    fun reset(): Boolean {
        if (closed) return false
        current.value = initial
        return true
    }

    @Synchronized
    fun error(key: String, message: String): Boolean {
        if (closed) return false
        require(form?.byKey?.containsKey(key) == true) { "未找到可显示提示的字段 $key" }
        val old = current.value
        val errors = if (message.isBlank()) old.errors - key else old.errors + (key to message)
        current.value = old.copy(errors = errors)
        return true
    }

    internal fun bind(close: () -> Unit) { requestClose = close }
    internal fun attach(parent: PluginWindow?) { previous = parent }

    @Synchronized
    internal fun invalidate() {
        closed = true
        requestClose = null
    }

    /** Editing the same field clears its validation message. Programmatic updates never recurse. */
    @Synchronized
    internal fun edit(key: String, value: Any): Boolean {
        val old = current.value
        if (closed || old.values[key] == value) return false
        current.value = FormState(old.values + (key to value), old.errors - key)
        return true
    }

    private fun normalize(key: String, value: Any): Any {
        require(form != null && key in initial.values) { "未找到字段 $key" }
        fun integer(number: Any?): Int {
            require(number is Number && number.toDouble() == number.toInt().toDouble()) {
                "字段 $key 需要整数"
            }
            return number.toInt()
        }
        val field = form.byKey[key]
        return when {
            field is DialogItem.Slider -> integer(value).also {
                require(field.accepts(it)) { "字段 $key 的值不符合滑块范围或步长" }
            }
            field is DialogItem.Progress -> integer(value).also {
                require(it in 0..100) { "进度应为 0 到 100 的整数" }
            }
            field is DialogItem.Choice && field.multiple -> {
                val indices = when (value) {
                    is IntArray -> value.toList()
                    is Collection<*> -> value.map(::integer)
                    else -> throw IllegalArgumentException("多选项 $key 需要 int[] 或整数集合")
                }
                require(indices.all { it in field.options.indices }) { "多选项 $key 下标越界" }
                indices.toSet()
            }
            field is DialogItem.Choice -> integer(value).also {
                require(it in field.options.indices) { "单选项 $key 下标越界" }
            }
            else -> {
                require(initial.values.getValue(key).javaClass.isInstance(value)) { "字段 $key 的类型不匹配" }
                value
            }
        }
    }
}
