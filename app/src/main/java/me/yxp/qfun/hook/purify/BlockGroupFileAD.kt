package me.yxp.qfun.hook.purify

import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.doNothing
import me.yxp.qfun.utils.qq.HostInfo
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher

@HookItemAnnotation(
    "屏蔽群文件广告流",
    "隐藏群文件页面中的底部浮层和更多推荐广告",
    HookCategory.PURIFY
)
object BlockGroupFileAD : BaseSwitchHookItem(), DexKitTask {

    override fun onInit(): Boolean {
        if (!HostInfo.isQQ || HostInfo.versionCode < 16580) return false
        return super.onInit()
    }

    override fun onHook() {
        requireMethod("onFileListLoaded").doNothing(this)
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "onFileListLoaded" to FindMethod().apply {
            searchPackages("group_file.group_file_home_modern.component.ad")
            matcher {
                paramTypes("int")
                returnType("void")
                usingEqStrings("onFileListLoaded fileCount=", "gf.home.GROUP_FILE_AD.VM")
            }
        }
    )
}
