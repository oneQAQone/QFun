qfun.events.on("timer.tick", "showTick");
qfun.tasks.every("timer", 60000L, "tick");

void tick(String id, long count) {
    qfun.events.emit("timer.tick", count);
    if (count >= 3) qfun.tasks.cancel(id);
}

void showTick(Object count) {
    log("定时任务第 " + count + " 次执行");
}
