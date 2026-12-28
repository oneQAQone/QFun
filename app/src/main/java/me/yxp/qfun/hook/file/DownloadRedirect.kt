package me.yxp.qfun.hook.file

import android.os.Environment
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findMethodOrNull
import java.io.File
import java.lang.reflect.Method

@HookItemAnnotation(
    "下载重定向",
    "重定向下载路径到Download/QQ(TIM)",
    HookCategory.FILE,
    "All"
)
object DownloadRedirect : BaseSwitchHookItem() {

    private val excludedProcessSuffixes = arrayOf(":MSF", ":unity", ":mini")

    private lateinit var getSDKPrivatePath: Method

    private val redirectPath: String by lazy {
        "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath}/${HostInfo.hostName}/"
    }

    private val defaultRecvDirs: List<String> by lazy {
        val externalBase = HostInfo.hostContext.getExternalFilesDir(null)?.parent
            ?: "/storage/emulated/0/Android/data/${HostInfo.packageName}"
        val primaryName = if (HostInfo.isTIM) "TIMfile_recv" else "QQfile_recv"
        listOf(
            "$externalBase/Tencent/$primaryName",
            "$externalBase/Tencent/QQfile_recv",
            "$externalBase/Tencent/TIMfile_recv"
        ).distinct()
    }

    override val isNeedRestart: Boolean = true

    override fun onInit(): Boolean {
        getSDKPrivatePath = "com.tencent.mobileqq.vfs.VFSAssistantUtils".clazz
            ?.findMethodOrNull {
                name = "getSDKPrivatePath"
                paramTypes(string)
            } ?: return false
        return super.onInit()
    }

    override fun onHook() {
        if (excludedProcessSuffixes.any { HostInfo.processName.endsWith(it) }) return

        getSDKPrivatePath.hookAfter(this) { param ->
            val result = param.result as? String ?: return@hookAfter
            val matchedPrefix = defaultRecvDirs.firstOrNull { dir ->
                result == dir || result.startsWith("$dir/")
            } ?: return@hookAfter

            val file = File(result)
            if (file.exists() && file.isFile) return@hookAfter
            if (!ensureRedirectDirUsable()) return@hookAfter

            param.result = if (result == matchedPrefix) {
                redirectPath.removeSuffix("/")
            } else {
                redirectPath + result.substring(matchedPrefix.length + 1).trimStart('/')
            }
        }

        val privateExtDataPath = "${defaultRecvDirs.first()}/"
        "com.tencent.guild.api.msg.impl.GuildMsgApiImpl".clazz
            ?.findMethodOrNull {
                name = "getNTKernelExtDataPath"
                paramCount = 0
            }?.hookAfter(this) { param ->
                param.result = privateExtDataPath
            }
    }

    private fun ensureRedirectDirUsable(): Boolean {
        if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) return false
        val dir = File(redirectPath)
        if (dir.exists() && dir.isFile) return false
        if (!dir.exists() && !dir.mkdirs()) return false
        return dir.isDirectory && dir.canWrite()
    }

}