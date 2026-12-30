package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.LocalAmbientBackdrop
import me.yxp.qfun.ui.designsystem.glass.LocalQFunBackdrop
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.roundToInt

/**
 * Authentic Kyant0 / iOS 26 Liquid Glass segmented control powered by [DampedDragAnimation].
 * - Standalone mode (API 33+ with Backdrop): mirrors `LiquidBottomTabs` so the moving crystal
 *   droplet truly refracts and magnifies the active label from a hidden `tabsBackdrop` layer,
 *   with zero duplicate text blocking the lens.
 * - Embedded mode (`embedded = true`): renders a clean concave neutral trough for use inside cards.
 */
@Composable
fun QFunSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false
) {
    if (options.isEmpty()) return
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val capability = GlassCapability.current
    val parentBackdrop = LocalQFunBackdrop.current ?: LocalAmbientBackdrop.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)

    val cornerStyle = QFunTheme.shapes.style
    val capsuleShape = remember(cornerStyle) { Capsule(cornerStyle) }
    var currentIndex by remember(options.size) { mutableIntStateOf(safeIndex) }
    var dragTarget by remember(options.size) { mutableFloatStateOf(safeIndex.toFloat()) }
    var isDragging by remember(options.size) { mutableStateOf(false) }

    val interactiveHighlight = remember(scope, options.size) {
        InteractiveHighlight(animationScope = scope)
    }

    val dampedDrag = remember(scope, options.size) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = safeIndex.toFloat(),
            valueRange = 0f..options.lastIndex.toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.12f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> }
        )
    }

    LaunchedEffect(safeIndex, options.size) {
        val clamped = safeIndex.coerceIn(0, options.lastIndex)
        if (!isDragging && currentIndex != clamped) {
            currentIndex = clamped
            dragTarget = clamped.toFloat()
            dampedDrag.animateToValue(clamped.toFloat())
        }
    }

    val containerColor = if (isDark) {
        Color(0xFF121212).copy(alpha = 0.32f)
    } else {
        Color(0xFFFAFAFA).copy(alpha = 0.32f)
    }
    val activeTextColor = colors.accentContent
    val useCrystalTabs = !embedded && parentBackdrop != null && capability.usesOpticalRefraction

    val selectIndex: (Int) -> Unit = { index ->
        val clamped = index.coerceIn(0, options.lastIndex)
        isDragging = false
        dragTarget = clamped.toFloat()
        if (clamped != safeIndex) {
            currentIndex = clamped
            dampedDrag.animateToValue(clamped.toFloat())
            QFunHaptics.tick(haptic)
            onSelected(clamped)
        } else {
            dampedDrag.animateToValue(clamped.toFloat())
        }
    }

    val onDragStarted: () -> Unit = {
        isDragging = true
        dragTarget = dampedDrag.value.fastCoerceIn(0f, options.lastIndex.toFloat())
        dampedDrag.press()
    }

    val onDragDelta: (Float) -> Unit = { deltaFraction ->
        if (isDragging) {
            dragTarget = (dragTarget + deltaFraction).fastCoerceIn(0f, options.lastIndex.toFloat())
            dampedDrag.updateValue(dragTarget)
        }
    }

    val onDragStopped: (Float) -> Unit = { velocityFraction ->
        isDragging = false
        val flingBias = (velocityFraction * 0.06f).fastCoerceIn(-0.45f, 0.45f)
        val target = (dragTarget + flingBias).fastRoundToInt().fastCoerceIn(0, options.lastIndex)
        dragTarget = target.toFloat()
        val changed = target != currentIndex
        currentIndex = target
        dampedDrag.animateToValue(target.toFloat())
        if (changed) {
            QFunHaptics.tick(haptic)
            onSelected(target)
        }
    }

    if (useCrystalTabs) {
        CrystalSegmentedControl(
            options = options,
            parentBackdrop = parentBackdrop,
            capsuleShape = capsuleShape,
            containerColor = containerColor,
            activeTextColor = activeTextColor,
            interactiveHighlight = interactiveHighlight,
            dampedDrag = dampedDrag,
            onSelectIndex = selectIndex,
            onDragStarted = onDragStarted,
            onDragDelta = onDragDelta,
            onDragStopped = onDragStopped,
            modifier = modifier
        )
    } else {
        TroughSegmentedControl(
            options = options,
            safeIndex = safeIndex,
            embedded = embedded,
            activeTextColor = activeTextColor,
            capsuleShape = capsuleShape,
            dampedDrag = dampedDrag,
            onSelectIndex = selectIndex,
            onDragStarted = onDragStarted,
            onDragDelta = onDragDelta,
            onDragStopped = onDragStopped,
            modifier = modifier
        )
    }
}

