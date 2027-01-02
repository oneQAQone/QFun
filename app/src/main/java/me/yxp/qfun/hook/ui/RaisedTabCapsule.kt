package me.yxp.qfun.hook.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.withSave
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

internal class RaisedTabCapsule(
    private val glass: View,
    private val source: TabBackdropSource,
    private val layer: GraphicsLayer,
    private val composeDensity: Density,
    private val direction: LayoutDirection
) : Drawable() {
    private val drawScope = CanvasDrawScope()
    private var host: View? = null
    private var pending = false
    private var recorded = false
    private var left = 0f
    private var top = 0f
    private var size = Size.Zero
    var raised by mutableStateOf(false)
        private set

    private val lift = Runnable {
        pending = false
        val parent = glass.parent as? View ?: return@Runnable
        if (!glass.isShown || !glass.isHardwareAccelerated || layer.isReleased) return@Runnable
        host = parent
        parent.overlay.add(this)
        raised = true
    }

    fun onPress(pressed: Boolean) {
        release()
        if (pressed) {
            pending = glass.postDelayed(lift, ViewConfiguration.getLongPressTimeout().toLong())
        }
    }

    fun release() {
        if (pending) glass.removeCallbacks(lift)
        pending = false
        raised = false
        recorded = false
        host?.overlay?.remove(this)
        host = null
    }

    fun place(x: Float, y: Float, layerSize: Size) {
        val parent = host ?: return
        left = x
        top = y
        size = layerSize
        recorded = true
        setBounds(0, glass.top, parent.width, glass.bottom)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (!recorded || source.recording || !canvas.isHardwareAccelerated || layer.isReleased) return
        canvas.withSave {
            translate(left, top)
            drawScope.draw(composeDensity, direction, ComposeCanvas(this), size) {
                drawLayer(layer)
            }
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
