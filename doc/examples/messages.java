// 只统计其他人发来的 /todo 指令，不保存消息内容。
qfun.messages.rule("todo")
    .group().exceptSender(myUin).has("text")
    .startsWith("/todo ", true)
    .on("countTodo");

void countTodo(Object msg) {
    if (msg.plainText.substring(6).trim().isEmpty()) return;
    qfun.config("todo").increment(msg.peerUin);
}

addItem("本群待办统计", "showTodoCount");

void showTodoCount(int chatType, String peerUin, String peerName) {
    if (chatType != 2) return;
    Object count = qfun.config("todo").get(peerUin, 0);
    toast(peerName + " 已收到 " + count + " 条待办指令");
}
