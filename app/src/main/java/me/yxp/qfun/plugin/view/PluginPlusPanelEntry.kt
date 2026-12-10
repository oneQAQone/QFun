package me.yxp.qfun.plugin.view

import com.tencent.qqnt.pluspanel.data.appinfo.PlusPanelAppInfo
import me.yxp.qfun.R
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseApiHookItem
import me.yxp.qfun.hook.base.Listener
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.newInstanceWithArgs
import me.yxp.qfun.utils.reflect.toClass
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Constructor
import java.lang.reflect.Method

@HookItemAnnotation("脚本加号面板入口")
object PluginPlusPanelEntry : BaseApiHookItem<Listener>(), DexKitTask {

    private const val APP_ID = 114514
    private const val LOADER = "Loader"
    private const val FETCH_COMPLETED = $$"com.tencent.qqnt.pluspanel.data.PlusPanelUiState$FetchCompleted"
    private const val CLICK_PROCESSOR = "com.tencent.qqnt.pluspanel.processor.CommonWebOnClickProcessor"

    private val APP_ID_REGEX = Regex("appid=(\\d+)")

    private lateinit var fetchCompleted: Constructor<*>
    private lateinit var click: Method
    private lateinit var panelItem: Any

    private class CustomAppInfo : PlusPanelAppInfo(0) {

        init {
            setUrl("qfun://pluspanel")
        }

        override fun getAppID(): Int = APP_ID
        override fun defaultDrawableID(): Int = R.drawable.ic_float_ball
        override fun getTitle(): String = "脚本菜单"
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        LOADER to FindClass().apply {
            searchPackages("com.tencent.qqnt.pluspanel")
            matcher { usingStrings("102", "103") }
        }
    )

    @Suppress("UNCHECKED_CAST")
    override fun loadHook() {
        val loader = requireClass(LOADER)

        val convert = loader.findMethod {
            paramTypes(PlusPanelAppInfo::class.java, int, context)
        }

        panelItem = convert.invoke(
            loader.newInstanceWithArgs("", 1),
            CustomAppInfo(),
            0,
            HostInfo.hostContext
        )!!

        fetchCompleted = FETCH_COMPLETED.toClass.constructors.first()
        click = CLICK_PROCESSOR.toClass.findMethod {
            returnType = void
            paramCount = 2
        }

        fetchCompleted.hookBefore(this) { param ->
            val items = param.args[0] as ArrayList<Any>
            if (PluginEntryMode.PLUS_PANEL in PluginEntryConfig.modes) {
                items.add(0, panelItem)
            }
        }

        click.hookReplace(this) { chain ->
            if (APP_ID_REGEX.find(chain.args[0].toString())!!.groupValues[1].toInt() == APP_ID) {
                onItemClick()
                null
            } else {
                chain.proceed()
            }
        }
    }

    private fun onItemClick() {
        val activity = QQCurrentEnv.activity ?: return
        ModuleScope.launchMain {
            PluginView(activity).showMenu()
        }
    }
}
