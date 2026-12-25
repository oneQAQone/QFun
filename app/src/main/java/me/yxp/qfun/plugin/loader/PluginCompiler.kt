package me.yxp.qfun.plugin.loader

import bsh.BshMethod
import bsh.Interpreter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.MenuClickListener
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
import me.yxp.qfun.plugin.audio.PluginAudio
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.plugin.bean.PluginInfo
import me.yxp.qfun.plugin.runtime.ScriptRuntime
import me.yxp.qfun.plugin.ui.PluginUi
import me.yxp.qfun.plugin.ui.QFunDialogPresenter
import me.yxp.qfun.plugin.view.PluginViewLoader
import me.yxp.qfun.utils.log.PluginError
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.ClassUtils
import java.io.File
import java.lang.reflect.Modifier
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

class PluginCompiler(val info: PluginInfo) {
    val interpreter = Interpreter()
    val loader = FixClassLoader()
    @Volatile
    var menuItems: Map<String, String> = emptyMap()
        private set
    private val activities = linkedMapOf<String, Class<*>>()
    private val menuListeners = linkedMapOf<String, MenuClickListener>()
    private var menusRegistered = false
    private val lane = Dispatchers.IO.limitedParallelism(1)
    private val reportError: (Throwable) -> Unit = { PluginError.callError(it, info) }
    private val runtime = ScriptRuntime(interpreter, File(info.dirPath), reportError, lane, info.dataDirectory)
    private val ui = PluginUi(interpreter, QFunDialogPresenter, reportError, io = lane)
    private val audio = PluginAudio()
    val callback = PluginCallback(this, runtime)
    @Volatile private var paused = false
    val active: Boolean get() = !paused && info.compiler === this
    private var registered = false

    /** Prepare a fresh interpreter before retiring the live one. No script tree is shared across loads. */
    internal fun prepare() {
        val scriptFile = File(info.dirPath, "main.java")
        check(scriptFile.isFile) { "main.java not found" }
        interpreter.apply {
            set("context", HostInfo.hostContext)
            set("myUin", QQCurrentEnv.currentUin)
            set("classLoader", ClassUtils.hostClassLoader)
            set("pluginPath", info.dirPath)
            set("pluginId", info.id)
            set("qfun", runtime)
            setClassLoader(loader)
            registerPluginApi(PluginMethod(this@PluginCompiler))
            registerPluginApi(ui)
            registerPluginApi(audio)
            runtime.captureApi(globalApiNames)
            source(scriptFile)
        }
    }

    internal fun activate(epoch: Long): Boolean {
        registered = true
        // If a hook cannot be registered, the previous session still owns all its callbacks.
        registerCallbacks()
        val previous = info.compiler
        previous?.stop(replacing = true)
        synchronized(activities) {
            if (!PluginManager.publish(this, epoch)) return false
            activities.values.forEach(DynamicActivityRegistry::register)
        }
        ui.start()
        runtime.start()
        if (previous?.menuItems.isNullOrEmpty() != menuItems.isEmpty()) PluginViewLoader.menusChanged()
        return true
    }

    internal fun registerActivity(type: Class<*>) {
        synchronized(activities) {
            activities[type.name] = type
            if (active) DynamicActivityRegistry.register(type)
        }
    }

    internal fun pause() {
        paused = true
        runtime.cancelWork()
        ui.close()
    }

    internal fun stop(invokeCallback: Boolean = true, replacing: Boolean = false) {
        if (info.compiler === this) {
            info.compiler = null
            if (!replacing && menuItems.isNotEmpty()) PluginViewLoader.menusChanged()
        }
        // An unload hook may take time. Cancel pending work first but keep its storage open for it.
        pause()
        try {
            audio.close()
            if (invokeCallback) callback.unLoadPlugin()
        } finally {
            cleanup()
        }
    }

