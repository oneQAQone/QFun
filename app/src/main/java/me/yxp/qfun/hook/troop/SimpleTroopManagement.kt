package me.yxp.qfun.hook.troop

import android.app.Activity
import android.view.View
import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.mobileqq.aio.msglist.holder.component.avatar.AIOAvatarContentComponent
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.loader.hookapi.Chain
import me.yxp.qfun.ui.host.HostUiBridge
import me.yxp.qfun.ui.host.TroopManagementParams
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.MsgTool
import me.yxp.qfun.utils.qq.TroopTool
import me.yxp.qfun.utils.reflect.getObjectByType
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

@HookItemAnnotation(
    "简洁群管",
    "点击群聊头像开启菜单，省去进入主页管理群员",
    HookCategory.GROUP
)
object SimpleTroopManagement : BaseSwitchHookItem(), DexKitTask {

    lateinit var onClick: Method

    override fun onInit(): Boolean {
        onClick = requireClass("listener")
            .getDeclaredMethod("onClick", View::class.java)
        return super.onInit()
    }

    override fun onHook() {
        onClick.hookReplace(this) { param ->
            val listener = param.thisObject
            val view = param.args[0] as View

            val component = listener.getObjectByType<AIOAvatarContentComponent>()
            val msgItem = component.getObjectByType<AIOMsgItem>()
            val msgRecord = msgItem.msgRecord

            if (msgRecord.chatType != 2) return@hookReplace param.invokeOriginal()

            val troopUin = msgRecord.peerUin.toString()
            val troopInfo = TroopTool.getGroupInfo(troopUin)
            if (!troopInfo.isOwnerOrAdmin) return@hookReplace param.invokeOriginal()

            showManagementSheet(view.context as Activity, msgRecord, param, troopInfo.isOwner)
            return@hookReplace null
        }
    }

    private fun showManagementSheet(
        activity: Activity,
        msgRecord: MsgRecord,
        param: Chain,
        isOwner: Boolean
    ) {
        val troopUin = msgRecord.peerUin.toString()
        val memberUin = msgRecord.senderUin.toString()
        val nick = msgRecord.sendMemberName.ifEmpty { msgRecord.sendNickName }

        HostUiBridge.showTroopManagement(
            activity = activity,
            params = TroopManagementParams(
                memberUin = memberUin,
                memberNick = nick,
                isOwner = isOwner,
                onEnterProfile = { runAction { param.invokeOriginal() } },
                onRecall = { runAction { MsgTool.recallMsg(2, troopUin, msgRecord.msgId) } },
                onSetAdmin = { runAction { TroopTool.setGroupAdmin(troopUin, memberUin, true) } },
                onCancelAdmin = { runAction { TroopTool.setGroupAdmin(troopUin, memberUin, false) } },
                onSetMute = { duration -> runAction { TroopTool.shutUp(troopUin, memberUin, duration) } },
                onCancelMute = { runAction { TroopTool.shutUp(troopUin, memberUin, 0) } },
                onSetTitle = { title -> runAction { TroopTool.setGroupMemberTitle(troopUin, memberUin, title) } },
                onSetCard = { card ->
                    runAction {
                        TroopTool.changeMemberName(troopUin, memberUin, card)
                        msgRecord.sendMemberName = card
                    }
                },
                onKick = { runAction { TroopTool.kickGroup(troopUin, memberUin, false) } },
                onKickBlock = { runAction { TroopTool.kickGroup(troopUin, memberUin, true) } },
                onMuteAll = { runAction { TroopTool.shutUpAll(troopUin, true) } },
                onUnmuteAll = { runAction { TroopTool.shutUpAll(troopUin, false) } }
            )
        )
    }

    private fun runAction(action: () -> Unit) {
        runCatching { action() }.onFailure { LogUtils.e(this, it) }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "listener" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.msglist.holder.component.avatar")
            matcher {
                addInterface(View.OnClickListener::class.java.name)
                methods {
                    add { name("onClick") }
                }
            }
        }
    )
}
