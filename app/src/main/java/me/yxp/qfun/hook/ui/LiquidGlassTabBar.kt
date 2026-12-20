package me.yxp.qfun.hook.ui

import android.graphics.RectF
import android.os.SystemClock
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ancestors
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tencent.mobileqq.activity.SplashActivity
import com.tencent.mobileqq.app.BaseActivity
import com.tencent.mobileqq.app.FrameFragment
import com.tencent.mobileqq.quibadge.QUIBadge
import com.tencent.mobileqq.tab.TabFrameLayout
import com.tencent.mobileqq.widget.QQTabLayout
import com.tencent.qui.quiblurview.QQBlurViewWrapper
import me.yxp.qfun.annotation.HookCategory
import me.yxp.qfun.annotation.HookItemAnnotation
import me.yxp.qfun.hook.base.BaseSwitchHookItem
import me.yxp.qfun.utils.dexkit.DexKitTask
import me.yxp.qfun.utils.hook.hookAfter
import me.yxp.qfun.utils.hook.hookBefore
import me.yxp.qfun.utils.hook.returnConstant
import me.yxp.qfun.utils.reflect.callMethod
import me.yxp.qfun.utils.reflect.findField
import me.yxp.qfun.utils.reflect.findMethod
import me.yxp.qfun.utils.reflect.findMethodOrNull
import me.yxp.qfun.utils.reflect.getObjectByType
import me.yxp.qfun.utils.reflect.getObjectOrNull
import me.yxp.qfun.utils.reflect.toClass
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.base.BaseMatcher
import java.util.Collections
import java.util.IdentityHashMap
import java.lang.reflect.Method

@HookItemAnnotation(
    "液态玻璃导航栏",
    "用 Compose 液态玻璃导航栏替换 QQ 原生底部导航栏",
    HookCategory.OTHER
)
object LiquidGlassTabBar : BaseSwitchHookItem(), DexKitTask {

    override val isNeedRestart = true

    private const val VIEW_TAG = "QFun_LiquidGlassTabBar"

    private const val BADGE_NUM_RED = 2
    private const val BADGE_TEXT_RED = 4
    private const val CONVERSATION_TAG = "com.tencent.mobileqq.activity.home.Conversation"

    private var lifecycleOwner: SplashLifecycleOwner? = null
    private var nativeTabLayout: QQTabLayout? = null
    private val tabTags = mutableStateListOf<String>()
    private val currentTabTag = mutableStateOf("")
    private val tabBadgeTexts = mutableStateMapOf<Int, String>()
    private val tabBadgeBounds = HashMap<Int, RectF>()
    private val managedTabLayouts: MutableSet<QQTabLayout> =
        Collections.newSetFromMap(IdentityHashMap())
    private val watchedBadges: MutableSet<View> =
        Collections.newSetFromMap(IdentityHashMap())
    private var alignScheduled = false

    private val lifecycleEvents = mapOf(
        "doOnCreate" to Lifecycle.Event.ON_CREATE,
        "doOnStart" to Lifecycle.Event.ON_START,
        "doOnResume" to Lifecycle.Event.ON_RESUME,
        "doOnPause" to Lifecycle.Event.ON_PAUSE,
        "doOnStop" to Lifecycle.Event.ON_STOP,
        "doOnDestroy" to Lifecycle.Event.ON_DESTROY,
    )

    private lateinit var tabRebuildMethod: Method
    private lateinit var onTabChangedMethod: Method
    private lateinit var initTabLayoutSwitch: Method
    private lateinit var needShowTabHostDivider: Method

    private val lifecycleMethods = mutableListOf<Pair<Method, Lifecycle.Event>>()

    override fun onInit(): Boolean {
        tabRebuildMethod = TabFrameLayout::class.java.findMethod {
            returnType = void
            paramTypes(int)
        }
        onTabChangedMethod = FrameFragment::class.java
            .getDeclaredMethod("onTabChanged", String::class.java)

        val baseActivityClass = BaseActivity::class.java
        lifecycleEvents.forEach { (methodName, event) ->
            lifecycleMethods += baseActivityClass.findMethod { name = methodName } to event
        }

        needShowTabHostDivider = requireMethod("needShowTabHostDivider")
        initTabLayoutSwitch = requireMethod("initTabLayoutSwitch")
        return super.onInit()
    }

