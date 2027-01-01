package me.yxp.qfun.hook.ui

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.view.doOnAttach
import androidx.core.view.doOnDetach
import com.tencent.qqnt.aio.menu.MenuWrapper
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.toClass
import java.lang.reflect.Method

@HookItemAnnotation(
    "长按菜单景深",
    "长按消息时，虚化并压暗当前消息和菜单以外的内容",
    HookCategory.UI
)
object ChatMenuDepth : BaseSwitchHookItem() {

    private lateinit var showMenu: Method
    private lateinit var messageList: Class<*>

    override fun onInit(): Boolean {
        if (!HostInfo.isQQ) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        messageList = "androidx.recyclerview.widget.AIORecycleView".toClass
        showMenu = MenuWrapper::class.java.findMethod {
            returnType = void
            isStatic = false
            paramTypes(view, int, int, null, view, boolean, null, Activity::class.java, boolean)
        }
        return super.onInit()
    }

    override fun onHook() {
        showMenu.hookAfter(this) { param ->
            val anchor = param.args[0] as View
            val menu = param.args[4] as View
            val row = messageRow(anchor) ?: return@hookAfter
            menu.doOnAttach {
                if (messageRow(anchor) !== row) return@doOnAttach
                ChatMenuDepthEffect.show(menu, row)
                menu.doOnDetach { ChatMenuDepthEffect.hide(menu) }
            }
        }
    }

    private fun messageRow(anchor: View): View? {
        var child = anchor
        while (true) {
            val parent = child.parent as? ViewGroup ?: return null
            if (messageList.isInstance(parent)) return child
            child = parent
        }
    }
}
