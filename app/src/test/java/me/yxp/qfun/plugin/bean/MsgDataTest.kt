package me.yxp.qfun.plugin.bean

import com.tencent.qqnt.kernel.nativeinterface.ArkElement
import com.tencent.qqnt.kernel.nativeinterface.FileElement
import com.tencent.qqnt.kernel.nativeinterface.MsgConstant
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.PttElement
import com.tencent.qqnt.kernel.nativeinterface.TextElement
import com.tencent.qqnt.kernel.nativeinterface.VideoElement
import me.yxp.qfun.hook.api.forEachReceived
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MsgDataTest {
    private fun message(vararg parts: MsgElement) = MsgData(MsgRecord().apply {
        chatType = 2
        peerUid = "example"
        guildId = ""
        elements = arrayListOf(*parts)
    })

    private fun voice(path: String) = MsgElement().apply {
        elementType = MsgConstant.KELEMTYPEPTT
        pttElement = PttElement().apply { filePath = path }
    }

    @Test
    fun exposesVoicePathsAndSkipsUnavailableFiles() {
        val missing = MsgElement().apply { elementType = MsgConstant.KELEMTYPEPTT }
        val m = message(missing, voice(""), voice("/sample/recording.dat"))
        assertEquals("/sample/recording.dat", m.path)
        assertEquals(listOf(m.path), m.paths)
        assertTrue(message(voice("")).paths.isEmpty())
    }

    @Test
    fun firstPathStaysUsableAndAllLocalAttachmentsKeepTheirOrder() {
        val file = MsgElement().apply {
            elementType = 3
            fileElement = FileElement().apply { filePath = "/sample/report.txt" }
        }
        val video = MsgElement().apply {
            elementType = 5
            videoElement = VideoElement().apply { filePath = "/sample/clip.mp4" }
        }
        val m = message(file, voice("/sample/note.m4a"), video)
        assertEquals("/sample/report.txt", m.path)
        assertEquals(listOf("/sample/report.txt", "/sample/note.m4a", "/sample/clip.mp4"), m.paths)
    }

    @Test
    fun batchKeepsOrderAndSkipsEmptyRecordsIncludingTheFirst() {
        fun record(id: Long, empty: Boolean = false) = MsgRecord().apply {
            msgId = id
            elements = if (empty) arrayListOf() else arrayListOf(voice("note"))
        }
        val seen = mutableListOf<Long>()
        emptyList<MsgRecord>().forEachReceived { seen += it.msgId }
        listOf(record(0, true), record(11), record(22), record(30, true), record(33))
            .forEachReceived { seen += it.msgId }
        assertEquals(listOf(11L, 22L, 33L), seen)
    }

    @Test
    fun plainTextExcludesCardPayloadWithoutLosingSurroundingText() {
        fun text(content: String) = MsgElement().apply {
            elementType = 1
            textElement = TextElement().apply { this.content = content }
        }
        val card = MsgElement().apply {
            elementType = 10
            arkElement = ArkElement().apply { bytesData = "card-content" }
        }
        val msg = message(text("前"), card, text("后"), voice("note"))
        assertEquals("前card-content后", msg.msg)
        assertEquals("前后", msg.plainText)
        assertArrayEquals(intArrayOf(1, 10, 1, MsgConstant.KELEMTYPEPTT), msg.elementTypes)
        assertTrue(msg.has("text") && msg.has("card") && msg.has("voice"))
    }
}
