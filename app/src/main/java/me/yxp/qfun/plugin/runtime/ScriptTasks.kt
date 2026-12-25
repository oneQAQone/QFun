package me.yxp.qfun.plugin.runtime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** In-process, fixed-delay jobs. The same name only replaces a job belonging to this script. */
class ScriptTasks internal constructor(private val runtime: ScriptRuntime) {
    private val jobs = linkedMapOf<String, Job>()

    fun run(id: String, callback: String) = after(id, 0, callback)

    fun after(id: String, delayMs: Long, callback: String) = schedule(id, delayMs, 0, callback)

    fun at(id: String, epochMs: Long, callback: String) =
        after(id, if (epochMs <= 0) 0 else (epochMs - System.currentTimeMillis()).coerceAtLeast(0), callback)

    fun every(id: String, intervalMs: Long, callback: String) {
        require(intervalMs > 0) { "重复间隔必须大于 0" }
        schedule(id, intervalMs, intervalMs, callback)
    }

    private fun schedule(id: String, waitMs: Long, intervalMs: Long, callback: String) {
        require(callback.isNotBlank() && waitMs >= 0) { "回调名或延迟无效" }
        submit(id) {
            delay(waitMs)
            var count = 0L
            do {
                ensureActive()
                runtime.call(callback, id, ++count)
                if (intervalMs == 0L) break
                delay(intervalMs)
            } while (true)
        }
    }

    internal fun submit(id: String, action: suspend CoroutineScope.() -> Unit) {
        require(id.isNotBlank()) { "任务名不能为空" }
        val job = runtime.launch(lazy = true, action = action)
        val old = synchronized(jobs) { jobs.put(id, job) }
        old?.cancel()
        job.invokeOnCompletion {
            synchronized(jobs) { if (jobs[id] === job) jobs.remove(id) }
        }
        job.start()
    }

    fun names(): Array<String> = synchronized(jobs) { jobs.keys.toTypedArray() }

    fun running(id: String): Boolean = synchronized(jobs) { id in jobs }

    fun cancel(id: String): Boolean {
        val job = synchronized(jobs) { jobs.remove(id) } ?: return false
        job.cancel()
        return true
    }

    fun cancelAll() {
        val copy = synchronized(jobs) { jobs.values.toList().also { jobs.clear() } }
        copy.forEach { it.cancel() }
    }
}
