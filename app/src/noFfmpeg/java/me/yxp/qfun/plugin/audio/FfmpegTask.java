package me.yxp.qfun.plugin.audio;

/** Keeps the default build free of FFmpeg classes and native libraries. */
final class FfmpegTask {
    static boolean available() {
        return false;
    }

    FfmpegTask(String[] arguments) {
        throw new UnsupportedOperationException("此版本未启用 FFmpeg");
    }

    void execute(String output) {
        throw new UnsupportedOperationException("此版本未启用 FFmpeg");
    }

    void cancel() {}
}
