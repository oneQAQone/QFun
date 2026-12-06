package me.yxp.qfun.hook.chat

import android.annotation.SuppressLint
import android.net.Uri
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.ImageSpan
import android.widget.EditText
import com.tencent.input.base.mvicompat.DelegateMediator
import com.tencent.mobileqq.aio.input.reply.InputReplyUIState
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.api.SendMsgListener
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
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
object MixedEmoAndText : BaseSwitchHookItem(), SendMsgListener, DexKitTask {

    private lateinit var sendPicEmotion: Method

    private lateinit var createImageSpan: Method

    private lateinit var handleUIState: Method

    private var isReplying = false

    override fun onSend(elements: ArrayList<MsgElement>) {
        if (elements.isEmpty()) return

        if (elements.any { it.textElement != null }) return

        if (elements.any { it.replyElement != null }) return

        val edit = getInputEdit() ?: return
        if (!isReplying && edit.text.isNullOrEmpty()) return

        val paths = elements.mapNotNull { element ->
            element.picElement?.sourcePath
                ?: element.marketFaceElement?.let { it.staticFacePath ?: it.dynamicFacePath }
        }.filter { it.isNotEmpty() && File(it).exists() }

        if (paths.isEmpty()) return

        val spans = paths.mapNotNull { createImageSpan(it) }
        if (spans.isEmpty()) return

        insertAtCursor(edit, spans)
        elements.clear()
    }

    override fun onInit(): Boolean {
        sendPicEmotion = requireClass("emotionPanel").findMethod {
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
            insertAtCursor(edit, listOf(span))
            null
        }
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

        return SpannableStringBuilder("图片").apply {
            setSpan(customSpan, 0, 2, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun insertAtCursor(edit: EditText, spans: List<CharSequence>) {
        val editable = edit.text
        var position = edit.selectionStart.takeIf { it >= 0 }?.coerceIn(0, editable.length)
            ?: editable.length
        editable.getSpans(0, editable.length, ImageSpan::class.java).forEach { span ->
            val start = editable.getSpanStart(span)
            val end = editable.getSpanEnd(span)
            if (position in (start + 1) until end) {
                position = end
            }
        }
        spans.forEach { span ->
            editable.insert(position, span)
            position += span.length
        }
        edit.setSelection(position.coerceAtMost(editable.length))
        notifyTextWatchers(edit, editable)
    }

    private fun notifyTextWatchers(edit: EditText, editable: Editable) {
        val field = android.widget.TextView::class.java.declaredFields.firstOrNull { f ->
            f.isAccessible = true
            val value = runCatching { f.get(edit) }.getOrNull()
            value is List<*> && value.any { it is TextWatcher }
        } ?: return
        val listeners = runCatching { field.get(edit) as? List<*> }.getOrNull() ?: return
        listeners.forEach { watcher ->
            if (watcher is TextWatcher) {
                runCatching { watcher.afterTextChanged(editable) }
            }
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun getInputEdit() = runCatching {
        val activity = QQCurrentEnv.activity ?: return@runCatching null
        val id = activity.resources.getIdentifier("input", "id", HostInfo.packageName)
        if (id != 0) activity.findViewById<EditText>(id) else null
    }.getOrNull()

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "ImageUtils" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.input.fullscreen")
            matcher {
                usingStrings("sampleSize")
            }
        },
        "emotionPanel" to FindClass().apply {
            searchPackages("com.tencent.mobileqq.aio.panel.emoticon")
            matcher {
                usingStrings("[sendPicEmotion] aioContext=")
            }
        }
    )

}
