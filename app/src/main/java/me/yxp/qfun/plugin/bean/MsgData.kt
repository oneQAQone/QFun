package me.yxp.qfun.plugin.bean

import com.tencent.qqnt.kernel.nativeinterface.MsgConstant
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import me.yxp.qfun.hook.api.OnGetRKey
import me.yxp.qfun.utils.qq.FriendTool

class MsgData(@JvmField val data: MsgRecord) {

    @JvmField
    val type: Int = data.chatType

    @JvmField
    val msgType: Int = data.msgType

    @JvmField
    val peerUin: String = data.peerUin.toString()

    @JvmField
    val peerUid: String = data.peerUid ?: ""

    @JvmField
    val userUin: String = data.senderUin.toString()

    @JvmField
    val userUid: String = data.senderUid ?: ""

    @JvmField
    val time: Long = data.msgTime

    @JvmField
    val msgId: Long = data.msgId

    @JvmField
    val contact: Contact = Contact(data.chatType, data.peerUid, data.guildId)

    @JvmField
    var msg: String = ""

    @JvmField
    val atList: ArrayList<String> = ArrayList()

    @JvmField
    val atMap: HashMap<String, String> = HashMap()

    @JvmField
    var path: String = ""

    @JvmField
    val paths: ArrayList<String> = ArrayList()

    @JvmField
    val plainText: String

    @JvmField
    val elementTypes: IntArray = IntArray(data.elements.size)

    fun has(kind: String): Boolean = validateKind(kind) in elementTypes

    companion object {
        internal fun validateKind(kind: String): Int = when (kind) {
            "text" -> 1
            "image" -> 2
            "file" -> 3
            "voice" -> MsgConstant.KELEMTYPEPTT
            "video" -> 5
            "card" -> 10
            else -> throw IllegalArgumentException("消息元素可选 text、image、file、voice、video、card")
        }
    }

    init {
        plainText = processElements(data.elements)
    }

    private fun processElements(elements: ArrayList<MsgElement>): String {
        val msgBuilder = StringBuilder()
        // Text-only messages need a single buffer. Split only when rich content is appended.
        var textOnly: StringBuilder? = null
        var index = 0
        elements.forEach {
            elementTypes[index++] = it.elementType
            when (it.elementType) {
                1 -> {
                    val textElement = it.textElement ?: return@forEach
                    val content = textElement.content.orEmpty()
                    msgBuilder.append(content)
                    textOnly?.append(content)
                    if (textElement.atType == 2) {
                        val atUin = runCatching { FriendTool.getUinFromUid(textElement.atNtUid) }
                            .getOrNull().orEmpty().ifEmpty { textElement.atUid.toString() }
                        atList.add(atUin)
                        atMap[atUin] = content
                    }
                }

                2 -> {
                    val rkey = if (type == 1) OnGetRKey.friendRkey else OnGetRKey.groupRkey
                    val picElement = it.picElement ?: return@forEach
                    val url = picElement.originImageUrl
                    if (!url.isNullOrEmpty()) {
                        if (textOnly == null) textOnly = StringBuilder(msgBuilder)
                        msgBuilder.append("[pic=https://multimedia.nt.qq.com.cn$url$rkey]")
                    }
                }

                3 -> addPath(it.fileElement?.filePath)

                MsgConstant.KELEMTYPEPTT -> addPath(it.pttElement?.filePath)

                5 -> addPath(it.videoElement?.filePath)

                10 -> {
                    it.arkElement?.bytesData?.let { body ->
                        if (textOnly == null) textOnly = StringBuilder(msgBuilder)
                        msgBuilder.append(body)
                    }
                }
            }
        }
        msg = msgBuilder.toString()
        return textOnly?.toString() ?: msg
    }

    private fun addPath(value: String?) {
        if (value.isNullOrEmpty()) return
        if (paths.isEmpty()) path = value
        paths += value
    }

}
