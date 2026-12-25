package me.yxp.qfun.utils.audio

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

internal object AudioDuration {
    private val silkHeader = "#!SILK_V3".toByteArray(Charsets.US_ASCII)

    /** Zero means unknown. The one-second display fallback belongs only to the sender. */
    fun readMs(path: String): Int {
        val file = File(path)
        if (!file.isFile || file.length() == 0L) return 0
        return runCatching {
            file.inputStream().buffered().use { silkDurationMs(it) } ?: androidDurationMs(file)
        }.getOrDefault(0)
    }

    /** Null means a different container. Count complete SILK packets without buffering the file. */
    internal fun silkDurationMs(input: InputStream): Int? {
        val first = input.read()
        val start = if (first == 0x02) 0 else if (first == '#'.code) 1 else return null
        for (i in start until silkHeader.size) {
            if (input.read() != silkHeader[i].toInt()) return null
        }
        val block = ByteArray(4096)
        var frames = 0L
        while (true) {
            val low = input.read()
            if (low == -1) break
            val high = input.read()
            if (high == -1) return 0
            val size = low or (high shl 8)
            if (size == 0xffff) break
            if (size !in 1..block.size) return 0
            var remaining = size
            while (remaining > 0) {
                val count = input.read(block, 0, remaining)
                if (count <= 0) return 0
                remaining -= count
            }
            frames++
        }
        return (frames * 20L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun androidDurationMs(file: File): Int {
        val extractor = MediaExtractor()
        try {
            FileInputStream(file).use { extractor.setDataSource(it.fd, 0, file.length()) }
            for (i in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(i)
                if (track.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") != true) continue
                if (!track.containsKey(MediaFormat.KEY_DURATION)) continue
                val us = track.getLong(MediaFormat.KEY_DURATION)
                if (us > 0L) return (us / 1000L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
            }
            return 0
        } finally {
            extractor.release()
        }
    }

    fun forMessage(path: String, overrideMs: Int): Int =
        (if (overrideMs > 0) overrideMs else readMs(path)).coerceAtLeast(1000)
}
