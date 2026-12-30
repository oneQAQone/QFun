package me.yxp.qfun.ui.host

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop

internal fun computeHostBackdropOffset(
    dialogOriginX: Float,
    dialogOriginY: Float,
    nodeInDialogX: Float,
    nodeInDialogY: Float,
    hostOriginX: Float,
    hostOriginY: Float
): Offset = Offset(
    x = (dialogOriginX + nodeInDialogX) - hostOriginX,
    y = (dialogOriginY + nodeInDialogY) - hostOriginY
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Event-driven, double-buffered GPU PixelCopy backdrop controller for QQ/TIM host dialogs.
 * - Captures at 0.35x resolution on a background HandlerThread, throttled to ~20fps.
 * - Hooks ViewTreeObserver.OnDrawListener so idle screens incur zero CPU/GPU capture cost,
 *   while incoming messages/GIFs/animations update the refracted glass automatically.
 * - Reads [frameVersion] exclusively inside DrawScope so updates invalidate drawing without
 *   triggering Compose recomposition or relayout.
 */
internal class HostWindowBackdropController(
    private val context: Context,
    private val dialogOriginProvider: () -> Offset,
    private val onFirstFrameReady: (Backdrop?) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var copyThread: HandlerThread? = null
    private var copyHandler: Handler? = null

    private var frontBitmap: Bitmap? = null
    private var backBitmap: Bitmap? = null
    private var frontImageBitmap: ImageBitmap? = null
    private var frameVersion by mutableIntStateOf(0)

    private var hostOriginX = 0f
    private var hostOriginY = 0f
    private var hostWidthPx = 0
    private var hostHeightPx = 0

    private var isStarted = false
    private var isPaused = false
    private var isDisposed = false
    private var isInFlight = false
    private var isDirty = false
    private var isCaptureScheduled = false
    private var firstFrameDelivered = false
    private var lastCaptureAtMs = 0L

    private var observedDecor: View? = null
    private val locBuffer = IntArray(2)

    private val drawListener = ViewTreeObserver.OnDrawListener {
        if (isDisposed || isPaused) return@OnDrawListener
        isDirty = true
        scheduleCapture()
    }

    private val captureRunnable = Runnable {
        isCaptureScheduled = false
        if (isDisposed || isPaused) return@Runnable
        if (!isInFlight && isDirty) {
            requestCapture()
        }
    }

    val backdrop: Backdrop = object : Backdrop {
        override val isCoordinatesDependent: Boolean = true

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?
        ) {
            // Read frameVersion strictly in draw phase for recomposition-free invalidation.
            if (frameVersion <= 0) return
            val image = frontImageBitmap ?: return
            val coords = coordinates ?: return
            val posInDialog = coords.positionInWindow()
            val dialogOrigin = dialogOriginProvider()
            val offset = computeHostBackdropOffset(
                dialogOriginX = dialogOrigin.x,
                dialogOriginY = dialogOrigin.y,
                nodeInDialogX = posInDialog.x,
                nodeInDialogY = posInDialog.y,
                hostOriginX = hostOriginX,
                hostOriginY = hostOriginY
            )
            withTransform({
                translate(-offset.x, -offset.y)
            }) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(hostWidthPx, hostHeightPx),
                    filterQuality = FilterQuality.Low
                )
            }
        }
    }

    fun start() {
        if (isStarted || isDisposed) return
        isStarted = true
        isPaused = false

        val activity = context.findActivity()
        val decor = activity?.window?.decorView
        if (activity == null || activity.isFinishing || activity.isDestroyed || decor == null) {
            deliverFirstFrame(null)
            return
        }

        val thread = HandlerThread("QFunHostBackdrop").apply { start() }
        copyThread = thread
        copyHandler = Handler(thread.looper)

        observedDecor = decor
        if (decor.viewTreeObserver.isAlive) {
            decor.viewTreeObserver.addOnDrawListener(drawListener)
        }

        isDirty = true
        requestCapture()
    }

    /**
     * Stops scheduling new PixelCopy captures while keeping [frontImageBitmap] alive so exit
     * animations do not flash to fallback surfaces.
     */
    fun pauseUpdates() {
        if (isPaused) return
        isPaused = true
        isDirty = false
        mainHandler.removeCallbacks(captureRunnable)
        isCaptureScheduled = false
        detachDrawListener()
    }

    fun dispose() {
        if (isDisposed) return
        isDisposed = true
        pauseUpdates()
        frontImageBitmap = null
        frameVersion = 0

        copyThread?.quitSafely()
        copyThread = null
        copyHandler = null

        if (!isInFlight) {
            recycleBitmapsDeferred()
        }
    }

    private fun detachDrawListener() {
        val decor = observedDecor
        observedDecor = null
        if (decor != null && decor.viewTreeObserver.isAlive) {
            try {
                decor.viewTreeObserver.removeOnDrawListener(drawListener)
            } catch (_: Exception) {
            }
        }
    }

    private fun scheduleCapture() {
        if (isDisposed || isPaused || isCaptureScheduled || isInFlight) return
        val elapsed = SystemClock.uptimeMillis() - lastCaptureAtMs
        val delayMs = (MIN_REFRESH_INTERVAL_MS - elapsed).coerceAtLeast(0L)
        isCaptureScheduled = true
        mainHandler.postDelayed(captureRunnable, delayMs)
    }

    private fun requestCapture() {
        if (isDisposed || isPaused || isInFlight) return
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            deliverFirstFrame(null)
            pauseUpdates()
            return
        }
        val hostWindow = activity.window
        val decor = hostWindow?.decorView
        val handler = copyHandler
        if (hostWindow == null || decor == null || handler == null || decor.width <= 0 || decor.height <= 0) {
            if (!firstFrameDelivered) deliverFirstFrame(null)
            return
        }

        decor.getLocationOnScreen(locBuffer)
        val curOriginX = locBuffer[0].toFloat()
        val curOriginY = locBuffer[1].toFloat()
        val curHostW = decor.width
        val curHostH = decor.height
        val targetW = (curHostW * SAMPLE_SCALE).toInt().coerceAtLeast(1)
        val targetH = (curHostH * SAMPLE_SCALE).toInt().coerceAtLeast(1)

        val targetBitmap = ensureBackBitmap(targetW, targetH)
        if (targetBitmap == null) {
            if (!firstFrameDelivered) deliverFirstFrame(null)
            return
        }

        isDirty = false
        isInFlight = true
        lastCaptureAtMs = SystemClock.uptimeMillis()

        try {
            PixelCopy.request(
                hostWindow,
                targetBitmap,
                { result ->
                    mainHandler.post {
                        onCopyCompleted(
                            result = result,
                            copiedBitmap = targetBitmap,
                            originX = curOriginX,
                            originY = curOriginY,
                            hostW = curHostW,
                            hostH = curHostH
                        )
                    }
                },
                handler
            )
        } catch (_: Exception) {
            isInFlight = false
            if (!firstFrameDelivered) deliverFirstFrame(null)
            if (isDisposed) {
                recycleBitmapsDeferred()
            }
        }
    }

    private fun onCopyCompleted(
        result: Int,
        copiedBitmap: Bitmap,
        originX: Float,
        originY: Float,
        hostW: Int,
        hostH: Int
    ) {
        isInFlight = false
        if (isDisposed) {
            recycleBitmapsDeferred()
            return
        }

        if (result == PixelCopy.SUCCESS && !copiedBitmap.isRecycled) {
            // Swap front/back ping-pong buffers without mutating the currently displayed bitmap.
            val previousFront = frontBitmap
            frontBitmap = copiedBitmap
            backBitmap = previousFront
            frontImageBitmap = copiedBitmap.asImageBitmap()
            hostOriginX = originX
            hostOriginY = originY
            hostWidthPx = hostW
            hostHeightPx = hostH
            frameVersion += 1
            deliverFirstFrame(backdrop)
        } else if (!firstFrameDelivered) {
            deliverFirstFrame(null)
        }

        if (isDirty && !isPaused && !isDisposed) {
            scheduleCapture()
        }
    }

    private fun ensureBackBitmap(width: Int, height: Int): Bitmap? {
        val existing = backBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            return existing
        }
        if (existing != null && !existing.isRecycled) {
            try {
                existing.recycle()
            } catch (_: Exception) {
            }
        }
        backBitmap = null
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                backBitmap = it
            }
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun deliverFirstFrame(value: Backdrop?) {
        if (firstFrameDelivered) return
        firstFrameDelivered = true
        onFirstFrameReady(value)
    }

    private fun recycleBitmapsDeferred() {
        val frontToRecycle = frontBitmap
        val backToRecycle = backBitmap
        frontBitmap = null
        backBitmap = null
        if (frontToRecycle == null && backToRecycle == null) return
        // Post one frame cycle so Compose finishes any draw referencing the previous ImageBitmap.
        mainHandler.post {
            try {
                if (frontToRecycle != null && !frontToRecycle.isRecycled) frontToRecycle.recycle()
            } catch (_: Exception) {
            }
            try {
                if (backToRecycle != null && !backToRecycle.isRecycled) backToRecycle.recycle()
            } catch (_: Exception) {
            }
        }
    }

    private companion object {
        const val SAMPLE_SCALE = 0.35f
        const val MIN_REFRESH_INTERVAL_MS = 50L
    }
}
