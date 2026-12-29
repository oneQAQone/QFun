package me.yxp.qfun.hook.chat

import android.annotation.SuppressLint
import android.net.Uri
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ImageSpan
import android.widget.EditText
import com.tencent.commonsdk.util.HexUtil
import com.tencent.input.base.mvicompat.DelegateMediator
import com.tencent.mobileqq.aio.input.reply.InputReplyUIState
import com.tencent.mobileqq.data.MarkFaceMessage
import com.tencent.mobileqq.emoticon.data.MarketFaceStorageUtil
import com.tencent.mobileqq.emoticonview.PicEmoticonInfo
import com.tencent.mobileqq.utils.SecurityUtile
import com.tencent.qqnt.emotion.api.IEmojiManagerService
import com.tencent.qqnt.emotion.api.IEmoticonManagerService
import com.tencent.qqnt.kernel.nativeinterface.MarketFaceElement
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.qq.runtime
import me.yxp.qfun.utils.reflect.TAG
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.instance
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.io.File
import java.lang.reflect.Method

@HookItemAnnotation(
    "发送文字表情复合消息",
    "当输入框有任意内容时，点击表情会暂存在输入框中与其他消息混合发送",
    HookCategory.CHAT
)
object MixedEmoAndText : BaseSwitchHookItem(), DexKitTask, SendMsgListener {

    private lateinit var sendPicEmotion: Method

    private lateinit var createImageSpan: Method

    private lateinit var handleUIState: Method

    private var isReplying = false

    override fun onInit(): Boolean {
        sendPicEmotion = requireClass("EmotionPanel").findMethod {
            paramTypes(string, int, string, null, string)
        }
        createImageSpan = requireClass("ImageUtils").findMethod {
            paramTypes(string, Uri::class.java, boolean)
        }
        handleUIState = DelegateMediator::class.java.findMethod {
            returnType = void
            paramTypes(obj)
        }
        return super.onInit()
    }

    override fun onHook() {
        handleUIState.hookAfter(this) { param ->
            val state = param.args.firstOrNull()
            isReplying = when (state) {
                is InputReplyUIState.SetReplyUIState -> true
                is InputReplyUIState.ClearReplyUIState -> false
                else -> isReplying
            }
        }

        sendPicEmotion.hookReplace(this) { param ->
            val path = param.args[0] as? String ?: return@hookReplace param.invokeOriginal()
            val edit = getInputEdit() ?: return@hookReplace param.invokeOriginal()
            if (!isReplying && edit.text.isNullOrEmpty()) return@hookReplace param.invokeOriginal()
            val span = createImageSpan(path) ?: return@hookReplace param.invokeOriginal()
            insertAtCursor(edit, span)
            null
        }
    }

    override fun onSend(elements: ArrayList<MsgElement>) {
        val edit = getInputEdit() ?: return
        if (!isReplying && edit.text.isNullOrEmpty()) return

        if (elements.any {
                it.replyElement != null ||
                        it.textElement != null ||
                        it.faceElement != null
            }) return

        if (elements.size != 1) return
        val element = elements[0]
        if (element.marketFaceElement == null && element.picElement == null) return

        elements.clear()
        insertElementSpan(edit, element)
    }

    private fun insertElementSpan(edit: EditText, element: MsgElement) {
        ModuleScope.launchIO(TAG) {
            val path = when {
                element.picElement != null -> element.picElement.sourcePath
                element.marketFaceElement != null -> saveMarketFace(element.marketFaceElement)?.absolutePath
                else -> null
            } ?: return@launchIO

            ModuleScope.launchMain {
                createImageSpan(path)?.let { insertAtCursor(edit, it) }
            }
        }
    }

    private fun saveMarketFace(element: MarketFaceElement): File? {
        val epId = element.emojiPackageId.toString()
        val eId = element.emojiId.lowercase()
        val base = MarketFaceStorageUtil.getEmoticonImagePath(epId, eId)

        val src = locateMarketFace(base) ?: run {
            if (!downloadMarketFace(element)) return null
            locateMarketFace(base) ?: return null
        }

        val data = src.readBytes()
        SecurityUtile.xorInLimit(data, 0, data.size, 0L, 200)

        return File.createTempFile("mf_${epId}_", "_$eId", HostInfo.hostContext.cacheDir)
            .apply { deleteOnExit() }
            .apply { writeBytes(data) }
    }

    private fun locateMarketFace(base: String): File? =
        File(base).takeIf { it.isFile } ?: File("${base}_apng").takeIf { it.isFile }

    private fun downloadMarketFace(element: MarketFaceElement): Boolean {
        val message = convertMarketFace(element)

        val service = runtime<IEmoticonManagerService>()
        val info = service.syncGetEmoticonInfo(message) as? PicEmoticonInfo ?: return false
        val em = info.emoticon

        val mask = 4 or (if (em.isAPNG) 32 else 0)

        return runtime<IEmojiManagerService>().downloadAIOEmoticon(em, mask)
    }

    private fun convertMarketFace(element: MarketFaceElement): MarkFaceMessage {
        val message = MarkFaceMessage()
        message.dwMSGItemType = element.itemType
        message.cFaceInfo = element.faceInfo
        message.dwTabID = element.emojiPackageId
        message.cSubType = element.subType
        message.mediaType = element.mediaType
        message.imageWidth = element.imageWidth
        message.imageHeight = element.imageHeight
        message.faceName = element.faceName
        message.sbufID = element.emojiId?.let { HexUtil.hexStr2Bytes(it) }
        message.sbfKey = element.key?.toByteArray(Charsets.UTF_8)
        message.mobileparam = element.mobileParam
        message.copywritingType = element.sourceType ?: 0
        message.beginTime = element.startTime?.toLong() ?: 0L
        message.endTime = element.endTime?.toLong() ?: 0L
        message.isAPNG = element.emojiType == 2
        message.hasIpProduct = element.hasIpProduct == 1
        message.voicePrintItems = element.voiceItemHeightArr
        message.copywritingContent = element.sourceName
        message.jumpUrl = element.sourceJumpUrl
        message.backColor = element.backColor
        message.volumeColor = element.volumeColor
        message.supportSize = element.supportSize
        message.apngSupportSize = element.apngSupportSize
        return message
    }

    private fun createImageSpan(localPath: String): SpannableStringBuilder? {

        val file = File(localPath)
        if (!file.exists()) return null

        val customSpan = createImageSpan.invoke(
            requireClass("ImageUtils").instance,
            localPath,
            Uri.fromFile(file),
            false
        ) as? ImageSpan ?: return null

        return SpannableStringBuilder("[图片]").apply {
            setSpan(customSpan, 0, 4, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun insertAtCursor(edit: EditText, text: CharSequence) {
        edit.post {
            val start = edit.selectionStart
            val end = edit.selectionEnd
            edit.text.replace(start, end, text)
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun getInputEdit() = runCatching {
        val activity = QQCurrentEnv.activity ?: return@runCatching null
        val id = activity.resources.getIdentifier("input", "id", HostInfo.packageName)
        activity.findViewById<EditText>(id)
    }.getOrNull()

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "ImageUtils" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.input.fullscreen")
            matcher {
                usingStrings("sampleSize")
            }
        },
        "EmotionPanel" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.panel.emoticon")
            matcher {
                usingStrings("[sendPicEmotion] aioContext=")
            }
        }
    )

}
