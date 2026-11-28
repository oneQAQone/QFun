package me.yxp.qfun.utils.log

import android.os.Build
import android.util.Log
import me.yxp.qfun.BuildConfig
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.hook.base.BaseHookItem
import me.yxp.qfun.loader.hookapi.HookEngineManager
import me.yxp.qfun.utils.io.FileUtils
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.QQCurrentEnv
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object LogUtils {

    private const val TAG = "QFun"
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

    private fun formatNow(): String = LocalDateTime.now().format(dateFormatter)

    fun d(msg: String) {
        FileUtils.writeText(File(QQCurrentEnv.currentDir, "log.txt"), "$msg\n", true)
    }

    fun e(tag: String, t: Throwable) {
        val stackTrace = Log.getStackTraceString(t)
        val msg = "[$tag] Error:\n$stackTrace"
        HookEngineManager.engine.log(Log.ERROR, "[$TAG] [$tag]", "Error occurred:", t)

        saveCrashLog(tag, msg)
    }

    fun e(hookItem: BaseHookItem, t: Throwable) {
        e(hookItem.name, t)
    }

    fun getEnvironmentInfo(): String {
        val engine = HookEngineManager.engine
        return """
                === Environment Information ===
                Record Time: ${formatNow()}

                --- Device Information ---
                Brand: ${Build.BRAND}
                Model: ${Build.MODEL}
                Device: ${Build.DEVICE}
                Product: ${Build.PRODUCT}
                Manufacturer: ${Build.MANUFACTURER}
                Android Version: ${Build.VERSION.RELEASE}
                API Level: ${Build.VERSION.SDK_INT}
                Build ID: ${Build.ID}
                Fingerprint: ${Build.FINGERPRINT}
                Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}

                --- Xposed Framework Information ---
                Framework Name: ${engine.frameworkName}
                Framework Version: ${engine.frameworkVersion}
                Framework Version Code: ${engine.frameworkVersionCode}
                API Version: ${engine.apiLevel}

                --- Host Application Information ---
                Package Name: ${HostInfo.packageName}
                Version Name: ${HostInfo.versionName}
                Version Code: ${HostInfo.versionCode}

                --- Module Information ---
                Module Version Name: ${BuildConfig.VERSION_NAME}
                Module Version Code: ${BuildConfig.VERSION_CODE}

                ======================================
            """.trimIndent()
    }

    fun logEnvironment() {
        ModuleScope.launchIO("EnvLog") {
            val info = getEnvironmentInfo()
            val file = File("${HostInfo.moduleDataPath}global/log", "environment_info.txt")
            FileUtils.writeText(file, info)
        }
    }

    private fun saveCrashLog(tag: String, content: String) {
        val dir = QQCurrentEnv.currentDir
        ModuleScope.launchIO("WriteLog") {
            val time = formatNow()
            val logContent = "\n=== $time [$tag] ===\n$content\n"
            val file = File("${dir}log", "error_log.txt")
            FileUtils.writeText(file, logContent, true)
        }
    }
}
