package me.yxp.qfun.hook.chat

import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isEmpty
import com.tencent.mobileqq.aio.msg.AIOMsgItem
import com.tencent.mvi.mvvm.BaseVM
import com.tencent.mvi.mvvm.framework.FrameworkVM
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import kotlinx.coroutines.delay
import me.yxp.qfun.R
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.MsgTool
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.Toasts
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethodOrNull
import me.yxp.qfun.utils.reflect.getObject
import me.yxp.qfun.utils.reflect.instance
import me.yxp.qfun.utils.reflect.toClass
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds

@HookItemAnnotation(
    "多选撤回",
    "为多选菜单中添加批量撤回功能",
    HookCategory.CHAT
)
object MultiRecall : BaseSwitchHookItem(), DexKitTask {

    private data class BarTarget(
        val makeView: Method,
        val createVM: Method,
        val makeOperationLayout: Method,
        val getOperationBar: Method?,
        val handleUIState: Method?
    )

    private val barTargets = mutableListOf<BarTarget>()

    private val recallId = R.drawable.ic_action_recall

    private lateinit var getMsgList: Method

    private lateinit var getMContext: Method

    private var multiSelectBarVM: Any? = null

    override fun onInit(): Boolean {

        val classNames = listOf(
            "com.tencent.tim.aio.inputbar.TimMultiSelectBarVB",
            "com.tencent.mobileqq.aio.input.multiselect.MultiSelectBarVB",
            "com.tencent.mobileqq.aio.input.multiselect.AskQBaoMultiSelectBarVB"
        )

        classNames.mapNotNull { it.clazz }.forEach { multiSelectBarClass ->
            runCatching { resolveTarget(multiSelectBarClass) }
                .onSuccess { barTargets.add(it) }
                .onFailure { LogUtils.e(this, it) }
        }

        if (barTargets.isEmpty()) return false

        val multiSelectUtil = requireClass("MultiSelectUtil")

        getMsgList = multiSelectUtil.findMethod {
            returnType = list
            paramCount = 1
        }

        getMContext = FrameworkVM::class.java
            .findMethod {
                returnType = getMsgList.parameterTypes[0].superclass
                paramCount = 0
            }

        return super.onInit()
    }

    private fun resolveTarget(multiSelectBarClass: Class<*>): BarTarget {
        val operationLayoutClass = (multiSelectBarClass.name + $$"$mOperationLayout$2").toClass
        return BarTarget(
            makeView = multiSelectBarClass.findMethod {
                returnType = view
                paramTypes(multiSelectBarClass, int, int, View.OnClickListener::class.java)
            },
            createVM = multiSelectBarClass.findMethod {
                returnType = BaseVM::class.java
                paramCount = 0
            },
            makeOperationLayout = operationLayoutClass.findMethod { name = "invoke" },
            getOperationBar = multiSelectBarClass.findMethodOrNull {
                returnType = LinearLayout::class.java
                paramCount = 0
            },
            handleUIState = multiSelectBarClass.findMethodOrNull {
                name = "handleUIState"
                paramCount = 1
            }
        )
    }

    override fun onHook() {

        barTargets.forEach { (makeView, createVM, makeOperationLayout, getOperationBar, handleUIState) ->
            createVM.hookAfter(this) {
                multiSelectBarVM = it.result
            }

            makeOperationLayout.hookAfter(this) { param ->
                val operationLayout = param.result as? LinearLayout ?: return@hookAfter
                operationLayout.ensureRecallButton(param.thisObject.getObject("this$0"), makeView)
            }

            if (getOperationBar == null || handleUIState == null) return@forEach

            handleUIState.hookAfter(this) { param ->
                val operationLayout = getOperationBar.invoke(param.thisObject) as? LinearLayout
                    ?: return@hookAfter
                operationLayout.ensureRecallButton(param.thisObject, makeView)
            }
        }
    }

    private fun LinearLayout.ensureRecallButton(multiSelectBarVB: Any, makeView: Method) {
        val row = children.lastOrNull() as? LinearLayout ?: this
        val hostAlpha = row.children.firstOrNull { it.id != recallId && it.isClickable }?.alpha ?: 1f

        row.findViewById<View>(recallId)?.let {
            it.alpha = hostAlpha
            return
        }

        val recallButton = (makeView.invoke(
            null,
            multiSelectBarVB,
            recallId,
            recallId,
            View.OnClickListener {
                performBatchRecall()
            }
        ) as View).apply {
            id = recallId
            alpha = hostAlpha
            contentDescription = "多选撤回"
        }

        if (row === this) row.addBeforeLastButton(recallButton)
        else row.addBeforeMore(recallButton)
    }

    private fun LinearLayout.addBeforeLastButton(recallButton: View) {
        val lastButton = children.indexOfLast { !it.isSpacer }.coerceAtLeast(0)
        val index = if (lastButton > 0 && getChildAt(lastButton - 1).isSpacer) lastButton - 1 else lastButton

        addView(View(context), index, LinearLayout.LayoutParams(0, 0, 1f))
        addView(recallButton, index + 1)
    }

    private val View.isSpacer: Boolean
        get() = (layoutParams as? LinearLayout.LayoutParams)?.width == 0

    private fun LinearLayout.addBeforeMore(recallButton: View) {
        val emptyCell = children.filterIsInstance<FrameLayout>().firstOrNull { it.isEmpty() } ?: return
        val moreCell = children.take(indexOfChild(emptyCell))
            .filterIsInstance<FrameLayout>()
            .lastOrNull { !it.isEmpty() }

        recallButton.setPadding(0, 0, 0, 0)
        emptyCell.addView(recallButton, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        if (moreCell == null) return

        val emptyIndex = indexOfChild(emptyCell)
        val moreIndex = indexOfChild(moreCell)
        removeView(emptyCell)
        removeView(moreCell)
        addView(emptyCell, moreIndex)
        addView(moreCell, emptyIndex)
    }

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    private fun performBatchRecall() {

        try {
            val vm = multiSelectBarVM ?: return

            val multiSelectUtil = requireClass("MultiSelectUtil")

            val instance = multiSelectUtil.instance

            val mContext = getMContext.invoke(vm)

            val msgList = getMsgList.invoke(instance, mContext) as List<AIOMsgItem>

            val size = msgList.size

            ModuleScope.launchIO(name) {
                CopyOnWriteArrayList(msgList).forEach {
                    recallSingleItem(it)
                    if (size > 10) delay(300.milliseconds)
                }
            }
            Toasts.qqToast(2, "开始撤回 $size 条消息...")


        } catch (t: Throwable) {
            LogUtils.e(this, t)
            Toasts.qqToast(1, "批量撤回失败: ${t.message}")
        }

        QQCurrentEnv.activity?.onBackPressed()

    }

    private fun recallSingleItem(aioMsgItem: AIOMsgItem) {
        try {

            val msgRecord = aioMsgItem.msgRecord
            val contact = Contact(
                msgRecord.chatType,
                msgRecord.peerUid,
                msgRecord.guildId
            )
            MsgTool.recallMsg(contact, msgRecord.msgId)

        } catch (t: Throwable) {
            LogUtils.e(this, t)
        }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(

        "MultiSelectUtil" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.msglist.holder.component.multifoward")
            matcher {
                usingStrings("msgList")
            }
        }
    )
}
