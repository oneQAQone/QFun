package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.LocalAmbientBackdrop
import me.yxp.qfun.ui.designsystem.glass.LocalQFunBackdrop
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Authentic Kyant0 / iOS 26 Liquid Glass Toggle (54×32dp track, 28×26dp capsule droplet thumb).
 * - Quick tap: crisp iOS spring glide with subtle mid-flight horizontal stretch (solid white droplet).
 * - Press-and-hold or horizontal drag: expands optically via `layerBlock` into a crystal-clear
 *   water droplet refracting both the underlying wallpaper/parent backdrop and the scaled track,
 *   with ambient edge highlight, chromatic aberration, and dark InnerShadow thickness.
 */
@Composable
fun QFunSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val capability = GlassCapability.current
    val parentBackdrop = LocalQFunBackdrop.current ?: LocalAmbientBackdrop.current

    val trackShape = QFunTheme.shapes.pill
    val thumbShape = QFunTheme.shapes.pill

    val travelDp = 20.dp
    val travelPx = with(density) { travelDp.toPx() }

    val fraction = remember { Animatable(if (checked) 1f else 0f) }
    val holdProgress = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val useLiquidDroplet by remember(capability) {
        derivedStateOf {
            capability.usesOpticalRefraction &&
                (isPressed || isDragging || holdProgress.value > 0.01f)
        }
    }

    LaunchedEffect(checked, isDragging) {
        if (!isDragging) {
            val target = if (checked) 1f else 0f
            if (fraction.value != target) {
                fraction.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                )
            }
        }
    }

    LaunchedEffect(isPressed, isDragging, enabled) {
        if (!enabled) {
            holdProgress.snapTo(0f)
        } else if (isPressed || isDragging) {
            holdProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
            )
        } else {
            holdProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 380f)
            )
        }
    }

    val offTrack = if (isDark) {
        Color(0xFF787880).copy(alpha = 0.36f)
    } else {
        Color(0xFF787878).copy(alpha = 0.22f)
    }
    val onTrack = if (isDark) Color(0xFF30D158) else Color(0xFF34C759)
    val thumbRimBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                Color.White.copy(alpha = 0.45f),
                Color(0xFFDDE5F0).copy(alpha = 0.74f)
            )
        )
    }

    val draggableState = rememberDraggableState { deltaPx ->
        if (!enabled || travelPx <= 0f) return@rememberDraggableState
        val next = (fraction.value + deltaPx / travelPx).coerceIn(0f, 1f)
        scope.launch { fraction.snapTo(next) }
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .width(54.dp)
            .height(32.dp)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = { isDragging = true },
                onDragStopped = {
                    val targetChecked = fraction.value >= 0.5f
                    isDragging = false
                    scope.launch {
                        fraction.animateTo(
                            targetValue = if (targetChecked) 1f else 0f,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                        )
                    }
                    if (targetChecked != checked) {
                        QFunHaptics.tick(haptic)
                        onCheckedChange(targetChecked)
                    }
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    QFunHaptics.tick(haptic)
                    onCheckedChange(!checked)
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbPositionModifier = Modifier
            .padding(start = 3.dp)
            .offset { IntOffset((fraction.value * travelPx).roundToInt(), 0) }
            .size(width = 28.dp, height = 26.dp)

        if (useLiquidDroplet) {
            val trackBackdrop = rememberLayerBackdrop()
            // Recessed neutral track captured into trackBackdrop only while actively held/dragged.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(trackBackdrop)
                    .clip(trackShape)
                    .drawBehind {
                        val f = fraction.value.coerceIn(0f, 1f)
                        drawRect(lerp(offTrack, onTrack, f))
                    }
            )

            val scaledTrackBackdrop = rememberBackdrop(trackBackdrop) { drawBackdrop ->
                val hold = holdProgress.value.coerceIn(0f, 1f)
                val sx = lerp(2f / 3f, 0.80f, hold)
                val sy = lerp(0f, 0.80f, hold)
                scale(sx, sy) {
                    drawBackdrop()
                }
            }
            val thumbBackdrop = if (parentBackdrop != null) {
                rememberCombinedBackdrop(parentBackdrop, scaledTrackBackdrop)
            } else {
                trackBackdrop
            }

            Box(
                modifier = thumbPositionModifier
                    .drawBackdrop(
                        backdrop = thumbBackdrop,
                        shape = { thumbShape },
                        effects = {
                            val hold = holdProgress.value.coerceIn(0f, 1f)
                            val blurPx = 6.dp.toPx() * (1f - hold)
                            if (blurPx > 0.2f) {
                                blur(blurPx)
                            }
                            if (hold > 0.02f) {
                                lens(
                                    refractionHeight = 5.dp.toPx() * hold,
                                    refractionAmount = 10.dp.toPx() * hold,
                                    depthEffect = true,
                                    chromaticAberration = true
                                )
                            }
                        },
                        highlight = {
                            val hold = holdProgress.value.coerceIn(0f, 1f)
                            Highlight.Ambient.copy(
                                width = Highlight.Ambient.width / 1.5f,
                                blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                alpha = hold
                            )
                        },
                        shadow = {
                            Shadow(
                                radius = 4.dp,
                                color = Color.Black.copy(alpha = 0.08f)
                            )
                        },
                        innerShadow = {
                            val hold = holdProgress.value.coerceIn(0f, 1f)
                            if (hold > 0.02f) {
                                InnerShadow(
                                    radius = 4.dp * hold,
                                    alpha = hold
                                )
                            } else {
                                null
                            }
                        },
                        layerBlock = {
                            val f = fraction.value.coerceIn(0f, 1f)
                            val glideStretch = sin(f * PI).toFloat()
                            val hold = holdProgress.value.coerceIn(0f, 1f)
                            scaleX = 1f + 0.14f * glideStretch + 0.34f * hold
                            scaleY = 1f - 0.04f * glideStretch + 0.24f * hold
                        },
                        onDrawSurface = {
                            val hold = holdProgress.value.coerceIn(0f, 1f)
                            drawRect(Color.White.copy(alpha = 1f - 0.94f * hold))
                        }
                    )
            )
        } else {
            // Fast idle/scrolling path: zero LayerBackdrop allocation or RenderEffect blur.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(trackShape)
                    .drawBehind {
                        val f = fraction.value.coerceIn(0f, 1f)
                        drawRect(lerp(offTrack, onTrack, f))
                    }
            )

            Box(
                modifier = thumbPositionModifier
                    .graphicsLayer {
                        val f = fraction.value.coerceIn(0f, 1f)
                        val glideStretch = sin(f * PI).toFloat()
                        val hold = holdProgress.value.coerceIn(0f, 1f)
                        scaleX = 1f + 0.14f * glideStretch + 0.12f * hold
                        scaleY = 1f - 0.04f * glideStretch + 0.06f * hold
                    }
                    .shadow(
                        elevation = 3.dp,
                        shape = thumbShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.24f)
                    )
                    .clip(thumbShape)
                    .drawBehind {
                        val hold = holdProgress.value.coerceIn(0f, 1f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White, Color(0xFFF0F4FA))
                            ),
                            alpha = 1f - 0.22f * hold
                        )
                    }
                    .border(0.6.dp, thumbRimBrush, thumbShape)
            )
        }
    }
}
