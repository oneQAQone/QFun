package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import kotlinx.coroutines.flow.collectLatest
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

/**
 * Notched-border floating-label glass text field:
 * - True Canvas stroke cutout on the top border (zero opaque patch behind the floating label).
 * - Subtle split recessed tint for readability across glass surfaces.
 * - Whole-container tap-to-focus, AGSL touch shimmer, micro-lift (`1.008f`), and focus aura.
 * - Physical horizontal error shake, haptic confirmation, supporting feedback, and tabular counter.
 */
@Composable
fun QFunTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    hint: String = "",
    supportingText: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    clearable: Boolean = false,
    maxLength: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val cornerDp = QFunTheme.shapes.inputCornerDp
    val shape = QFunTheme.shapes.input
    val focusRequester = remember { FocusRequester() }
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }

    val state = rememberTextFieldState(initialText = value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    var isFocused by remember { mutableStateOf(false) }

    val shakeOffset = remember { Animatable(0f) }
    var wasError by remember { mutableStateOf(isError) }

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }

    LaunchedEffect(state, maxLength) {
        snapshotFlow { state.text.toString() }.collectLatest { current ->
            val clamped = if (maxLength != null && current.length > maxLength) {
                val trimmed = current.take(maxLength)
                state.setTextAndPlaceCursorAtEnd(trimmed)
                trimmed
            } else {
                current
            }
            if (clamped != value) {
                latestOnValueChange(clamped)
            }
        }
    }

    LaunchedEffect(isError) {
        if (isError && !wasError) {
            QFunHaptics.confirm(haptic)
            val peaks = listOf(-9f, 9f, -5f, 5f, 0f)
            for (dpPeak in peaks) {
                val px = with(density) { dpPeak.dp.toPx() }
                shakeOffset.animateTo(px, tween(durationMillis = 55))
            }
        }
        wasError = isError
    }

    val hasLabel = !label.isNullOrEmpty()
    val hasText = state.text.isNotEmpty()
    val isFloated = isFocused || hasText

    val textMeasurer = rememberTextMeasurer()
    val floatedLabelStyle = remember(typography.bodyLarge) {
        typography.bodyLarge.copy(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 14.sp
        )
    }
    val floatedLabelWidthPx = remember(label, floatedLabelStyle) {
        if (hasLabel) {
            textMeasurer.measure(
                text = label.orEmpty(),
                style = floatedLabelStyle,
                maxLines = 1
            ).size.width.toFloat()
        } else {
            0f
        }
    }

    val floatProgress by animateFloatAsState(
        targetValue = if (isFloated) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f),
        label = "notchedLabelProgress"
    )
    val containerScale by animateFloatAsState(
        targetValue = if (isFocused) 1.008f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 440f),
        label = "inputFocusScale"
    )
    val topFill by animateColorAsState(
        targetValue = when {
            isDark && isFocused -> Color(0x401A1D24)
            isDark -> Color(0x28101216)
            isFocused -> Color(0x52FFFFFF)
            else -> Color(0x28FFFFFF)
        },
        animationSpec = QFunMotion.fastTween(),
        label = "textFieldTopFill"
    )
    val bottomFill by animateColorAsState(
        targetValue = when {
            isDark && isFocused -> Color(0x321E222B)
            isDark -> Color(0x2014171D)
            isFocused -> Color(0x74FFFFFF)
            else -> Color(0x46FFFFFF)
        },
        animationSpec = QFunMotion.fastTween(),
        label = "textFieldBottomFill"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            isError -> if (isDark) Color(0xFFFF7A72) else colors.danger
            isFocused -> colors.accentContent
            isFloated -> if (isDark) Color(0xFFD2DCEB) else colors.textSecondary
            isDark -> Color(0xFFB6C2D9)
            else -> colors.textSecondary
        },
        animationSpec = QFunMotion.fastTween(),
        label = "textFieldLabelColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isFocused || isError) 1.4.dp else 0.85.dp,
        animationSpec = QFunMotion.fastTween(),
        label = "textFieldBorderW"
    )

    val rimBrush = remember(isFocused, isError, isDark, colors.accent, colors.accentContent, colors.danger) {
        when {
            isError -> SolidColor(if (isDark) Color(0xFFFF6961) else colors.danger)
            isFocused -> Brush.linearGradient(
                listOf(
                    colors.accent,
                    if (isDark) colors.accentContent else colors.accent.copy(alpha = 0.82f)
                )
            )
            isDark -> SolidColor(Color.White.copy(alpha = 0.28f))
            else -> SolidColor(Color(0x440A1224))
        }
    }
    val glowColor = when {
        isError -> colors.danger
        isFocused -> colors.accent
        else -> null
    }
    val showCounter = maxLength != null && (isFocused || hasText)
    val labelStartDp = (cornerDp + 5.dp).coerceAtLeast(19.dp)
    val restingTopPx = with(density) { (7.dp + 16.dp).toPx() }
    val restingStartPx = with(density) { (if (leadingContent != null) 46.dp else 16.dp).toPx() }
    val floatedStartPx = with(density) { labelStartDp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = shakeOffset.value
                scaleX = containerScale
                scaleY = containerScale
            }
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (hasLabel) 7.dp else 0.dp)
                    .heightIn(min = 52.dp)
                    .then(
                        if (glowColor != null) {
                            Modifier.shadow(
                                elevation = 8.dp,
                                shape = shape,
                                clip = false,
                                ambientColor = glowColor.copy(alpha = 0.22f),
                                spotColor = glowColor.copy(alpha = 0.26f)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(shape)
                    .drawBehind {
                        if (size.minDimension <= 0f) return@drawBehind
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(topFill, bottomFill)
                            )
                        )
                    }
                    .then(interactiveHighlight.modifier)
                    .then(interactiveHighlight.gestureModifier)
                    .drawNotchedBorder(
                        shape = shape,
                        borderWidth = borderWidth,
                        cornerDp = cornerDp,
                        labelStartDp = labelStartDp,
                        floatedLabelWidthPx = floatedLabelWidthPx,
                        hasLabel = hasLabel,
                        floatProgress = floatProgress,
                        rimBrush = rimBrush
                    )
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { focusRequester.requestFocus() }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (leadingContent != null) {
                        leadingContent()
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    BasicTextField(
                        state = state,
                        enabled = enabled,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onFocusChanged { isFocused = it.isFocused },
                        textStyle = typography.bodyLarge.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        lineLimits = if (singleLine) {
                            TextFieldLineLimits.SingleLine
                        } else {
                            TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 6)
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = imeAction
                        ),
                        onKeyboardAction = onImeAction?.let { action ->
                            KeyboardActionHandler { action() }
                        },
                        decorator = { innerTextField ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                val showHint = hint.isNotEmpty() && state.text.isEmpty() && (!hasLabel || isFocused)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showHint,
                                    enter = fadeIn(QFunMotion.fastTween()),
                                    exit = fadeOut(QFunMotion.fastTween())
                                ) {
                                    Text(
                                        text = hint,
                                        style = typography.bodyLarge,
                                        color = if (isDark) Color(0xFFABB7CF) else colors.textTertiary,
                                        maxLines = 1
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    if (clearable && enabled) {
                        ClearFieldButton(
                            visible = hasText,
                            isDark = isDark,
                            onClear = {
                                QFunHaptics.tick(haptic)
                                onValueChange("")
                            }
                        )
                    }

                    if (trailingContent != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        trailingContent()
                    }
                }
            }

            if (hasLabel) {
                val labelSize = lerp(15f, 11.5f, floatProgress).sp
                val labelLineH = lerp(20f, 14f, floatProgress).sp
                val labelShadow = if (isDark && isFloated) {
                    Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 0.5f), 4f)
                } else {
                    null
                }
                Text(
                    text = label.orEmpty(),
                    style = typography.bodyLarge.copy(
                        fontSize = labelSize,
                        lineHeight = labelLineH,
                        fontWeight = if (isFloated) FontWeight.SemiBold else FontWeight.Normal,
                        shadow = labelShadow
                    ),
                    color = labelColor,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer {
                            translationX = lerp(restingStartPx, floatedStartPx, floatProgress)
                            translationY = lerp(restingTopPx, 0f, floatProgress)
                        }
                )
            }
        }

        TextFieldFooter(
            supportingText = supportingText,
            isError = isError,
            showCounter = showCounter,
            textLength = state.text.length,
            maxLength = maxLength
        )
    }
}

