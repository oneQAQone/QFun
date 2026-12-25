package me.yxp.qfun.plugin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.utils.qq.QQCurrentEnv

object MainPlugin {
    private val lifecycle = Dispatchers.IO.limitedParallelism(1)
    private var pending: Job? = null

    /** Called from the host's message-facade constructor. Never scan files or run script hooks here. */
    @Synchronized
    fun initAllPluginForCurrent() {
        val account = QQCurrentEnv.currentDir
        pending?.cancel()
        PluginManager.pauseForAccountChange()
        pending = ModuleScope.launch(lifecycle) {
            PluginManager.stopAllPlugins()
            ensureActive()
            if (QQCurrentEnv.currentDir != account) return@launch
            PluginManager.loadAll()
            ensureActive()
            if (QQCurrentEnv.currentDir == account) PluginManager.autoStart()
        }
    }
}