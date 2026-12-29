package me.yxp.qfun.plugin.api

import bsh.BshMethod
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.JoinGroupApplyListener
import me.yxp.qfun.hook.api.PaiYiPaiListener
import me.yxp.qfun.utils.reflect.TAG
import me.yxp.qfun.hook.api.ReceiveMsgListener
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.api.TroopJoinListener
import me.yxp.qfun.hook.api.TroopQuitListener
import me.yxp.qfun.hook.api.TroopShutUpListener
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.plugin.loader.PluginCompiler
import me.yxp.qfun.utils.log.PluginError
import java.util.concurrent.ConcurrentHashMap

class PluginCallback(val compiler: PluginCompiler) {

    private val info = compiler.info

    private val anyParamTypes = arrayOf<Class<*>>(Any::class.java)
    private val stringParamTypes = arrayOf<Class<*>>(String::class.java)
    private val twoStringParamTypes = arrayOf<Class<*>>(String::class.java, String::class.java)
    private val shutUpParamTypes = arrayOf<Class<*>>(
        String::class.java, String::class.java, Long::class.java, String::class.java
    )
    private val joinGroupApplyParamTypes = arrayOf<Class<*>>(
        String::class.java, String::class.java, String::class.java, String::class.java
    )
    private val paiYiPaiParamTypes = arrayOf<Class<*>>(
        String::class.java, Int::class.java, String::class.java
    )
    private val chatInterfaceParamTypes = arrayOf<Class<*>>(
        Integer.TYPE, String::class.java, String::class.java
    )

    private val methodCache = ConcurrentHashMap<String, Any>()
    private val noMethod = Any()

    fun clearMethodCache() {
        methodCache.clear()
    }

    private fun lookupMethod(methodName: String, paramTypes: Array<Class<*>>): BshMethod? {
        val cached = methodCache[methodName]
        if (cached === noMethod) return null
        if (cached is BshMethod && cached.parameterTypes.contentEquals(paramTypes)) return cached

        val method = runCatching {
            compiler.interpreter.nameSpace.getMethod(methodName, paramTypes)
        }.onFailure {
            PluginError.callError(it, compiler.info)
        }.getOrNull()
        if (method == null) methodCache[methodName] = noMethod else methodCache[methodName] = method
        return method
    }

    val receiveMsgListener = ReceiveMsgListener { msgRecord ->
        runOnBackground("onMsg", anyParamTypes) { arrayOf(MsgData(msgRecord)) }
    }

    val troopJoinListener = TroopJoinListener { troopUin, memberUin ->
        runOnBackground("joinGroup", twoStringParamTypes) { arrayOf(troopUin, memberUin) }
    }

    val troopQuitListener = TroopQuitListener { troopUin, memberUin ->
        runOnBackground("quitGroup", twoStringParamTypes) { arrayOf(troopUin, memberUin) }
    }

    val troopShutUpListener = TroopShutUpListener { troopUin, memberUin, time, opUin ->
        runOnBackground("shutUpGroup", shutUpParamTypes) {
            arrayOf(troopUin, memberUin, time, opUin)
        }
    }

    val paiYiPaiListener = PaiYiPaiListener { peerUin, chatType, opUin ->
        runOnBackground("onPaiYiPai", paiYiPaiParamTypes) {
            arrayOf(peerUin, chatType, opUin)
        }
    }

    val joinGroupApplyListener = JoinGroupApplyListener { troopUin, applicantUin, reason, applyId ->
        runOnBackground("joinGroupApply", joinGroupApplyParamTypes) {
            arrayOf(troopUin, applicantUin, reason, applyId)
        }
    }

    val sendMsgListener = SendMsgListener { elements ->
        val interpreter = info.compiler.interpreter
        val nameSpace = interpreter.nameSpace
        val getMsgMethod = lookupMethod("getMsg", stringParamTypes)

        if (getMsgMethod != null) {
            elements.mapNotNull { it.textElement }.forEach { textElement ->

                val new = runCatching {
                    getMsgMethod.invoke(arrayOf(textElement.content), interpreter) as String
                }.onFailure {
                    PluginError.callError(it, compiler.info)
                }.getOrElse { textElement.content }
                textElement.content = new
            }
        }
    }

    fun unLoadPlugin() {
        invokeMethodExists("unLoadPlugin", emptyArray()) { emptyArray() }
    }

    fun chatInterface(chatType: Int, peerUin: String, peerName: String) {
        runOnBackground("chatInterface", chatInterfaceParamTypes) {
            arrayOf(chatType, peerUin, peerName)
        }
    }

    fun invokeMsgMenuItem(methodName: String, msgData: MsgData) {
        runOnBackground(methodName, anyParamTypes) { arrayOf(msgData) }
    }

    fun invokeMenuItem(
        methodName: String, chatType: Int, peerUin: String, peerName: String, contact: Any?
    ) {
        val bsh = compiler.interpreter

        ModuleScope.launchIO(TAG) {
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
        methodName: String, paramTypes: Array<Class<*>>, args: () -> Array<Any>
    ) {
        runCatching {
            val interpreter = compiler.interpreter
            lookupMethod(methodName, paramTypes)?.invoke(args(), interpreter)
        }.onFailure {
            PluginError.callError(it, compiler.info)
        }
    }

    private fun runOnBackground(
        methodName: String, paramTypes: Array<Class<*>>, args: () -> Array<Any>
    ) {
        val interpreter = compiler.interpreter
        val method = lookupMethod(methodName, paramTypes) ?: return

        ModuleScope.launchIO(TAG) {
            runCatching {
                method.invoke(args(), interpreter)
            }.onFailure {
                PluginError.callError(it, compiler.info)
            }
        }
    }
}