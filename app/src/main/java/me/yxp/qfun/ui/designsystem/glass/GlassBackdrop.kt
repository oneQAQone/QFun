package me.yxp.qfun.ui.designsystem.glass

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class QFunBackdropStyle {
    WALLPAPER,
    AURORA,
    CUSTOM
}

@Immutable
data class QFunBackdropConfig(
    val style: QFunBackdropStyle = QFunBackdropStyle.WALLPAPER,
    val customImage: ImageBitmap? = null,
    val version: Int = 0
)

val LocalQFunBackdropConfig = staticCompositionLocalOf { QFunBackdropConfig() }

/**
 * Screen-level Backdrop sampled strictly by Layer 2 overlay chrome (floating TopBar, BottomTabs,
 * FABs, and in-window GlassDialog/GlassBottomSheet). Combines ambient Layer 0 + content Layer 1.
 * Intentionally null inside [QFunBackdropContainer]'s content layer so cyclic self-sampling
 * is structurally impossible.
 */
val LocalQFunBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Living luminous wallpaper / aurora layer behind page content,
 * sampled by all spatial glass cards & panels.
 */
val LocalAmbientBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun QFunBackdropContainer(
    modifier: Modifier = Modifier,
    ambientBackground: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    val colors = QFunTheme.colors
    val config = LocalQFunBackdropConfig.current
    val capability = GlassCapability.current
    val useBackdropLayers = capability.usesBackdropCapture
    val effectiveStyle = if (config.style == QFunBackdropStyle.CUSTOM && config.customImage == null) {
        QFunBackdropStyle.WALLPAPER
    } else {
        config.style
    }

    val ambientBackdrop = if (useBackdropLayers) rememberLayerBackdrop() else null
    val contentBackdrop = if (useBackdropLayers) rememberLayerBackdrop() else null
    val overlayBackdrop = if (ambientBackdrop != null && contentBackdrop != null) {
        rememberCombinedBackdrop(ambientBackdrop, contentBackdrop)
    } else {
        null
    }

    // Only animate phase when Aurora mode is actively displayed AND glass rendering is enabled.
    val phase = if (useBackdropLayers && ambientBackground && effectiveStyle == QFunBackdropStyle.AURORA) {
        val transition = rememberInfiniteTransition(label = "spatialAurora")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auroraPhase"
        )
        animated
    } else {
        0f
    }

    val ambientLayerModifier = if (ambientBackdrop != null) {
        Modifier.fillMaxSize().layerBackdrop(ambientBackdrop)
    } else {
        Modifier.fillMaxSize()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 0: Default liquid-glass wallpaper, custom user photo, or living aurora canvas
        when {
            !ambientBackground -> {
                Box(
                    modifier = ambientLayerModifier
                        .drawBehind {
                            if (size.minDimension <= 0f) return@drawBehind
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(colors.canvasTop, colors.canvas, colors.canvasBottom)
                                )
                            )
                        }
                )
            }

            effectiveStyle == QFunBackdropStyle.AURORA -> {
                Box(
                    modifier = ambientLayerModifier
                        .drawBehind {
                            if (size.minDimension <= 0f) return@drawBehind
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(colors.canvasTop, colors.canvas, colors.canvasBottom)
                                )
                            )
                            drawSpatialAtmosphere(
                                phase = phase,
                                topOrb = colors.canvasAccentTop,
                                midOrb = colors.canvasAccentMid,
                                bottomOrb = colors.canvasAccentBottom,
                                warmOrb = colors.canvasAccentWarm,
                                isDark = colors.isDark
                            )
                        }
                )
            }

            else -> {
                Box(modifier = ambientLayerModifier) {
                    if (effectiveStyle == QFunBackdropStyle.CUSTOM && config.customImage != null) {
                        Image(
                            bitmap = config.customImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Adaptive readability veil over arbitrary user photos
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    if (size.minDimension <= 0f) return@drawBehind
                                    drawRect(
                                        brush = if (colors.isDark) {
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0xFF0A0A0E).copy(alpha = 0.44f),
                                                    Color(0xFF0A0A0E).copy(alpha = 0.28f),
                                                    Color(0xFF0A0A0E).copy(alpha = 0.36f)
                                                )
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0xFFF6F8FC).copy(alpha = 0.26f),
                                                    Color(0xFFF6F8FC).copy(alpha = 0.14f),
                                                    Color(0xFFF6F8FC).copy(alpha = 0.20f)
                                                )
                                            )
                                        }
                                    )
                                }
                        )
                    } else {
                        Crossfade(
                            targetState = colors.isDark,
                            animationSpec = QFunMotion.emphasizedTween(),
                            label = "wallpaperTheme"
                        ) { dark ->
                            Image(
                                painter = painterResource(
                                    if (dark) R.drawable.bg_liquid_dark else R.drawable.bg_liquid_light
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        // Light top veil keeps status bar and Large Title crisp without muting central ribbons
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    if (size.minDimension <= 0f) return@drawBehind
                                    drawRect(
                                        brush = if (colors.isDark) {
                                            Brush.verticalGradient(
                                                0f to Color(0xFF06080E).copy(alpha = 0.16f),
                                                0.16f to Color.Transparent,
                                                1f to Color.Transparent
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                0f to Color(0xFFF6F8FC).copy(alpha = 0.10f),
                                                0.14f to Color.Transparent,
                                                1f to Color.Transparent
                                            )
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }

        // Layer 1: Scrollable page content captured into contentBackdrop when glass is enabled.
        // LocalQFunBackdrop is explicitly null here so no child can ever self-sample contentBackdrop.
        val contentLayerModifier = if (contentBackdrop != null) {
            Modifier.fillMaxSize().layerBackdrop(contentBackdrop)
        } else {
            Modifier.fillMaxSize()
        }
        CompositionLocalProvider(
            LocalAmbientBackdrop provides ambientBackdrop,
            LocalQFunBackdrop provides null
        ) {
            Box(modifier = contentLayerModifier) {
                content()
            }
        }

        // Layer 2: Floating glass chrome & in-window spatial overlays refracting BOTH Layer 0 and Layer 1.
        CompositionLocalProvider(
            LocalAmbientBackdrop provides ambientBackdrop,
            LocalQFunBackdrop provides overlayBackdrop
        ) {
            overlay()
        }
    }
}

private fun DrawScope.drawSpatialAtmosphere(
    phase: Float,
    topOrb: Color,
    midOrb: Color,
    bottomOrb: Color,
    warmOrb: Color,
    isDark: Boolean
) {
    val w = size.width
    val h = size.height
    val maxDim = size.maxDimension
    if (maxDim <= 0f || w <= 0f || h <= 0f) return

    val r1 = maxDim * 0.48f
    val c1 = Offset(
        x = w * (0.24f + 0.12f * cos(phase)),
        y = h * (0.14f + 0.06f * sin(phase))
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                topOrb.copy(alpha = if (isDark) 0.62f else 0.56f),
                topOrb.copy(alpha = if (isDark) 0.18f else 0.14f),
                Color.Transparent
            ),
            center = c1,
            radius = r1
        ),
        radius = r1,
        center = c1
    )

    val r2 = maxDim * 0.44f
    val c2 = Offset(
        x = w * (0.78f + 0.10f * sin(phase * 0.85f)),
        y = h * (0.44f + 0.08f * cos(phase * 0.85f))
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                midOrb.copy(alpha = if (isDark) 0.54f else 0.50f),
                midOrb.copy(alpha = if (isDark) 0.16f else 0.12f),
                Color.Transparent
            ),
            center = c2,
            radius = r2
        ),
        radius = r2,
        center = c2
    )

    val r3 = maxDim * 0.46f
    val c3 = Offset(
        x = w * (0.26f + 0.14f * sin(phase + 1.5f)),
        y = h * (0.78f + 0.06f * cos(phase + 1.5f))
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                bottomOrb.copy(alpha = if (isDark) 0.50f else 0.48f),
                bottomOrb.copy(alpha = if (isDark) 0.14f else 0.12f),
                Color.Transparent
            ),
            center = c3,
            radius = r3
        ),
        radius = r3,
        center = c3
    )

    val r4 = maxDim * 0.34f
    val c4 = Offset(
        x = w * (0.76f + 0.08f * cos(phase + 2.4f)),
        y = h * (0.18f + 0.07f * sin(phase + 2.4f))
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                warmOrb.copy(alpha = if (isDark) 0.28f else 0.24f),
                Color.Transparent
            ),
            center = c4,
            radius = r4
        ),
        radius = r4,
        center = c4
    )

    val driftY1 = h * 0.035f * sin(phase)
    val driftY2 = h * 0.04f * cos(phase * 0.9f + 1.2f)

    val primaryRibbon = Path().apply {
        moveTo(-w * 0.18f, h * 0.32f + driftY1)
        cubicTo(
            w * 0.22f, h * 0.14f - driftY2,
            w * 0.62f, h * 0.56f + driftY1,
            w * 1.18f, h * 0.30f - driftY1
        )
    }
    drawPath(
        path = primaryRibbon,
        brush = Brush.linearGradient(
            colors = listOf(
                topOrb.copy(alpha = 0f),
                (if (isDark) Color(0xFF70C2FF) else Color.White).copy(alpha = if (isDark) 0.26f else 0.36f),
                midOrb.copy(alpha = if (isDark) 0.28f else 0.34f),
                bottomOrb.copy(alpha = 0f)
            ),
            start = Offset(0f, h * 0.2f),
            end = Offset(w, h * 0.55f)
        ),
        style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
    )

    val secondaryRibbon = Path().apply {
        moveTo(-w * 0.12f, h * 0.72f - driftY2)
        cubicTo(
            w * 0.30f, h * 0.88f + driftY1,
            w * 0.66f, h * 0.42f - driftY2,
            w * 1.16f, h * 0.66f + driftY2
        )
    }
    drawPath(
        path = secondaryRibbon,
        brush = Brush.linearGradient(
            colors = listOf(
                bottomOrb.copy(alpha = 0f),
                (if (isDark) Color(0xFF8BECE2) else Color.White).copy(alpha = if (isDark) 0.34f else 0.42f),
                warmOrb.copy(alpha = if (isDark) 0.22f else 0.26f),
                topOrb.copy(alpha = 0f)
            ),
            start = Offset(0f, h * 0.78f),
            end = Offset(w, h * 0.52f)
        ),
        style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
    )
}
