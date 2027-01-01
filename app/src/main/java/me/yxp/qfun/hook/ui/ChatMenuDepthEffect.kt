package me.yxp.qfun.hook.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import androidx.core.view.children
import java.util.Collections
import java.util.WeakHashMap

internal object ChatMenuDepthEffect : View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {

    private const val MAX_BLUR_DP = 14f
    private const val DIMMED_BRIGHTNESS = 0.78f
    private const val SHOW_DURATION_MS = 220L
    private const val HIDE_DURATION_MS = 160L

    private val showInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val hideInterpolator = PathInterpolator(0.4f, 0f, 1f, 1f)
    private val visibleMenus: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val backgrounds = mutableSetOf<View>()

    private var activeTarget: View? = null
    private var progress = 0f
    private var animator: ValueAnimator? = null

    fun show(menu: View, row: View) {
        if (!row.isShown || row.windowVisibility != View.VISIBLE) return
        if (row !== activeTarget) {
            clearTarget()
            activeTarget = row
            row.addOnAttachStateChangeListener(this)
            row.viewTreeObserver.addOnGlobalLayoutListener(this)
            onGlobalLayout()
            if (activeTarget !== row) return
        }
        visibleMenus.add(menu)
        animateTo(row, 1f, SHOW_DURATION_MS, showInterpolator)
    }

    fun hide(menu: View) {
        if (!visibleMenus.remove(menu) || visibleMenus.isNotEmpty()) return
        animateTo(activeTarget ?: return, 0f, HIDE_DURATION_MS, hideInterpolator)
    }

    override fun onViewAttachedToWindow(v: View) = Unit

    override fun onViewDetachedFromWindow(v: View) {
        if (v === activeTarget) clearTarget()
    }

    override fun onGlobalLayout() {
        val row = activeTarget ?: return
        val siblings = mutableSetOf<View>()
        var branch = row
        while (branch.id != android.R.id.content) {
            val parent = branch.parent as? ViewGroup ?: return clearTarget()
            parent.children.filterTo(siblings) { it !== branch && it.visibility == View.VISIBLE }
            branch = parent
        }
        if (backgrounds == siblings) return
        for (view in backgrounds) if (view !in siblings) view.setRenderEffect(null)
        backgrounds.clear()
        backgrounds.addAll(siblings)
        if (progress > 0f) apply(row, progress)
    }

    private fun animateTo(target: View, goal: Float, duration: Long, interpolator: PathInterpolator) {
        stopAnimation()
        if (progress == goal) {
            if (goal <= 0f) clearTarget() else apply(target, goal)
            return
        }
        val running = ValueAnimator.ofFloat(progress, goal)
        running.duration = duration
        running.interpolator = interpolator
        running.addUpdateListener { animation ->
            if (animation !== animator) return@addUpdateListener
            apply(target, animation.animatedValue as Float)
        }
        running.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (animation !== animator) return
                animator = null
                if (goal <= 0f) clearTarget() else apply(target, goal)
            }
        })
        animator = running
        running.start()
    }

    private fun apply(target: View, value: Float) {
        progress = value.coerceIn(0f, 1f)
        if (progress <= 0f) {
            backgrounds.forEach { it.setRenderEffect(null) }
            return
        }
        val brightness = 1f - (1f - DIMMED_BRIGHTNESS) * progress
        val radius = MAX_BLUR_DP * target.resources.displayMetrics.density * progress
        val effect = RenderEffect.createChainEffect(
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setScale(brightness, brightness, brightness, 1f) })),
            RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        )
        backgrounds.forEach { it.setRenderEffect(effect) }
    }

    private fun stopAnimation() {
        val running = animator ?: return
        animator = null
        running.cancel()
    }

    private fun clearTarget() {
        val row = activeTarget ?: return
        stopAnimation()
        row.removeOnAttachStateChangeListener(this)
        row.viewTreeObserver.removeOnGlobalLayoutListener(this)
        apply(row, 0f)
        backgrounds.clear()
        visibleMenus.clear()
        activeTarget = null
    }

}
