package me.yxp.qfun.ui.designsystem.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.RoundedRectangularShape
import com.kyant.shapes.UnevenRoundedRectangle
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

@Composable
private fun resolveBackdropForTier(tier: GlassTier, explicit: Backdrop?): Backdrop? =
    explicit ?: when (tier) {
        GlassTier.Panel, GlassTier.StatusCard -> LocalAmbientBackdrop.current
        GlassTier.TopBar, GlassTier.FloatingBar, GlassTier.Overlay -> LocalQFunBackdrop.current
    }

@Composable
private fun rememberSafeSingleLayerMaxPx(): Int {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    return remember(configuration.screenHeightDp, density.density) {
        (configuration.screenHeightDp * density.density * 1.15f).toInt().coerceIn(2200, 3000)
    }
}

/**
 * Neutral crystal liquid-glass modifier powered by Kyant0 Backdrop:
 * - Low blur + SDF lens refraction + vibrancy on API 33+ (`FULL_REFRACTION`).
 * - Uses directional highlight strictly on circular/capsule shapes and plain highlight elsewhere.
 * - Optional `layerBlock` feeds into `drawBackdrop` so interactive motion stays coupled to the
 *   refracted background.
 * - Enforces a device-aware offscreen texture ceiling to keep tall surfaces hardware-safe.
 */
