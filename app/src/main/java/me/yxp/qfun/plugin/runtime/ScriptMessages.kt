package me.yxp.qfun.plugin.runtime

import me.yxp.qfun.plugin.bean.MsgData

/** Optional subscriptions complement onMsg. A rule only observes messages this script already receives. */
class ScriptMessages internal constructor(private val runtime: ScriptRuntime) {
    private class Subscription(val checks: List<(MsgData) -> Boolean>, val callback: String)
    // Registration is infrequent. Publish snapshots so receiving a message needs no copy or lock.
    @Volatile private var rules = emptyMap<String, Subscription>()

    fun rule(name: String): Rule {
        require(name.isNotBlank()) { "规则名不能为空" }
        return Rule(this, name)
    }

    @Synchronized
    fun remove(name: String): Boolean {
        if (name !in rules) return false
        rules = rules - name
        return true
    }

    fun names(): Array<String> = rules.keys.toTypedArray()

    internal fun hasRules(): Boolean = rules.isNotEmpty()

    @Synchronized
    internal fun clear() { rules = emptyMap() }

    internal fun dispatch(message: MsgData) {
        for ((name, rule) in rules) {
            if (rule.checks.all { it(message) }) {
                runtime.launch {
                    if (rules[name] === rule) runtime.call(rule.callback, message, name)
                }
            }
        }
    }

    class Rule internal constructor(private val owner: ScriptMessages, private val name: String) {
        private val checks = mutableListOf<(MsgData) -> Boolean>()

        fun group() = apply { checks += { it.type == 2 } }
        fun privateChat() = apply { checks += { it.type == 1 } }
        fun peer(id: String) = apply { checks += { it.peerUin == id } }
        fun from(id: String) = apply { checks += { it.userUin == id } }
        fun exceptSender(id: String) = apply { checks += { it.userUin != id } }
        fun mentions(id: String) = apply { checks += { id in it.atList } }
        fun type(type: Int) = apply { checks += { it.msgType == type } }
        fun has(kind: String) = apply {
            MsgData.validateKind(kind)
            checks += { it.has(kind) }
        }

        @JvmOverloads
        fun contains(text: String, ignoreCase: Boolean = false) = apply {
            checks += { it.plainText.contains(text, ignoreCase) }
        }

        @JvmOverloads
        fun startsWith(text: String, ignoreCase: Boolean = false) = apply {
            checks += { it.plainText.startsWith(text, ignoreCase) }
        }

        fun on(callback: String) {
            require(callback.isNotBlank()) { "回调方法名不能为空" }
            synchronized(owner) { owner.rules = owner.rules + (name to Subscription(checks.toList(), callback)) }
        }
    }
}