@Composable
private fun CrystalSegmentedControl(
    options: List<String>,
    parentBackdrop: Backdrop,
    capsuleShape: Capsule,
    containerColor: Color,
    activeTextColor: Color,
    interactiveHighlight: InteractiveHighlight,
    dampedDrag: DampedDragAnimation,
    onSelectIndex: (Int) -> Unit,
    onDragStarted: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragStopped: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val typography = QFunTheme.typography
    val density = LocalDensity.current
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(parentBackdrop, tabsBackdrop)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .drawBackdrop(
                backdrop = parentBackdrop,
                shape = { capsuleShape },
                effects = {
                    vibrancy()
                    blur(4.dp.toPx())
                    lens(16.dp.toPx(), 28.dp.toPx(), depthEffect = true)
                },
                highlight = {
                    Highlight(
                        width = 0.6.dp,
                        alpha = if (isDark) 0.85f else 0.92f
                    )
                },
                shadow = {
                    Shadow(
                        radius = 16.dp,
                        color = Color.Black.copy(alpha = if (isDark) 0.22f else 0.08f)
                    )
                },
                onDrawSurface = { drawRect(containerColor) }
            )
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier)
            .padding(3.5.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val segmentWidthPx = with(density) { segmentWidth.toPx() }
        val draggableState = rememberDraggableState { deltaPx ->
            if (segmentWidthPx <= 0f || options.size <= 1) return@rememberDraggableState
            onDragDelta(deltaPx / segmentWidthPx)
        }

        // Base label row (quiet secondary ink, visible outside the moving droplet)
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Hidden accent label layer captured into tabsBackdrop for live magnification/refraction
        Row(
            modifier = Modifier
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(tabsBackdrop)
                .drawBackdrop(
                    backdrop = parentBackdrop,
                    shape = { capsuleShape },
                    effects = {
                        val p = dampedDrag.pressProgress
                        vibrancy()
                        blur(4.dp.toPx())
                        if (p > 0.01f) {
                            lens(16.dp.toPx() * p, 28.dp.toPx() * p, depthEffect = true)
                        }
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .fillMaxSize()
        ) {
            options.forEach { label ->
                val labelScale = lerp(1f, 1.12f, dampedDrag.pressProgress)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = activeTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            scaleX = labelScale
                            scaleY = labelScale
                        }
                    )
                }
            }
        }

        // Sliding crystal droplet refracting both parentBackdrop and magnified active labels
        Box(
            modifier = Modifier
                .offset { IntOffset((dampedDrag.value * segmentWidthPx).roundToInt(), 0) }
                .width(segmentWidth)
                .fillMaxHeight()
                .drawBackdrop(
                    backdrop = combinedBackdrop,
                    shape = { capsuleShape },
                    effects = {
                        val p = dampedDrag.pressProgress
                        if (p > 0.01f) {
                            lens(
                                refractionHeight = 10.dp.toPx() * p,
                                refractionAmount = 14.dp.toPx() * p,
                                chromaticAberration = true
                            )
                        }
                    },
                    highlight = {
                        val p = dampedDrag.pressProgress
                        Highlight.Default.copy(alpha = p)
                    },
                    shadow = {
                        val p = dampedDrag.pressProgress
                        Shadow(alpha = p)
                    },
                    innerShadow = {
                        val p = dampedDrag.pressProgress
                        if (p > 0.01f) {
                            InnerShadow(radius = 6.dp * p, alpha = p)
                        } else {
                            null
                        }
                    },
                    layerBlock = {
                        val v = dampedDrag.velocity / 10f
                        scaleX = dampedDrag.scaleX / (1f - (v * 0.55f).fastCoerceIn(-0.18f, 0.18f))
                        scaleY = dampedDrag.scaleY * (1f - (v * 0.22f).fastCoerceIn(-0.12f, 0.12f))
                    },
                    onDrawSurface = {
                        val p = dampedDrag.pressProgress
                        drawRect(
                            if (isDark) Color.White.copy(alpha = 0.13f)
                            else Color.Black.copy(alpha = 0.08f),
                            alpha = 1f - p
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * p))
                    }
                )
        )

        SegmentGestureRow(
            optionCount = options.size,
            segmentWidthPx = segmentWidthPx,
            draggableState = draggableState,
            onDragStarted = onDragStarted,
            onDragStopped = onDragStopped
        ) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelectIndex(index) }
                    )
            )
        }
    }
}

