package me.yxp.qfun.hook.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.ImageView
import androidx.core.view.isVisible
import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.mobileqq.aio.msglist.holder.component.msgfollow.AIOMsgFollowComponent
import com.tencent.qqnt.kernel.nativeinterface.IKernelMsgService
import com.tencent.qqnt.kernel.nativeinterface.MsgConstant
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import me.yxp.qfun.R
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.conf.RepeatConfig
import me.yxp.qfun.hook.api.MenuClickListener
import me.yxp.qfun.hook.base.BaseClickableHookItem
import me.yxp.qfun.hook.base.ConfigPresentation
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import me.yxp.qfun.utils.reflect.callMethod
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.getObjectByType
import me.yxp.qfun.utils.reflect.toClass
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Method

@HookItemAnnotation(
    "消息复读",
    "支持快捷图标、长按菜单或右滑消息复读，点击配置具体方式及自定义图标",
    HookCategory.CHAT
)
object RepeatMsg : BaseClickableHookItem<RepeatConfig>(RepeatConfig.serializer()),
    MenuClickListener {

    override val defaultConfig: RepeatConfig = RepeatConfig()

    override val menuKey: String
        get() = if (config.enableMenu) "[QFun],RepeatMsg,复读,," else ""

    private lateinit var handleIntent: Method
    private var lastClickTime = 0L
    var bitmap: Bitmap? = null

    override fun onInit(): Boolean {
        handleIntent = AIOMsgFollowComponent::class.java.findMethod {
            returnType = void
            paramTypes(int, AIOMsgItem::class.java.superclass, list)
        }
        return super.onInit()
    }

    override fun onHook() {
        runCatching {
            RepeatMsgSwipe.install(
                owner = this,
                canRepeat = ::canSwipeRepeat,
                repeat = ::performRepeat
            )
        }.onFailure {
            LogUtils.e(this, it)
        }

        handleIntent.hookAfter(this) { param ->
            val lazy = param.thisObject.getObjectByType("kotlin.Lazy".toClass)
            val repeatView = lazy.callMethod("getValue") as ImageView

            if (!config.enableIcon) {
                repeatView.isVisible = false
                return@hookAfter
            }

            val aioMsgItem = param.args[1] as AIOMsgItem
            if (repeatView.context.javaClass.name.contains("MultiForwardActivity")) return@hookAfter

            repeatView.apply {
                visibility = View.VISIBLE
                if (bitmap != null) {
                    setImageBitmap(bitmap)
                } else {
                    setImageResource(R.drawable.ic_action_repeat)
                }
                setOnClickListener {
                    if (!config.doubleClick || isDoubleClick()) {
                        performRepeat(aioMsgItem.msgRecord)
                    }
                }
            }
        }
    }

    override fun onClick(msgData: MsgData) = performRepeat(msgData.data)

    private fun canRepeat(msgRecord: MsgRecord): Boolean {
        if (msgRecord.msgType == MsgConstant.KMSGTYPEWALLET) return false
        val elements = msgRecord.elements
        return !elements.isNullOrEmpty()
    }

    private fun canSwipeRepeat(msgRecord: MsgRecord): Boolean {
        if (!config.enableSwipe) return false
        if (msgRecord.msgType == MsgConstant.KMSGTYPEGRAYTIPS) return false
        return !msgRecord.elements.isNullOrEmpty()
    }

    private fun performRepeat(msgRecord: MsgRecord) {
        if (!canRepeat(msgRecord)) {
            Toasts.toast("该消息不支持复读")
            return
        }
        val msgService = QQCurrentEnv.kernelMsgService
        if (msgService == null) {
            Toasts.toast("获取消息服务失败")
            return
        }
        if (isNeedForward(msgRecord)) forwardSend(msgRecord, msgService)
        else directSend(msgRecord, msgService)

    }

    private fun isNeedForward(msgRecord: MsgRecord): Boolean = when (msgRecord.msgType) {
        in listOf(3, 7) -> true
        2 if msgRecord.elements.mapNotNull { it.textElement }.all { it.atType != 2 } -> true
        else -> false
    }

    private fun forwardSend(msgRecord: MsgRecord, msgService: IKernelMsgService) {
        val contact = Contact(
            msgRecord.chatType,
            msgRecord.peerUid,
            msgRecord.guildId
        )
        msgService.forwardMsg(
            arrayListOf(msgRecord.msgId),
            contact,
            arrayListOf(contact),
            msgRecord.msgAttrs,
            null
        )
    }

    private fun directSend(msgRecord: MsgRecord, msgService: IKernelMsgService) {

        val msgId = msgService.generateMsgUniqueId(
            msgRecord.chatType,
            System.currentTimeMillis()
        )

        msgService.sendMsg(
            msgId,
            Contact(
                msgRecord.chatType,
                msgRecord.peerUid,
                msgRecord.guildId
            ),
            msgRecord.elements,
            msgRecord.msgAttrs,
            null
        )

    }

    private fun isDoubleClick(): Boolean {
        val now = System.currentTimeMillis()
        val time = now - lastClickTime
        lastClickTime = now
        return time < 500
    }

    override fun initData() {
        val file = File("${QQCurrentEnv.currentDir}data/repeat")
        if (file.exists()) {
            bitmap = BitmapFactory.decodeFile(file.absolutePath)
        }
        super.initData()
    }

    override fun saveData() {
        val file = File("${QQCurrentEnv.currentDir}data/repeat")
        if (bitmap == null) {
            try {
                if (file.exists()) file.delete()
            } catch (_: Exception) {
            }
        } else if (FileUtils.ensureFile(file)) {
            FileOutputStream(file).use {
                bitmap?.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        super.saveData()
    }

    fun resetIcon() {
        bitmap = null
        val file = File("${QQCurrentEnv.currentDir}data/repeat")
        try {
            if (file.exists()) file.delete()
        } catch (_: Exception) {
        }
    }

    override val configPresentation: ConfigPresentation = ConfigPresentation.PAGE
}
