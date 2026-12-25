package me.yxp.qfun.plugin.audio;

import android.os.Process;
import com.arthenica.ffmpegkit.FFmpegKitConfig;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.FFprobeKit;
import com.arthenica.ffmpegkit.FFprobeSession;
import com.arthenica.ffmpegkit.ReturnCode;
import java.util.Locale;

/** Native libraries are loaded only after an explicit request, never at script startup. */
final class FfmpegTask {
    private final FFmpegSession session;

    static boolean available() {
        if (!Process.is64Bit()) return false;
        try {
            return FFmpegKitConfig.getVersion() != null;
        } catch (LinkageError | RuntimeException unavailable) {
            return false;
        }
    }

    FfmpegTask(String[] arguments) {
        session = FFmpegSession.create(arguments);
    }

    void execute(String output) {
        FFmpegKitConfig.ffmpegExecute(session);
        if (!ReturnCode.isSuccess(session.getReturnCode())) {
            throw new IllegalStateException("音频处理失败 " + session.getReturnCode()
                    + " " + session.getLogsAsString().trim());
        }
        // The FLAC encoder can emit a metadata packet even with -abort_on empty_output.
        if (output.toLowerCase(Locale.ROOT).endsWith(".flac")) {
            FFprobeSession probe = FFprobeKit.executeWithArguments(new String[] {
                    "-v", "error", "-select_streams", "a:0", "-read_intervals", "%+#1",
                    "-show_entries", "packet=size", "-of", "default=noprint_wrappers=1:nokey=1", output
            });
            if (!ReturnCode.isSuccess(probe.getReturnCode())
                    || !probe.getOutput().trim().matches("[1-9][0-9]*")) {
                throw new IllegalStateException("生成的 FLAC 中没有可读的音频包");
            }
        }
    }

    void cancel() {
        session.cancel();
    }
}
