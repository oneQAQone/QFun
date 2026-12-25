package me.yxp.qfun.hook.api

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.qqnt.aio.menu.ui.QQCustomMenuExpandableLayout
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import me.yxp.qfun.R
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseApiHookItem
import me.yxp.qfun.hook.base.BaseHookItem
import me.yxp.qfun.hook.base.Listener
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.getObjectByType
import me.yxp.qfun.utils.reflect.getObjectByTypeOrNull
import me.yxp.qfun.utils.reflect.instance
import me.yxp.qfun.utils.reflect.newInstanceWithArgs
import me.yxp.qfun.utils.reflect.setObjectByType
import me.yxp.qfun.utils.reflect.toClass
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.util.WeakHashMap

@HookItemAnnotation("监听消息菜单")
object OnMenuBuild : BaseApiHookItem<MenuClickListener>(), DexKitTask {

    private const val PREFIX = "[QFun]"

    private const val MENU_TYPE = "CopyMenuItem"

    override fun loadHook() {

        val itemClass = requireClass(MENU_TYPE)
        val itemSuperClass = itemClass.superclass!!

        HostMenuBridge.install(this)

        QQCustomMenuExpandableLayout::class.java
            .findMethod {
                name = "setMenu"
            }.hookBefore(this) { param ->
                val customMenu = param.args[0] ?: return@hookBefore

                val items =
                    customMenu.getObjectByTypeOrNull<MutableList<Any>>(customMenu.javaClass.superclass)
                if (items.isNullOrEmpty()) return@hookBefore
                val aioMsgItem = items[0].getObjectByType<AIOMsgItem>(itemSuperClass)
                val msgRecord = aioMsgItem.msgRecord
                val msgType = msgRecord.msgType.toString()


               forEachChecked { listener ->

                    if (items.any { isModuleItem(it, listener.menuKey) }) return@forEachChecked

                    val args = listener.menuKey.split(",")
                    if (args.size < 5) return@forEachChecked

                    val targetTypes = args.subList(4, args.size).filter { it.isNotEmpty() }
                    if (targetTypes.isNotEmpty() && !targetTypes.contains(msgType)) {
                        return@forEachChecked
                    }

                    addMenuItem(items, itemClass, listener.menuKey, aioMsgItem)
                }

            }

        QQCustomMenuExpandableLayout::class.java.findMethod {
            returnType = view
            paramTypes(int, itemClass, boolean, floatArr)
        }.hookReplace(this) { param ->
            val menuItem = param.args[1] ?: return@hookReplace param.invokeOriginal()
            if (menuItem.javaClass != itemClass)
                return@hookReplace param.invokeOriginal()
            val label = menuItem.getObjectByType<String>()

            if (label.startsWith(PREFIX)) {

                val aioMsgItem = menuItem.getObjectByType<AIOMsgItem>(itemSuperClass)
                val msgRecord = aioMsgItem.msgRecord

                return@hookReplace createMenuItemView(
                    label,
                    msgRecord,
                    param.thisObject as QQCustomMenuExpandableLayout
                )
            }

            return@hookReplace param.invokeOriginal()
        }
    }

    private fun addMenuItem(
        items: MutableList<Any>,
        itemClass: Class<*>,
        key: String,
        aioMsgItem: AIOMsgItem
    ) {
        val context = QQCurrentEnv.activity ?: QQCurrentEnv.qQAppInterface.application
        val newItem = itemClass.newInstanceWithArgs(context, aioMsgItem)
        newItem.setObjectByType(key)
        items.add(0, newItem)
    }

    private fun createMenuItemView(
        menuKey: String,
        msgRecord: MsgRecord,
        expandable: QQCustomMenuExpandableLayout
    ): View {

        val activity = QQCurrentEnv.activity ?: throw IllegalStateException("Activity is null")
        val args = menuKey.split(",")
        val menuName = args[2]

        val layout = LayoutInflater.from(activity).inflate(R.layout.item_msg_menu, null)
        val nameText = layout.findViewById<TextView>(R.id.tv_msg_menu)
        nameText.apply {
            text = menuName
            setTextColor(Color.WHITE)
        }
        // A menu drawn before a reload must never invoke the replacement script.
        val owner = listenerSet.firstOrNull { it.menuKey == menuKey }
        layout.setOnClickListener {
            try {
                if (owner != null && owner in listenerSet) owner.onClick(MsgData(msgRecord))
            } catch (t: Throwable) {
                LogUtils.e(this, t)
            } finally {
                HostMenuBridge.closeMenu(expandable, layout)
            }
        }
        return layout
    }

    private fun isModuleItem(item: Any, key: String): Boolean {
        return runCatching {
            val label = item.getObjectByType<String>()
            label == key
        }.getOrElse { false }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        MENU_TYPE to FindClass().apply {
            searchPackages("com.tencent.qqnt.aio.menu")
            matcher {
                usingStrings(MENU_TYPE)
            }
        }
    )

}

private object HostMenuBridge {

    private val clickListeners = WeakHashMap<QQCustomMenuExpandableLayout, View.OnClickListener>()

    private var pressedAnchor: View? = null

    private var restorePressedScale: ((View) -> Unit)? = null

    fun install(hookItem: BaseHookItem) {
        QQCustomMenuExpandableLayout::class.java
            .findMethod {
                name = "setMenuIconClickListener"
            }.hookBefore(hookItem) { param ->
                val listener = param.args.getOrNull(0) as? View.OnClickListener ?: return@hookBefore
                clickListeners[param.thisObject as QQCustomMenuExpandableLayout] = listener
            }

        runCatching {
            val menuUtils = "com.tencent.qqnt.aio.menu.MenuUtils".toClass.instance ?: return@runCatching
            val scale = menuUtils.javaClass.findMethod {
                returnType = void
                paramTypes(view, boolean)
            }
            restorePressedScale = { anchor -> scale.invoke(menuUtils, anchor, false) }
            scale.hookBefore(hookItem) { param ->
                val anchor = param.args.getOrNull(0) as? View ?: return@hookBefore
                pressedAnchor = if (param.args.getOrNull(1) == true) anchor else null
            }
        }.onFailure { LogUtils.e("HostMenuBridge", it) }
    }

    fun closeMenu(expandable: QQCustomMenuExpandableLayout, itemView: View) {
        clickListeners[expandable]?.let { listener ->
            runCatching { listener.onClick(itemView) }.onFailure { LogUtils.e("HostMenuBridge", it) }
        }
        expandable.dismiss()
        releasePressedBubble()
    }

    private fun releasePressedBubble() {
        val anchor = pressedAnchor ?: return
        pressedAnchor = null
        val pressed = anchor.parent as? View ?: anchor
        if (pressed.scaleX == 1f && pressed.scaleY == 1f) return
        restorePressedScale?.invoke(anchor)
    }
}

interface MenuClickListener : Listener {
    val menuKey: String
    fun onClick(msgData: MsgData)
}
