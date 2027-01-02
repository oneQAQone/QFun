package me.yxp.qfun.plugin.loader

import bsh.BshMethod
import bsh.Interpreter
import me.yxp.qfun.hook.api.MenuClickListener
import me.yxp.qfun.hook.api.OnJoinGroupApply
import me.yxp.qfun.hook.api.OnMenuBuild
import me.yxp.qfun.hook.api.OnPaiYiPai
import me.yxp.qfun.hook.api.OnReceiveMsg
import me.yxp.qfun.hook.api.OnSendMsg
import me.yxp.qfun.hook.api.OnTroopJoin
import me.yxp.qfun.hook.api.OnTroopQuit
import me.yxp.qfun.hook.api.OnTroopShutUp
import me.yxp.qfun.lifecycle.DynamicActivityRegistry
import me.yxp.qfun.plugin.api.PluginCallback
import me.yxp.qfun.plugin.api.PluginMethod
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.utils.log.PluginError
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.ClassUtils
import java.io.File
import java.lang.reflect.Modifier

class PluginCompiler(val info: PluginInfo) {
    var interpreter = Interpreter()
    val menuItems = linkedMapOf<String, String>()
    val msgMenuItem = mutableSetOf<String>()
    val registedActivitys = mutableSetOf<String>()

    private val api = PluginMethod(this)
    private var crashRegistration: AutoCloseable? = null
    val callback = PluginCallback(this)
    var loader = FixClassLoader()
        private set

    @Synchronized
    fun start() {
        if (info.isRunning) {
            stop(false)
        }

        info.updateFromDisk()

        val scriptFile = File(info.dirPath, "main.java")
        if (!scriptFile.exists()) throw IllegalStateException("main.java not found")

        try {
            val currentLoader = FixClassLoader()
            loader = currentLoader
            interpreter = Interpreter()
            callback.clearMethodCache()

            interpreter.apply {
                set("context", HostInfo.hostContext)
                set("myUin", QQCurrentEnv.currentUin)
                set("classLoader", ClassUtils.hostClassLoader)
                set("pluginPath", info.dirPath)
                set("pluginId", info.id)
                setClassLoader(currentLoader)

                PluginMethod::class.java.declaredMethods
                    .filter { Modifier.isPublic(it.modifiers) }
                    .filterNot { it.name.contains("$") }
                    .forEach { nameSpace.setMethod(BshMethod(it, api)) }

                val manager = classManager
                val directory = File(info.dirPath).canonicalPath
                crashRegistration = PluginCrashSource.register {
                    PluginCrashSource(info.id, info.name, directory, currentLoader.pluginLoaders(), manager)
                }
                source(scriptFile.absolutePath)
            }
            registerCallbacks()
            info.isRunning = true
        } finally {
            if (!info.isRunning) cleanup()
        }
    }

    @Synchronized
    fun stop(invokeCallback: Boolean = true) {
        if (!info.isRunning) return

        try {
            if (invokeCallback) callback.unLoadPlugin()
        } catch (e: Exception) {
            PluginError.callError(e, info)
        } finally {
            cleanup()
        }
    }

    private fun cleanup() {
        crashRegistration?.close()
        crashRegistration = null
        try {
            registedActivitys.forEach {
                DynamicActivityRegistry.unregister(it)
            }
            removeCallbacks()
            interpreter.nameSpace.clear()
            menuItems.clear()
            msgMenuItem.clear()
            registedActivitys.clear()
        } catch (e: Exception) {
            PluginError.callError(e, info)
        } finally {
            info.isRunning = false
        }
    }

    private fun registerCallbacks() {
        OnReceiveMsg.addListener(callback.receiveMsgListener)
        OnSendMsg.addListener(callback.sendMsgListener)
        OnTroopJoin.addListener(callback.troopJoinListener)
        OnTroopQuit.addListener(callback.troopQuitListener)
        OnTroopShutUp.addListener(callback.troopShutUpListener)
        OnPaiYiPai.addListener(callback.paiYiPaiListener)
        OnJoinGroupApply.addListener(callback.joinGroupApplyListener)
        msgMenuItem.forEach { item ->
            val args = item.split(",")
            if (args.size >= 4) {
                OnMenuBuild.addListener(object : MenuClickListener {
                    override val menuKey: String get() = item
                    override fun onClick(msgData: MsgData) {
                        callback.invokeMsgMenuItem(args[3], msgData)
                    }
                })
            }
        }
    }

    private fun removeCallbacks() {
        OnReceiveMsg.removeListener(callback.receiveMsgListener)
        OnSendMsg.removeListener(callback.sendMsgListener)
        OnTroopJoin.removeListener(callback.troopJoinListener)
        OnTroopQuit.removeListener(callback.troopQuitListener)
        OnTroopShutUp.removeListener(callback.troopShutUpListener)
        OnPaiYiPai.removeListener(callback.paiYiPaiListener)
        OnJoinGroupApply.removeListener(callback.joinGroupApplyListener)
        msgMenuItem.forEach { item ->
            OnMenuBuild.listenerSet.removeIf { it.menuKey == item }
        }
    }
}
