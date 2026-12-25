// 从脚本菜单打开，数据只保存在本机。这里不需要持有 Activity 或自己创建线程。
addItem("随手记", "openNotes");

void openNotes(int chatType, String peerUin, String peerName) {
    String last = qfun.config("notes").get("lastCategory", "工作");
    uiPage("随手记")
        .tab("编辑")
        .input("title", "标题", "", "给这条记录起个名字")
        .textArea("body", "内容", "", "在这里写下想法")
        .toggle("ranked", "设置优先级", true)
        .slider("priority", "优先级", 1, 5, 3)
        .visibleWhen("priority", "ranked", true)
        .action("选择分类", "chooseCategory", "更改当前记录的标签", false)
        .status("category", "分类", last)
        .button("保存记录", "saveNote", "config", false)
        .status("feedback", "编辑状态", "尚未保存")
        .tab("记录")
        .status("count", "本地记录", "正在读取")
        .progress("progress", "记录目标 · 10 条", 0)
        .status("recent", "最近一条", "暂无")
        .status("export", "文本导出", "可从右上角菜单导出最近 100 条")
        .menu("清空草稿", "refresh", "resetNote")
        .menu("导出文本", "export", "exportNotes")
        .onOpen("loadNotes")
        .onChange("body", "bodyChanged", 180)
        .refresh("loadNotes")
        .show();
}

void resetNote(Map form, Object window) {
    window.reset();
    window.setValue("category", qfun.config("notes").get("lastCategory", "工作"));
    loadNotes(window.values(), window);
}

void bodyChanged(Map form, Object window, String key) {
    String text = form.get(key);
    window.setValue("feedback", "正文已输入 " + text.codePointCount(0, text.length()) + " 个字符");
}

void chooseCategory(Map form, Object window) {
    Map options = new LinkedHashMap();
    options.put("work", "工作");
    options.put("idea", "灵感");
    options.put("life", "生活");
    Object picker = uiSelector("选择分类", "categoryChosen").single().options(options);
    for (id : options.keySet()) {
        if (options.get(id).equals(form.get("category"))) picker.selected(id);
    }
    picker.push();
}

void categoryChosen(Map selection, Object child) {
    String[] names = selection.get("names");
    if (names.length > 0) child.parent().setValue("category", names[0]);
}

Object notesDb() {
    Object db = qfun.db("notes");
    db.exec("CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY, title TEXT, content TEXT, category TEXT, priority INTEGER)");
    return db;
}

void loadNotes(Map form, Object window) {
    Object db = notesDb();
    long count = db.scalar("SELECT count(*) FROM notes");
    Map row = db.first("SELECT title, category FROM notes ORDER BY id DESC LIMIT 1");
    Map fields = new LinkedHashMap();
    fields.put("count", count + " 条");
    fields.put("progress", count >= 10 ? 100 : (int) count * 10);
    fields.put("recent", row == null ? "暂无" : row.get("category") + " · " + row.get("title"));
    window.update(fields);
}

void saveNote(Map form, Object window) {
    String title = form.get("title").trim();
    if (title.isEmpty()) {
        window.error("title", "请先填写标题");
        window.setValue("feedback", "请先填写标题");
        return;
    }
    Object db = notesDb();
    int priority = form.get("ranked") ? form.get("priority") : 0;
    db.insert("INSERT INTO notes(title, content, category, priority) VALUES(?, ?, ?, ?)",
        title, form.get("body"), form.get("category"), priority);
    window.setValue("title", "");
    window.setValue("body", "");
    window.setValue("feedback", "已保存「" + title + "」");
    qfun.config("notes").put("lastCategory", form.get("category"));
    loadNotes(form, window);
}

void exportNotes(Map form, Object window) {
    Object db = notesDb();
    List rows = db.query("SELECT title, content FROM notes ORDER BY id DESC LIMIT 100");
    StringBuilder text = new StringBuilder();
    for (row : rows) {
        text.append(row.get("title")).append("\n").append(row.get("content")).append("\n\n");
    }
    qfun.files.writeText("notes.txt", text.toString());
    window.setValue("export", "已将 " + rows.size() + " 条记录写入脚本数据目录的 notes.txt");
}
