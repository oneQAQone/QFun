package me.yxp.qfun.ui.host

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassBottomSheet
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassDialog
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.LocalAmbientBackdrop
import me.yxp.qfun.ui.designsystem.glass.LocalQFunBackdrop
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.utils.ui.ThemeHelper
import me.yxp.qfun.utils.ui.UiPreferences

/**
 * Unified Compose Dialog host for dialogs displayed inside QQ/TIM host Activities.
 * Captures a live event-driven GPU PixelCopy backdrop of the host window when Liquid Glass is
 * enabled so overlays reflect real-time chat messages/GIFs without mutating host Views.
 */
@Suppress("DEPRECATION")
abstract class QFunHostDialog(
    context: Context,
    private val cancelableOnTouchOutside: Boolean = true
) : Dialog(context, android.R.style.Theme_Material_Light_NoActionBar) {

    private val dialogLifecycleOwner = HostDialogLifecycleOwner()
    protected var isVisible by mutableStateOf(false)
    private var hostBackdrop by mutableStateOf<Backdrop?>(null)
    private var backdropController: HostWindowBackdropController? = null
    private var dialogOrigin by mutableStateOf(Offset.Zero)
    private var composeView: ComposeView? = null
    private var isDismissing = false

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCanceledOnTouchOutside(cancelableOnTouchOutside)
        configureWindow()
    }

    protected open fun configureWindow() {
        window?.apply {
            WindowCompat.setDecorFitsSystemWindows(this, false)
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.CENTER)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                attributes = attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeHelper.applyTheme(context)
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val styleConfig = UiPreferences.loadStyleConfig(context)
        val effectiveTier = GlassCapability.effectiveTier(styleConfig.liquidGlassEnabled)
        if (effectiveTier.usesHostLiveBackdrop) {
            val controller = HostWindowBackdropController(
                context = context,
                dialogOriginProvider = { dialogOrigin }
            ) { backdrop ->
                if (!isDismissing) {
                    hostBackdrop = backdrop
                    isVisible = true
                }
            }
            backdropController = controller
            controller.start()
        } else {
            hostBackdrop = null
            isVisible = true
        }

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(dialogLifecycleOwner)
            setViewTreeSavedStateRegistryOwner(dialogLifecycleOwner)
        }
        composeView = view
        setContentView(view)

        window?.decorView?.let { decorView ->
            decorView.setViewTreeLifecycleOwner(dialogLifecycleOwner)
            decorView.setViewTreeSavedStateRegistryOwner(dialogLifecycleOwner)
        }

        val appMetrics = context.applicationContext.resources.displayMetrics
        val stableDensity = Density(
            density = appMetrics.density,
            fontScale = appMetrics.scaledDensity / appMetrics.density
        )

        view.setContent {
            // Non-blocking safety ceiling so enter animation never stalls if PixelCopy is slow.
            LaunchedEffect(Unit) {
                if (effectiveTier.usesHostLiveBackdrop) {
                    delay(65L)
                }
                if (!isDismissing) isVisible = true
            }
            CompositionLocalProvider(
                LocalLifecycleOwner provides dialogLifecycleOwner,
                LocalDensity provides stableDensity,
                LocalQFunBackdrop provides hostBackdrop,
                LocalAmbientBackdrop provides hostBackdrop
            ) {
                QFunTheme(
                    darkTheme = ThemeHelper.isNightMode(context),
                    styleConfig = styleConfig
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned {
                                window?.decorView?.let { decor ->
                                    val loc = IntArray(2)
                                    decor.getLocationOnScreen(loc)
                                    val next = Offset(loc[0].toFloat(), loc[1].toFloat())
                                    if (next != dialogOrigin) {
                                        dialogOrigin = next
                                    }
                                }
                            }
                    ) {
                        DialogContent()
                    }
                }
            }
        }
    }

    @Composable
    protected abstract fun DialogContent()

    protected fun dismissWithAnimation() {
        if (isDismissing) return
        isDismissing = true
        backdropController?.pauseUpdates()
        isVisible = false
        val decor = window?.decorView
        if (decor != null) {
            decor.postDelayed({
                try {
                    dismiss()
                } catch (_: Exception) {
                }
            }, 190L)
        } else {
            try {
                dismiss()
            } catch (_: Exception) {
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_START)
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onStop() {
        hostBackdrop = null
        backdropController?.dispose()
        backdropController = null
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        dialogLifecycleOwner.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onStop()
    }

    override fun dismiss() {
        hostBackdrop = null
        backdropController?.dispose()
        backdropController = null
        composeView = null
        super.dismiss()
    }
}

private class HostDialogLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    init {
        savedStateRegistryController.performRestore(null)
    }

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        if (lifecycleRegistry.currentState == Lifecycle.State.DESTROYED) return
        lifecycleRegistry.handleLifecycleEvent(event)
    }
}

class QFunHostCenterDialog(
    context: Context,
    private val dismissOnTouchOutside: Boolean = true,
    private val content: @Composable (onDismiss: () -> Unit) -> Unit
) : QFunHostDialog(context, cancelableOnTouchOutside = dismissOnTouchOutside) {

    @Composable
    override fun DialogContent() {
        QFunGlassDialog(
            visible = isVisible,
            onDismiss = ::dismissWithAnimation,
            dismissOnClickOutside = dismissOnTouchOutside,
            handleBack = false
        ) {
            content(::dismissWithAnimation)
        }
    }
}

class QFunHostBottomSheetDialog(
    context: Context,
    private val dismissOnTouchOutside: Boolean = true,
    private val content: @Composable (onDismiss: () -> Unit) -> Unit
) : QFunHostDialog(context, cancelableOnTouchOutside = dismissOnTouchOutside) {

    override fun configureWindow() {
        super.configureWindow()
        window?.setGravity(Gravity.BOTTOM)
    }

    @Composable
    override fun DialogContent() {
        QFunGlassBottomSheet(
            visible = isVisible,
            onDismiss = ::dismissWithAnimation,
            dismissOnClickOutside = dismissOnTouchOutside,
            handleBack = false
        ) {
            content(::dismissWithAnimation)
        }
    }
}
