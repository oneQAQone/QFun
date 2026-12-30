package me.yxp.qfun.hook.social

import com.tencent.mobileqq.paiyipai.PaiYiPaiHandler
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.loader.hookapi.Chain
import me.yxp.qfun.ui.host.HostUiBridge
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.hook.returnConstant
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethodOrNull
import java.lang.reflect.Method

@HookItemAnnotation(
    "拍一拍连拍",
    "双击头像后可输入次数(单日上限200)",
    HookCategory.SOCIAL
)
object MultiPaiYiPai : BaseSwitchHookItem() {

    private lateinit var sendPai: Method
    private lateinit var check: Method

    override fun onInit(): Boolean {
        val handler = PaiYiPaiHandler::class.java

        sendPai = handler.findMethodOrNull {
            returnType = void
            paramTypes(string, string, int, int)
        } ?: handler.findMethod {
            returnType = void
            paramTypes(int, int, string, string)
        }

        check = handler.findMethod {
            returnType = boolean
            paramTypes(string)
        }
        return super.onInit()
    }

    override fun onHook() {
        check.returnConstant(this, true)
        sendPai.hookReplace(this) {
            showDialog(it)
            return@hookReplace null
        }
    }

    private fun showDialog(param: Chain) {
        val activity = QQCurrentEnv.activity ?: return
        HostUiBridge.showNumberInput(
            context = activity,
            title = "请输入次数",
            label = "拍一拍次数",
            hint = "1-200",
            initialValue = 1,
            min = 1,
            max = 200
        ) { num ->
            repeat(times = num) { param.invokeOriginal() }
        }
    }
}