    override fun onHook() {
        hookLifecycle()
        hookTabRebuild()
        hookTabChanged()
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

    private fun hookLifecycle() {
        lifecycleMethods.forEach { (hookMethod, event) ->
            hookMethod.hookAfter(this) { param ->
                val activity = param.thisObject as? SplashActivity ?: return@hookAfter

                when (event) {
                    Lifecycle.Event.ON_CREATE -> {
                        nativeTabLayout = null
                        tabTags.clear()
                        tabBadgeTexts.clear()
                        clearGeometry()
                        currentTabTag.value = ""
                        lifecycleOwner = SplashLifecycleOwner(activity).also {
                            it.handle(Lifecycle.Event.ON_CREATE)
                        }
                    }

                    Lifecycle.Event.ON_DESTROY -> {
                        lifecycleOwner?.handle(Lifecycle.Event.ON_DESTROY)
                        lifecycleOwner = null
                        nativeTabLayout = null
                        tabTags.clear()
                        tabBadgeTexts.clear()
                        clearGeometry()
                        resetOverlayState()
                    }

                    else -> lifecycleOwner?.handle(event)
                }
            }
        }
    }

    private fun hookTabRebuild() {
        tabRebuildMethod.hookAfter(this) { param ->
            val tabFrameLayout = param.thisObject as TabFrameLayout
            val owner = lifecycleOwner ?: return@hookAfter

            val tabLayout = tabFrameLayout.getObjectByType<QQTabLayout>()
            nativeTabLayout = tabLayout

            val dragFrameLayout = tabLayout.parent as ViewGroup
            val pageRootView = tabFrameLayout.parent.parent as ViewGroup

            dragFrameLayout.children
                .filterIsInstance<QQBlurViewWrapper>()
                .forEach { hideView(it) }

            val viewPagerAdapter = tabFrameLayout.getObjectByType(
                $$"androidx.recyclerview.widget.RecyclerView$Adapter".toClass
            )
            val tabSpecList = viewPagerAdapter.getObjectByType<ArrayList<*>>()

            val tags = tabSpecList.mapNotNull { it.callMethod("getTag") as? String }
            if (tags.isEmpty()) return@hookAfter

            tabTags.clear()
            tabTags.addAll(tags)
            tabBadgeTexts.clear()
            clearGeometry()

            currentTabTag.value = tabLayout.currentTabTag

            prepareNativeTabOverlay(tabLayout)
            ensureComposeView(dragFrameLayout, owner, pageRootView)
            dragFrameLayout.bringChildToFront(tabLayout)
            scheduleAlign()
        }
    }

    private fun hookTabChanged() {
        onTabChangedMethod.hookAfter(this) { param ->
            currentTabTag.value = param.args[0] as String
        }
    }

    private fun hookQuiBadge() {
        val badgeClass = QUIBadge::class.java
        badgeClass.getDeclaredMethod("setPaintColorAndValidate")
            .hookAfter(this) { syncBadge(it.thisObject as QUIBadge) }
        badgeClass.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType)
            .hookAfter(this) { syncBadge(it.thisObject as QUIBadge) }
    }

