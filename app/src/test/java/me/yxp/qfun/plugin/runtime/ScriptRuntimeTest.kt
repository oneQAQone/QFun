package me.yxp.qfun.plugin.runtime

import bsh.Interpreter
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.TextElement
import kotlinx.coroutines.Dispatchers
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.utils.json.JsonConfigUtils
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ScriptRuntimeTest {
    @get:Rule val temp = TemporaryFolder()

    private class Session(root: File) : AutoCloseable {
        val i = Interpreter()
        val errors = mutableListOf<Throwable>()
        val api = ScriptRuntime(i, root, { errors += it }, Dispatchers.Unconfined)
        init { i.set("qfun", api) }
        override fun close() = api.close()
    }

    @Test
    fun scriptConfigMergesFormsAndInteroperatesWithLegacyFiles() {
        Session(temp.root).use { s ->
            val path = File(temp.root, "config").path
            JsonConfigUtils.putInt(path, "reminders", "legacy", 9)
            s.i.eval("""
                cfg = qfun.config("reminders");
                Map form = new LinkedHashMap();
                form.put("days", new int[]{2,0});
                form.put("enabled", true);
                form.put("name", "提醒");
                cfg.putAll(form).put("offset", 2147483650L);
            """.trimIndent())
            val config = s.api.config("reminders")
            assertEquals(listOf(2, 0), config.get("days"))
            assertEquals(9, config.get("legacy"))
            assertEquals(7, config.get("absent", 7))
            assertEquals(true, JsonConfigUtils.getBoolean(path, "reminders", "enabled", false))
            assertEquals("提醒", JsonConfigUtils.getString(path, "reminders", "name", ""))
            assertEquals(2147483650L, JsonConfigUtils.getLong(path, "reminders", "offset", 0))
            assertTrue(config.remove("name"))
            assertFalse(config.contains("name"))
            assertFalse(config.remove("absent"))
            assertEquals(setOf("legacy", "days", "enabled", "offset"), config.all().keys)
        }
    }

    @Test
    fun invalidWritesDoNotOverwriteGoodConfigOrDamagedInput() {
        val cfg = ScriptConfig(temp.root.path, "settings")
        cfg.put("kept", 1)
        val file = File(temp.root, "settings.json")
        val before = file.readText()
        val self = mutableMapOf<String, Any>()
        self["cycle"] = self
        assertThrows(IllegalArgumentException::class.java) { cfg.putAll(self) }
        assertThrows(IllegalArgumentException::class.java) { cfg.put("bad", Double.NaN) }
        assertEquals(before, file.readText())
        file.writeText("{bad")
        assertThrows(Exception::class.java) { cfg.put("try", 1) }
        assertEquals("{bad", file.readText())
        assertThrows(IllegalArgumentException::class.java) { ScriptConfig(temp.root.path, "../escape").all() }
    }

    @Test
    fun simultaneousLegacyAndNewWritesKeepAllKeysAndCounterIncrements() {
        val path = temp.root.path
        val cfg = ScriptConfig(path, "shared")
        val pool = Executors.newFixedThreadPool(4)
        val gate = CountDownLatch(1)
        try {
            val jobs = List(4) { id ->
                pool.submit {
                    gate.await()
                    repeat(12) { round ->
                        if (id % 2 == 0) JsonConfigUtils.putInt(path, "shared", "worker$id", round)
                        else cfg.put("worker$id", round)
                        cfg.increment("count")
                    }
                }
            }
            gate.countDown()
            jobs.forEach { it.get(30, TimeUnit.SECONDS) }
            assertEquals(48, cfg.get("count"))
            repeat(4) { assertEquals(11, cfg.get("worker$it")) }
            assertEquals(listOf("shared.json"), temp.root.list()!!.toList())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun filesUseScriptDirectoryAndRejectEscapingPaths() {
        Session(temp.root).use { s ->
            val files = s.api.files
            s.i.eval("""
                qfun.files.writeText("notes/记录.txt", "你好");
                qfun.files.appendText("notes/记录.txt", " QFun");
            """.trimIndent())
            assertEquals("你好 QFun", files.readText("notes/记录.txt"))
            assertArrayEquals(arrayOf("notes"), files.list())
            assertArrayEquals(arrayOf("记录.txt"), files.list("notes"))
            files.writeBytes("b.dat", byteArrayOf(-1, 0, 1))
            assertArrayEquals(byteArrayOf(-1, 0, 1), files.readBytes("b.dat"))
            assertEquals(3L, files.size("b.dat"))
            assertThrows(IllegalArgumentException::class.java) { files.writeText("../main.java", "x") }
            assertThrows(IllegalArgumentException::class.java) { files.path(temp.root.absolutePath) }
            assertFalse(files.deleteFile("notes"))
            assertTrue(files.deleteFile("b.dat"))
            assertFalse(files.exists("b.dat"))
        }
    }

    @Test
    fun eventsAreLocalOnceOnlyAndDeferredUntilInitializationCompletes() {
        Session(temp.root).use { s ->
            s.i.eval("""
                qfun.events.once("changed","one");
                qfun.events.on("changed","regular");
                qfun.events.emit("changed","A");
                qfun.events.emit("changed","B");
                String events="";
                void one(Object payload,String topic) { events+=topic+payload; }
                void regular(Object payload) { events+=":"+payload; }
            """.trimIndent())
            assertEquals("", s.i.get("events"))
            s.api.start()
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("changedA:A:B", s.i.get("events"))
            assertTrue(s.api.events.off("changed", "regular"))
            assertEquals(0, s.api.events.emit("changed"))
            Session(temp.newFolder()).use { other -> assertEquals(0, other.api.events.emit("changed")) }
        }
    }

    @Test
    fun tasksReplaceByNameAndStopWithoutTouchingOtherSessions() {
        Session(temp.root).use { s ->
            Session(temp.newFolder()).use { other ->
                s.i.eval("""
                    int calls = 0;
                    void old() { calls = -1; }
                    void runNow(String id, long tick) { calls += (int)tick; }
                    qfun.tasks.run("once", "old");
                    qfun.tasks.run("once", "runNow");
                    qfun.tasks.every("timer", 100000, "old");
                """.trimIndent())
                assertEquals(0, s.i.get("calls"))
                s.api.start()
                assertTrue(s.errors.toString(), s.errors.isEmpty())
                assertEquals(1, s.i.get("calls"))
                assertArrayEquals(arrayOf("timer"), s.api.tasks.names())
                other.api.tasks.after("timer", 100000, "other")
                s.close()
                assertFalse(s.api.tasks.running("timer"))
                assertTrue(other.api.tasks.running("timer"))
                assertTrue(other.api.tasks.cancel("timer"))
                assertFalse(other.api.tasks.cancel("timer"))
            }
        }
    }

    @Test
    fun failedLoadDiscardsWorkAndUnsubscribesBeforeReload() {
        val s = Session(temp.root)
        s.i.eval("""
            int calls = 0;
            void bump() { calls++; }
            qfun.tasks.run("work", "bump");
            qfun.events.on("event", "bump");
            qfun.events.emit("event");
        """.trimIndent())
        s.close()
        s.api.start()
        assertEquals(0, s.i.get("calls"))
        assertEquals(0, s.api.events.emit("event"))
        assertTrue(s.api.tasks.names().isEmpty())
        assertThrows(IllegalStateException::class.java) { s.api.db("old") }
    }

    @Test
    fun messageRulesArePerSessionAndMatchAllConditions() {
        Session(temp.root).use { s ->
            s.api.start()
            s.i.eval("""
                String matched = "";
                void receive(Object m, String id) { matched += id + ":" + m.plainText; }
                qfun.messages.rule("test").group().peer("321").exceptSender("555")
                    .has("text").contains("qfun",true).startsWith("Hi").on("receive");
            """.trimIndent())
            fun message(from: Long, text: String) = MsgData(MsgRecord().apply {
                chatType = 2
                peerUin = 321
                senderUin = from
                peerUid = "sample"
                guildId = ""
                elements = arrayListOf(MsgElement().apply {
                    elementType = 1
                    textElement = TextElement().apply { content = text }
                })
            })
            val hits = s.api.messages
            hits.dispatch(message(555, "Hi QFun"))
            hits.dispatch(message(666, "Hi there"))
            hits.dispatch(message(666, "Hi QFun"))
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("test:Hi QFun", s.i.get("matched"))
            assertTrue(hits.remove("test"))
            hits.dispatch(message(666, "Hi QFun"))
            assertEquals("test:Hi QFun", s.i.get("matched"))
        }
    }
}
