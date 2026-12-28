package me.yxp.qfun.hook.file

import android.os.Environment
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findFieldOrNull
import me.yxp.qfun.utils.reflect.findMethodOrNull

@HookItemAnnotation(
    "下载重定向",
    "重定向下载路径到Download/QQ(TIM)",
    HookCategory.FILE,
    "All"
)
object DownloadRedirect : BaseSwitchHookItem() {

    override val isNeedRestart: Boolean = true

    private val redirectPath =
        "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)}/${HostInfo.hostName}/"

    override fun onHook() {
        if (!isEnable) return

        val savePathField = "com.tencent.mobileqq.app.AppConstants".clazz
            ?.findFieldOrNull { name = "SDCARD_FILE_SAVE_PATH" } ?: return
        val privateRecvPath = savePathField.get(null) as? String ?: return
        savePathField.set(null, redirectPath)

        keepKernelExtDataPrivate(privateRecvPath)
    }

    private fun keepKernelExtDataPrivate(privateRecvPath: String) {
        val sessionConfig = "com.tencent.qqnt.kernel.nativeinterface.InitSessionConfig".clazz
        val extDataPathField = sessionConfig?.findFieldOrNull { name = "extDataPath" }

        if (sessionConfig != null && extDataPathField != null) {
            sessionConfig.declaredConstructors
                .firstOrNull { constructor ->
                    constructor.parameterTypes.any {
                        it.name == "com.tencent.qqnt.kernel.nativeinterface.InitSessionDesktopPathConfig"
                    }
                }
                ?.hookAfter { param ->
                    if (extDataPathField.get(param.thisObject) == redirectPath) {
                        extDataPathField.set(param.thisObject, privateRecvPath)
                    }
                }
        }

        "com.tencent.guild.api.msg.impl.GuildMsgApiImpl".clazz
            ?.findMethodOrNull {
                name = "getNTKernelExtDataPath"
                paramCount = 0
            }
            ?.hookAfter { param ->
                if (param.result == redirectPath) {
                    param.result = privateRecvPath
                }
            }
    }

}
