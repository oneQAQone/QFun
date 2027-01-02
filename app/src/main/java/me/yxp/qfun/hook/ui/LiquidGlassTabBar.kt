package me.yxp.qfun.hook.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ancestors
import androidx.core.view.children
import androidx.core.view.descendants
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tencent.mobileqq.activity.SplashActivity
import com.tencent.mobileqq.app.FrameFragment
import com.tencent.mobileqq.quibadge.QUIBadge
import com.tencent.mobileqq.tab.TabFrameLayout
import com.tencent.mobileqq.vas.theme.api.ThemeUtil
import com.tencent.mobileqq.widget.QQTabLayout
import com.tencent.qui.quiblurview.QQBlurViewWrapper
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
import me.yxp.qfun.utils.reflect.findField
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethodOrNull
import me.yxp.qfun.utils.reflect.getObjectByType
import me.yxp.qfun.utils.reflect.getObjectOrNull
import me.yxp.qfun.utils.reflect.toClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.lang.reflect.Method
import kotlin.math.roundToInt

@HookItemAnnotation(
    "液态玻璃导航栏",
    "将 QQ 底栏改为悬浮的玻璃胶囊",
    HookCategory.UI
)
object LiquidGlassTabBar : BaseSwitchHookItem(), DexKitTask {

    override val isNeedRestart = true

    private const val VIEW_TAG = "QFun_LiquidGlassTabBar"

    private const val BADGE_NUM_RED = 2
    private const val BADGE_TEXT_RED = 4

