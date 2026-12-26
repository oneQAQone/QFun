package me.yxp.qfun.plugin

import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.utils.json.JsonConfigUtils

object MainPlugin {
    fun initAllPluginForCurrent() {
        PluginManager.stopAllPlugins()
        JsonConfigUtils.clearAll()
        PluginManager.plugins.clear()
        PluginManager.loadAll()
        PluginManager.autoStart()
    }

}
