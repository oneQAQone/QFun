# 脚本调用示例

[随手记](notes/main.java) 可以直接试用。把 [notes](notes) 整个目录复制到当前账号的 `plugin` 目录，启用后从聊天界面的脚本菜单打开。

| 示例 | 用到的接口 |
| --- | --- |
| [随手记，编辑、保存和导出](notes/main.java) | `uiPage`、`uiSelector`、`qfun.db`、`qfun.files` |
| [在底部面板里选群、修改本地备注](settings.java) | `uiSheet`、`uiDialog`、`uiSelector`、`groups()`、`qfun.config` |
| [统计群里的待办指令](messages.java) | `qfun.messages.rule`、`msg.plainText`、`qfun.config("todo").increment` |
| [定时触发事件，执行三次后停止](timer.java) | `qfun.tasks.every`、`qfun.tasks.cancel`、`qfun.events` |
| [请求服务状态并读取 JSON](http.java) | `qfun.http.get`、`response.json()` |
| [读取时长、截取试听片段](audio.java) | `audioDurationMs`、`hasFFmpeg`、`audioEdit` |

单个文件可复制到脚本里，也可以放在 `main.java` 旁边，按需加载，例如 `loadJava(pluginPath + "/settings.java", true)`。
