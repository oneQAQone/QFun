package me.yxp.qfun.hook.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tencent.mobileqq.activity.SplashActivity
import com.tencent.mobileqq.app.FrameFragment
import com.tencent.mobileqq.tab.TabFrameLayout
import com.tencent.mobileqq.vas.theme.api.ThemeUtil
import com.tencent.mobileqq.widget.QQTabLayout
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.lifecycle.HostActivityLifecycle
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.hook.returnConstant
import me.yxp.qfun.utils.qq.QQCurrentEnv
import me.yxp.qfun.utils.reflect.callMethod
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findField
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethodOrNull
import me.yxp.qfun.utils.reflect.getObjectByTypeOrNull
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method

@HookItemAnnotation(
    "液态玻璃导航栏",
    "将 QQ 底栏改为悬浮的玻璃胶囊",
    HookCategory.UI
)
object LiquidGlassTabBar : BaseSwitchHookItem(), DexKitTask {

    override val isNeedRestart = true

    private val owners = mutableMapOf<SplashActivity, SplashLifecycleOwner>()
    private var lifecycleOwner: SplashLifecycleOwner? = null
    private var overlay: NativeTabOverlay? = null
    private var isDark by mutableStateOf(false)
    private val currentTabTag = mutableStateOf("")

    private lateinit var tabRebuildMethod: Method
    private lateinit var onTabChangedMethod: Method
    private lateinit var initTabLayoutSwitch: Method
    private lateinit var needShowTabHostDivider: Method

    override fun onInit(): Boolean {
        tabRebuildMethod = TabFrameLayout::class.java.findMethod {
            returnType = void
            paramTypes(int)
        }
        onTabChangedMethod = FrameFragment::class.java
            .getDeclaredMethod("onTabChanged", String::class.java)

        needShowTabHostDivider = requireMethod("needShowTabHostDivider")
        initTabLayoutSwitch = requireMethod("initTabLayoutSwitch")
        return super.onInit()
    }

    override fun onHook() {
        HostActivityLifecycle.addObserver(::onActivityEvent)
        hookTabRebuild()
        hookTabChanged()
        hookThemeChanged()
        needShowTabHostDivider.returnConstant(this, false)
        initTabLayoutSwitch.hookBefore(this) {
            initTabLayoutSwitch.declaringClass.findField {
                type = Boolean::class.java
            }.set(null, true)
        }
    }

    private fun onActivityEvent(activity: Activity, event: Lifecycle.Event) {
        if (activity !is SplashActivity) return
        if (event == Lifecycle.Event.ON_CREATE && isEnable) {
            owners[activity] = SplashLifecycleOwner()
        }
        val owner = owners[activity] ?: return
        if (event == Lifecycle.Event.ON_DESTROY) {
            owners.remove(activity)
            if (owner === lifecycleOwner) {
                lifecycleOwner = null
                removeOverlay()
            }
        }
        owner.handle(event)
    }

    private fun hookTabRebuild() {
        tabRebuildMethod.hookAfter(this) { param ->
            val tabFrameLayout = param.thisObject as TabFrameLayout
            if (overlay?.frame === tabFrameLayout) removeOverlay()
            val activity = tabFrameLayout.context.findSplashActivity()
                ?: tabFrameLayout.rootView.context.findSplashActivity()
                ?: return@hookAfter
            val owner = owners[activity] ?: return@hookAfter

            val tabLayout = tabFrameLayout.getObjectByTypeOrNull<QQTabLayout>() ?: return@hookAfter
            val dragFrameLayout = tabLayout.parent as? FrameLayout ?: return@hookAfter

            val adapterType = $$"androidx.recyclerview.widget.RecyclerView$Adapter".clazz ?: return@hookAfter
            val viewPagerAdapter = tabFrameLayout.getObjectByTypeOrNull(adapterType) ?: return@hookAfter
            val tabSpecList = viewPagerAdapter.getObjectByTypeOrNull<ArrayList<*>>() ?: return@hookAfter

            val tags = tabSpecList.mapNotNull { it.callMethod("getTag") as? String }
            if (tags.isEmpty()) return@hookAfter

            val strip = tabLayout.getChildAt(0) as? ViewGroup ?: return@hookAfter
            if (strip.childCount != tags.size) return@hookAfter
            if (overlay != null) removeOverlay()
            lifecycleOwner = owner
            currentTabTag.value = tabLayout.currentTabTag.orEmpty()
            updateTheme()

            val nativeTabs = NativeTabOverlay(tabFrameLayout, tabLayout, strip)
            val source = TabBackdropSource(nativeTabs.glass, tabLayout, nativeTabs)
            overlay = nativeTabs
            owner.attachTo(activity.window.decorView)
            nativeTabs.glass.apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setContent {
                    LiquidGlassTabBarContent(
                        tabCount = tags.size,
                        selectedIndex = tags.indexOf(currentTabTag.value).coerceAtLeast(0),
                        isDark = isDark,
                        source = source,
                        nativeTabs = nativeTabs,
                        onTabSelected = { tabLayout.setCurrentTab(it) }
                    )
                }
            }
            nativeTabs.install(dragFrameLayout)
        }
    }

    private tailrec fun Context.findSplashActivity(): SplashActivity? = when (this) {
        is SplashActivity -> this
        is ContextWrapper -> baseContext.findSplashActivity()
        else -> null
    }

    private fun hookThemeChanged() {
        FrameFragment::class.java.findMethodOrNull {
            name = "onPostThemeChanged"
            paramCount = 0
            returnType = void
        }?.hookAfter(this) { updateTheme() }
    }

    private fun updateTheme() {
        isDark = ThemeUtil.isInNightMode(QQCurrentEnv.qQAppInterface)
    }

    private fun hookTabChanged() {
        onTabChangedMethod.hookAfter(this) { param ->
            currentTabTag.value = param.args[0] as String
        }
    }

    private fun removeOverlay() {
        overlay?.remove()
        overlay = null
        currentTabTag.value = ""
    }

    override fun getQueryMap(): Map<String, BaseMatcher> = mapOf(
        "needShowTabHostDivider" to FindMethod().apply {
            searchPackages("com.tencent.mobileqq.utils")
            matcher {
                usingStrings("needShowTabHostDivider")
            }
        },
        "initTabLayoutSwitch" to FindMethod().apply {
            searchPackages("com.tencent.mobileqq.util")
            matcher {
                usingStrings("initTabLayoutSwitch")
            }
        }
    )

}