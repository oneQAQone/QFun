package me.yxp.qfun.plugin.audio

import android.os.Looper
import me.yxp.qfun.utils.audio.AudioDuration
import java.io.File
import java.nio.file.Files

internal class PluginAudio {
    private val active = mutableSetOf<FfmpegTask>()
    private var closed = false

    fun audioDurationMs(path: String): Int = AudioDuration.readMs(path)

    fun hasFFmpeg(): Boolean = FfmpegTask.available()

    fun audioEdit(input: String, output: String): AudioEdit = AudioEdit(input, output, ::process)

    private fun process(edit: AudioEdit, target: File): String {
        check(Looper.myLooper() != Looper.getMainLooper()) { "请在后台线程处理音频" }
        check(hasFFmpeg()) { "当前构建或运行环境不支持 FFmpeg，请先检查 hasFFmpeg()" }
        require(!target.exists()) { "输出文件已存在: $target" }
        val directory = requireNotNull(target.parentFile)
        require(directory.isDirectory) { "输出目录不存在: $directory" }
        val temp = File.createTempFile(".qfun-audio-", ".${target.extension}", directory)
        try {
            val task = FfmpegTask(edit.arguments(temp))
            synchronized(active) {
                check(!closed) { "脚本已停止" }
                active.add(task)
            }
            try {
                task.execute(temp.absolutePath)
                check(temp.length() > 0) { "音频处理结果为空" }
                synchronized(active) {
                    check(!closed) { "脚本已停止" }
                    Files.move(temp.toPath(), target.toPath())
                }
                return target.absolutePath
            } finally {
                synchronized(active) { active.remove(task) }
            }
        } finally {
            temp.delete()
        }
    }

    internal fun close() {
        val tasks = synchronized(active) {
            closed = true
            active.toList()
        }
        tasks.forEach { it.cancel() }
    }
}