@Composable
private fun TroughSegmentedControl(
    options: List<String>,
    safeIndex: Int,
    embedded: Boolean,
    activeTextColor: Color,
    capsuleShape: Capsule,
    dampedDrag: DampedDragAnimation,
    onSelectIndex: (Int) -> Unit,
    onDragStarted: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragStopped: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val typography = QFunTheme.typography
    val density = LocalDensity.current

    val wellRimBrush = remember(isDark) {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = if (isDark) 0.24f else 0.09f),
                Color.White.copy(alpha = if (isDark) 0.16f else 0.48f)
            )
        )
    }
    val thumbFill = if (isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.90f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(if (embedded) 40.dp else 46.dp)
            .clip(capsuleShape)
            .drawBehind {
                drawRect(if (isDark) Color.Black.copy(alpha = 0.22f) else Color(0x140A1224))
            }
            .border(0.6.dp, wellRimBrush, capsuleShape)
            .padding(3.5.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val segmentWidthPx = with(density) { segmentWidth.toPx() }
        val draggableState = rememberDraggableState { deltaPx ->
            if (segmentWidthPx <= 0f || options.size <= 1) return@rememberDraggableState
            onDragDelta(deltaPx / segmentWidthPx)
        }

        Box(
            modifier = Modifier
                .offset { IntOffset((dampedDrag.value * segmentWidthPx).roundToInt(), 0) }
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val v = dampedDrag.velocity / 10f
                    scaleX = dampedDrag.scaleX / (1f - (v * 0.45f).fastCoerceIn(-0.16f, 0.16f))
                    scaleY = dampedDrag.scaleY * (1f - (v * 0.18f).fastCoerceIn(-0.10f, 0.10f))
                }
                .shadow(
                    elevation = if (embedded) 2.dp else 4.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.12f)
                )
                .clip(capsuleShape)
                .background(thumbFill)
        )

        SegmentGestureRow(
            optionCount = options.size,
            segmentWidthPx = segmentWidthPx,
            draggableState = draggableState,
            onDragStarted = onDragStarted,
            onDragStopped = onDragStopped
        ) { index ->
            val isSelected = index == safeIndex
            val labelColor by animateColorAsState(
                targetValue = when {
                    isSelected && !embedded -> activeTextColor
                    isSelected -> colors.textPrimary
                    else -> colors.textSecondary
                },
                animationSpec = QFunMotion.fastTween(),
                label = "segmentFallbackLabel"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelectIndex(index) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = options[index],
                    style = typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SegmentGestureRow(
    optionCount: Int,
    segmentWidthPx: Float,
    draggableState: DraggableState,
    onDragStarted: () -> Unit,
    onDragStopped: (Float) -> Unit,
    segment: @Composable RowScope.(Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                enabled = optionCount > 1,
                onDragStarted = { onDragStarted() },
                onDragStopped = { velocityPx ->
                    val velocityFraction = if (segmentWidthPx > 0f) velocityPx / segmentWidthPx else 0f
                    onDragStopped(velocityFraction)
                }
            )
    ) {
        for (index in 0 until optionCount) {
            segment(index)
        }
    }
}
