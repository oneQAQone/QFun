package me.yxp.qfun.plugin.ui

import bsh.Interpreter
import me.yxp.qfun.common.ModuleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal typealias SubmitAction = (DialogAction, Map<String, Any>) -> Job?

internal fun interface DialogPresenter {
    /** Show on the main thread and return a function that closes this specific window. */
    fun show(spec: UiSpec, submit: SubmitAction, onDismiss: () -> Unit): () -> Unit
}

/** One session per interpreter. The main dispatcher owns the stack and every window operation. */
internal class PluginUi(
    private val interpreter: Interpreter,
    private val presenter: DialogPresenter,
    private val reportError: (Throwable) -> Unit,
    main: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private class Frame(val spec: UiSpec) {
        var dismiss: (() -> Unit)? = null
        var submitted = false
        val work = mutableMapOf<DialogAction, Job>()
    }

    private val scope = ModuleScope.child(main)
    private val lifetime = requireNotNull(scope.coroutineContext[Job])
    private val callbacks = Mutex()
    private val stack = mutableListOf<Frame>()
    // Conflate replacement requests while Android is busy. Keep only windows the script still wants.
    private val requested = MutableStateFlow<List<UiSpec>>(emptyList())
    private var ready = false
    private var observing = false

    fun uiDialog(title: String) = PluginDialog(title, Layout.DIALOG, ::request)
    fun uiSheet(title: String) = PluginDialog(title, Layout.SHEET, ::request)
    fun uiPage(title: String) = PluginDialog(title, Layout.PAGE, ::request)
    fun uiSelector(title: String, callback: String) = PluginSelector(title, callback, ::request)
    @Synchronized
    fun uiDismiss() = truncate(0)

    @Synchronized
    fun uiBack() = truncate(requested.value.lastIndex)

    @Synchronized
    private fun request(spec: UiSpec) {
        if (!lifetime.isActive) return spec.window.invalidate()
        val previous = requested.value
        if (!spec.stacked) previous.forEach { it.window.invalidate() }
        spec.window.bind { dismiss(spec) }
        requested.value = if (spec.stacked) previous + spec else listOf(spec)
        observeIfReady()
    }

    @Synchronized
    private fun dismiss(spec: UiSpec) = truncate(requested.value.indexOf(spec))

    private fun truncate(index: Int) {
        val windows = requested.value
        if (index !in windows.indices) return
        for (i in index..windows.lastIndex) windows[i].window.invalidate()
        requested.value = windows.take(index)
    }

    @Synchronized
    internal fun start() {
        ready = true
        observeIfReady()
    }

    private fun observeIfReady() {
        if (!ready || observing || requested.value.isEmpty()) return
        observing = true
        scope.launch {
            try {
                requested.collect { windows ->
                    var common = 0
                    while (common < stack.size && common < windows.size &&
                        stack[common].spec === windows[common]) common++
                    closeFrom(common)
                    for (index in common until windows.size) {
                        if (!windows[index].window.isOpen()) break
                        show(windows[index])
                    }
                }
            } finally {
                closeFrom(0)
            }
        }
    }

    /** Remove first, so a delayed Android dismiss callback cannot pop the next page. */
    private fun closeFrom(index: Int) {
        if (index !in stack.indices) return
        while (stack.size > index) {
            val frame = stack.removeAt(stack.lastIndex)
            frame.spec.window.invalidate()
            frame.work.values.forEach { it.cancel() }
            try {
                frame.dismiss?.invoke()
            } catch (e: Exception) {
                scope.launch(io) { reportError(e) }
            }
        }
    }

    private fun show(spec: UiSpec) {
        val frame = Frame(spec)
        spec.window.attach(stack.lastOrNull()?.spec?.window)
        stack.add(frame)
        try {
            frame.dismiss = presenter.show(
                spec,
                submit = { action, values -> submit(frame, action, values) },
                onDismiss = {
                    frame.dismiss = null
                    dismiss(spec)
                }
            )
            if (spec is DialogSpec) spec.onOpen?.let { submit(frame, it, spec.window.state.value.values) }
        } catch (e: Exception) {
            dismiss(spec)
            scope.launch(io) { reportError(e) }
        }
    }

    private fun submit(frame: Frame, action: DialogAction, values: Map<String, Any>): Job? {
        if (stack.lastOrNull() !== frame || frame.submitted || !lifetime.isActive || !frame.spec.window.isOpen()) return null
        val previous = frame.work[action]
        if (previous?.isActive == true) {
            if (action.changedKey == null) return previous
            previous.cancel()
        }
        frame.submitted = action.close
        val spec = frame.spec
        val result = if (spec is DialogSpec) spec.result(values) else values
        val job = scope.launch(io, start = CoroutineStart.LAZY) {
            try {
                if (action.debounceMs > 0) delay(action.debounceMs)
                callbacks.withLock {
                    ensureActive()
                    invoke(action, result, spec.window)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                reportError(e)
            }
        }
        // Closing a form must not cancel its final confirmation. Unloading the script still does.
        if (!action.close) frame.work[action] = job
        job.start()
        return job
    }

    internal fun close() {
        lifetime.cancel()
        uiDismiss()
    }

    private fun invoke(action: DialogAction, values: Map<String, Any>, window: PluginWindow) {
        val ns = interpreter.nameSpace
        val name = action.callback
        val signature = arrayOf(Map::class.java, PluginWindow::class.java, String::class.java)
        val args = arrayOf<Any?>(values, window, action.changedKey)
        for (count in (if (action.changedKey == null) 2 else 3) downTo 0) {
            val method = ns.getMethod(name, signature.copyOfRange(0, count), true) ?: continue
            method.invoke(args.copyOfRange(0, count), interpreter)
            return
        }
        throw NoSuchMethodException("未找到界面回调 $name，请检查方法名和参数")
    }
}
