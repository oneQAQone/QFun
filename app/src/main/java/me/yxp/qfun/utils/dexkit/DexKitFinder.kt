package me.yxp.qfun.utils.dexkit

import android.app.Activity
import android.content.Context
import androidx.lifecycle.Lifecycle
import com.tencent.mobileqq.activity.SplashActivity
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.generated.HookRegistry
import me.yxp.qfun.lifecycle.HostActivityLifecycle
import me.yxp.qfun.ui.host.HostUiBridge
import me.yxp.qfun.ui.host.ProgressDialogHandle
import me.yxp.qfun.utils.json.MessageTool
import me.yxp.qfun.utils.log.LogUtils
import me.yxp.qfun.utils.qq.AppRestartUtils
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.MsgTool
import me.yxp.qfun.utils.reflect.TAG
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

object DexKitFinder {

    fun findOnFirstResume() {
        HostActivityLifecycle.addObserver(::onActivityEvent)
    }

    private fun onActivityEvent(activity: Activity, event: Lifecycle.Event) {
        if (event != Lifecycle.Event.ON_RESUME || activity !is SplashActivity || activity.isFinishing) return
        showFindDialog(activity)
        HostActivityLifecycle.removeObserver(::onActivityEvent)
    }

    fun doFindManually(activity: Activity) = showFindDialog(activity)

    private fun showFindDialog(activity: Activity) {
        System.loadLibrary("dexkit")
        val dialog = HostUiBridge.showProgress(activity, "查找方法中", "准备开始查找...")
        startFind(activity, dialog)
    }

    private fun startFind(context: Context, dialog: ProgressDialogHandle) {
        ModuleScope.launchIO(TAG) {
            DexKitCache.cacheMap.clear()
            val tasks = HookRegistry.hookItems.filterIsInstance<DexKitTask>().toMutableList()
            tasks.apply {
                add(MsgTool)
                add(MessageTool)
            }

            val allQueries = tasks.flatMap { task ->
                runCatching {
                    task.getQueryMap().entries.map { (name, query) -> Triple(task, name, query) }
                }.onFailure {
                    LogUtils.e(task.TAG, it)
                }.getOrDefault(emptyList())
            }
            val total = allQueries.size
            var completed = 0
            var matched = 0
            dialog.updateProgress(0, total, "正在初始化索引...", 0)

            val sourceDir = HostInfo.hostContext.applicationInfo.sourceDir
            DexKitBridge.create(sourceDir).use { bridge ->
                allQueries.forEach { (task, name, query) ->
                    val tip = "${task.TAG}->$name"
                    dialog.updateProgress(completed, total, tip, matched)
                    runCatching {
                        when (query) {
                            is FindClass -> bridge.findClass(query).singleOrNull()?.let {
                                DexKitCache.cacheMap[tip] = it.descriptor
                                matched += 1
                            }

                            is FindMethod -> bridge.findMethod(query).singleOrNull()?.let {
                                DexKitCache.cacheMap[tip] = it.descriptor
                                matched += 1
                            }
                        }
                    }.onFailure { LogUtils.e(task.TAG, it) }
                    completed += 1
                    dialog.updateProgress(completed, total, tip, matched)
                }
            }
            dialog.updateProgress(total, total, "查找完成，保存并重启应用", matched)
            DexKitCache.saveCache()
            ModuleScope.launchMain {
                AppRestartUtils.restartApp(context)
            }
        }
    }
}

interface DexKitTask {

    fun getQueryMap(): Map<String, BaseMatcher>

    fun requireClass(name: String): Class<*> {
        return DexKitCache.getClass("${TAG}->$name")
    }

    fun requireMethod(name: String): Method {
        return DexKitCache.getMethod("${TAG}->$name")
    }
}
