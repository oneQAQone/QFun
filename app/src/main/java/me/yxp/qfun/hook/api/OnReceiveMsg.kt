package me.yxp.qfun.hook.api

import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import kotlinx.coroutines.delay
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseApiHookItem
import me.yxp.qfun.hook.base.Listener
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.findMethod
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Modifier

@HookItemAnnotation("监听接收消息")
object OnReceiveMsg : BaseApiHookItem<ReceiveMsgListener>(), DexKitTask {

    @Suppress("UNCHECKED_CAST")
    override fun loadHook() {

        val msgService = requireClass("msgService")

        msgService.findMethod {
            name = "onAddSendMsg"
        }.hookAfter(this) { param ->

            val msgRecord = param.args[0] as MsgRecord

            if (msgRecord.elements.isEmpty()) return@hookAfter

            ModuleScope.launchIO("onSelfMsg") {

                delay(250)

                QQCurrentEnv.kernelMsgService?.getMsgsByMsgId(
                    Contact(msgRecord.chatType, msgRecord.peerUid, msgRecord.guildId),
                    arrayListOf(msgRecord.msgId)
                ) { _, _, arrayList ->
                    val record = arrayList.firstOrNull() ?: msgRecord
                    forEachChecked { it.onReceive(record) }
                }

            }


        }

        msgService.findMethod {
            name = "onRecvMsg"
        }.hookAfter(this) { param ->

            val msgRecords = param.args[0] as ArrayList<MsgRecord>

            msgRecords.forEachReceived { record -> forEachChecked { it.onReceive(record) } }
        }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "msgService" to FindClass().apply {
            searchPackages("com.tencent.qqnt.msg")
            excludePackages("com.tencent.qqnt.msg.migration")
            matcher {
                modifiers(Modifier.FINAL)
                methods {
                    add { name("onRecvMsg") }
                    add { name("onAddSendMsg") }
                }
            }
        }
    )
}

internal inline fun List<MsgRecord>.forEachReceived(deliver: (MsgRecord) -> Unit) {
    for (record in this) {
        if (!record.elements.isNullOrEmpty()) deliver(record)
    }
}

fun interface ReceiveMsgListener : Listener {
    fun onReceive(msgRecord: MsgRecord)
}