    private fun syncBadge(badge: QUIBadge) {
        val index = badge.findTabIndex() ?: return
        if (!badge.isVisible) {
            tabBadgeTexts.remove(index)
            tabBadgeBounds.remove(index)
            scheduleAlign()
            return
        }
        when (badge.getObjectOrNull("mViewType") as Int) {
            BADGE_NUM_RED -> {
                val num = badge.getObjectOrNull("mNum") as Int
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
                    if (param.thisObject in managedTabLayouts) param.result = false
                }
            }
            type = current.superclass
        }
    }

    private fun prepareNativeTabOverlay(tabLayout: QQTabLayout) {
        managedTabLayouts += tabLayout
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

        val allViews = ArrayList<View>()
        collectViews(tabLayout, allViews)
        val badgeAncestors: MutableSet<View> = Collections.newSetFromMap(IdentityHashMap())
        allViews.filterIsInstance<QUIBadge>().forEach { badge ->
            var parent = badge.parent
            while (parent is View) {
                badgeAncestors += parent
                if (parent === tabLayout) break
                parent = parent.parent
            }
            if (watchedBadges.add(badge)) {
                badge.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scheduleAlign() }
            }
        }
        allViews.forEach { view ->
            if (view === tabLayout || view is QUIBadge) return@forEach
            view.isClickable = false
            view.isLongClickable = false
            view.isFocusable = false
            view.isFocusableInTouchMode = false
            if (view !in badgeAncestors) view.visibility = View.INVISIBLE
        }

        val tabStrip = tabLayout.getChildAt(0) as? ViewGroup ?: return
        tabStrip.children.forEachIndexed { index, tabView ->
            val badge = findFirstBadge(tabView) ?: return@forEachIndexed
            val clickTarget = badge.parent as? View ?: return@forEachIndexed
            if (!clickTarget.hasOnClickListeners()) {
                clickTarget.setOnClickListener { selectTab(index) }
            }
            clickTarget.isClickable = false
        }
        if (tabLayout.isLaidOut) scheduleAlign()
    }

    private fun hookTabIconTouch() {
        val iconClass = runCatching {
            "com.tencent.mobileqq.widget.TabDragAnimationView".toClass
        }.getOrNull() ?: return
        iconClass.findMethodOrNull {
            name = "onTouchEvent"
            paramTypes(MotionEvent::class.java)
            returnType = Boolean::class.javaPrimitiveType
        }?.hookBefore(this) { param ->
            val view = param.thisObject as? View ?: return@hookBefore
            var parent = view.parent
            while (parent is View) {
                if (managedTabLayouts.any { it === parent }) {
                    param.result = false
                    return@hookBefore
                }
                parent = parent.parent
            }
        }
    }

    private fun clearGeometry() {
        tabBadgeBounds.clear()
        alignScheduled = false
    }

    private fun resetOverlayState() {
        managedTabLayouts.clear()
        watchedBadges.clear()
    }

    private fun collectViews(view: View, out: MutableList<View>) {
        out += view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) collectViews(view.getChildAt(index), out)
        }
    }

    private fun findFirstBadge(view: View): QUIBadge? {
        if (view is QUIBadge) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findFirstBadge(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun selectTab(index: Int) {
        val tag = tabTags.getOrNull(index) ?: return
        currentTabTag.value = tag
        nativeTabLayout?.setCurrentTab(index)
    }

    private fun scheduleAlign() {
        if (alignScheduled) return
        val tabLayout = nativeTabLayout ?: return
        alignScheduled = true
        tabLayout.post {
            alignScheduled = false
            alignNativeTabLayout()
        }
    }

    private fun alignNativeTabLayout() {
        val tabLayout = nativeTabLayout ?: return
        if (!tabLayout.isLaidOut) return
        val count = tabTags.size
        if (count <= 0) return
        val tabStrip = tabLayout.getChildAt(0) as? ViewGroup ?: return
        if (tabStrip.childCount < count) return

        val anchorIndex = tabTags.indexOf(CONVERSATION_TAG).takeIf { it >= 0 } ?: 0
        val anchorBadge = tabBadgeBounds[anchorIndex] ?: return
        val composeCenterX = (anchorBadge.left + anchorBadge.right) / 2f
        val composeCenterY = (anchorBadge.top + anchorBadge.bottom) / 2f
        val previousTranslationX = tabLayout.translationX
        val previousTranslationY = tabLayout.translationY
        var aligned = false
        try {
            tabLayout.translationX = 0f
            tabLayout.translationY = 0f

            val layoutLocation = IntArray(2)
            tabLayout.getLocationInWindow(layoutLocation)
            val viewLocation = IntArray(2)
            val anchorTab = tabStrip.getChildAt(anchorIndex)
            if (anchorTab.width <= 0) return
            anchorTab.getLocationInWindow(viewLocation)

            val badge = findFirstBadge(tabStrip.getChildAt(anchorIndex)) ?: return
            if (badge.width <= 0 || badge.height <= 0) return
            badge.getLocationInWindow(viewLocation)
            val nativeBadgeCenterX = viewLocation[0] - layoutLocation[0] + badge.width / 2f
            val nativeBadgeCenterY = viewLocation[1] - layoutLocation[1] + badge.height / 2f

            val translationX = composeCenterX - layoutLocation[0] - nativeBadgeCenterX
            val translationY = composeCenterY - layoutLocation[1] - nativeBadgeCenterY

            tabLayout.translationX = translationX
            tabLayout.translationY = translationY
            aligned = true
        } finally {
            if (!aligned) {
                tabLayout.translationX = previousTranslationX
                tabLayout.translationY = previousTranslationY
            }
        }
    }

    private fun triggerNativeDoubleTap(index: Int) {
        val tabLayout = nativeTabLayout ?: return
        val tabStrip = tabLayout.getChildAt(0) as? ViewGroup ?: return
        val badge = findFirstBadge(tabStrip.getChildAt(index)) ?: return
        val listener =
            badge.getObjectOrNull("mOnDoubleTapListener") as? GestureDetector.OnDoubleTapListener
                ?: return
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 0f, 0f, 0)
        try {
            listener.onDoubleTap(event)
        } finally {
            event.recycle()
        }
    }

    private fun QUIBadge.findTabIndex(): Int? {
        val layout = nativeTabLayout ?: return null
        val tabStrip = layout.getChildAt(0) as? ViewGroup ?: return null
        return tabStrip.children.indexOfFirst { tabView -> ancestors.any { it === tabView } }
            .takeIf { it >= 0 }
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
                    tabTags = tabTags,
                    currentTag = currentTabTag.value,
                    badgeTexts = tabBadgeTexts,
                    pageRootView = pageRootView,
                    onTabSelected = { index, tag ->
                        currentTabTag.value = tag
                        nativeTabLayout?.setCurrentTab(index)
                    },
                    onTabDoubleTap = { index -> triggerNativeDoubleTap(index) },
                    onTabBadgeBounds = { index, bounds ->
                        val current = tabBadgeBounds[index]
                        if (current == null || bounds.top > current.top) {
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
