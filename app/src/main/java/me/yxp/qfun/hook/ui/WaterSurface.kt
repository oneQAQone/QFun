package me.yxp.qfun.hook.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

internal class WaterSurface {

    private var cols = 0
    private var rows = 0
    private var height = FloatArray(0)
    private var before = FloatArray(0)
    private var after = FloatArray(0)
    private var pixels: ByteBuffer = ByteBuffer.allocate(0)
    private var bitmap: Bitmap? = null
    private var fingerX = 0f
    private var fingerY = 0f
    private var hasFinger = false
    private var lastNanos = 0L
    private var lastPublishNanos = 0L
    private var owed = 0.0
    private var peak = 0f

    var surface: BitmapShader? = null
        private set

    var moving = false
        private set

    fun cover(widthDp: Float, heightDp: Float) {
        val c = ceil(widthDp / CELL).toInt() + 2
        val r = ceil(heightDp / CELL).toInt() + 2
        if ((c == cols && r == rows) || c <= 2 || r <= 2) return
        cols = c
        rows = r
        height = FloatArray(c * r)
        before = FloatArray(c * r)
        after = FloatArray(c * r)
        val b = Bitmap.createBitmap(c, r, Bitmap.Config.ARGB_8888)
        bitmap = b
        pixels = ByteBuffer.allocate(b.rowBytes * r)
        surface = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
        calm()
    }

    fun down(x: Float, y: Float) {
        fingerX = x
        fingerY = y
        hasFinger = true
    }

    fun slide(x: Float, y: Float) {
        if (hasFinger) press(fingerX, fingerY, x, y)
        fingerX = x
        fingerY = y
        if (!moving && cols > 0) {
            moving = true
            lastNanos = 0L
            lastPublishNanos = 0L
            owed = 0.0
        }
    }

    fun lift() {
        hasFinger = false
    }

    fun reset() {
        hasFinger = false
        calm()
    }

    private fun press(ax: Float, ay: Float, bx: Float, by: Float) {
        if (cols == 0) return
        val length = hypot(bx - ax, by - ay)
        if (length <= 0f) return
        val reach = ceil(3 * RADIUS / CELL).toInt()
        val n = max(1, ceil(length / 2).toInt())
        val depth = 0.0045f * length / n
        val spread = 1f / (2 * RADIUS * RADIUS)
        for (s in 1..n) {
            val f = s.toFloat() / n
            val cx = ax + (bx - ax) * f
            val cy = ay + (by - ay) * f
            val gx = (cx / CELL).toInt()
            val gy = (cy / CELL).toInt()
            for (y in max(1, gy - reach)..min(rows - 2, gy + reach + 1)) {
                val dy = y * CELL - cy
                for (x in max(1, gx - reach)..min(cols - 2, gx + reach + 1)) {
                    val dx = x * CELL - cx
                    height[y * cols + x] -= depth * exp(-(dx * dx + dy * dy) * spread)
                }
            }
        }
    }

    fun tick(nanos: Long) {
        owed += if (lastNanos == 0L) STEP else min(0.05, (nanos - lastNanos) / 1e9)
        lastNanos = nanos
        var steps = 0
        while (owed >= STEP && steps < MAX_STEPS) {
            step()
            owed -= STEP
            steps++
        }
        if (owed > STEP * MAX_STEPS) owed = STEP * MAX_STEPS
        if (peak < 0.004f) {
            calm()
        } else if (steps > 0 || lastPublishNanos == 0L) {
            lastPublishNanos = nanos
            publish()
        }
    }

    private fun step() {
        val c2 = (130f / RATE / CELL).pow(2)
        val keep = exp(-1.4f / RATE).toFloat()
        val h = height
        val p = before
        val n = after
        var top = 0f
        for (y in 1 until rows - 1) {
            for (x in 1 until cols - 1) {
                val i = y * cols + x
                val here = h[i]
                val around = h[i - 1] + h[i + 1] + h[i - cols] + h[i + cols] - 4 * here
                val v = (here + (here - p[i]) * keep + c2 * around) * keep
                n[i] = v
                top = max(top, abs(v))
            }
        }
        peak = top
        before = h
        height = n
        after = p
    }

    private fun publish() {
        val b = bitmap ?: return
        val row = b.rowBytes
        val buf = pixels
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                val v = (min(1f, max(0f, 0.5f + height[y * cols + x] * 0.5f)) * 255f + 0.5f).toInt()
                buf.put(y * row + x * 4 + 3, v.toByte())
            }
        }
        buf.rewind()
        b.copyPixelsFromBuffer(buf)
    }

    private fun calm() {
        height.fill(0f)
        before.fill(0f)
        after.fill(0f)
        peak = 0f
        lastPublishNanos = 0L
        moving = false
    }

    companion object {
        const val CELL = 6f
        private const val RATE = 120f
        private const val STEP = 1.0 / 120
        private const val MAX_STEPS = 4
        private const val RADIUS = 12f
    }
}
