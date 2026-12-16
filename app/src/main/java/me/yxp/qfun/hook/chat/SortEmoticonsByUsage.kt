package me.yxp.qfun.hook.chat

import android.view.View
import android.widget.FrameLayout
import com.tencent.mobileqq.AIODepend.IPanelInteractionListener
import com.tencent.mobileqq.app.FavEmoRoamingHandler
import com.tencent.mobileqq.emosm.api.IFavroamingDBManagerService
import com.tencent.mobileqq.emoticonview.FavoriteEmoticonInfo
import com.tencent.mobileqq.emoticonview.FavoriteEmotionAdapter
import com.tencent.mobileqq.emoticonview.api.IEmosmService
import com.tencent.mobileqq.esemoticonservice.ESFavoriteEmoticonPreviewOperation
import com.tencent.mobileqq.esemoticonservice.panel.adapter.ESFavoriteEmotionAdapter
import com.tencent.qphone.base.remote.ToServiceMsg
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.doNothing
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.api
import me.yxp.qfun.utils.qq.handler
import me.yxp.qfun.utils.qq.runtime
import me.yxp.qfun.utils.reflect.callMethod
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethods
import me.yxp.qfun.utils.reflect.getObject
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

@HookItemAnnotation(
    "收藏表情按使用排序",
    "发送收藏表情后，自动将其排在列表最前面",
    HookCategory.CHAT
)
object SortEmoticonsByUsage : BaseSwitchHookItem(), DexKitTask {

    private const val MIN_NEW_VERSION_CODE = 16410L

    private val elementIdRegex = Regex("elementId=([^,)]+)")

    private lateinit var onClick: Method
    private lateinit var roamReportMethod: Method
    private lateinit var newOnClick: Method
    private lateinit var moveToFront: Method

    private lateinit var toast: Method
    private var oldAvailable = false
    private var newAvailable = false

    override fun onInit(): Boolean {
        if (!HostInfo.isQQ || HostInfo.versionCode < MIN_NEW_VERSION_CODE) {
            oldAvailable = initOld()
        } else {
            oldAvailable = runCatching { initOld() }.getOrDefault(false)
            newAvailable = runCatching { initNew() }.getOrDefault(false)
            if (!oldAvailable && !newAvailable) error("收藏表情按使用排序：新旧实现都不存在")

        }
        return super.onInit()
    }

    private fun initOld(): Boolean {
        onClick = FavoriteEmotionAdapter::class.java.getDeclaredMethod("onClick", View::class.java)
        roamReportMethod = requireMethod("roamReportMethod")
        return true
    }

    private fun initNew(): Boolean {
        val adapterClass = ESFavoriteEmotionAdapter::class.java
        val operationClass = ESFavoriteEmoticonPreviewOperation::class.java

        newOnClick = adapterClass.findMethods {
            returnType = void
            paramTypes(adapterClass, null, view)
        }.single { method ->
            method.parameterTypes[1].declaredMethods.any {
                it.returnType == FrameLayout::class.java
            }
        }
        moveToFront = requireMethod("moveToFront")
        toast = operationClass.findMethod {
            returnType = void
            paramTypes(operationClass, boolean, string, string)
        }

        return true
    }

    override fun onHook() {
        if (oldAvailable) {
            FavEmoRoamingHandler::class.java
                .findMethod {
                    name = "onReceive"
                }
                .hookBefore(this) { param ->
                    val msg = param.args[0] as ToServiceMsg
                    if (msg.extraData.getInt("cmd_fav_subcmd") == 6) param.result = null
                }
            onClick.hookAfter(this) { param ->
                val adapter = param.thisObject as FavoriteEmotionAdapter
                val view = param.args[0] as View
                val tag = view.tag as? FavoriteEmoticonInfo ?: return@hookAfter
                val emoId = tag.emoId

                if (emoId == 0) return@hookAfter

                val dbService = runtime<IFavroamingDBManagerService>()
                val emoticonDataList = dbService.emoticonDataList ?: return@hookAfter

                val targetData = emoticonDataList.find { it.emoId == emoId } ?: return@hookAfter
                val maxEmoId = emoticonDataList.maxOfOrNull { it.emoId } ?: 1

                if (emoId == maxEmoId) return@hookAfter

                val resid = targetData.resid
                if (!resid.isNullOrEmpty()) {
                    roamReportMethod.invoke(handler<FavEmoRoamingHandler>(), arrayListOf(resid))
                }

                dbService.deleteCustomEmotion(targetData)
                val cloneData = targetData.cloneEmotionData(targetData)
                cloneData.emoId = maxEmoId + 1
                dbService.insertCustomEmotion(cloneData)
                dbService.trimCache()

                val listener =
                    adapter.getObject("mInteractionListener") as IPanelInteractionListener
                api<IEmosmService>().tryGetEmoticonMainPanel(listener).updateFavEmoticonPanel()

            }
        }

        if (newAvailable) {
            newOnClick.hookAfter(this) { param ->
                val adapter = param.args[0] ?: return@hookAfter
                val holder = param.args[1] ?: return@hookAfter
                val position = holder.callMethod("getAdapterPosition") as Int
                val item = adapter.callMethod("getItem", position)
                val elementId = elementIdRegex.find(item.toString())!!.groupValues[1]
                moveToFront.invoke(ESFavoriteEmoticonPreviewOperation(0), elementId)
            }
            toast.doNothing(this)
        }
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "moveToFront" to FindMethod().apply {
            searchPackages("com.tencent.mobileqq.esemoticonservice")
            matcher {
                returnType(Void.TYPE)
                paramTypes(String::class.java)
                usingStrings("onMoveToFront elementId is empty")
            }
        },
        "roamReportMethod" to FindMethod().apply {
            matcher {
                declaredClass(FavEmoRoamingHandler::class.java)
                usingStrings("moveEmotion exception =")
            }
        }
    )
}