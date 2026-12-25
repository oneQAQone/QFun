package me.yxp.qfun.plugin.ui

import bsh.Interpreter
import com.tencent.qqnt.kernel.nativeinterface.MsgElement
import com.tencent.qqnt.kernel.nativeinterface.MsgRecord
import com.tencent.qqnt.kernel.nativeinterface.TextElement
import kotlinx.coroutines.Dispatchers
import me.yxp.qfun.plugin.bean.MsgData
import me.yxp.qfun.plugin.loader.registerPluginApi
import me.yxp.qfun.plugin.runtime.ScriptHttp
import me.yxp.qfun.plugin.runtime.ScriptRuntime
import me.yxp.qfun.utils.json.JsonConfigUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScriptExamplesTest {
    @get:Rule val temp = TemporaryFolder()
    private val examples = listOf(File("../doc/examples"), File("doc/examples")).first { it.isDirectory }
    private val interpreter = Interpreter()
    private val errors = mutableListOf<Throwable>()
    private lateinit var runtime: ScriptRuntime

    @Before
    fun setUp() {
        runtime = ScriptRuntime(interpreter, temp.root, { errors += it }, Dispatchers.Unconfined)
        interpreter.set("qfun", runtime)
        interpreter.set("myUin", "123")
        interpreter.eval("""
            String output = "";
            void toast(String text) { output = text; }
            void log(String text) { output = text; }
            void addItem(String name, String callback) {}
        """.trimIndent())
    }

    @After
    fun tearDown() {
        runtime.close()
        assertTrue(errors.toString(), errors.isEmpty())
    }

    private fun load(name: String) {
        interpreter.eval(File(examples, name).readText())
    }

    @Test
    fun notesAndSnippetsLoadWithTheBundledInterpreter() {
        load("notes/main.java")
        examples.listFiles()!!.filter { it.extension == "java" }.forEach { load(it.name) }
    }

    @Test
    fun selectGroupValidateAliasAndReadItWithLegacyGetter() {
        lateinit var shown: UiSpec
        lateinit var submit: SubmitAction
        val ui = PluginUi(interpreter, DialogPresenter { spec, action, _ ->
            shown = spec
            submit = action
            return@DialogPresenter {}
        }, { errors += it }, Dispatchers.Unconfined, Dispatchers.Unconfined)
        try {
            interpreter.registerPluginApi(ui)
            load("settings.java")
            runtime.start()
            ui.start()
            interpreter.eval("""openSettings(2, "321", "示例群");""")
            val sheet = shown as DialogSpec
            assertEquals(Layout.SHEET, sheet.layout)
            val _ = submit((sheet.common.single() as DialogItem.Action).button, emptyMap())
            val picker = shown as SelectorSpec
            assertTrue(picker.single)
            val _ = submit(picker.confirm, picker.result(setOf("321"), mapOf("321" to "示例群")))
            val form = shown as DialogSpec
            val window = form.window
            val save = requireNotNull(form.confirm)
            val _ = submit(save, window.values())
            assertTrue(window.isOpen())
            assertTrue("alias" in window.state.value.errors)
            window.setValue("alias", "  读书会  ")
            val _ = submit(save, window.values())
            assertFalse(window.isOpen())
            assertEquals("读书会", JsonConfigUtils.getString(File(temp.root, "config").path, "aliases", "321", ""))
        } finally {
            ui.close()
        }
    }

    @Test
    fun todoCounterIgnoresSelfAndEmptyCommands() {
        load("messages.java")
        runtime.start()
        fun receive(sender: Long, text: String) {
            val record = MsgRecord().apply {
                chatType = 2
                peerUin = 321
                senderUin = sender
                peerUid = "sample"
                guildId = ""
                elements = arrayListOf(MsgElement().apply {
                    elementType = 1
                    textElement = TextElement().apply { content = text }
                })
            }
            runtime.messages.dispatch(MsgData(record))
        }
        receive(123, "/todo 自己")
        receive(456, "/todo  ")
        receive(456, "/TODO 带书")
        interpreter.eval("""showTodoCount(2, "321", "示例群");""")
        assertEquals("示例群 已收到 1 条待办指令", interpreter.get("output"))
    }

    @Test
    fun thirdTickPublishesTheEventAndStopsTheTimer() {
        load("timer.java")
        runtime.start()
        assertTrue(runtime.tasks.running("timer"))
        runtime.call("tick", "timer", 3L)
        assertFalse(runtime.tasks.running("timer"))
        assertEquals("定时任务第 3 次执行", interpreter.get("output"))
    }

    @Test
    fun statusAndAudioCallbacksHandleUnavailableServices() {
        load("http.java")
        load("audio.java")
        runtime.start()
        runtime.call("statusResult", ScriptHttp.Response(200, """{"status":"ok"}""", null, null))
        assertEquals("服务状态 ok", interpreter.get("output"))
        runtime.call("statusResult", ScriptHttp.Response(503, "", null, null))
        assertEquals("HTTP 503", interpreter.get("output"))
        interpreter.eval("""
            boolean hasFFmpeg() { return false; }
            int audioDurationMs(String path) { return 2300; }
            makePreview("sample.mp3");
        """.trimIndent())
        assertEquals("音频时长 2300 毫秒", interpreter.get("output"))
    }
}
