package me.yxp.qfun.hook.file

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.activity.SystemFilePickActivity
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.plugin.view.PluginViewLoader
import me.yxp.qfun.ui.components.dialogs.CenterDialogContainerNoButton
import me.yxp.qfun.ui.core.compatibility.QFunCenterDialog
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookReplace
import me.yxp.qfun.utils.hook.invokeOriginal
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.FriendTool
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.callMethod
import me.yxp.qfun.utils.reflect.getObject
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

@HookItemAnnotation(
    "TIM系统文件选择",
    "点击文件时可选系统文件浏览发送文件",
    HookCategory.FILE
)
object TimFileChooser : BaseSwitchHookItem(), DexKitTask {

    private lateinit var onFileClick: Method

    override fun onInit(): Boolean {
        if (!HostInfo.isTIM) return false
        val dataClass = requireClass("PluginData")
        onFileClick = requireClass("FileOnClickProcessor").declaredMethods.singleOrNull {
            it.name == "a" && it.parameterCount == 2 && it.parameterTypes[0] == dataClass
        } ?: return false
        return super.onInit()
    }

    override fun onHook() {
        onFileClick.hookReplace(this) { param ->
            val session = snapshotSession(param.args.getOrNull(0))
            ModuleScope.launchMain {
                val activity = QQCurrentEnv.activity ?: param.args.getOrNull(1)
                    ?.callMethod("c")?.callMethod("requireActivity") as? Activity
                if (activity == null || session == null) {
                    param.invokeOriginal()
                    return@launchMain
                }
                showChooser(activity, session.first, session.second) {
                    param.invokeOriginal()
                }
            }
            null
        }
    }

    private fun snapshotSession(data: Any?): Pair<Int, String>? {
        return runCatching {
            val contact = PluginViewLoader.currentContact
            if (contact.chatType in intArrayOf(1, 2, 100) && contact.peerUin.isNotEmpty()) {
                return@runCatching contact.chatType to contact.peerUin
            }
            val appId = (data?.callMethod("c") as? Number)?.toLong() ?: return null
            val peerId = data.getObject("i") as? String ?: return null
            val chatType = if (appId == 206L) 1 else 2
            val peerUin = if (chatType == 2) peerId else FriendTool.getUinFromUid(peerId)
            if (peerId.isEmpty() || peerUin.isEmpty()) null else chatType to peerUin
        }.getOrNull()
    }

    private fun showChooser(activity: Activity, chatType: Int, peerUin: String, onNative: () -> Unit) {
        QFunCenterDialog(activity) { dismiss ->
            CenterDialogContainerNoButton("选择文件发送方式") {
                SelectionList(listOf("TIM 文件选择", "系统文件浏览")) { index ->
                    dismiss()
                    if (index == 0) {
                        onNative()
                    } else {
                        runCatching {
                            val intent = Intent(activity, SystemFilePickActivity::class.java).apply {
                                putExtra(SystemFilePickActivity.EXTRA_CHAT_TYPE, chatType)
                                putExtra(SystemFilePickActivity.EXTRA_PEER_UIN, peerUin)
                            }
                            activity.startActivity(intent)
                        }.onFailure { LogUtils.e(this, it) }
                    }
                }
            }
        }.show()
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "PluginData" to FindClass().apply {
            searchPackages("com.tencent.qqnt.pluspanel.data")
            matcher {
                usingStrings("PluginData{drawable=")
            }
        },
        "FileOnClickProcessor" to FindClass().apply {
            searchPackages("com.tencent.qqnt.pluspanel.processor")
            matcher {
                usingStrings("qq_file_aio_file_panel")
            }
        }
    )
}

@Composable
private fun SelectionList(items: List<String>, onItemClick: (Int) -> Unit) {
    val colors = QFunTheme.colors
    LazyColumn(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
    ) {
        itemsIndexed(items) { index, item ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.background)
                    .clickable { onItemClick(index) }
                    .padding(20.dp, 16.dp),
                Alignment.Center
            ) {
                Text(item, fontSize = 16.sp, color = colors.textPrimary)
            }
        }
    }
}
