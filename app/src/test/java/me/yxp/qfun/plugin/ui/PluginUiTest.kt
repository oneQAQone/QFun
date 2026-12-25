package me.yxp.qfun.plugin.ui

import bsh.Interpreter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import me.yxp.qfun.plugin.loader.registerPluginApi
import me.yxp.qfun.ui.components.dialogs.SelectionChange
import me.yxp.qfun.ui.components.dialogs.SelectionItem
import me.yxp.qfun.ui.components.dialogs.updateSelection
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

class PluginUiTest {
    private class Window(val spec: UiSpec, val submit: SubmitAction, val dismissed: () -> Unit) {
        var closed = false
        val form get() = spec as DialogSpec
        fun confirm(values: Map<String, Any> = form.initialValues) {
            val _ = submit(requireNotNull(form.confirm), values)
        }
    }

    private class Session(io: CoroutineDispatcher = Dispatchers.Unconfined) : AutoCloseable {
        val interpreter = Interpreter()
        val windows = mutableListOf<Window>()
        val errors = mutableListOf<Throwable>()
        var noActivity = false
        val ui = PluginUi(
            interpreter,
            DialogPresenter { spec, submit, onDismiss ->
                check(!noActivity) { "No activity" }
                val window = Window(spec, submit, onDismiss)
                windows.add(window)
                return@DialogPresenter { window.closed = true }
            },
            { errors += it },
            Dispatchers.Unconfined, io
        )

        init {
            interpreter.registerPluginApi(ui)
        }

        fun eval(script: String): Any? = interpreter.eval(script)

        override fun close() = ui.close()
    }

    @Test
    fun realBeanShellApiBindsOnlyIntendedGlobalsAndDefersDisplayUntilLoaded() {
        Session().use { s ->
            assertEquals(
                setOf("uiDialog", "uiSheet", "uiPage", "uiSelector", "uiDismiss", "uiBack"),
                s.interpreter.nameSpace.methodNames.toSet()
            )
            s.eval(
                """
                uiDialog("提醒").text("说明").data("peer", "123")
                    .toggle("enabled", "启用", true)
                    .input("word", "关键词", "旧值", "请输入")
                    .singleChoice("mode", "范围", new String[]{"全部", "仅提及"}, 1)
                    .multiChoice("days", "日期", new String[]{"一","二","三"}, new int[]{2,0})
                    .confirm("保存", "save").show();
                String saved = "";
                void save(Map fields) {
                    saved = fields.get("peer") + ":" + fields.get("enabled") + ":"
                        + fields.get("word") + ":" + fields.get("mode") + ":" + fields.get("days")[0];
                }
                """.trimIndent()
            )
            assertTrue(s.windows.isEmpty())
            s.ui.start()
            val window = s.windows.single()
            val edited = window.form.initialValues.toMutableMap()
            edited["enabled"] = false
            edited["word"] = "新值"
            window.confirm(edited)
            window.confirm()
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("123:false:新值:1:0", s.interpreter.get("saved"))
        }
    }

    @Test
    fun beanShellCanComposePageControlsAndSearchWithoutLosingEdits() {
        Session().use { s ->
            s.ui.start()
            s.eval(
                """
                int calls=0;
                void runAction() { calls++; }
                uiPage("提醒").text("共同说明").tab("设置")
                    .toggleCard("enabled","启用",true,"仅当前群")
                    .input("word","关键词").section("操作").divider()
                    .button("重试","runAction","success")
                    .iconButton("导出","export","runAction")
                    .tab("历史").card("记录","最近一天","runAction")
                    .action("清除","runAction").loading().empty("没有记录")
                    .refresh("runAction").confirm("保存","runAction").show();
                """.trimIndent()
            )
            val w = s.windows.single()
            assertEquals(Layout.PAGE, w.form.layout)
            assertEquals(listOf("设置", "历史"), w.form.tabs.keys.toList())
            assertEquals(1, w.form.fields(0, "当前群").size)
            assertEquals(1, w.form.fields(1, "共同说明").size)
            assertTrue(w.form.fields(0, "记录").isEmpty())
            val values = w.form.initialValues.toMutableMap()
            values["word"] = "edited"
            val _ = w.submit(requireNotNull(w.form.refresh), values)
            assertFalse(w.closed)
            w.confirm(values)
            w.confirm(values)
            assertEquals(2, s.interpreter.get("calls"))
            assertTrue(s.errors.toString(), s.errors.isEmpty())
        }
    }

