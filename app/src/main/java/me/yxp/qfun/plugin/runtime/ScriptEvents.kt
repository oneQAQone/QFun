package me.yxp.qfun.plugin.runtime

/** Local events let separate .java files communicate without sharing a mutable global variable. */
class ScriptEvents internal constructor(private val runtime: ScriptRuntime) {
    private val topics = linkedMapOf<String, LinkedHashMap<String, Boolean>>()

    fun on(topic: String, callback: String) = subscribe(topic, callback, false)
    fun once(topic: String, callback: String) = subscribe(topic, callback, true)

    @Synchronized
    private fun subscribe(topic: String, callback: String, once: Boolean) {
        require(topic.isNotBlank() && callback.isNotBlank()) { "事件名和回调名不能为空" }
        topics.getOrPut(topic) { linkedMapOf() }[callback] = once
    }

    @Synchronized
    fun off(topic: String, callback: String): Boolean {
        val listeners = topics[topic] ?: return false
        val removed = listeners.remove(callback) != null
        if (listeners.isEmpty()) topics.remove(topic)
        return removed
    }

    @Synchronized
    fun off(topic: String) { topics.remove(topic) }

    @JvmOverloads
    fun emit(topic: String, payload: Any? = null): Int {
        val callbacks = synchronized(this) {
            val listeners = topics[topic] ?: return 0
            val snapshot = listeners.keys.toList()
            listeners.entries.removeIf { it.value }
            if (listeners.isEmpty()) topics.remove(topic)
            snapshot
        }
        callbacks.forEach { name -> runtime.launch { runtime.call(name, payload, topic) } }
        return callbacks.size
    }

    @Synchronized
    internal fun clear() = topics.clear()
}
