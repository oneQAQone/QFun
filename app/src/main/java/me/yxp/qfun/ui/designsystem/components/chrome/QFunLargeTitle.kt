package me.yxp.qfun.ui.designsystem.components.chrome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import kotlinx.coroutines.flow.collectLatest
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.glass.GlassTier
import me.yxp.qfun.ui.designsystem.glass.QFunGlassSurface
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress

/**
 * Computes scroll collapse progress (0f at top -> 1f when Large Title scrolls into NavBar).
 */
@Composable
fun rememberCollapseProgress(listState: LazyListState): State<Float> {
    val thresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    return remember(listState, thresholdPx) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
            }
        }
    }
}

@Composable
fun rememberCollapseProgress(scrollState: ScrollState): State<Float> {
    val thresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    return remember(scrollState, thresholdPx) {
        derivedStateOf {
            (scrollState.value / thresholdPx).coerceIn(0f, 1f)
        }
    }
}

/**
 * Compact iOS 26 Collapsible Liquid-Glass Navigation Bar (44dp height) with optional
 * hidden click-to-pop-out FloatingBar search capsule.
 */
@Composable
fun QFunCollapsibleNavBar(
    title: String,
    collapseProgress: Float,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    isSearchExpanded: Boolean = false,
    onSearchExpandedChange: ((Boolean) -> Unit)? = null,
    searchHint: String = "搜索...",
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val searchEnabled = onSearchQueryChange != null && onSearchExpandedChange != null
    val smoothProgress by animateFloatAsState(
        targetValue = collapseProgress.coerceIn(0f, 1f),
        animationSpec = QFunMotion.fastTween(),
        label = "navBarCollapse"
    )
    val isCollapsed = smoothProgress > 0.35f

    val bleedTop = 18.dp
    val bleedBottom = 26.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .offset(y = 6.dp - bleedTop)
            .height(44.dp + bleedTop + bleedBottom),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = isSearchExpanded && searchEnabled,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(
                        animationSpec = tween(durationMillis = 180, delayMillis = 55, easing = QFunMotion.SilkEasing)
                    ) + scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.92f, 0.455f),
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 480f)
                    )) togetherWith (fadeOut(
                        animationSpec = tween(durationMillis = 90, easing = QFunMotion.StandardEasing)
                    ) + scaleOut(
                        targetScale = 0.96f,
                        transformOrigin = TransformOrigin(0.5f, 0.455f),
                        animationSpec = tween(durationMillis = 100, easing = QFunMotion.StandardEasing)
                    )) using SizeTransform(clip = false)
                } else {
                    (fadeIn(
                        animationSpec = tween(durationMillis = 180, delayMillis = 55, easing = QFunMotion.SilkEasing)
                    ) + scaleIn(
                        initialScale = 0.96f,
                        transformOrigin = TransformOrigin(0.5f, 0.455f),
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 480f)
                    )) togetherWith (fadeOut(
                        animationSpec = tween(durationMillis = 90, easing = QFunMotion.StandardEasing)
                    ) + scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.92f, 0.455f),
                        animationSpec = tween(durationMillis = 100, easing = QFunMotion.StandardEasing)
                    )) using SizeTransform(clip = false)
                }
            },
            label = "navBarSearchExpand"
        ) { expanded ->
            if (expanded && searchEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = bleedTop, bottom = bleedBottom)
                        .height(44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpandableSearchCapsule(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        hint = searchHint,
                        modifier = Modifier.weight(1f)
                    )
                    QFunGlassCircleAction(
                        onClick = {
                            QFunHaptics.tick(haptic)
                            focusManager.clearFocus()
                            onSearchQueryChange("")
                            onSearchExpandedChange(false)
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "关闭搜索",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp + bleedTop + bleedBottom)
                ) {
                    if (smoothProgress > 0.02f) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = smoothProgress }
                                .padding(start = 16.dp, end = 16.dp, top = bleedTop, bottom = bleedBottom)
                        ) {
                            QFunGlassSurface(
                                tier = GlassTier.TopBar,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxSize()
                            ) {}
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = bleedTop, bottom = bleedBottom)
                            .height(44.dp)
                    ) {
                        if (showBackButton) {
                            if (!isCollapsed) {
                                QFunGlassCircleAction(
                                    onClick = onBackClick,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                ) {
                                    NavBackChevron(tint = colors.textPrimary)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 3.dp)
                                        .qfunSpatialPress(enabled = true, pressedScale = 0.90f, shape = CircleShape)
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onBackClick
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    NavBackChevron(tint = colors.textPrimary)
                                }
                            }
                        }

                        Text(
                            text = title,
                            style = typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 60.dp)
                                .graphicsLayer {
                                    alpha = ((smoothProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                    translationY = (1f - smoothProgress) * 6f
                                }
                        )

                        if (searchEnabled || actions != null) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = if (isCollapsed) 4.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (searchEnabled) {
                                    QFunGlassCircleAction(
                                        onClick = {
                                            QFunHaptics.tick(haptic)
                                            onSearchExpandedChange(true)
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_search),
                                                contentDescription = "搜索",
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            if (searchQuery.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.accent)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (actions != null) {
                                    actions()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableSearchCapsule(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val typography = QFunTheme.typography
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val state = rememberTextFieldState(initialText = query)
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)

    val capsuleShape = QFunTheme.shapes.pill
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(query) {
        if (state.text.toString() != query) {
            state.setTextAndPlaceCursorAtEnd(query)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collectLatest { current ->
            if (current != query) {
                latestOnQueryChange(current)
            }
        }
    }

    QFunGlassSurface(
        tier = GlassTier.FloatingBar,
        shape = capsuleShape,
        modifier = modifier
            .height(44.dp)
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier)
            .border(
                0.85.dp,
                colors.accent.copy(alpha = if (isDark) 0.55f else 0.45f),
                capsuleShape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            BasicTextField(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                textStyle = typography.bodyLarge.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler { focusManager.clearFocus() },
                decorator = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.text.isEmpty()) {
                            Text(
                                text = hint,
                                style = typography.bodyLarge,
                                color = if (isDark) Color(0xFFB4C0D8) else colors.textSecondary.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                        innerTextField()
                    }
                }
            )
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(QFunMotion.fastTween()) + scaleIn(initialScale = 0.75f),
                exit = fadeOut(QFunMotion.fastTween()) + scaleOut(targetScale = 0.75f)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDark) Color.White.copy(alpha = 0.22f) else Color(0x280A1224)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onQueryChange("") }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "清除搜索",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
    }
}

/**
 * Floating circular Liquid-Glass action button for TopBar left/right slots (e.g. +, gear, back).
 */
@Composable
fun QFunGlassCircleAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val capsule = QFunTheme.shapes.pill
    QFunGlassSurface(
        tier = GlassTier.FloatingBar,
        shape = capsule,
        onClick = onClick,
        pressedScale = 0.89f,
        modifier = modifier.size(40.dp)
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Large Title block with optional aligned tabular count pill badge.
 */
@Composable
fun QFunLargeTitleHeader(
    title: String,
    collapseProgress: Float,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val clamped = collapseProgress.coerceIn(0f, 1f)
    val fade = (1f - clamped * 1.45f).coerceIn(0f, 1f)
    val scale = 1f - clamped * 0.12f
    val titleShadow = Shadow(
        color = if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.72f),
        offset = Offset(0f, 1.5f),
        blurRadius = 8f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 4.dp)
            .graphicsLayer {
                alpha = fade
                scaleX = scale
                scaleY = scale
                translationY = -10f * clamped
            }
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = typography.displayLarge.copy(shadow = titleShadow),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!badgeText.isNullOrEmpty()) {
                Text(
                    text = badgeText,
                    style = typography.titleSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        shadow = titleShadow
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        if (!subtitle.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = typography.bodySmall.copy(shadow = titleShadow),
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun NavBackChevron(tint: Color) {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_left),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(17.dp)
    )
}
