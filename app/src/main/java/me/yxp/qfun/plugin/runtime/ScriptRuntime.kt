package me.yxp.qfun.plugin.runtime

import bsh.Interpreter
import me.yxp.qfun.common.ModuleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.yxp.qfun.utils.io.FileUtils
import java.io.File

/** One namespace and task lifetime per load of main.java. No global cross-plugin registry. */
class ScriptRuntime @JvmOverloads internal constructor(
    private val interpreter: Interpreter,
    private val root: File,
    private val reportError: (Throwable) -> Unit,
    dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val dataDir: File = root
) {
    private val scope = ModuleScope.child(dispatcher)
    private val lifetime = requireNotNull(scope.coroutineContext[Job])
    private val ready = CompletableDeferred<Unit>()
    private val databases = mutableMapOf<String, ScriptDatabase>()
    private var storageClosed = false

    @JvmField val files = ScriptFiles(File(dataDir, "files"))
    @JvmField val tasks = ScriptTasks(this)
    @JvmField val events = ScriptEvents(this)
    @JvmField val messages = ScriptMessages(this)
    @JvmField val json = ScriptJson
    @JvmField val http = ScriptHttp(this)

    fun config(name: String) = ScriptConfig(File(root, "config").path, name)

    @Synchronized
    fun db(name: String): ScriptDatabase {
        check(!storageClosed) { "脚本已停止" }
        require(name.isNotBlank() && name.none { it == '/' || it == '\\' }) { "数据库名不能为空或包含路径" }
        return databases.getOrPut(name) {
            ScriptDatabase(FileUtils.child(File(dataDir, "databases"), "$name.db"))
        }
    }

    /** Discover host-supplied global functions independently of the script's own methods. */
    private var globals = emptySet<String>()
    internal fun captureApi() { captureApi(interpreter.nameSpace.methodNames.toSortedSet()) }
    internal fun captureApi(names: Set<String>) { globals = names }
    fun methods(): Array<String> = globals.toTypedArray()
    fun hasMethod(name: String): Boolean = name in globals

    internal fun start() { ready.complete(Unit) }

    internal fun launch(lazy: Boolean = false, action: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(start = if (lazy) CoroutineStart.LAZY else CoroutineStart.DEFAULT) {
            try {
                ready.await()
                ensureActive()
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (lifetime.isActive) reportError(e)
            }
        }

    internal fun call(name: String, vararg args: Any?) {
        if (!lifetime.isActive) return
        val ns = interpreter.nameSpace
        for (n in args.size downTo 0) {
            val signature = Array<Class<*>?>(n) { args[it]?.javaClass }
            val method = ns.getMethod(name, signature, true) ?: continue
            method.invoke(args.copyOfRange(0, n), interpreter)
            return
        }
        throw NoSuchMethodException("未找到脚本方法 $name，请检查方法名和参数")
    }

    internal fun cancelWork() {
        scope.cancel()
        ready.cancel()
        tasks.cancelAll()
    }

    internal fun close() {
        if (lifetime.isActive) cancelWork()
        events.clear()
        messages.clear()
        synchronized(this) {
            storageClosed = true
            databases.values.forEach { database ->
                runCatching { database.close() }.onFailure(reportError)
            }
            databases.clear()
        }
    }
}