fun Modifier.qfunGlass(
    tier: GlassTier,
    shape: Shape,
    backdrop: Backdrop? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null
): Modifier = composed {
    val colors = QFunTheme.colors
    val style = QFunTheme.style
    val spec = remember(tier, colors, style) { GlassTokens.specFor(tier, colors, style) }
    val resolvedBackdrop = resolveBackdropForTier(tier, backdrop)
    val capability = GlassCapability.current

    if (!capability.usesBackdropCapture || resolvedBackdrop == null) {
        val lightElevation = (spec.shadowElevation * 0.45f).coerceAtLeast(2.dp)
        return@composed this
            .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
            .shadow(
                elevation = lightElevation,
                shape = shape,
                ambientColor = spec.shadowColor.copy(alpha = spec.shadowAlpha * 0.55f),
                spotColor = spec.shadowColor.copy(alpha = spec.shadowAlpha * 0.75f)
            )
            .clip(shape)
            .background(spec.fallbackSurface)
            .border(0.6.dp, spec.fallbackBorderColor, shape)
    }

    val supportsLensShape = shape is CornerBasedShape || shape is RoundedRectangularShape
    val useDirectional = spec.useDirectionalHighlight && (shape is Capsule || shape == CircleShape)
    val safeSingleLayerMaxPx = rememberSafeSingleLayerMaxPx()
    var exceedsOffscreenLimit by remember { mutableStateOf(false) }
    val sizedModifier = this.onSizeChanged { size ->
        exceedsOffscreenLimit = maxOf(size.width, size.height) > safeSingleLayerMaxPx
    }

    when {
        !exceedsOffscreenLimit && capability.usesOpticalRefraction -> {
            sizedModifier
                .drawBackdrop(
                    backdrop = resolvedBackdrop,
                    shape = { shape },
                    effects = {
                        if (size.maxDimension <= safeSingleLayerMaxPx.toFloat()) {
                            colorControls(
                                brightness = spec.brightness,
                                contrast = spec.contrast,
                                saturation = spec.saturation
                            )
                            if (spec.blurRadius > 0.dp) {
                                blur(spec.blurRadius.toPx())
                            }
                            if (supportsLensShape && spec.lensHeight > 0.dp && spec.lensAmount > 0.dp) {
                                lens(
                                    refractionHeight = spec.lensHeight.toPx(),
                                    refractionAmount = spec.lensAmount.toPx(),
                                    depthEffect = spec.useDepthEffect,
                                    chromaticAberration = false
                                )
                            }
                        }
                    },
                    highlight = {
                        Highlight(
                            width = spec.highlightWidth,
                            alpha = spec.highlightAlpha,
                            style = if (useDirectional) {
                                HighlightStyle.Default(
                                    color = spec.highlightColor,
                                    angle = 45f,
                                    falloff = spec.highlightFalloff
                                )
                            } else {
                                HighlightStyle.Plain(color = spec.highlightColor)
                            }
                        )
                    },
                    shadow = {
                        if (!exceedsOffscreenLimit && spec.shadowElevation > 0.dp) {
                            Shadow(
                                radius = spec.shadowElevation,
                                offset = DpOffset(0.dp, spec.shadowElevation / 5f),
                                color = spec.shadowColor.copy(alpha = spec.shadowAlpha),
                                alpha = 1f
                            )
                        } else {
                            null
                        }
                    },
                    innerShadow = null,
                    layerBlock = layerBlock,
                    onDrawSurface = {
                        drawRect(spec.surfaceTint)
                    }
                )
        }

        !exceedsOffscreenLimit && capability.usesBlurOnly -> {
            sizedModifier
                .then(
                    if (spec.shadowElevation > 0.dp) {
                        Modifier.shadow(
                            elevation = spec.shadowElevation,
                            shape = shape,
                            ambientColor = spec.shadowColor.copy(alpha = spec.shadowAlpha * 0.7f),
                            spotColor = spec.shadowColor.copy(alpha = spec.shadowAlpha)
                        )
                    } else {
                        Modifier
                    }
                )
                .drawBackdrop(
                    backdrop = resolvedBackdrop,
                    shape = { shape },
                    effects = {
                        if (size.maxDimension <= safeSingleLayerMaxPx.toFloat() && spec.blurOnlyRadius > 0.dp) {
                            blur(spec.blurOnlyRadius.toPx())
                        }
                    },
                    layerBlock = layerBlock,
                    onDrawSurface = {
                        drawRect(spec.blurOnlySurfaceTint)
                    }
                )
                .clip(shape)
                .border(0.5.dp, spec.fallbackBorderColor, shape)
        }

        else -> {
            sizedModifier
                .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
                .then(
                    if (spec.shadowElevation > 0.dp) {
                        Modifier.shadow(
                            elevation = spec.shadowElevation,
                            shape = shape,
                            ambientColor = spec.shadowColor.copy(alpha = spec.shadowAlpha * 0.7f),
                            spotColor = spec.shadowColor.copy(alpha = spec.shadowAlpha)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .background(spec.fallbackSurface)
                .border(0.6.dp, spec.fallbackBorderColor, shape)
        }
    }
}

@Composable
fun QFunGlassSurface(
    tier: GlassTier,
    modifier: Modifier = Modifier,
    shape: Shape = QFunTheme.shapes.card,
    backdrop: Backdrop? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    pressedScale: Float = 0.955f,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = QFunTheme.colors
    val style = QFunTheme.style
    val spec = remember(tier, colors, style) { GlassTokens.specFor(tier, colors, style) }
    val resolvedBackdrop = resolveBackdropForTier(tier, backdrop)
    val capability = GlassCapability.current

    // Fast path for degraded mode or missing backdrop: zero position/size observers or offscreen layers.
    if (!capability.usesBackdropCapture || resolvedBackdrop == null) {
        Box(
            modifier = modifier
                .then(
                    if (onClick != null && enabled) {
                        Modifier.qfunSpatialPress(
                            enabled = true,
                            pressedScale = pressedScale,
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
                .qfunGlass(tier = tier, shape = shape, backdrop = null)
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(shape)
                            .clickable(
                                enabled = enabled,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onClick
                            )
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                modifier = Modifier.clip(shape),
                propagateMinConstraints = true,
                content = content
            )
        }
        return
    }

    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenHeightPx = remember(configuration.screenHeightDp, density.density) {
        (configuration.screenHeightDp * density.density).toInt().coerceAtLeast(1)
    }
    val safeSingleLayerMaxPx = rememberSafeSingleLayerMaxPx()
    val bleedPx = remember(density.density) { with(density) { 220.dp.toPx().toInt() } }
    val stepPx = remember(density.density) { with(density) { 128.dp.toPx().toInt().coerceAtLeast(64) } }
    val hysteresisMarginPx = remember(density.density) { with(density) { 56.dp.toPx().toInt() } }

    var cardHeightPx by remember { mutableIntStateOf(0) }
    var visTopPx by remember { mutableIntStateOf(0) }
    var visBottomPx by remember { mutableIntStateOf(0) }

    val sizeTracker = Modifier.onSizeChanged { size ->
        if (size.height != cardHeightPx) {
            cardHeightPx = size.height
        }
    }

    val isTallViewportGlass by remember(safeSingleLayerMaxPx) {
        derivedStateOf { cardHeightPx > safeSingleLayerMaxPx }
    }

    if (isTallViewportGlass) {
        val tallPositionTracker = Modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            val h = coords.size.height
            val previousSlice = if (h != cardHeightPx) {
                cardHeightPx = h
                null
            } else {
                TallGlassSlice(visTopPx, visBottomPx)
            }
            val rootH = coords.findRootCoordinates().size.height
            val viewportH = if (rootH > 0) rootH else screenHeightPx
            val slice = computeTallGlassSlice(
                cardHeightPx = h,
                topInWindowPx = coords.positionInWindow().y.toInt(),
                viewportHeightPx = viewportH,
                desiredBleedPx = bleedPx,
                stepPx = stepPx,
                previousSlice = previousSlice,
                hysteresisMarginPx = hysteresisMarginPx
            )
            if (slice.topPx != visTopPx || slice.bottomPx != visBottomPx) {
                visTopPx = slice.topPx
                visBottomPx = slice.bottomPx
            }
        }
        Box(
            modifier = modifier
                .then(tallPositionTracker)
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(shape)
                            .clickable(
                                enabled = enabled,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onClick
                            )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Viewport-bounded crystal backdrop layer isolated in its own recomposition scope
            // so scrolling updates never recompose card content rows.
            TallGlassBackdropSlice(
                cardHeightProvider = { cardHeightPx },
                visTopProvider = { visTopPx },
                visBottomProvider = { visBottomPx },
                shape = shape,
                spec = spec,
                resolvedBackdrop = resolvedBackdrop,
                capability = capability,
                modifier = Modifier.matchParentSize()
            )

            // Foreground content (determines card height; clipped cleanly to full card shape)
            Box(
                modifier = Modifier.clip(shape),
                propagateMinConstraints = true,
                content = content
            )
        }
        return
    }

    val useOpticalPress = onClick != null &&
        enabled &&
        capability.usesOpticalRefraction

    if (useOpticalPress) {
        val scope = rememberCoroutineScope()
        val interactiveHighlight = remember(scope) {
            InteractiveHighlight(animationScope = scope)
        }
        val isCompactControl = tier == GlassTier.FloatingBar || tier == GlassTier.TopBar
        val liquidLayerBlock: GraphicsLayerScope.() -> Unit = {
            val width = size.width
            val height = size.height
            val progress = interactiveHighlight.pressProgress
            val offset = interactiveHighlight.offset
            if (width > 0f && height > 0f && (progress > 0.001f || offset != Offset.Zero)) {
                val maxInflatePx = if (isCompactControl) 4f.dp.toPx() else 3f.dp.toPx()
                val inflateCap = if (isCompactControl) 1.10f else 1.025f
                val targetScale = (1f + maxInflatePx / height).coerceAtMost(inflateCap)
                val baseScale = lerp(1f, targetScale, progress)

                val maxOffset = size.minDimension
                val initialDerivative = if (isCompactControl) 0.045f else 0.015f
                translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)

                val maxDragScale = (if (isCompactControl) 4f.dp.toPx() else 2f.dp.toPx()) / height
                val offsetAngle = atan2(offset.y, offset.x)
                val maxDim = size.maxDimension
                scaleX = baseScale +
                    maxDragScale * abs(cos(offsetAngle) * offset.x / maxDim) *
                    (width / height).fastCoerceAtMost(1f)
                scaleY = baseScale +
                    maxDragScale * abs(sin(offsetAngle) * offset.y / maxDim) *
                    (height / width).fastCoerceAtMost(1f)
            }
        }

        Box(
            modifier = modifier
                .then(sizeTracker)
                .clickable(
                    enabled = true,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        ) {
            // Recreate only the backdrop node when shape changes so DrawBackdropNode's constant
            // layoutLayerBlock clip GraphicsLayer updates immediately without canceling gestures.
            key(shape) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .qfunGlass(
                            tier = tier,
                            shape = shape,
                            backdrop = resolvedBackdrop,
                            layerBlock = liquidLayerBlock
                        )
                )
            }
            Box(
                modifier = Modifier
                    .graphicsLayer(liquidLayerBlock)
                    .clip(shape)
                    .then(interactiveHighlight.modifier)
                    .then(interactiveHighlight.gestureModifier),
                propagateMinConstraints = true,
                content = content
            )
        }
    } else {
        Box(
            modifier = modifier
                .then(sizeTracker)
                .then(
                    if (onClick != null && enabled) {
                        Modifier.qfunSpatialPress(
                            enabled = true,
                            pressedScale = pressedScale,
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // Keep shadow unclipped on the outer Box while recreating only the glass backdrop node.
            key(shape) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .qfunGlass(tier = tier, shape = shape, backdrop = resolvedBackdrop)
                )
            }
            Box(
                modifier = Modifier.clip(shape),
                propagateMinConstraints = true,
                content = content
            )
        }
    }
}

@Composable
private fun TallGlassBackdropSlice(
    cardHeightProvider: () -> Int,
    visTopProvider: () -> Int,
    visBottomProvider: () -> Int,
    shape: Shape,
    spec: GlassSpec,
    resolvedBackdrop: Backdrop,
    capability: GlassCapabilityTier,
    modifier: Modifier = Modifier
) {
    val cardHeightPx = cardHeightProvider()
    val visTop = visTopProvider().coerceIn(0, cardHeightPx)
    val visBottom = visBottomProvider().coerceIn(visTop, cardHeightPx)
    val visHeight = (visBottom - visTop).coerceIn(0, TALL_GLASS_MAX_SLICE_PX)
    val baseCornerDp = (shape as? RoundedRectangle)?.cornerRadius ?: 20.dp
    val cornerStyle = (shape as? RoundedRectangularShape)?.style ?: QFunTheme.shapes.style
    val sliceAtTop = visTop == 0
    val sliceAtBottom = visTop + visHeight >= cardHeightPx
    val sliceShape = if (sliceAtTop && sliceAtBottom) {
        shape
    } else {
        UnevenRoundedRectangle(
            topStart = if (sliceAtTop) baseCornerDp else 0.dp,
            topEnd = if (sliceAtTop) baseCornerDp else 0.dp,
            bottomEnd = if (sliceAtBottom) baseCornerDp else 0.dp,
            bottomStart = if (sliceAtBottom) baseCornerDp else 0.dp,
            style = cornerStyle
        )
    }

    Box(modifier = modifier.clip(shape)) {
        if (visHeight > 0) {
            val sliceMod = Modifier.layout { measurable, constraints ->
                val w = constraints.maxWidth
                val h = visHeight.coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) {
                    placeable.place(0, visTop)
                }
            }

            key(sliceShape) {
                if (capability.usesOpticalRefraction) {
                    Box(
                        modifier = sliceMod.drawBackdrop(
                            backdrop = resolvedBackdrop,
                            shape = { sliceShape },
                            effects = {
                                if (size.maxDimension <= TALL_GLASS_MAX_SLICE_PX.toFloat()) {
                                    colorControls(
                                        brightness = spec.brightness,
                                        contrast = spec.contrast,
                                        saturation = spec.saturation
                                    )
                                    if (spec.blurRadius > 0.dp) {
                                        blur(spec.blurRadius.toPx())
                                    }
                                    if (spec.lensHeight > 0.dp && spec.lensAmount > 0.dp) {
                                        lens(
                                            refractionHeight = spec.lensHeight.toPx(),
                                            refractionAmount = spec.lensAmount.toPx(),
                                            depthEffect = spec.useDepthEffect,
                                            chromaticAberration = false
                                        )
                                    }
                                }
                            },
                            highlight = {
                                Highlight(
                                    width = spec.highlightWidth,
                                    alpha = spec.highlightAlpha,
                                    style = HighlightStyle.Plain(color = spec.highlightColor)
                                )
                            },
                            shadow = null,
                            innerShadow = null,
                            onDrawSurface = { drawRect(spec.surfaceTint) }
                        )
                    )
                } else {
                    Box(
                        modifier = sliceMod.drawBackdrop(
                            backdrop = resolvedBackdrop,
                            shape = { sliceShape },
                            effects = {
                                if (size.maxDimension <= TALL_GLASS_MAX_SLICE_PX.toFloat() && spec.blurOnlyRadius > 0.dp) {
                                    blur(spec.blurOnlyRadius.toPx())
                                }
                            },
                            highlight = null,
                            shadow = null,
                            innerShadow = null,
                            onDrawSurface = { drawRect(spec.blurOnlySurfaceTint) }
                        )
                    )
                }
            }
        }
    }
}

internal data class TallGlassSlice(
    val topPx: Int,
    val bottomPx: Int
) {
    val heightPx: Int get() = (bottomPx - topPx).coerceAtLeast(0)
}

// TallViewportGlass disables ShadowNode (shadow = null), so only blur padding (~36-48px)
// is added on top of the slice height, staying safely below HWUI's 4096px texture ceiling.
internal const val TALL_GLASS_MAX_SLICE_PX = 3840

internal fun computeTallGlassSlice(
    cardHeightPx: Int,
    topInWindowPx: Int,
    viewportHeightPx: Int,
    desiredBleedPx: Int,
    stepPx: Int,
    maxSlicePx: Int = TALL_GLASS_MAX_SLICE_PX,
    previousSlice: TallGlassSlice? = null,
    hysteresisMarginPx: Int = 0
): TallGlassSlice {
    if (cardHeightPx <= 0 || viewportHeightPx <= 0 || maxSlicePx <= 0) {
        return TallGlassSlice(0, 0)
    }

    val visibleTop = (-topInWindowPx).coerceIn(0, cardHeightPx)
    val visibleBottom = (viewportHeightPx - topInWindowPx).coerceIn(visibleTop, cardHeightPx)

    if (previousSlice != null &&
        visibleBottom > visibleTop &&
        previousSlice.topPx in 0..cardHeightPx &&
        previousSlice.bottomPx in previousSlice.topPx..cardHeightPx &&
        previousSlice.heightPx in 1..maxSlicePx
    ) {
        val margin = hysteresisMarginPx.coerceAtLeast(0)
        val coversTop = previousSlice.topPx == 0 ||
            previousSlice.topPx <= (visibleTop - margin).coerceAtLeast(0)
        val coversBottom = previousSlice.bottomPx == cardHeightPx ||
            previousSlice.bottomPx >= (visibleBottom + margin).coerceAtMost(cardHeightPx)
        if (coversTop && coversBottom) {
            return previousSlice
        }
    }

    val safeStep = stepPx.coerceAtLeast(1)
    val maxBleed = ((maxSlicePx - viewportHeightPx) / 2 - safeStep).coerceAtLeast(0)
    val bleed = desiredBleedPx.coerceIn(0, maxBleed)

    val rawTop = (-topInWindowPx - bleed).coerceIn(0, cardHeightPx)
    val rawBottom = (viewportHeightPx - topInWindowPx + bleed).coerceIn(rawTop, cardHeightPx)
    if (rawBottom <= rawTop) {
        return TallGlassSlice(rawTop, rawTop)
    }

    var nextTop = if (rawTop <= safeStep) 0 else (rawTop / safeStep) * safeStep
    var nextBottom = if (cardHeightPx - rawBottom <= safeStep) {
        cardHeightPx
    } else {
        (((rawBottom + safeStep - 1) / safeStep) * safeStep).coerceAtMost(cardHeightPx)
    }

    if (nextBottom - nextTop > maxSlicePx) {
        val visibleStart = (-topInWindowPx).coerceIn(0, cardHeightPx)
        val visibleEnd = (viewportHeightPx - topInWindowPx).coerceIn(visibleStart, cardHeightPx)
        var excess = (nextBottom - nextTop) - maxSlicePx
        val topBleed = (visibleStart - nextTop).coerceAtLeast(0)
        val bottomBleed = (nextBottom - visibleEnd).coerceAtLeast(0)
        if (topBleed + bottomBleed > 0) {
            val trimTop = ((excess.toLong() * topBleed) / (topBleed + bottomBleed)).toInt()
                .coerceAtMost(topBleed)
            nextTop += trimTop
            excess -= trimTop
            val trimBottom = excess.coerceAtMost(bottomBleed)
            nextBottom -= trimBottom
            excess -= trimBottom
            if (excess > 0) {
                val extraTop = excess.coerceAtMost((visibleStart - nextTop).coerceAtLeast(0))
                nextTop += extraTop
                excess -= extraTop
            }
        }
        if (excess > 0) {
            val center = (visibleStart + visibleEnd) / 2
            nextTop = (center - maxSlicePx / 2).coerceIn(0, (cardHeightPx - maxSlicePx).coerceAtLeast(0))
            nextBottom = (nextTop + maxSlicePx).coerceAtMost(cardHeightPx)
        }
    }

    return TallGlassSlice(nextTop, nextBottom)
}