    private val owners = mutableMapOf<SplashActivity, SplashLifecycleOwner>()
    private var lifecycleOwner: SplashLifecycleOwner? = null
    private var nativeTabLayout: QQTabLayout? = null
    private var tabs by mutableStateOf<List<NativeGlassTab>>(emptyList())
    private var isDark by mutableStateOf(false)
    private var lastTappedTab: NativeGlassTab? = null
    private var lastTapTime = 0L
    private val currentTabTag = mutableStateOf("")
    private val tabBadgeTexts = mutableStateMapOf<Int, String>()
    private val tabBadgeBounds = HashMap<Int, RectF>()
    private val badgeLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scheduleAlign() }
    private var alignScheduled = false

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
        hookQuiBadge()
        hookTabLayoutTouch()
        hookTabIconTouch()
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
                resetOverlayState()
            }
        }
        owner.handle(event)
    }

    private fun hookTabRebuild() {
        tabRebuildMethod.hookAfter(this) { param ->
            val tabFrameLayout = param.thisObject as TabFrameLayout
            val activity = tabFrameLayout.context.findSplashActivity()
                ?: tabFrameLayout.rootView.context.findSplashActivity()
                ?: return@hookAfter
            val owner = owners[activity] ?: return@hookAfter

            val tabLayout = tabFrameLayout.getObjectByType<QQTabLayout>()
            val dragFrameLayout = tabLayout.parent as ViewGroup
            val pageRootView = tabFrameLayout.parent.parent as ViewGroup

            val viewPagerAdapter = tabFrameLayout.getObjectByType(
                $$"androidx.recyclerview.widget.RecyclerView$Adapter".toClass
            )
            val tabSpecList = viewPagerAdapter.getObjectByType<ArrayList<*>>()

            val tags = tabSpecList.mapNotNull { it.callMethod("getTag") as? String }
            if (tags.isEmpty()) return@hookAfter

            val strip = tabLayout.getChildAt(0) as? ViewGroup ?: return@hookAfter
            if (strip.childCount != tags.size) return@hookAfter
            dragFrameLayout.children.filterIsInstance<QQBlurViewWrapper>().forEach(::hideView)
            resetOverlayState()
            lifecycleOwner = owner
            nativeTabLayout = tabLayout
            tabs = tags.mapIndexed { index, tag -> NativeGlassTab(tag, strip.getChildAt(index)) }
            currentTabTag.value = tabLayout.currentTabTag.orEmpty()
            updateTheme()

            prepareNativeTabOverlay(tabLayout)
            owner.attachTo(activity.window.decorView)
            ensureComposeView(dragFrameLayout, owner, pageRootView)
            dragFrameLayout.bringChildToFront(tabLayout)
            scheduleAlign()
        }
    }

    private tailrec fun Context.findSplashActivity(): SplashActivity? = when (this) {
        is SplashActivity -> this
        is ContextWrapper -> baseContext.findSplashActivity()
        else -> null
    }

    private fun hookTabChanged() {
        onTabChangedMethod.hookAfter(this) { param ->
            currentTabTag.value = param.args[0] as String
            lastTappedTab = null
        }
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

    private fun hookQuiBadge() {
        val badgeClass = QUIBadge::class.java
        badgeClass.getDeclaredMethod("setPaintColorAndValidate")
            .hookAfter(this) { syncBadge(it.thisObject as QUIBadge) }
        badgeClass.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType)
            .hookAfter(this) { syncBadge(it.thisObject as QUIBadge) }
    }

    private fun syncBadge(badge: QUIBadge) {
        val index = tabs.indexOfFirst { it.badge === badge }
        if (index < 0) return
        if (!badge.isVisible) {
            tabBadgeTexts.remove(index)
            tabBadgeBounds.remove(index)
            scheduleAlign()
            return
        }
        when (badge.getObjectOrNull("mViewType")) {
            BADGE_NUM_RED -> {
                val num = badge.getObjectOrNull("mNum") as? Int ?: 0
                if (num > 0) tabBadgeTexts[index] = num.toString() else tabBadgeTexts.remove(index)
            }
            BADGE_TEXT_RED -> tabBadgeTexts[index] = badge.getObjectOrNull("mText") as? String ?: ""
            else -> tabBadgeTexts.remove(index)
        }
        if (index !in tabBadgeTexts) tabBadgeBounds.remove(index)
        scheduleAlign()
    }

    private fun hookTabLayoutTouch() {
        val names = listOf("onInterceptTouchEvent", "onTouchEvent")
        var type: Class<*>? = QQTabLayout::class.java
        while (type != null && !type.name.startsWith("android.")) {
            val current = type
            names.forEach { name ->
                current.findMethodOrNull {
                    this.name = name
                    paramTypes(MotionEvent::class.java)
                    returnType = Boolean::class.javaPrimitiveType
                }?.hookBefore(this) { param ->
                    if (param.thisObject === nativeTabLayout) param.result = false
                }
            }
            type = current.superclass
        }
    }

    private fun prepareNativeTabOverlay(tabLayout: QQTabLayout) {
        tabLayout.alpha = 0f
        tabLayout.pivotX = 0f
        tabLayout.pivotY = 0f
        tabLayout.scaleX = 1f
        tabLayout.translationX = 0f
        tabLayout.translationY = 0f
        tabLayout.isClickable = false
        tabLayout.isLongClickable = false
        tabLayout.isFocusable = false
        tabLayout.isFocusableInTouchMode = false

        val visible = mutableSetOf<View>()
        tabs.forEach { tab ->
            listOfNotNull(tab.badge, tab.icon).forEach { child ->
                visible += child
                child.ancestors.takeWhile { it !== tabLayout }.filterIsInstance<View>().forEach { visible += it }
            }
            val badge = tab.badge ?: return@forEach
            tab.tabView.translationX = 0f
            tab.tabView.translationY = 0f
            badge.addOnLayoutChangeListener(badgeLayoutListener)
            if (badge.isVisible) syncBadge(badge)
            val target = badge.parent as? View ?: return@forEach
            if (target !== tab.tabView && !target.hasOnClickListeners()) {
                target.setOnClickListener { view ->
                    val index = tabs.indexOfFirst { it.badge?.parent === view }
                    if (index >= 0 && !tabs[index].tabView.performClick()) selectTab(index)
                }
            }
        }
        tabLayout.descendants.forEach { view ->
            if (view is QUIBadge) return@forEach
            view.isClickable = false
            view.isLongClickable = false
            view.isFocusable = false
            view.isFocusableInTouchMode = false
            if (view !in visible && view.isVisible) view.visibility = View.INVISIBLE
        }
    }

    private fun hookTabIconTouch() {
        val iconClass = NativeGlassTab.iconClass ?: return
        iconClass.findMethodOrNull {
            name = "onTouchEvent"
            paramTypes(MotionEvent::class.java)
            returnType = Boolean::class.javaPrimitiveType
        }?.hookBefore(this) { param ->
            val view = param.thisObject as? View ?: return@hookBefore
            if (view.ancestors.any { it === nativeTabLayout }) param.result = false
        }
    }

    private fun resetOverlayState() {
        tabs.forEach { it.badge?.removeOnLayoutChangeListener(badgeLayoutListener) }
        nativeTabLayout = null
        tabs = emptyList()
        currentTabTag.value = ""
        lastTappedTab = null
        tabBadgeTexts.clear()
        tabBadgeBounds.clear()
        alignScheduled = false
    }

    private fun selectTab(index: Int) {
        if (index !in tabs.indices) return
        lastTappedTab = null
        nativeTabLayout?.setCurrentTab(index)
    }

    private fun clickTab(index: Int) {
        val tab = tabs.getOrNull(index) ?: return
        val wasSelected = tab.tag == currentTabTag.value
        val now = SystemClock.uptimeMillis()
        val repeated = wasSelected && lastTappedTab === tab &&
            now - lastTapTime in 60L..ViewConfiguration.getDoubleTapTimeout().toLong()
        lastTappedTab = null
        if (repeated && dispatchDoubleTap(tab, now)) return
        if (!tab.performClick()) selectTab(index)
        if (wasSelected && tabs.getOrNull(index) === tab) {
            lastTappedTab = tab
            lastTapTime = now
        }
    }

    private fun scheduleAlign() {
        if (alignScheduled) return
        val tabLayout = nativeTabLayout ?: return
        alignScheduled = true
        tabLayout.post {
            if (nativeTabLayout !== tabLayout) return@post
            alignScheduled = false
            alignNativeTabLayout()
        }
    }

    private fun alignNativeTabLayout() {
        val tabLayout = nativeTabLayout ?: return
        if (!tabLayout.isLaidOut) return
        val location = IntArray(2)
        var aligned = false
        tabs.forEachIndexed { index, tab ->
            val bounds = tabBadgeBounds[index] ?: return@forEachIndexed
            val badge = tab.badge ?: return@forEachIndexed
            if (!badge.isVisible || badge.width == 0 || badge.height == 0) return@forEachIndexed
            badge.getLocationInWindow(location)
            tab.tabView.translationX += (bounds.centerX() - location[0] - badge.width / 2f).roundToInt()
            val deltaY = (bounds.centerY() - location[1] - badge.height / 2f).roundToInt()
            if (aligned) {
                tab.tabView.translationY += deltaY
            } else {
                tabLayout.translationY += deltaY
                aligned = true
            }
        }
    }

    private fun dispatchDoubleTap(tab: NativeGlassTab, now: Long): Boolean {
        val listener = tab.doubleTapListener() ?: return false
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 0f, 0f, 0)
        try {
            listener.onDoubleTap(event)
            return true
        } finally {
            event.recycle()
        }
    }

    private fun hideView(view: View) {
        view.apply {
            isVisible = false
            if (tag != "MARKED") {
                viewTreeObserver.addOnGlobalLayoutListener {
                    if (isVisible) isVisible = false
                }
                tag = "MARKED"
            }
        }
    }

    private fun ensureComposeView(
        realParent: ViewGroup,
        owner: SplashLifecycleOwner,
        pageRootView: ViewGroup
    ) {
        val existingView = realParent.findViewWithTag<ComposeView>(VIEW_TAG)
        if (existingView != null) return

        val composeView = ComposeView(realParent.context).apply {
            tag = VIEW_TAG
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                LiquidGlassTabBarContent(
                    tabs = tabs,
                    currentTag = currentTabTag.value,
                    isDark = isDark,
                    badgeTexts = tabBadgeTexts,
                    pageRootView = pageRootView,
                    onTabSelected = ::selectTab,
                    onTabClick = ::clickTab,
                    onTapCancelled = { lastTappedTab = null },
                    onTabBadgeBounds = { index, bounds ->
                        if (tabBadgeBounds[index] != bounds) {
                            tabBadgeBounds[index] = bounds
                            scheduleAlign()
                        }
                    }
                )
            }
        }

        realParent.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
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
