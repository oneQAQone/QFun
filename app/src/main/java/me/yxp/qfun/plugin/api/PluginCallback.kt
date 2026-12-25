package me.yxp.qfun.plugin.api

import bsh.BshMethod
import me.yxp.qfun.plugin.runtime.ScriptRuntime
import me.yxp.qfun.hook.api.PaiYiPaiListener
import me.yxp.qfun.hook.api.ReceiveMsgListener
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.api.TroopJoinListener
import me.yxp.qfun.hook.api.TroopQuitListener
import me.yxp.qfun.hook.api.TroopShutUpListener
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.plugin.loader.PluginCompiler
import me.yxp.qfun.utils.log.PluginError

class PluginCallback(val compiler: PluginCompiler, private val runtime: ScriptRuntime) {
    private val interpreter = compiler.interpreter

    private val info = compiler.info
    private val messageSignature = arrayOf(MsgData::class.java)
    private val textSignature = arrayOf(String::class.java)
    val receiveMsgListener = ReceiveMsgListener { msgRecord ->
        if (!compiler.active) return@ReceiveMsgListener
        // Declared-only lookup reads the BeanShell method table directly, including late loadJava().
        val callback = interpreter.nameSpace.getMethod("onMsg", messageSignature, true)
        val filtered = runtime.messages.hasRules()
        if (callback == null && !filtered) return@ReceiveMsgListener
        val message = MsgData(msgRecord)
        if (filtered) runtime.messages.dispatch(message)
        if (callback != null) runtime.launch { callback.invoke(arrayOf(message), interpreter) }
    }

    val troopJoinListener = TroopJoinListener { troopUin, memberUin ->
        runOnBackground(
            "joinGroup",
            arrayOf(String::class.java, String::class.java),
            arrayOf(troopUin, memberUin)
        )
    }

    val troopQuitListener = TroopQuitListener { troopUin, memberUin ->
        runOnBackground(
            "quitGroup",
            arrayOf(String::class.java, String::class.java),
            arrayOf(troopUin, memberUin)
        )
    }

    val troopShutUpListener = TroopShutUpListener { troopUin, memberUin, time, opUin ->
        runOnBackground(
            "shutUpGroup", arrayOf(
                String::class.java, String::class.java, Long::class.java, String::class.java
            ), arrayOf(troopUin, memberUin, time, opUin)
        )

    }

    val paiYiPaiListener = PaiYiPaiListener { peerUin, chatType, opUin ->
        runOnBackground(
            "onPaiYiPai", arrayOf(
                String::class.java, Int::class.java, String::class.java
            ), arrayOf(peerUin, chatType, opUin)
        )
    }

    val sendMsgListener = SendMsgListener { elements ->
        if (!compiler.active) return@SendMsgListener
        val callback = interpreter.nameSpace.getMethod("getMsg", textSignature, true)
            ?: return@SendMsgListener
        for (element in elements) {
            val text = element.textElement ?: continue
            try {
                text.content = callback.invoke(arrayOf(text.content), interpreter) as String
            } catch (e: Exception) {
                PluginError.callError(e, info)
            }
        }
    }

    fun unLoadPlugin() {
        invokeMethodExists("unLoadPlugin", emptyArray(), emptyArray())
    }

    fun chatInterface(chatType: Int, peerUin: String, peerName: String) {
        runOnBackground(
            "chatInterface",
            arrayOf(Integer.TYPE, String::class.java, String::class.java),
            arrayOf(chatType, peerUin, peerName)
        )
    }

    fun invokeMsgMenuItem(methodName: String, msgData: MsgData) {
        runOnBackground(methodName, messageSignature, arrayOf(msgData))
    }

    fun invokeMenuItem(
        methodName: String, chatType: Int, peerUin: String, peerName: String, contact: Any?
    ) {
        if (!compiler.active) return
        val bsh = interpreter

        runtime.launch {
            try {
                val nameSpace = bsh.nameSpace
                var targetMethod: BshMethod? = null
                var args: Array<Any?>? = null

                for (method in nameSpace.methods) {
                    if (method.name != methodName) continue

                    val paramTypes = method.parameterTypes

                    if (paramTypes.size == 3) {
                        targetMethod = method
                        args = arrayOf(chatType, peerUin, peerName)
                        break
                    }

                    if (paramTypes.size == 4) {
                        targetMethod = method
                        args = arrayOf(chatType, peerUin, peerName, contact)
                        break
                    }
                }

                if (targetMethod != null) {
                    targetMethod.invoke(args, bsh)
                } else {
                    throw NoSuchMethodException("未找到匹配参数的方法: $methodName (需定义3参或4参)")
                }

            } catch (e: Exception) {
                if (e is NoSuchMethodException) {
                    PluginError.findError(e, info, methodName)
                } else {
                    PluginError.callError(e, info)
                }
            }
        }
    }

    private fun invokeMethodExists(
        methodName: String, paramTypes: Array<out Class<*>>, args: Array<Any>
    ) {
        runCatching {
            interpreter.nameSpace.getMethod(methodName, paramTypes, true)?.invoke(args, interpreter)
        }.onFailure {
            PluginError.callError(it, compiler.info)
        }
    }

    private fun runOnBackground(
        methodName: String, paramTypes: Array<out Class<*>>, args: Array<Any>
    ) {
        if (!compiler.active) return
        val method = interpreter.nameSpace.getMethod(methodName, paramTypes, true) ?: return
        runtime.launch { method.invoke(args, interpreter) }
    }
}