    @Test
    fun oldDismissAndClicksCannotAffectAReplacementOrAnotherPlugin() {
        Session().use { s ->
            Session().use { other ->
                s.ui.start()
                other.ui.start()
                other.eval("""uiSheet("独立脚本").text("保持显示").show();""")
                s.eval(
                    """
                    int counter = 0;
                    void save() { counter++; }
                    uiDialog("旧").confirm("旧","save").show();
                    uiSheet("新").confirm("新","save").show();
                    """.trimIndent()
                )
                val old = s.windows.first()
                val new = s.windows.last()
                assertTrue(old.closed)
                old.dismissed()
                old.confirm()
                assertEquals(0, s.interpreter.get("counter"))
                new.confirm()
                assertEquals(1, s.interpreter.get("counter"))
                s.eval("uiDismiss();")
                assertTrue(new.closed)
                assertFalse(other.windows.single().closed)
            }
        }
    }

    @Test
    fun earlyFailureAndUnloadInvalidateQueuedUiAndCallbacks() {
        val tasks = mutableListOf<Runnable>()
        val queued = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                tasks += block
            }
        }
        val failed = Session()
        failed.eval("""uiDialog("初始化中").show();""")
        failed.close()
        failed.ui.start()
        assertTrue(failed.windows.isEmpty())

        val s = Session(queued)
        s.ui.start()
        s.eval(
            """
            int counter = 0;
            void save() { counter++; }
            dialog = uiSheet("旧脚本").confirm("保存", "save");
            dialog.show();
            """.trimIndent()
        )
        val old = s.windows.single()
        old.confirm()
        assertEquals(1, tasks.size)
        s.close()
        tasks.forEach { it.run() }
        s.eval("dialog.show();")
        old.confirm()
        assertEquals(0, s.interpreter.get("counter"))
        assertTrue(old.closed)
        assertEquals(1, s.windows.size)
    }

    @Test
    fun dismissNeverSubmitsAndErrorsDoNotBreakLaterRequests() {
        Session().use { s ->
            s.noActivity = true
            s.ui.start()
            s.ui.uiDialog("无窗口").show()
            assertEquals(1, s.errors.size)
            s.noActivity = false
            s.ui.uiDialog("取消").confirm("保存", "missing").show()
            val first = s.windows.single()
            first.dismissed()
            first.confirm()
            assertEquals(1, s.errors.size)
            s.ui.uiDialog("检查错误").confirm("保存", "missing").show()
            s.windows.last().confirm()
            assertTrue(s.errors.last() is NoSuchMethodException)
            s.eval("""uiDialog("恢复").show();""")
            assertEquals("恢复", s.windows.last().spec.title)
        }
    }

    @Test
    fun optionsAndResultsAreSnapshotsAndInvalidArgumentsFailInScriptThread() {
        Session().use { s ->
            s.ui.start()
            val source = arrayOf("一", "二", "三")
            val selected = intArrayOf(2, 0, 0)
            val form = s.ui.uiDialog("配置").multiChoice("days", "日期", source, selected)
            form.show()
            source[0] = "新值"
            selected[0] = 1
            form.text("新字段")
            val spec = s.windows.single().form
            assertEquals("一", (spec.common.single() as DialogItem.Choice).options[0])
            val result = spec.result(spec.initialValues)
            assertArrayEquals(intArrayOf(0, 2), result["days"] as IntArray)
            assertThrows(IllegalArgumentException::class.java) { form.input("days", "重复") }
            assertThrows(IllegalArgumentException::class.java) { form.toggle("", "开关", true) }
            assertThrows(IllegalArgumentException::class.java) { form.singleChoice("a", "空", emptyArray()) }
            assertThrows(IllegalArgumentException::class.java) { form.multiChoice("b", "错", source, intArrayOf(-1)) }
            assertThrows(IllegalArgumentException::class.java) { form.button("按钮", "ok", "unknown") }
            assertThrows(IllegalArgumentException::class.java) { form.iconButton("按钮", "bad", "ok") }
            assertThrows(IllegalArgumentException::class.java) { form.tab("仅页面") }
            assertThrows(IllegalArgumentException::class.java) { form.confirm("保存", " ") }
        }
    }

    @Test
    fun selectorUsesIdsAndBulkActionsLeaveHiddenItemsAlone() {
        Session().use { s ->
            s.ui.start()
            s.eval(
                """
                String selection = "";
                void choose(values) { selection = String.join(",", values.get("ids")); }
                uiSelector("选择群", "choose").option("B","同名",true)
                    .option("A","同名").option("C","其他").show();
                """.trimIndent()
            )
            val w = s.windows.single()
            val spec = w.spec as SelectorSpec
            val visible = listOf(SelectionItem("A", "同名"), SelectionItem("C", "其他"))
            val all = updateSelection(spec.selected, visible, SelectionChange.ALL)
            assertEquals(setOf("A", "B", "C"), all)
            assertEquals(setOf("B"), updateSelection(all, visible, SelectionChange.NONE))
            val inverted = updateSelection(setOf("B", "A"), visible, SelectionChange.INVERT)
            assertEquals(setOf("B", "C"), inverted)
            val _ = w.submit(spec.confirm, spec.result(inverted))
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("B,C", s.interpreter.get("selection"))
            val builder = s.ui.uiSelector("名单", "choose").option("1", "a")
            assertThrows(IllegalArgumentException::class.java) { builder.option("1", "b") }
            assertNull(spec.options["unknown"])
        }
    }

    @Test
    fun updatesInPlaceAreTypedAtomicAndBoundToOneWindow() {
        Session().use { s ->
            s.ui.start()
            s.eval("""
                void ready(Map form, Object window) { window.setValue("state", "就绪"); }
                void advance(Map form, Object window) {
                    window.setValue("progress", form.get("progress") + 10);
                    window.error("note", "请补充备注");
                }
                w = uiPage("工具").status("state","状态").progress("progress","完成比例")
                    .textArea("note","备注").slider("volume","音量",0,200,100,5,"%")
                    .multiChoice("days","日期",new String[]{"一","二"})
                    .field("url","网址","url").onOpen("ready")
                    .menu("预览","search","advance").confirm("检查","advance",false).show();
            """.trimIndent())
            val first = s.windows.single()
            val handle = s.interpreter.get("w") as PluginWindow
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("就绪", handle.getValue("state"))
            first.confirm(handle.state.value.values)
            assertEquals(10, handle.getValue("progress"))
            assertEquals("请补充备注", handle.state.value.errors["note"])
            assertTrue(handle.update(mapOf("note" to "新值", "days" to listOf(1, 0))))
            assertTrue(handle.state.value.errors.isEmpty())
            val picked = handle.getValue("days") as IntArray
            picked[0] = 99
            assertArrayEquals(intArrayOf(0, 1), handle.getValue("days") as IntArray)
            assertThrows(IllegalArgumentException::class.java) {
                handle.update(mapOf("note" to "覆盖", "volume" to 101))
            }
            assertThrows(IllegalArgumentException::class.java) { handle.setValue("progress", 150) }
            assertEquals("新值", handle.getValue("note"))
            val _ = first.submit(first.form.menus.single().action, handle.state.value.values)
            assertEquals(20, handle.getValue("progress"))
            assertFalse(first.closed)
            assertTrue(handle.reset())
            assertEquals(0, handle.getValue("progress"))
            s.eval("""uiPage("另一页").progress("progress","重复键").show();""")
            assertFalse(handle.isOpen())
            assertFalse(handle.setValue("progress", 100))
            handle.dismiss()
            assertFalse(s.windows.last().closed)
        }
    }

    @Test
    fun aChildCanReturnResultsAndBackPreservesUnsavedFields() {
        Session().use { s ->
            s.ui.start()
            s.eval("""
                void result(Map fields, Object child) {
                    child.parent().setValue("title", fields.get("names")[0]);
                }
                p = uiPage("上层").status("title","目标").input("draft","草稿").show();
                p.setValue("draft","仍在编辑");
                child = uiSelector("选择","result").single().option("1","甲").option("2","乙")
                    .selected("1").push();
            """.trimIndent())
            val first = s.windows.first()
            val last = s.windows.last()
            val spec = last.spec as SelectorSpec
            assertTrue(spec.single)
            assertEquals(setOf("1"), spec.selected)
            assertSame(first.spec.window, last.spec.window.parent())
            val _ = last.submit(spec.confirm, spec.result(setOf("2")))
            last.dismissed()
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("乙", first.spec.window.getValue("title"))
            assertEquals("仍在编辑", first.spec.window.getValue("draft"))
            s.eval("""uiSheet("子面板").push(); uiBack();""")
            assertTrue(s.windows.last().closed)
            assertFalse(first.closed)
            s.eval("""uiDialog("子弹窗").push(); uiDismiss();""")
            assertTrue(first.closed)
            assertTrue(s.windows.last().closed)
        }
    }

    @Test
    fun userChangesCanControlVisibilityAndProgrammaticWritesDoNotLoop() {
        Session().use { s ->
            s.ui.start()
            s.eval("""
                int changed=0;
                void update(Map v, Object window, String key) {
                    changed++;
                    window.setValue("description", key + "=" + v.get(key));
                }
                uiDialog("联动").toggle("show","展开",false).onChange("show","update")
                    .input("extra","内容","保留").visibleWhen("extra","show",true)
                    .status("description","状态").show();
            """.trimIndent())
            val w = s.windows.single()
            val handle = w.spec.window
            assertTrue(w.form.fields(0,"内容").isEmpty())
            assertTrue(handle.edit("show", true))
            val _ = w.submit(w.form.changes.getValue("show"), handle.state.value.values)
            assertTrue(s.errors.toString(), s.errors.isEmpty())
            assertEquals("show=true", handle.getValue("description"))
            assertEquals(1, w.form.fields(0,"内容",handle.state.value.values).size)
            assertTrue(handle.setValue("show", false))
            assertEquals(1, s.interpreter.get("changed"))
            assertEquals("保留", handle.getValue("extra"))
            assertFalse(handle.edit("show", false))
        }
    }

    @Test
    fun closingOrChangingAFieldDropsObsoleteWorkInTheQueue() {
        val queue = mutableListOf<Runnable>()
        val io = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { queue += block }
        }
        Session(io).use { s ->
            s.ui.start()
            s.eval("""
                String history="";
                void changed(Map values) { history += values.get("word"); }
                uiPage("搜索").input("word","关键词").onChange("word","changed")
                    .button("预览","changed",false).show();
            """.trimIndent())
            val page = s.windows.single()
            val change = page.form.changes.getValue("word")
            for (text in listOf("a", "ab", "abc")) {
                val _ = page.submit(change, mapOf("word" to text))
            }
            while (queue.isNotEmpty()) queue.removeAt(0).run()
            assertEquals("abc", s.interpreter.get("history"))
            val click = (page.form.common.last() as DialogItem.Button).action
            repeat(2) { val _ = page.submit(click, mapOf("word" to "!")) }
            assertEquals(1, queue.size)
            page.dismissed()
            while (queue.isNotEmpty()) queue.removeAt(0).run()
            assertEquals("abc", s.interpreter.get("history"))
        }
    }

    @Test
    fun invalidOrAmbiguousControlsAreRejectedBeforeOpening() {
        Session().use { s ->
            val form = s.ui.uiPage("表单")
            assertThrows(IllegalArgumentException::class.java) { form.slider("a","错误",0,5,2,0) }
            assertThrows(IllegalArgumentException::class.java) { form.slider("b","错误",0,10,3,2) }
            assertThrows(IllegalArgumentException::class.java) { form.field("c","错误","nope") }
            assertThrows(IllegalArgumentException::class.java) { form.onChange("unknown","missing").show() }
            val picker = s.ui.uiSelector("单选","accept").single()
            assertThrows(IllegalArgumentException::class.java) { picker.selected("1","2").show() }
            assertThrows(IllegalArgumentException::class.java) { picker.groups().friends() }
            assertTrue(s.windows.isEmpty())
        }
    }

    @Test
    fun pendingReplacementsSkipObsoleteWindowsAndBackKeepsTheRequestedParent() {
        Session().use { s ->
            val obsolete = List(300) { s.ui.uiDialog("替换 $it").show() }
            val root = s.ui.uiPage("保留").input("name", "名字").show()
            root.setValue("name", "草稿")
            val first = s.ui.uiSheet("子窗口").push()
            val second = s.ui.uiDialog("临时窗口").push()
            s.ui.uiBack()
            assertTrue(obsolete.none { it.isOpen() })
            assertFalse(second.isOpen())
            s.ui.start()
            assertEquals(listOf("保留", "子窗口"), s.windows.map { it.spec.title })
            assertSame(root, first.parent())
            first.dismiss()
            assertFalse(first.isOpen())
            assertTrue(root.isOpen())
            assertEquals("草稿", root.getValue("name"))
            s.ui.uiDismiss()
            assertFalse(root.isOpen())
            assertTrue(s.windows.all { it.closed })
        }
    }

    @Test
    fun onOpenSeesUpdatesMadeBeforeActivation() {
        Session().use { s ->
            s.eval("""
                String observed = "";
                void opened(Map form) { observed = form.get("field"); }
                page = uiPage("预填").input("field","标题").onOpen("opened").show();
                page.setValue("field","新值");
            """.trimIndent())
            s.ui.start()
            assertEquals("新值", s.interpreter.get("observed"))
        }
    }
}
