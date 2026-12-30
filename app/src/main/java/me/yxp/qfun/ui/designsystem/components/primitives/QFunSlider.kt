package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tactile iOS-style continuous slider with optional step snapping, default value tick marker,
 * haptic feedback on step changes, and subtle thumb scale lift during drag.
 */
@Composable
fun QFunSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    stepSize: Float? = null,
    defaultMarkerValue: Float? = null,
    enabled: Boolean = true,
    activeColor: Color = QFunTheme.colors.accent
) {
    val colors = QFunTheme.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val thumbSize = 22.dp
    val trackHeight = 6.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clampedValue - valueRange.start) / span).coerceIn(0f, 1f)

    val latestValue by rememberUpdatedState(clampedValue)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestStep by rememberUpdatedState(stepSize)
    var isDragging by remember { mutableStateOf(false) }

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.14f else 1.0f,
        animationSpec = QFunMotion.fastTween(),
        label = "sliderThumbScale"
    )
    val trackColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        Color.Black.copy(alpha = 0.10f)
    }
    val markerColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.44f)
    } else {
        Color.Black.copy(alpha = 0.24f)
    }

    fun emitFromFraction(rawFraction: Float) {
        val rawValue = valueRange.start + rawFraction.coerceIn(0f, 1f) * span
        val step = latestStep
        val next = if (step != null && step > 0f) {
            val steps = ((rawValue - valueRange.start) / step).roundToInt()
            (valueRange.start + steps * step).coerceIn(valueRange.start, valueRange.endInclusive)
        } else {
            rawValue.coerceIn(valueRange.start, valueRange.endInclusive)
        }
        val prev = latestValue
        if (abs(next - prev) > 0.0001f) {
            if (step != null && step > 0f) {
                QFunHaptics.tick(haptic)
            }
            latestOnValueChange(next)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.CenterStart
    ) {
        val usablePx = (constraints.maxWidth.toFloat() - thumbSizePx).coerceAtLeast(1f)
        val thumbOffsetPx = (usablePx * fraction).roundToInt()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .then(
                    if (enabled) {
                        Modifier
                            .pointerInput(valueRange, usablePx) {
                                detectTapGestures { offset ->
                                    val f = (offset.x - thumbSizePx / 2f) / usablePx
                                    emitFromFraction(f)
                                }
                            }
                            .pointerInput(valueRange, usablePx) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        isDragging = true
                                        val f = (offset.x - thumbSizePx / 2f) / usablePx
                                        emitFromFraction(f)
                                    },
                                    onDragEnd = { isDragging = false },
                                    onDragCancel = { isDragging = false },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val f = (change.position.x - thumbSizePx / 2f) / usablePx
                                        emitFromFraction(f)
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = thumbSize / 2)
                    .height(trackHeight)
                    .clip(QFunTheme.shapes.pill)
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(trackHeight)
                        .clip(QFunTheme.shapes.pill)
                        .background(activeColor)
                )
            }

            if (defaultMarkerValue != null &&
                defaultMarkerValue in valueRange.start..valueRange.endInclusive
            ) {
                val markerFraction = ((defaultMarkerValue - valueRange.start) / span).coerceIn(0f, 1f)
                val markerOffsetPx = (thumbSizePx / 2f + usablePx * markerFraction - with(density) { 2.dp.toPx() }).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(markerOffsetPx, 0) }
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(markerColor)
                )
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetPx, 0) }
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .size(thumbSize)
                    .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f))
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.6.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
            )
        }
    }
}