    private fun cleanup() {
        runtime.close()
        if (registered) {
            synchronized(activities) {
                activities.values.forEach(DynamicActivityRegistry::unregister)
            }
            removeCallbacks()
            registered = false
        }
        // A blocking BeanShell callback that was already running must finish before its scope is cleared.
        val namespace = interpreter.nameSpace
        ModuleScope.launch(lane) { namespace.clear() }
    }

    private fun registerCallbacks() {
        OnReceiveMsg.addListener(callback.receiveMsgListener)
        OnSendMsg.addListener(callback.sendMsgListener)
        OnTroopJoin.addListener(callback.troopJoinListener)
        OnTroopQuit.addListener(callback.troopQuitListener)
        OnTroopShutUp.addListener(callback.troopShutUpListener)
        OnPaiYiPai.addListener(callback.paiYiPaiListener)
        synchronized(menuListeners) {
            menusRegistered = true
            menuListeners.values.forEach(OnMenuBuild::addListener)
        }
    }

    @Synchronized
    internal fun putItem(name: String, method: String) {
        val first = menuItems.isEmpty()
        menuItems = menuItems + (name to method)
        if (first && active) PluginViewLoader.menusChanged()
    }

    @Synchronized
    internal fun removeItem(name: String): Boolean {
        if (name !in menuItems) return false
        menuItems = menuItems - name
        if (menuItems.isEmpty() && active) PluginViewLoader.menusChanged()
        return true
    }

    internal fun addMessageMenu(name: String, method: String, types: IntArray) {
        // The host menu key is comma-delimited. Keep the callback itself separate from the display label.
        val key = menuPrefix(name) + method + "," + types.joinToString(",")
        synchronized(menuListeners) {
            if (key in menuListeners) return
            val listener = object : MenuClickListener {
                override val menuKey = key
                override fun onClick(msgData: MsgData) {
                    if (synchronized(menuListeners) { menuListeners[key] === this }) {
                        callback.invokeMsgMenuItem(method, msgData)
                    }
                }
            }
            menuListeners[key] = listener
            if (menusRegistered) OnMenuBuild.addListener(listener)
        }
    }

    private fun menuPrefix(name: String) =
        "[QFun],${info.id.replace(',', '，')},${name.replace(',', '，')},"

    internal fun removeMessageMenu(name: String): Boolean = synchronized(menuListeners) {
        val prefix = menuPrefix(name)
        val matches = menuListeners.keys.filter { it.startsWith(prefix) }
        for (key in matches) {
            val listener = menuListeners.remove(key) ?: continue
            if (menusRegistered) OnMenuBuild.removeListener(listener)
        }
        matches.isNotEmpty()
    }

    private fun removeCallbacks() {
        OnReceiveMsg.removeListener(callback.receiveMsgListener)
        OnSendMsg.removeListener(callback.sendMsgListener)
        OnTroopJoin.removeListener(callback.troopJoinListener)
        OnTroopQuit.removeListener(callback.troopQuitListener)
        OnTroopShutUp.removeListener(callback.troopShutUpListener)
        OnPaiYiPai.removeListener(callback.paiYiPaiListener)
        synchronized(menuListeners) {
            menusRegistered = false
            menuListeners.values.forEach(OnMenuBuild::removeListener)
            menuListeners.clear()
        }
    }
}

// Only cache the fixed module providers. Binding a BshMethod also captures its session, so bind afresh.
private val providerMethods = ConcurrentHashMap<Class<*>, List<Method>>()

private val globalApiNames by lazy {
    listOf(PluginMethod::class.java, PluginUi::class.java, PluginAudio::class.java)
        .flatMap(::methodsOf).mapTo(sortedSetOf()) { it.name }
}

private fun methodsOf(type: Class<*>): List<Method> =
    providerMethods.computeIfAbsent(type) { provider ->
        provider.declaredMethods.filter {
            Modifier.isPublic(it.modifiers) && !it.isSynthetic && !it.name.contains("$")
        }
    }

internal fun Interpreter.registerPluginApi(provider: Any) {
    methodsOf(provider.javaClass).forEach { nameSpace.setMethod(BshMethod(it, provider)) }
}