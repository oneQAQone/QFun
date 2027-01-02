package me.yxp.qfun.hook.ui

import android.graphics.Canvas
import android.graphics.Rect
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.withSave
import androidx.core.view.children
import androidx.core.view.descendants
import com.tencent.mobileqq.quibadge.QUIBadge
import com.tencent.mobileqq.tab.TabFrameLayout
import com.tencent.mobileqq.widget.QQTabLayout
import com.tencent.qui.quiblurview.QQBlurViewWrapper
import me.yxp.qfun.utils.reflect.clazz
import me.yxp.qfun.utils.reflect.findFieldOrNull

internal class NativeTabOverlay(
    val frame: TabFrameLayout,
    private val tabLayout: QQTabLayout,
    private val strip: ViewGroup
) : View(tabLayout.context) {
    val glass = ComposeView(context)
    private val originalWidth = tabLayout.layoutParams.width
    private val originalTranslationX = tabLayout.translationX
    private val originalTranslationY = tabLayout.translationY
    private val wasSkippingTabDraw = tabLayout.willNotDraw()
    private var barBackground = tabLayout.background
    private var stripBackground = strip.background
    private val tabBounds = Rect()
    private var layoutDirty = true
    private var alignedTabY = 0f
    private val layoutViews = listOf(glass, tabLayout, strip) + strip.children
    private val layoutListener = OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) layoutDirty = true
    }
    private val icons = arrayOfNulls<View>(strip.childCount)
    private val badges = ArrayList<QUIBadge>()
    private val backgrounds = ArrayList<Pair<QQBlurViewWrapper, Int>>()
    private val touchSlopSquared = ViewConfiguration.get(context).scaledTouchSlop.let { it * it }
    private val location = IntArray(2)
    private var downX = 0f
    private var downY = 0f
    private var trackingTap = false
    private var trackingGlass = false
    private var clickTarget: View? = null
    private var tapDetector: GestureDetector? = null
    private var iconOffsetX = 0f
    private var iconOffsetY = 0f

    private companion object {
        val iconClass = "com.tencent.mobileqq.widget.TabDragAnimationView".clazz
        val doubleTapField = iconClass?.findFieldOrNull {
            type = GestureDetector.OnDoubleTapListener::class.java
            isStatic = false
        }
        val detectorField = iconClass?.findFieldOrNull {
            type = GestureDetector::class.java
            isStatic = false
        }
    }

    fun install(host: ViewGroup) {
        for (index in icons.indices) {
            val tab = strip.getChildAt(index) as? ViewGroup ?: continue
            for (view in tab.descendants) {
                if (view is QUIBadge) badges.add(view)
                if (icons[index] == null && iconClass?.isInstance(view) == true) {
                    icons[index] = view
                    view.addOnLayoutChangeListener(layoutListener)
                }
            }
        }
        for (child in host.children) {
            if (child !is QQBlurViewWrapper) continue
            val params = child.layoutParams as? FrameLayout.LayoutParams ?: continue
            if (params.height != ViewGroup.LayoutParams.MATCH_PARENT &&
                (params.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM
            ) {
                backgrounds.add(child to child.visibility)
            }
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        tabLayout.setWillNotDraw(true)
        clearBarBackground()
        host.addView(
            glass, host.indexOfChild(tabLayout),
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        host.addView(this, host.indexOfChild(tabLayout) + 1, FrameLayout.LayoutParams(0, 0))
        layoutViews.forEach { it.addOnLayoutChangeListener(layoutListener) }
    }

    fun remove() {
        layoutViews.forEach { it.removeOnLayoutChangeListener(layoutListener) }
        icons.forEach { it?.removeOnLayoutChangeListener(layoutListener) }
        (parent as? ViewGroup)?.removeView(this)
        (glass.parent as? ViewGroup)?.removeView(glass)
        if (tabLayout.layoutParams.width == tabBounds.width() && originalWidth != tabBounds.width()) {
            tabLayout.layoutParams = tabLayout.layoutParams.apply { width = originalWidth }
        }
        tabLayout.translationX = originalTranslationX
        tabLayout.translationY = originalTranslationY
        backgrounds.forEach { (view, visibility) -> view.visibility = visibility }
        tabLayout.setWillNotDraw(wasSkippingTabDraw)
        if (tabLayout.background == null) tabLayout.background = barBackground
        if (strip.background == null) strip.background = stripBackground
    }

    private fun clearBarBackground() {
        for (index in backgrounds.indices) {
            val background = backgrounds[index].first
            if (background.visibility == VISIBLE) background.visibility = GONE
        }
        tabLayout.background?.let {
            barBackground = it
            tabLayout.background = null
        }
        strip.background?.let {
            stripBackground = it
            strip.background = null
        }
    }

    fun setTabBounds(left: Int, top: Int, right: Int, bottom: Int) {
        if (tabBounds.left == left && tabBounds.top == top &&
            tabBounds.right == right && tabBounds.bottom == bottom
        ) return
        tabBounds.set(left, top, right, bottom)
        layoutDirty = true
        updateTabWidth(right - left)
    }

    private fun updateTabWidth(width: Int) {
        val params = tabLayout.layoutParams
        if (width > 0 && params.width != width) {
            params.width = width
            tabLayout.layoutParams = params
        }
    }

    fun prepareFrame() {
        clearBarBackground()
        if (!layoutDirty) {
            if (tabLayout.x != x) tabLayout.x = x
            if (tabLayout.y != alignedTabY) tabLayout.y = alignedTabY
            return
        }
        if (tabBounds.isEmpty || parent == null) return
        val tab = strip.getChildAt(0) ?: return
        val targetWidth = tabBounds.width()
        val targetHeight = maxOf(tabBounds.height(), tab.height)
        layoutDirty = false
        updateTabWidth(targetWidth)
        if (layoutParams.width != targetWidth || layoutParams.height != targetHeight) {
            layoutParams = FrameLayout.LayoutParams(targetWidth, targetHeight, Gravity.TOP or Gravity.LEFT)
        }
        val centerY = glass.top + tabBounds.exactCenterY()
        x = glass.left + tabBounds.left.toFloat()
        y = centerY - targetHeight / 2f
        tabLayout.x = x
        alignedTabY = centerY - strip.top - tab.top - tab.height / 2f
        tabLayout.y = alignedTabY
        icons.forEachIndexed { index, icon ->
            if (icon == null || icon.visibility != VISIBLE || !icon.isLaidOut || icon.isLayoutRequested) return@forEachIndexed
            if (icon.height > 0 || icon.measuredHeight > 0 || icon.layoutParams.height > 0) return@forEachIndexed
            val rowHeight = strip.getChildAt(index)?.height ?: return@forEachIndexed
            val fallback = if (rowHeight > 0) rowHeight else tabBounds.height()
            icon.layoutParams = icon.layoutParams.apply { height = fallback }
        }
    }

    fun drawLensContent(canvas: Canvas, left: Int, top: Int) {
        if (!tabLayout.isShown || tabLayout.width == 0 || tabLayout.height == 0) return
        tabLayout.getLocationInWindow(location)
        canvas.withSave {
            translate((location[0] - left - tabLayout.scrollX).toFloat(), (location[1] - top - tabLayout.scrollY).toFloat())
            tabLayout.draw(this)
        }
    }

    private fun hitsBadge(event: MotionEvent): Boolean {
        for (index in badges.indices) {
            val badge = badges[index]
            if (!badge.isShown) continue
            badge.getLocationOnScreen(location)
            val dx = event.rawX - location[0]
            val dy = event.rawY - location[1]
            if (dx >= 0 && dy >= 0 && dx < badge.width && dy < badge.height) return true
        }
        return false
    }

    private fun bindTap(event: MotionEvent) {
        tapDetector = null
        clickTarget = null
        val localX = event.x + x - tabLayout.x + tabLayout.scrollX - strip.x + strip.scrollX
        for (index in icons.indices) {
            val tab = strip.getChildAt(index) ?: continue
            if (localX < tab.x || localX >= tab.x + tab.width) continue
            if (!trackingGlass && !tab.isSelected) return
            val icon = icons[index]?.takeIf { it.isShown && it.isEnabled } ?: return
            val listenerField = doubleTapField ?: return
            if (listenerField.get(icon) != null) {
                tapDetector = detectorField?.get(icon) as? GestureDetector ?: return
                icon.getLocationOnScreen(location)
                iconOffsetX = event.rawX - event.x - location[0]
                iconOffsetY = event.rawY - event.y - location[1]
            } else {
                val item = icon.parent as? View
                clickTarget = item?.takeIf { it.hasOnClickListeners() } ?: tab
            }
            return
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!tabLayout.isShown || hitsBadge(event)) return false
            trackingGlass = dispatchTo(glass, event)
            bindTap(event)
            if (!trackingGlass && tapDetector == null && clickTarget == null) return false
            downX = event.x
            downY = event.y
            trackingTap = dispatchTap(event)
            return true
        }
        if (trackingTap) {
            val dx = event.x - downX
            val dy = event.y - downY
            val cancelled = event.pointerCount > 1 || dx * dx + dy * dy > touchSlopSquared
            val action = if (cancelled) MotionEvent.ACTION_CANCEL else event.action
            dispatchTap(event, action)
            if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
                trackingTap = false
                tapDetector = null
                clickTarget = null
            }
        }
        if (trackingGlass) dispatchTo(glass, event)
        return true
    }

    private fun dispatchTap(event: MotionEvent, action: Int = event.action): Boolean {
        clickTarget?.let { target ->
            if (action == MotionEvent.ACTION_UP && target.isShown && target.isEnabled &&
                event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
            ) target.performClick()
            return true
        }
        val detector = tapDetector ?: return dispatchTo(tabLayout, event, action)
        return withLocalEvent(event, action, iconOffsetX, iconOffsetY) {
            detector.onTouchEvent(it)
            true
        }
    }

    private fun dispatchTo(target: View, event: MotionEvent, action: Int = event.action): Boolean =
        withLocalEvent(event, action, x - target.x, y - target.y) { target.dispatchTouchEvent(it) }

    private inline fun withLocalEvent(
        event: MotionEvent,
        action: Int,
        offsetX: Float,
        offsetY: Float,
        dispatch: (MotionEvent) -> Boolean
    ): Boolean {
        val originalAction = event.action
        event.offsetLocation(offsetX, offsetY)
        if (action != originalAction) event.action = action
        try {
            return dispatch(event)
        } finally {
            if (event.action != originalAction) event.action = originalAction
            event.offsetLocation(-offsetX, -offsetY)
        }
    }
}
