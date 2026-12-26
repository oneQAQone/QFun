package me.yxp.qfun.plugin.view

import android.annotation.SuppressLint
import android.app.Activity
import com.tencent.mobileqq.activity.ScaleAIOActivity
import com.tencent.qqnt.aio.activity.AIODelegate
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseApiHookItem
import me.yxp.qfun.hook.base.Listener
import me.yxp.qfun.plugin.loader.PluginManager
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.FriendTool
import me.yxp.qfun.utils.qq.QQCurrentEnv
import java.lang.ref.WeakReference

@HookItemAnnotation("监听聊天界面")
object PluginViewLoader : BaseApiHookItem<Listener>() {

    data class PluginContact(
        val chatType: Int = 0,
        val peerUid: String = "",
        val peerUin: String = "",
        val guild: String = "",
        val peerName: String = ""
    )

    @SuppressLint("StaticFieldLeak")
    private var currentPluginView: PluginView? = null
    private var chatActivity = WeakReference<Activity>(null)
    private var aioDelegate: AIODelegate? = null
    @Volatile var visibleGroup: String? = null
        private set
    private val contactField = """(\w+)=([^,)]*)""".toRegex()

    val currentContact: PluginContact
        get() = aioDelegate?.let {
            parseToPluginContact(it.aioContact.toString())
        } ?: PluginContact()

    override fun loadHook() {
        AIODelegate::class.java.getDeclaredMethod("show").hookAfter(this) { param ->
            val delegate = param.thisObject as AIODelegate
            aioDelegate = delegate
            visibleGroup = null
            val contact = currentContact
            if (contact.chatType == 0) return@hookAfter
            if (contact.chatType == 2) visibleGroup = contact.peerUid
            ModuleScope.launchMainDelayed(1) {
                if (aioDelegate !== delegate) return@launchMainDelayed
                val activity = QQCurrentEnv.activity ?: return@launchMainDelayed
                chatActivity = WeakReference(activity)
                refreshEntry()
                if (PluginManager.plugins.any { it.isRunning && it.compiler.menuItems.isNotEmpty() }) {
                    for (plugin in PluginManager.plugins) {
                        if (plugin.isRunning) plugin.compiler.callback.chatInterface(contact.chatType, contact.peerUin, contact.peerName)
                    }
                }
            }
        }
        AIODelegate::class.java.getDeclaredMethod("hide").hookAfter(this) { param ->
            if (aioDelegate === param.thisObject) visibleGroup = null
            if (QQCurrentEnv.activity !is ScaleAIOActivity) {
                currentPluginView?.dismiss()
                currentPluginView = null
            }
        }
    }

    fun refreshEntry() {
        currentPluginView?.dismiss()
        currentPluginView = null
        val activity = chatActivity.get() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        if (PluginEntryMode.FLOATING in PluginEntryConfig.modes && QQCurrentEnv.activity === activity &&
            PluginManager.plugins.any { it.isRunning && it.compiler.menuItems.isNotEmpty() }
        ) {
            currentPluginView = PluginView(activity).also { it.show() }
        }
    }

    private fun parseToPluginContact(input: String): PluginContact {
        val map = contactField.findAll(input).associate {
            it.groupValues[1] to it.groupValues[2].trim('\'')
        }

        val chatType = map["chatType"]?.toIntOrNull() ?: 0
        val peerUid = map["peerUid"] ?: ""
        val guild = map["guildId"] ?: ""
        val peerName = map["nick"] ?: ""

        val peerUin = if (chatType == 2) {
            peerUid
        } else {
            FriendTool.getUinFromUid(peerUid).ifEmpty {
                QQCurrentEnv.activity?.intent?.getStringExtra("key_peerUin") ?: ""
            }
        }

        return PluginContact(
            chatType,
            peerUid,
            peerUin,
            guild,
            peerName
        )
    }

}
