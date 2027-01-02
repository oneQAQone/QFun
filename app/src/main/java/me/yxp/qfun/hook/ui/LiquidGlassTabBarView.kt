package me.yxp.qfun.hook.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import kotlin.math.roundToInt

private const val IDLE_FALLBACK_MS = 3000L
private const val MIN_CAPTURE_INTERVAL_MS = 32L

private class BackdropRefresh(private val anchor: View) {
    private var wakeScheduled = false
    private val wake = Runnable {
        wakeScheduled = false
        if (active && dirty) anchor.invalidate()
    }
    private var dirty = true
    private var active = true
    private var lastRefreshAt = 0L

    fun markDirty() {
        dirty = true
    }

    fun activate() {
        active = true
        markDirty()
    }

    fun deactivate() {
        if (wakeScheduled) anchor.removeCallbacks(wake)
        wakeScheduled = false
        active = false
    }

    fun consume(now: Long): Boolean {
        if (!active || Build.VERSION.SDK_INT < 31) return false
        val elapsed = now - lastRefreshAt
        if (!dirty && elapsed < IDLE_FALLBACK_MS) return false
        if (lastRefreshAt != 0L && elapsed < MIN_CAPTURE_INTERVAL_MS) {
            if (!wakeScheduled) {
                wakeScheduled = anchor.postDelayed(wake, MIN_CAPTURE_INTERVAL_MS - elapsed)
            }
            return false
        }
        dirty = false
        lastRefreshAt = now
        return true
    }
}

@Composable
internal fun LiquidGlassTabBarContent(
    tabCount: Int,
    selectedIndex: Int,
    isDark: Boolean,
    source: TabBackdropSource,
    nativeTabs: NativeTabOverlay,
    onTabSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    val anchor = nativeTabs.glass
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val tabInset = with(density) { 4.dp.roundToPx() }
    val layer = rememberGraphicsLayer()
    val capsule = remember(nativeTabs, density, direction, layer) {
        RaisedTabCapsule(anchor, source, layer, density, direction)
    }
    val refresh = remember(anchor, capsule) { BackdropRefresh(anchor) }
    LaunchedEffect(selectedIndex) { refresh.markDirty() }
    LaunchedEffect(isDark) {
        refresh.markDirty()
        anchor.invalidate()
    }
    var redrawTrigger by remember { mutableIntStateOf(0) }
    val capsuleLoc = remember { IntArray(4) }
    val baseBackdrop = rememberLayerBackdrop {
        drawIntoCanvas { source.draw(it.nativeCanvas) }
    }
    val nativeContent = rememberLayerBackdrop {
        drawIntoCanvas { nativeTabs.drawLensContent(it.nativeCanvas, capsuleLoc[0], capsuleLoc[1]) }
    }
    val layerOrigin = remember { IntArray(2) }

    DisposableEffect(anchor, source, capsule) {
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                refresh.activate()
            } else {
                capsule.release()
                refresh.deactivate()
            }
        }
        val scrollListener = ViewTreeObserver.OnScrollChangedListener { refresh.markDirty() }
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener { refresh.markDirty() }
        val observer = anchor.viewTreeObserver
        var registered = false
        val preDrawListener = ViewTreeObserver.OnPreDrawListener {
            nativeTabs.prepareFrame()
            val now = SystemClock.uptimeMillis()
            if (refresh.consume(now)) {
                val width = capsuleLoc[2] - capsuleLoc[0]
                val height = capsuleLoc[3] - capsuleLoc[1]
                if (source.capture(capsuleLoc[0], capsuleLoc[1], width, height, now)) redrawTrigger++
            }
            true
        }

        fun attachPreDraw() {
            if (registered) return
            if (observer.isAlive) {
                observer.addOnPreDrawListener(preDrawListener)
                registered = true
            }
        }

        fun detachPreDraw() {
            if (!registered) return
            if (observer.isAlive) observer.removeOnPreDrawListener(preDrawListener)
            registered = false
        }

        observer.addOnWindowFocusChangeListener(focusListener)
        observer.addOnScrollChangedListener(scrollListener)
        observer.addOnGlobalLayoutListener(layoutListener)

        val gate = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        capsule.release()
                        refresh.deactivate()
                        detachPreDraw()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        refresh.activate()
                        attachPreDraw()
                    }
                }
            }
        }
        context.registerReceiver(
            gate,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        )

        attachPreDraw()

        onDispose {
            refresh.deactivate()
            capsule.release()
            detachPreDraw()
            context.unregisterReceiver(gate)
            if (observer.isAlive) {
                observer.removeOnWindowFocusChangeListener(focusListener)
                observer.removeOnScrollChangedListener(scrollListener)
                observer.removeOnGlobalLayoutListener(layoutListener)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow()
                    capsuleLoc[0] = bounds.left.roundToInt()
                    capsuleLoc[1] = bounds.top.roundToInt()
                    capsuleLoc[2] = bounds.right.roundToInt()
                    capsuleLoc[3] = bounds.bottom.roundToInt()
                    val local = coordinates.boundsInRoot()
                    layerOrigin[0] = local.left.roundToInt()
                    layerOrigin[1] = local.top.roundToInt()
                    nativeTabs.setTabBounds(
                        local.left.roundToInt() + tabInset,
                        local.top.roundToInt() + tabInset,
                        local.right.roundToInt() - tabInset,
                        local.bottom.roundToInt() - tabInset
                    )
                    refresh.markDirty()
                }
                .graphicsLayer()
                .drawWithContent {
                    redrawTrigger.let { drawContent() }
                }
                .layerBackdrop(baseBackdrop)
        )

        if (capsule.raised) {
            Spacer(Modifier.matchParentSize().layerBackdrop(nativeContent))
        }

        LiquidBottomTabs(
            selectedTabIndex = { selectedIndex },
            onTabSelected = onTabSelected,
            backdrop = baseBackdrop,
            tabsCount = tabCount,
            isDarkTheme = isDark,
            onCapsulePress = capsule::onPress,
            capsuleContent = if (capsule.raised) nativeContent else null,
            capsuleModifier = Modifier.drawWithContent {
                if (capsule.raised) {
                    layer.record { this@drawWithContent.drawContent() }
                    capsule.place(anchor.x + layerOrigin[0], anchor.y + layerOrigin[1], size)
                } else {
                    drawContent()
                }
            }
        ) {}
    }
}