addItem("群备注", "openSettings");

void openSettings(int chatType, String peerUin, String peerName) {
    uiSheet("群备注")
        .action("选择群聊", "chooseGroup", "备注只保存在本机")
        .show();
}

void chooseGroup() {
    uiSelector("选择群聊", "editAlias").groups().single().show();
}

void editAlias(Map selected) {
    String[] ids = selected.get("ids");
    if (ids.length == 0) return;
    String alias = qfun.config("aliases").get(ids[0], "");
    uiDialog("编辑群备注")
        .data("group", ids[0])
        .input("alias", "备注", alias, "最多 12 个字")
        .confirm("保存", "saveAlias", false)
        .show();
}

void saveAlias(Map form, Object window) {
    String value = form.get("alias").trim();
    if (value.isEmpty() || value.codePointCount(0, value.length()) > 12) {
        window.error("alias", "请输入 1 到 12 个字");
        return;
    }
    qfun.config("aliases").put(form.get("group"), value);
    window.dismiss();
}
