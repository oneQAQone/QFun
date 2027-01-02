/*
 * Copyright 2025 Kyant
 * SPDX-License-Identifier: Apache-2.0
 * Modified by the QFun project.
 */

package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.DampedDragAnimation.GestureEnd
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    onSelectedTabClick: ((Int) -> Unit)? = null,
    onTapCancelled: () -> Unit = {},
    tintBackdropContent: Boolean = true,
    onCapsulePress: ((Boolean) -> Unit)? = null,
    capsuleModifier: Modifier = Modifier,
    capsuleContent: Backdrop? = null,
    content: @Composable RowScope.(isBackdrop: Boolean) -> Unit
) {
    if (tabsCount <= 0) return
    val isLightTheme = !isDarkTheme
    val accentColor =
        if (isLightTheme) Color(0xFF0088FF)
        else Color(0xFF0091FF)
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(0.4f)
        else Color(0xFF121212).copy(0.4f)

    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }
        if (tabWidth <= 0f) return@BoxWithConstraints

        val offsetAnimation = remember(tabsCount, tabWidth) { Animatable(0f) }
        val panelOffset by remember(density, offsetAnimation) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val view = LocalView.current
        val animationScope = rememberCoroutineScope()
        val selectedIndex by rememberUpdatedState(selectedTabIndex().coerceIn(0, tabsCount - 1))
        val selectTab by rememberUpdatedState(onTabSelected)
        val clickSelectedTab by rememberUpdatedState(onSelectedTabClick)
        val cancelTap by rememberUpdatedState(onTapCancelled)
        val notifyPress by rememberUpdatedState(onCapsulePress)

        val dampedDragAnimation = remember(animationScope, tabsCount, tabWidth, isLtr, view) {
            var startIndex = selectedIndex
            var dragOffset = 0f
            val step = if (isLtr) tabWidth else -tabWidth
            fun dragTarget() = (startIndex + dragOffset / step).fastCoerceIn(0f, (tabsCount - 1).toFloat())

            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {
                    startIndex = selectedIndex
                    dragOffset = 0f
                    notifyPress?.invoke(true)
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                },
                onDragStopped = { end ->
                    notifyPress?.invoke(false)
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    if (end == GestureEnd.Tap && startIndex == selectedIndex) {
                        clickSelectedTab?.invoke(startIndex)
                    } else {
                        cancelTap()
                        val target = if (end == GestureEnd.Drag && startIndex == selectedIndex) {
                            dragTarget().fastRoundToInt()
                        } else {
                            selectedIndex
                        }
                        settleAt(target.toFloat())
                        animationScope.launch {
                            offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                        }
                        if (target != selectedIndex) selectTab(target)
                    }
                },
                onDrag = { _, dragAmount ->
                    dragOffset += dragAmount.x
                    updateValue(dragTarget())
                    animationScope.launch { offsetAnimation.snapTo(dragOffset) }
                }
            )
        }

        LaunchedEffect(selectedIndex, dampedDragAnimation) {
            if (dampedDragAnimation.targetValue != selectedIndex.toFloat()) {
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        val interactiveHighlight = remember(dampedDragAnimation) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = { content(false) }
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(
                                24f.dp.toPx() * progress,
                                24f.dp.toPx() * progress
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(56.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer(colorFilter = if (tintBackdropContent) ColorFilter.tint(accentColor) else null),
                verticalAlignment = Alignment.CenterVertically,
                content = { content(true) }
            )
        }

        Box(
            modifier = Modifier.matchParentSize().then(capsuleModifier),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .offset { IntOffset((selectedIndex * tabWidth).fastRoundToInt(), 0) }
                    .then(dampedDragAnimation.modifier)
                    .then(interactiveHighlight.gestureModifier)
                    .graphicsLayer {
                        val delta = (dampedDragAnimation.value - selectedIndex) * tabWidth
                        translationX = (if (isLtr) delta else -delta) + panelOffset
                    }
                    .drawBackdrop(
                        backdrop = if (capsuleContent == null) {
                            rememberCombinedBackdrop(backdrop, tabsBackdrop)
                        } else {
                            rememberCombinedBackdrop(backdrop, tabsBackdrop, capsuleContent)
                        },
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            lens(
                                10f.dp.toPx() * progress,
                                14f.dp.toPx() * progress,
                                chromaticAberration = true
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        shadow = {
                            val progress = dampedDragAnimation.pressProgress
                            Shadow(alpha = progress)
                        },
                        innerShadow = {
                            val progress = dampedDragAnimation.pressProgress
                            InnerShadow(
                                radius = 8f.dp * progress,
                                alpha = progress
                            )
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val progress = dampedDragAnimation.pressProgress
                            drawRect(
                                if (isLightTheme) Color.Black.copy(0.1f)
                                else Color.White.copy(0.1f),
                                alpha = 1f - progress
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        }
                    )
                    .height(56.dp)
                    .fillMaxWidth(1f / tabsCount)
            )
        }
    }
}
