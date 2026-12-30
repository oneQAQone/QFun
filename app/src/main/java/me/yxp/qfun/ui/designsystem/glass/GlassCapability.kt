package me.yxp.qfun.ui.designsystem.glass

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class GlassCapabilityTier {
    /** Android 13+ (API 33+): supports RenderEffect blur + AGSL RuntimeShader lens/vibrancy. */
    FULL_REFRACTION,

    /** Android 12 (API 31-32): supports RenderEffect GPU blur without AGSL lens refraction. */
    BLUR_ONLY,

    /** Android 8-11 (API 26-30) or user degraded mode: zero-blur elevated fallback surfaces. */
    TRANSLUCENT_FALLBACK;

    val usesBackdropCapture: Boolean
        get() = this != TRANSLUCENT_FALLBACK

    val usesOpticalRefraction: Boolean
        get() = this == FULL_REFRACTION

    val usesBlurOnly: Boolean
        get() = this == BLUR_ONLY

    val usesHostLiveBackdrop: Boolean
        get() = this != TRANSLUCENT_FALLBACK
}

val LocalGlassCapability = staticCompositionLocalOf { GlassCapability.hardwareTier }

object GlassCapability {
    val hardwareTier: GlassCapabilityTier
        get() = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassCapabilityTier.FULL_REFRACTION
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlassCapabilityTier.BLUR_ONLY
            else -> GlassCapabilityTier.TRANSLUCENT_FALLBACK
        }

    val isHardwareSupported: Boolean
        get() = hardwareTier.usesBackdropCapture

    fun effectiveTier(liquidGlassEnabled: Boolean): GlassCapabilityTier =
        if (liquidGlassEnabled) hardwareTier else GlassCapabilityTier.TRANSLUCENT_FALLBACK

    val current: GlassCapabilityTier
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassCapability.current
}
