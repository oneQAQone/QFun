// 在后台回调里调用 makePreview(本地音频路径)。编辑功能需启用 -Pqfun.ffmpeg=true。
void makePreview(String source) {
    int duration = audioDurationMs(source);
    if (!hasFFmpeg()) {
        toast(duration > 0 ? "音频时长 " + duration + " 毫秒" : "未识别到时长");
        return;
    }
    qfun.files.mkdir("preview");
    String output = qfun.files.path("preview/" + System.currentTimeMillis() + ".mp3");
    String path = audioEdit(source, output)
        .trim(0, 3000).speed(1.25).volume(0.5)
        .channels(1).sampleRate(48000).run();
    toast("已生成 " + audioDurationMs(path) + " 毫秒的试听片段");
}
