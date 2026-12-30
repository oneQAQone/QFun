package me.yxp.qfun.hook.msg

import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.api.GetMsgRecordListener
import me.yxp.qfun.hook.api.MenuClickListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.ui.host.HostUiBridge
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts

@HookItemAnnotation(
    "修改本地消息文本",
    "长按消息出现修改文本选项，滑动或重新进入聊天界面刷新",
    HookCategory.MSG
)
object ModifyMsgContent : BaseSwitchHookItem(), GetMsgRecordListener, MenuClickListener {

    override val menuKey: String = "[QFun],$name,文本修改,,2,9"

    private val msgMap = LinkedHashMap<Long, Map<Int, String>>()

    override fun onGet(msgRecord: MsgRecord) {
        val items = msgMap[msgRecord.msgId] ?: return
        val elements = msgRecord.elements

        items.forEach { (index, newContent) ->
            if (index in elements.indices) {
                val element = elements[index]
                element.textElement?.let {
                    it.content = newContent
                }
            }
        }
    }

    override fun onClick(msgData: MsgData) {
        val msgRecord = msgData.data
        val items = LinkedHashMap<Int, String>()

        try {
            val elements = msgRecord.elements

            elements.forEachIndexed { index, element ->
                val textElement = element.textElement ?: return@forEachIndexed
                if (textElement.atType == 0) {
                    items[index] = textElement.content
                }
            }

            if (items.isNotEmpty()) {
                showEditDialog(msgRecord.msgId, items)
            }
        } catch (t: Throwable) {
            LogUtils.e(this, t)
        }
    }

    private fun showEditDialog(msgId: Long, items: Map<Int, String>) {
        val activity = QQCurrentEnv.activity ?: return
        val indexList = items.keys.toList()
        val initialTexts = items.values.toList()

        HostUiBridge.showMultiTextEdit(
            context = activity,
            title = "修改本地文本",
            initialItems = initialTexts
        ) { updatedTexts ->
            val modifications = LinkedHashMap<Int, String>()
            updatedTexts.forEachIndexed { i, newText ->
                val originalText = items[indexList[i]]
                if (newText != originalText) modifications[indexList[i]] = newText
            }
            if (modifications.isNotEmpty()) {
                val currentMods = msgMap[msgId]?.toMutableMap() ?: LinkedHashMap()
                currentMods.putAll(modifications)
                msgMap[msgId] = currentMods
            }
            Toasts.qqToast(2, "滑动或重进刷新")
        }
    }
}