private fun Modifier.drawNotchedBorder(
    shape: Shape,
    borderWidth: Dp,
    cornerDp: Dp,
    labelStartDp: Dp,
    floatedLabelWidthPx: Float,
    hasLabel: Boolean,
    floatProgress: Float,
    rimBrush: Brush
): Modifier = drawWithContent {
    drawContent()
    val sw = borderWidth.toPx()
    val halfSw = sw / 2f
    val cornerR = cornerDp.toPx()
    val w = size.width
    val h = size.height
    if (w <= sw * 2f || h <= sw * 2f) return@drawWithContent

    val insetSize = Size((w - sw).coerceAtLeast(1f), (h - sw).coerceAtLeast(1f))
    val outline = shape.createOutline(insetSize, layoutDirection, this)
    val drawStroke: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
        translate(halfSw, halfSw) {
            drawOutline(
                outline = outline,
                brush = rimBrush,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }

    val gapPad = 4.dp.toPx()
    val fullGapStart = (labelStartDp.toPx() - gapPad).coerceAtLeast(cornerR + 1.dp.toPx())
    val fullGapEnd = (labelStartDp.toPx() + floatedLabelWidthPx + gapPad)
        .coerceAtMost(w - cornerR - 1.dp.toPx())

    if (!hasLabel || floatProgress < 0.02f || fullGapEnd <= fullGapStart) {
        drawStroke()
    } else {
        val gapCenter = (fullGapStart + fullGapEnd) / 2f
        val curGapStart = lerp(gapCenter, fullGapStart, floatProgress)
        val curGapEnd = lerp(gapCenter, fullGapEnd, floatProgress)
        clipRect(
            left = curGapStart,
            top = 0f,
            right = curGapEnd,
            bottom = sw + 2.dp.toPx(),
            clipOp = ClipOp.Difference
        ) {
            drawStroke()
        }
    }
}

@Composable
private fun ClearFieldButton(
    visible: Boolean,
    isDark: Boolean,
    onClear: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(QFunMotion.fastTween()) + scaleIn(
            initialScale = 0.7f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f)
        ),
        exit = fadeOut(QFunMotion.fastTween()) + scaleOut(targetScale = 0.7f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.22f) else Color(0x280A1224))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClear
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "清除",
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

@Composable
private fun TextFieldFooter(
    supportingText: String?,
    isError: Boolean,
    showCounter: Boolean,
    textLength: Int,
    maxLength: Int?
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val typography = QFunTheme.typography

    AnimatedVisibility(
        visible = !supportingText.isNullOrEmpty() || showCounter,
        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!supportingText.isNullOrEmpty()) {
                    if (isError) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color(0xFFFF7A72) else colors.danger)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = supportingText,
                        style = typography.bodySmall,
                        color = if (isError) {
                            if (isDark) Color(0xFFFF7A72) else colors.danger
                        } else {
                            colors.textSecondary
                        }
                    )
                }
            }
            if (showCounter && maxLength != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$textLength/$maxLength",
                    style = typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (textLength >= maxLength) colors.warning else colors.textTertiary,
                    maxLines = 1
                )
            }
        }
    }
}
