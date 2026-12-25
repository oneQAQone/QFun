package me.yxp.qfun.plugin.audio

import bsh.Interpreter
import me.yxp.qfun.plugin.loader.registerPluginApi
import me.yxp.qfun.utils.audio.AudioDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

class PluginAudioTest {
    @get:Rule val files = TemporaryFolder()

    private fun silk(frames: Int, qq: Boolean, end: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        if (qq) out.write(2)
        out.write("#!SILK_V3".toByteArray())
        repeat(frames) { out.write(byteArrayOf(3, 0, 10, 11, 12)) }
        if (end) out.write(byteArrayOf(-1, -1))
        return out.toByteArray()
    }

    @Test
    fun durationIsReportedInMillisecondsWithoutTheMessageDisplayMinimum() {
        for (qq in listOf(true, false)) {
            for (end in listOf(true, false)) {
                for (count in listOf(1, 47, 50, 132, 2050)) {
                    assertEquals(count * 20, AudioDuration.silkDurationMs(silk(count, qq, end).inputStream()))
                }
            }
        }
        val f = files.newFile("sample.dat").apply { writeBytes(silk(7, true)) }
        assertEquals(140, AudioDuration.readMs(f.path))
        assertEquals(1000, AudioDuration.forMessage(f.path, 0))
        assertEquals(2456, AudioDuration.forMessage(f.path, 2456))
        assertEquals(1000, AudioDuration.forMessage("missing", 0))
        assertEquals(9123, AudioDuration.forMessage("missing", 9123))
    }

    @Test
    fun incompletePacketsNeverProducePartialDurations() {
        assertNull(AudioDuration.silkDurationMs("RIFF".byteInputStream()))
        assertEquals(0, AudioDuration.silkDurationMs(silk(0, true).inputStream()))
        val bytes = silk(3, true)
        for (missing in 1..4) {
            assertEquals(0, AudioDuration.silkDurationMs(bytes.copyOf(bytes.size - missing).inputStream()))
        }
        assertEquals(0, AudioDuration.silkDurationMs((bytes + byteArrayOf(-1, 90)).inputStream()))
        assertEquals(0, AudioDuration.readMs(files.newFile().path))
    }

    @Test
    fun realInterpreterCanReadAndBuildAudioEditsWithoutLoadingNativeLibraries() {
        val input = files.newFile("a 录音.silk").apply { writeBytes(silk(132, false)) }
        val i = Interpreter()
        val api = PluginAudio()
        i.registerPluginApi(api)
        assertEquals(setOf("audioDurationMs", "audioEdit", "hasFFmpeg"), i.nameSpace.methodNames.toSet())
        i.set("source", input.absolutePath)
        assertEquals(2640, i.eval("return audioDurationMs(source);"))
        val edit = i.eval(
            """
            return audioEdit(source, "out.wav").trim(10, 1320)
                .speed(1.25).volume(0.8).channels(1).sampleRate(24000);
            """.trimIndent()
        ) as AudioEdit
        val args = edit.arguments(File(files.root, "out.wav")).toList()
        assertEquals("empty_output", args[args.indexOf("-abort_on") + 1])
        assertEquals(input.absolutePath, args[args.indexOf("-i") + 1])
        assertEquals(
            "atrim=start=0.010:end=1.320,asetpts=PTS-STARTPTS,atempo=1.25,volume=0.8",
            args[args.indexOf("-af") + 1]
        )
        assertEquals("pcm_s16le", args[args.indexOf("-c:a") + 1])
        assertEquals("1", args[args.indexOf("-ac") + 1])
        assertEquals("24000", args[args.indexOf("-ar") + 1])
        api.close()
    }

    @Test
    fun localFilesStaySeparateArgumentsAndCombinedEffectsUseTheJoinedTimeline() {
        val a = files.newFile("a space.wav")
        val b = files.newFile("next '音频'.ogg")
        val output = File(files.root, "out.MP3")
        val edit = PluginAudio().audioEdit(a.path, output.path).append(b.path).trim(125, 1234)
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val args = edit.arguments(output).toList()
            assertEquals(2, args.count { it == "-i" })
            assertEquals(2, args.count { it == "-protocol_whitelist" })
            assertTrue(a.absolutePath in args && b.absolutePath in args)
            assertEquals("libmp3lame", args[args.indexOf("-c:a") + 1])
            val filters = args[args.indexOf("-filter_complex") + 1]
            assertTrue(filters.startsWith("[0:a:0][1:a:0]concat=n=2:v=0:a=1,atrim=start=0.125:end=1.234"))
            assertEquals(output.absolutePath, args.last())
            assertFalse(output.exists())
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun invalidSettingsAreRejectedBeforeNativeProcessing() {
        val edit = PluginAudio().audioEdit("missing", "result.wav")
        assertThrows(IllegalArgumentException::class.java) { edit.trim(2, 1) }
        assertThrows(IllegalArgumentException::class.java) { edit.trim(-1, 1) }
        assertThrows(IllegalArgumentException::class.java) { edit.speed(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { edit.volume(-1.0) }
        assertThrows(IllegalArgumentException::class.java) { edit.channels(3) }
        assertThrows(IllegalArgumentException::class.java) { edit.sampleRate(0) }
        assertThrows(IllegalArgumentException::class.java) { edit.arguments(File("out.txt")) }
        assertThrows(IllegalArgumentException::class.java) { edit.arguments(File("out.wav")) }
    }
}
