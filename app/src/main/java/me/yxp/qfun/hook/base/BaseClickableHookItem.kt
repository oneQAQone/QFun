package me.yxp.qfun.hook.base

import kotlinx.serialization.KSerializer
import me.yxp.qfun.utils.io.ObjectStore

/**
 * Presentation mode declaring how a configurable hook item opens in QFun Settings.
 * Pure Kotlin contract so Hook layers carry zero Compose/UI dependencies.
 */
enum class ConfigPresentation {
    PAGE,
    SHEET,
    DIALOG
}

abstract class BaseClickableHookItem<C : Any>(
    private val serializer: KSerializer<C>,
    defaultEnable: Boolean = false
) : BaseSwitchHookItem(defaultEnable) {

    protected abstract val defaultConfig: C

    open val configPresentation: ConfigPresentation = ConfigPresentation.SHEET

    @Volatile
    private var configState: C? = null

    val config: C
        get() = configState ?: defaultConfig

    open fun initData() {
        configState = ObjectStore.load("data", name, serializer) ?: defaultConfig
    }

    open fun saveData() {
        ObjectStore.save("data", name, config, serializer)
    }

    fun updateConfig(newConfig: C) {
        val oldConfig = config
        configState = newConfig
        saveData()
        onConfigUpdated(oldConfig, newConfig)
    }

    protected open fun onConfigUpdated(oldConfig: C, newConfig: C) {}
}
