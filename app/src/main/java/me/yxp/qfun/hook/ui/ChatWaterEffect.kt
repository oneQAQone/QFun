package me.yxp.qfun.hook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import me.yxp.qfun.utils.ui.ThemeHelper
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

private const val SEND_DURATION = 1.4f
private const val VEIL_FADE_OUT_START = 0.78f
private const val LIGHT_END = 0.65f
private const val LIGHT_FADE_IN_END = 0.1f

private fun easeOut(x: Float): Float = 1f - (1f - x.coerceIn(0f, 1f)).pow(4)

private fun whiteWithAlpha(alpha: Float): Int =
    Color.argb((alpha * 255f).toInt().coerceIn(0, 255), 255, 255, 255)

private fun createLightBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val radius = bitmap.width / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            radius,
            radius,
            radius,
            intArrayOf(whiteWithAlpha(0.95f), whiteWithAlpha(0.45f), whiteWithAlpha(0f)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    Canvas(bitmap).drawCircle(radius, radius, radius, paint)
    return bitmap
}

internal class ChatWaterEffect private constructor(private val list: View) {

    private val density = list.resources.displayMetrics.density
    private val choreographer = Choreographer.getInstance()
    private val surface = WaterSurface()
    private val touchSlop = ViewConfiguration.get(list.context).scaledTouchSlop.toFloat()
    private val overlay = SendOverlay()

    private val touchShader = RuntimeShader(
        """
        uniform shader content;
        uniform shader heights;
        uniform float cell;
        uniform float density;
        float surface(float2 at) {
            return (heights.eval(at / cell + 0.5).a - 0.5) * 2.0;
        }
        half4 main(float2 position) {
            float2 dx = float2(cell, 0.0);
            float2 dy = float2(0.0, cell);
            float2 g = 0.5 * float2(surface(position + dx) - surface(position - dx),
                                    surface(position + dy) - surface(position - dy));
            float2 shift = -g * 1.8 * cell;
            float len = length(shift);
            float most = 3.0 * density;
            if (len > most) shift *= most / len;
            half4 color = content.eval(floor(position) + 0.5 + shift);
            float light = clamp((g.x * 0.6 + g.y * 0.8) * 5.0, -1.0, 1.0);
            half a = half(0.07 * abs(light));
            half4 tint = light > 0.0 ? half4(0.0, 0.0, 0.0, 1.0) : half4(1.0, 1.0, 1.0, 1.0);
            return color * (1.0 - a) + tint * a;
        }
        """
    )

    private val sendShader = RuntimeShader(
        """
        uniform shader content;
        uniform float2 origin;
        uniform float time;
        uniform float amplitude;
        uniform float frequency;
        uniform float decay;
        uniform float speed;
        half4 main(float2 position) {
            float2 away = position - origin;
            float reach = length(away);
            float t = max(0.0, time - reach / speed);
            float swing = amplitude * sin(frequency * t) * exp(-decay * t);
            float2 along = reach > 0.5 ? away / reach : float2(0.0);
            half4 color = content.eval(position + swing * along);
            color.rgb *= half(1.0 + 0.12 * sin(frequency * t) * exp(-decay * t));
            return color;
        }
        """
    ).apply {
        setFloatUniform("frequency", 34f)
        setFloatUniform("decay", 5.5f)
        setFloatUniform("speed", 1800f * density)
    }

    private var downX = 0f
    private var downY = 0f
    private var activePointer = -1
    private var sliding = false

    private var sendActive = false
    private var sendStartNanos = 0L
    private var sendTime = 0f
    private var sendOriginX = 0f
    private var sendOriginY = 0f
    private var overlayHost: View? = null

    private var effectApplied = false
    private var animating = false

    private val frameCallback: Choreographer.FrameCallback = Choreographer.FrameCallback { nanos ->
        if (!isVisible()) {
            stop()
            animating = false
            return@FrameCallback
        }
        val running = tickTouch(nanos) or tickSend(nanos)
        refreshEffect()
        if (running) choreographer.postFrameCallback(frameCallback) else animating = false
    }

    init {
        list.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}

