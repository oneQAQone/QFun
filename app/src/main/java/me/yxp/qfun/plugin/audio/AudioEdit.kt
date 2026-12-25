package me.yxp.qfun.plugin.audio

import java.io.File
import java.math.BigDecimal
import java.util.Locale

/** A local-file audio operation. The output extension selects the container and encoder. */
class AudioEdit internal constructor(
    input: String,
    private val output: String,
    private val process: (AudioEdit, File) -> String
) {
    private val inputs = mutableListOf(input)
    private var range: LongRange? = null
    private var gain = 1.0
    private var rate = 1.0
    private var sampleRate = 0
    private var channels = 0

    fun append(path: String) = apply { inputs += path }

    fun trim(startMs: Long, endMs: Long) = apply {
        require(startMs >= 0 && endMs > startMs) { "裁剪区间必须满足 0 ≤ 开始时间 < 结束时间" }
        range = startMs..endMs
    }

    fun volume(multiplier: Double) = apply {
        require(multiplier.isFinite() && multiplier >= 0) { "音量倍数必须是非负有限数" }
        gain = multiplier
    }

    fun speed(multiplier: Double) = apply {
        require(multiplier in 0.5..2.0) { "语速倍数范围为 0.5 到 2.0" }
        rate = multiplier
    }

    fun sampleRate(hz: Int) = apply {
        require(hz > 0) { "采样率必须为正数" }
        sampleRate = hz
    }

    fun channels(count: Int) = apply {
        require(count in 1..2) { "声道数请使用 1 或 2" }
        channels = count
    }

    fun run(): String = process(this, File(output).absoluteFile)

    internal fun arguments(target: File): Array<String> {
        val codec = when (target.extension.lowercase(Locale.ROOT)) {
            "wav" -> "pcm_s16le"
            "flac" -> "flac"
            "m4a", "aac" -> "aac"
            "mp3" -> "libmp3lame"
            "ogg" -> "libvorbis"
            "opus" -> "libopus"
            else -> throw IllegalArgumentException("输出可选 wav、flac、m4a、aac、mp3、ogg、opus")
        }
        // A trim beyond the end can otherwise succeed with a header-only output file.
        val args = mutableListOf("-nostdin", "-hide_banner", "-loglevel", "error", "-abort_on", "empty_output", "-y")
        inputs.forEach { path ->
            val file = File(path)
            require(file.isFile && file.canRead()) { "无法读取音频文件: $path" }
            args += listOf("-protocol_whitelist", "file", "-i", file.absolutePath)
        }
        val filters = mutableListOf<String>()
        if (inputs.size > 1) {
            val streams = inputs.indices.joinToString("") { "[$it:a:0]" }
            filters += "${streams}concat=n=${inputs.size}:v=0:a=1"
        }
        range?.let {
            val start = BigDecimal.valueOf(it.first, 3).toPlainString()
            val end = BigDecimal.valueOf(it.last, 3).toPlainString()
            filters += "atrim=start=$start:end=$end"
            filters += "asetpts=PTS-STARTPTS"
        }
        if (rate != 1.0) filters += "atempo=$rate"
        if (gain != 1.0) filters += "volume=$gain"
        if (inputs.size > 1) {
            args += listOf("-filter_complex", filters.joinToString(",") + "[out]", "-map", "[out]")
        } else {
            args += listOf("-map", "0:a:0")
            if (filters.isNotEmpty()) args += listOf("-af", filters.joinToString(","))
        }
        if (sampleRate > 0) args += listOf("-ar", sampleRate.toString())
        if (channels > 0) args += listOf("-ac", channels.toString())
        args += listOf("-map_metadata", "-1", "-vn", "-c:a", codec, target.absolutePath)
        return args.toTypedArray()
    }
}
