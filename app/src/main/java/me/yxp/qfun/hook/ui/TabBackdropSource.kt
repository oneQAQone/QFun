package me.yxp.qfun.hook.ui

import android.graphics.Canvas
import android.graphics.Picture
import android.os.Build
import android.util.Log
import android.view.View

internal class TabBackdropSource(
    private val glass: View,
    private val tabs: View,
    private val touchLayer: View
) {
    private val picture = Picture()
    private val location = IntArray(2)
    private var ready = false
    private var retryAfter = 0L
    var recording = false
        private set

    fun capture(left: Int, top: Int, width: Int, height: Int, now: Long): Boolean {
        if (Build.VERSION.SDK_INT < 31 || !glass.isHardwareAccelerated) return false
        if (recording || now < retryAfter || !glass.isShown || width <= 0 || height <= 0) return false
        val root = glass.rootView
        if (root === glass || !root.isAttachedToWindow) return false
        root.getLocationInWindow(location)
        val tabVisibility = tabs.visibility
        val touchVisibility = touchLayer.visibility
        val glassVisibility = glass.visibility
        recording = true
        try {
            val canvas = picture.beginRecording(width, height)
            try {
                canvas.clipRect(0, 0, width, height)
                canvas.translate((location[0] - left).toFloat(), (location[1] - top).toFloat())
                glass.setTransitionVisibility(View.INVISIBLE)
                tabs.setTransitionVisibility(View.INVISIBLE)
                touchLayer.setTransitionVisibility(View.INVISIBLE)
                root.draw(canvas)
            } finally {
                touchLayer.setTransitionVisibility(touchVisibility)
                tabs.setTransitionVisibility(tabVisibility)
                glass.setTransitionVisibility(glassVisibility)
                picture.endRecording()
            }
            retryAfter = 0L
            ready = true
        } catch (error: RuntimeException) {
            if (retryAfter == 0L) Log.w("QFun", "Unable to record the tab background", error)
            retryAfter = now + 3000L
            ready = false
        } finally {
            recording = false
        }
        return true
    }

    fun draw(canvas: Canvas) {
        if (ready && !recording) canvas.drawPicture(picture)
    }
}