            override fun onViewDetachedFromWindow(v: View) {
                stop()
            }
        })
    }

    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                activePointer = event.getPointerId(0)
                sliding = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (activePointer == -1) return
                val index = event.findPointerIndex(activePointer)
                if (index < 0) return
                val x = event.getX(index)
                val y = event.getY(index)
                if (!sliding) {
                    if (hypot(x - downX, y - downY) < touchSlop) return
                    sliding = true
                    surface.cover(list.width / density, list.height / density)
                    surface.down(downX / density, downY / density)
                }
                surface.slide(x / density, y / density)
                ensureAnimating()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finishTouch()

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointer) finishTouch()
            }
        }
    }

    fun fireSend() {
        if (!isVisible()) return
        val parent = list.parent as? View ?: return
        sendOriginX = list.width / 2f
        sendOriginY = list.height.toFloat()
        sendTime = 0f
        sendStartNanos = 0L
        sendActive = true
        overlay.time = 0f
        overlay.dark = runCatching { ThemeHelper.isNightMode() }.getOrDefault(true)
        if (!overlay.dark) {
            if (overlayHost == null) {
                parent.overlay.add(overlay)
                overlayHost = parent
            }
            syncOverlayBounds()
        }
        ensureAnimating()
    }

    private fun finishTouch() {
        if (sliding) surface.lift()
        sliding = false
        activePointer = -1
    }

    private fun ensureAnimating() {
        if (animating || !isVisible()) return
        animating = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun tickTouch(nanos: Long): Boolean {
        if (!surface.moving) return false
        surface.tick(nanos)
        return surface.moving
    }

    private fun tickSend(nanos: Long): Boolean {
        if (!sendActive) return false
        if (sendStartNanos == 0L) sendStartNanos = nanos
        val elapsed = (nanos - sendStartNanos) / 1e9f
        if (elapsed >= SEND_DURATION) {
            sendActive = false
            sendTime = 0f
            hideOverlay()
            return false
        }
        sendTime = elapsed
        if (!overlay.dark) {
            overlay.time = elapsed
            syncOverlayBounds()
            overlay.invalidateSelf()
        }
        return true
    }

    private fun isVisible(): Boolean =
        list.isAttachedToWindow && list.isShown && list.windowVisibility == View.VISIBLE &&
            list.width > 0 && list.height > 0

    private fun stop() {
        sendActive = false
        sendStartNanos = 0L
        sendTime = 0f
        sliding = false
        activePointer = -1
        surface.reset()
        hideOverlay()
        list.setRenderEffect(null)
        effectApplied = false
    }

    private fun hideOverlay() {
        overlayHost?.overlay?.remove(overlay)
        overlayHost = null
    }

    private fun syncOverlayBounds() {
        overlay.setBounds(
            list.x.toInt(),
            list.y.toInt(),
            list.x.toInt() + list.width,
            list.y.toInt() + list.height
        )
    }

    private fun refreshEffect() {
        val effect = when {
            sendActive && sendTime < 0.9f -> {
                sendShader.setFloatUniform("origin", sendOriginX, sendOriginY)
                sendShader.setFloatUniform("time", sendTime)
                sendShader.setFloatUniform(
                    "amplitude",
                    14f * density * ((0.9f - sendTime) / 0.18f).coerceIn(0f, 1f)
                )
                RenderEffect.createRuntimeShaderEffect(sendShader, "content")
            }

            surface.moving -> surface.surface?.let { heights ->
                touchShader.setInputShader("heights", heights)
                touchShader.setFloatUniform("cell", WaterSurface.CELL * density)
                touchShader.setFloatUniform("density", density)
                RenderEffect.createRuntimeShaderEffect(touchShader, "content")
            }

            else -> null
        }
        if (effect != null || effectApplied) {
            list.setRenderEffect(effect)
            effectApplied = effect != null
        }
    }

    private inner class SendOverlay : Drawable() {

        var time = 0f
        var dark = false

        private val veilPaint = Paint().apply { color = Color.BLACK }
        private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        private val lightRect = RectF()

        override fun draw(canvas: Canvas) {
            val t = time
            if (dark || t <= 0f || t >= SEND_DURATION || list.parent == null) return
            val ox = list.x
            val oy = list.y
            val w = list.width.toFloat()
            val h = list.height.toFloat()
            if (w <= 0f || h <= 0f) return
            drawVeil(canvas, ox, oy, w, h, t)
            if (t < LIGHT_END) drawLight(canvas, ox, oy, w, h, t)
        }

        private fun drawVeil(canvas: Canvas, ox: Float, oy: Float, w: Float, h: Float, t: Float) {
            val veil = when {
                t < 0.18f -> easeOut(t / 0.18f)
                t < VEIL_FADE_OUT_START -> 1f
                else -> 1f - easeOut((t - VEIL_FADE_OUT_START) / 0.6f)
            }
            veilPaint.alpha = (veil * 0.09f * 255f).toInt().coerceIn(0, 255)
            canvas.drawRect(ox, oy, ox + w, oy + h, veilPaint)
        }

        private fun drawLight(canvas: Canvas, ox: Float, oy: Float, w: Float, h: Float, t: Float) {
            val alpha = if (t < LIGHT_FADE_IN_END) easeOut(t / LIGHT_FADE_IN_END)
            else 1f - easeOut((t - LIGHT_FADE_IN_END) / 0.55f)
            val grow = easeOut(t / LIGHT_END)
            val scale = 0.55f + 0.6f * grow
            val width = max(w, 320f * density) * 1.3f * scale
            val height = 420f * density * scale
            val cx = ox + w / 2f
            val cy = oy + h - 90f * density * grow
            lightPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
            lightRect.set(cx - width / 2f, cy - height / 2f, cx + width / 2f, cy + height / 2f)
            canvas.drawBitmap(lightBitmap, null, lightRect, lightPaint)
        }

        override fun setAlpha(alpha: Int) {}

        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        private val lightBitmap by lazy { createLightBitmap() }
        private val effects = WeakHashMap<View, WeakReference<ChatWaterEffect>>()

        fun install(list: View): ChatWaterEffect {
            effects[list]?.get()?.let { return it }
            return ChatWaterEffect(list).also { effects[list] = WeakReference(it) }
        }

        fun active(): ChatWaterEffect? =
            effects.values.firstNotNullOfOrNull { it.get()?.takeIf { effect -> effect.isVisible() } }
    }
}
