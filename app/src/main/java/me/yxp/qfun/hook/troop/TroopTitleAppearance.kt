package me.yxp.qfun.hook.troop

import androidx.compose.runtime.Composable
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.conf.TroopTitlePalette
import me.yxp.qfun.conf.TroopTitleStyle
import me.yxp.qfun.hook.base.BaseClickableHookItem
import me.yxp.qfun.ui.pages.configs.TroopTitleStylePage
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.Toasts
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

@HookItemAnnotation("群头衔外观", "点击选择样式", HookCategory.GROUP)
object TroopTitleAppearance :
    BaseClickableHookItem<TroopTitleStyle>(TroopTitleStyle.serializer()), DexKitTask {

    override val defaultConfig get() = TroopTitleStyle.MIDDLE
    override val isNeedRestart = true

    private lateinit var parser: Method

    override fun onInit(): Boolean {
        if (!HostInfo.isQQ) return false
        parser = requireMethod("parseTitleConfig")
        return !parser.returnType.isPrimitive && parser.returnType == parser.declaringClass
    }

    override fun onHook() {
        parser.hookBefore(this) { param ->
            val source = param.args[0] as? String ?: return@hookBefore
            if (source.isBlank()) return@hookBefore
            param.args[0] = config.palette.applyTo(source)
        }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "parseTitleConfig" to FindMethod().apply {
            matcher {
                paramTypes(String::class.java)
                usingEqStrings(TroopTitlePalette.TITLES, TroopTitlePalette.LEVEL, "troopMemberLevelMap")
            }
        }
    )

    @Composable
    override fun ConfigContent(onDismiss: () -> Unit) {
        TroopTitleStylePage(config, onSave = { style ->
            if (style != config) {
                updateConfig(style)
                if (isEnable) Toasts.toast("群头衔外观将在重启 QQ 后生效")
            }
        }, onDismiss = onDismiss)
    }
}
