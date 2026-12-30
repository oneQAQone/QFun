package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp

/**
 * VisionOS-inspired tactile press interaction combining:
 * - Snappy spring depth compression
 * - Non-consuming fingertip radial specular gleam clipped strictly via [drawOutline]
 *   so outer shadows and backdrop shadows are never clipped.
 */
fun Modifier.qfunSpatialPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.955f,
    shape: Shape = RectangleShape,
    gleamColor: Color = Color.White
): Modifier = composed {
    if (!enabled) return@composed this
    val isDark = QFunTheme.colors.isDark
    var pressed by remember { mutableStateOf(false) }
    var touchOffset by remember { mutableStateOf(Offset.Unspecified) }

    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.56f,
            stiffness = 460f
        ),
        label = "spatialPressScale"
    )
    val targetGleam = if (pressed) {
        if (isDark) 0.30f else 0.42f
    } else {
        0f
    }
    val gleamAlpha by animateFloatAsState(
        targetValue = targetGleam,
        animationSpec = if (pressed) tween(durationMillis = 100) else tween(durationMillis = 260),
        label = "spatialGleamAlpha"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchOffset = down.position
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (gleamAlpha > 0.005f && size.minDimension > 0f) {
                val center = if (touchOffset == Offset.Unspecified) {
                    Offset(size.width * 0.5f, size.height * 0.5f)
                } else {
                    touchOffset
                }
                val radius = maxOf(size.width, size.height) * 0.90f
                if (radius > 0f) {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline = outline,
                        brush = Brush.radialGradient(
                            colors = listOf(
                                gleamColor.copy(alpha = gleamAlpha),
                                gleamColor.copy(alpha = gleamAlpha * 0.32f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        )
                    )
                }
            }
        }
}

/**
 * VisionOS floating rounded cushion pill press feedback for rows inside grouped cards.
 * - Eliminates all 90° rectangular box highlights and muddy grey Material ripples.
 * - Subtle spring micro-depression (`0.986f`) + inset rounded cushion pill + clipped fingertip gleam
 *   + delicate specular rim.
 * - Cancels press cleanly when dragging past touchSlop so vertical scrolling never sticks.
 */
fun Modifier.qfunRowGleam(
    enabled: Boolean = true,
    gleamColor: Color = Color.White
): Modifier = composed {
    if (!enabled) return@composed this
    val isDark = QFunTheme.colors.isDark
    var pressed by remember { mutableStateOf(false) }
    var touchOffset by remember { mutableStateOf(Offset.Unspecified) }

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.986f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "rowPressScale"
    )
    val washAlpha by animateFloatAsState(
        targetValue = if (pressed) {
            if (isDark) 0.11f else 0.28f
        } else {
            0f
        },
        animationSpec = if (pressed) tween(durationMillis = 75) else tween(durationMillis = 220),
        label = "rowWashAlpha"
    )
    val gleamAlpha by animateFloatAsState(
        targetValue = if (pressed) {
            if (isDark) 0.16f else 0.34f
        } else {
            0f
        },
        animationSpec = if (pressed) tween(durationMillis = 85) else tween(durationMillis = 240),
        label = "rowGleamAlpha"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            val slop = viewConfiguration.touchSlop
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    touchOffset = down.position
                    pressed = true
                    var totalMove = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            totalMove += change.positionChange().getDistance()
                            if (totalMove > slop) break
                            touchOffset = change.position
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (size.minDimension <= 0f) return@drawWithContent
            if (washAlpha <= 0.004f && gleamAlpha <= 0.004f) return@drawWithContent

            val insetX = 6.dp.toPx().coerceAtMost(size.width * 0.15f)
            val insetY = 3.dp.toPx().coerceAtMost(size.height * 0.18f)
            val pillTopLeft = Offset(insetX, insetY)
            val pillSize = Size(
                (size.width - insetX * 2f).coerceAtLeast(1f),
                (size.height - insetY * 2f).coerceAtLeast(1f)
            )
            val corner = 15.dp.toPx().coerceAtMost(pillSize.minDimension * 0.5f)
            val cornerRadius = CornerRadius(corner, corner)

            // Inset floating cushion pill wash
            if (washAlpha > 0.004f) {
                drawRoundRect(
                    color = gleamColor.copy(alpha = washAlpha),
                    topLeft = pillTopLeft,
                    size = pillSize,
                    cornerRadius = cornerRadius
                )
            }

            // Soft radial fingertip specular bloom strictly clipped inside the rounded cushion
            if (gleamAlpha > 0.004f) {
                val center = if (touchOffset == Offset.Unspecified) {
                    Offset(size.width * 0.5f, size.height * 0.5f)
                } else {
                    touchOffset
                }
                val radius = maxOf(pillSize.width, pillSize.height) * 0.72f
                val clip = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = pillTopLeft.x,
                            top = pillTopLeft.y,
                            right = pillTopLeft.x + pillSize.width,
                            bottom = pillTopLeft.y + pillSize.height,
                            cornerRadius = cornerRadius
                        )
                    )
                }
                clipPath(clip) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                gleamColor.copy(alpha = gleamAlpha),
                                gleamColor.copy(alpha = gleamAlpha * 0.25f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
            }

            // Delicate specular pressed rim
            if (washAlpha > 0.004f) {
                drawRoundRect(
                    color = gleamColor.copy(alpha = (washAlpha * 1.4f).coerceAtMost(0.5f)),
                    topLeft = pillTopLeft,
                    size = pillSize,
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 0.7.dp.toPx())
                )
            }
        }
}

object QFunHaptics {
    fun tick(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}
