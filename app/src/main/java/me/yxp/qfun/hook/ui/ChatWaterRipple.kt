package me.yxp.qfun.hook.ui

import android.os.Build
import android.view.MotionEvent
import android.view.View
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.reflect.findField
import me.yxp.qfun.utils.reflect.findMethodOrNull
import me.yxp.qfun.utils.reflect.toClass
import java.lang.reflect.Field
import java.lang.reflect.Method

@HookItemAnnotation(
    "聊天水波",
    "滑动聊天消息列表泛起水波涟漪，发送消息时从输入框荡开水波",
    HookCategory.UI
)
object ChatWaterRipple : BaseSwitchHookItem(), SendMsgListener {

    private const val MSG_LIST_VB = "com.tencent.mobileqq.aio.msglist.AIOMsgListVB"

    private lateinit var listClass: Class<*>
    private lateinit var listField: Field
    private lateinit var interceptTouch: Method
    private lateinit var touchEvent: Method

    override fun onInit(): Boolean {
        if (!HostInfo.isQQ) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val vbClass = MSG_LIST_VB.toClass
        listClass = "androidx.recyclerview.widget.AIORecycleView".toClass
        listField = vbClass.findField { type = listClass }
        interceptTouch = findTouchMethod("onInterceptTouchEvent")
        touchEvent = findTouchMethod("onTouchEvent")
        return super.onInit()
    }

    override fun onHook() {
        val vbClass = MSG_LIST_VB.toClass
        vbClass.findMethodOrNull {
            returnType = View::class.java
            paramTypes(null, View::class.java, null)
        }?.hookAfter(this) { param ->
            val list = listField.get(param.thisObject) as? View ?: return@hookAfter
            ChatWaterEffect.install(list)
        }

        listOf(interceptTouch, touchEvent).forEach { method ->
            method.hookBefore(this) { param ->
                val event = param.args[0] as? MotionEvent ?: return@hookBefore
                observe(param.thisObject, event)
            }
        }
    }

    private fun findTouchMethod(name: String): Method {
        var type: Class<*>? = listClass
        while (type != null && type.name != "androidx.recyclerview.widget.RecyclerView") {
            type.findMethodOrNull {
                this.name = name
                paramTypes(MotionEvent::class.java)
            }?.let { return it }
            type = type.superclass
        }
        throw NoSuchMethodException(name)
    }

    private fun observe(target: Any, event: MotionEvent) {
        if (!listClass.isInstance(target)) return
        ChatWaterEffect.install(target as View).onTouch(event)
    }

    override fun onSend(elements: ArrayList<MsgElement>) {
        ModuleScope.launchMain { ChatWaterEffect.active()?.fireSend() }
    }
}
