package me.yxp.qfun.hook.api

import android.util.Log
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyMsg
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyMsgStatus
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyMsgType
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyOperateMsg
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyOperateType
import com.tencent.qqnt.kernel.nativeinterface.GroupNotifyTargetMsg
import com.tencent.qqnt.kernel.nativeinterface.IKernelGroupListener
import com.tencent.qqnt.kernel.nativeinterface.IKernelGroupService
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseApiHookItem
import me.yxp.qfun.hook.base.Listener
import me.yxp.qfun.loader.hookapi.HookEngineManager
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.FriendTool
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.toClass
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

@HookItemAnnotation("监听入群申请")
object OnJoinGroupApply : BaseApiHookItem<JoinGroupApplyListener>() {

    private const val SEQ_TIME_UNIT = 1_000_000L
    private const val BIND_RETRY_TIMES = 15
    private const val BIND_RETRY_DELAY_MS = 2000L
    private const val OPERATE_TIMEOUT_MS = 5_000L
    private const val METHOD_NOTIFIES_UPDATED = "onGroupNotifiesUpdated"
    private const val METHOD_NOTIFIES_UPDATED_V2 = "onGroupNotifiesUpdatedV2"

    private val pendingApplies = ConcurrentHashMap<String, PendingApply>()
    private var boundService: IKernelGroupService? = null
    private var retrying = false
    private val startTimeSeconds = System.currentTimeMillis() / 1000

    private class PendingApply(
        val doubt: Boolean,
        val seq: Long,
        val type: GroupNotifyMsgType,
        val groupCode: Long
    ) {
        val handled = AtomicBoolean(false)
    }

    private val listener: IKernelGroupListener by lazy {
        Proxy.newProxyInstance(
            IKernelGroupListener::class.java.classLoader,
            arrayOf(IKernelGroupListener::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                METHOD_NOTIFIES_UPDATED -> handleNotifies(
                    args?.getOrNull(0) as? Boolean ?: false, args?.getOrNull(1)
                )

                METHOD_NOTIFIES_UPDATED_V2 -> handleNotifies(
                    args?.getOrNull(0) as? Boolean ?: false, args?.getOrNull(2)
                )

                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                "toString" -> "QFunJoinGroupApplyListener"
                else -> null
            }
        } as IKernelGroupListener
    }

    override fun loadHook() {
        "com.tencent.imcore.message.BaseQQMessageFacade".toClass
            .declaredConstructors.first()
            .hookAfter(this) { bindService() }

        bindService()
    }

    private fun bindService() {
        if (tryBind()) return
        if (!beginRetry()) return

        ModuleScope.launchIO("joinGroupApplyBind") {
            try {
                var bound = false
                var attempt = 0
                while (!bound && attempt < BIND_RETRY_TIMES) {
                    delay(BIND_RETRY_DELAY_MS)
                    bound = tryBind()
                    attempt++
                }
                if (!bound) {
                    HookEngineManager.engine.log(
                        Log.WARN, "[QFun]", "OnJoinGroupApply: kernel group service unavailable"
                    )
                }
            } finally {
                endRetry()
            }
        }
    }

    @Synchronized
    private fun beginRetry(): Boolean {
        if (retrying) return false
        retrying = true
        return true
    }

    @Synchronized
    private fun endRetry() {
        retrying = false
    }

    @Synchronized
    private fun tryBind(): Boolean {
        val service = QQCurrentEnv.kernelGroupService ?: return false
        if (service === boundService) return true
        service.addKernelGroupListener(listener)
        boundService = service
        return true
    }

    private fun handleNotifies(doubt: Boolean, raw: Any?) {
        val notifies = raw as? List<*> ?: return

        for (item in notifies) {
            val notify = item as? GroupNotifyMsg ?: continue
            if (notify.type != GroupNotifyMsgType.REQUESTJOINNEEDADMINISTRATORPASS) continue
            if (notify.status != GroupNotifyMsgStatus.KUNHANDLE) continue
            if (notify.seq / SEQ_TIME_UNIT < startTimeSeconds) continue

            val group = notify.group ?: continue
            val applicantUid = notify.user1?.uid
            if (applicantUid.isNullOrEmpty()) continue

            val applyId = notify.seq.toString()
            val troopUin = group.groupCode.toString()
            val reason = notify.postscript ?: ""

            ModuleScope.launchIO("joinGroupApply") {
                val applicantUin = FriendTool.getUinFromUid(applicantUid)
                if (applicantUin.isEmpty()) return@launchIO
                val pending = PendingApply(doubt, notify.seq, notify.type, group.groupCode)
                if (pendingApplies.putIfAbsent(applyId, pending) != null) return@launchIO
                forEachChecked { it.onApply(troopUin, applicantUin, reason, applyId) }
            }
        }
    }

    suspend fun operateJoinGroupApply(applyId: String, approve: Boolean, reason: String): Boolean {
        val pending = pendingApplies[applyId] ?: return false
        if (!pending.handled.compareAndSet(false, true)) return false

        val service = QQCurrentEnv.kernelGroupService
        if (service == null) {
            pending.handled.set(false)
            return false
        }

        val target = GroupNotifyTargetMsg().apply {
            seq = pending.seq
            type = pending.type
            groupCode = pending.groupCode
            postscript = reason.ifBlank { " " }
        }

        val msg = GroupNotifyOperateMsg().apply {
            operateType =
                if (approve) GroupNotifyOperateType.KAGREE else GroupNotifyOperateType.KREFUSE
            targetMsg = target
        }

        val success = withTimeoutOrNull(OPERATE_TIMEOUT_MS) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                service.operateSysNotify(pending.doubt, msg) { errCode, _ ->
                    if (continuation.isActive) continuation.resume(errCode == 0)
                }
            }
        } ?: false

        if (!success) pending.handled.set(false)
        return success
    }
}

fun interface JoinGroupApplyListener : Listener {
    fun onApply(troopUin: String, applicantUin: String, reason: String, applyId: String)
}
