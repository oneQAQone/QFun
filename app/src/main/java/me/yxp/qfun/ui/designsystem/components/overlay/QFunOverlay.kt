package me.yxp.qfun.ui.designsystem.components.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.GlassTier
import me.yxp.qfun.ui.designsystem.glass.QFunGlassSurface
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.roundToInt

/**
 * True when rendering inside a [QFunDialogSurface] or [QFunSheetSurface] so nested cards
 * and sections automatically switch to recessed tonal containers instead of double glass.
 */
val LocalInGlassOverlay = staticCompositionLocalOf { false }

/**
 * Reusable centered glass dialog container (works both in-window over Backdrop and inside host Dialogs).
 */
@Composable
fun QFunDialogSurface(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    scrollable: Boolean = true,
    bottomBar: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    QFunGlassSurface(
        tier = GlassTier.Overlay,
        shape = QFunTheme.shapes.dialog,
        modifier = modifier
            .padding(horizontal = 22.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
        ) {
            Text(
                text = title,
                style = typography.titleLarge,
                color = colors.textPrimary
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            val bodyModifier = if (scrollable) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            }

            CompositionLocalProvider(LocalInGlassOverlay provides true) {
                Column(
                    modifier = bodyModifier,
                    content = content
                )
            }

            if (bottomBar != null) {
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = bottomBar
                )
            }
        }
    }
}

/**
 * Reusable glass bottom-sheet container with drag pill handle and optional leading/trailing header slots.
 */
@Composable
fun QFunSheetSurface(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingHeader: (@Composable () -> Unit)? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    scrollable: Boolean = true,
    bottomBar: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    QFunGlassSurface(
        tier = GlassTier.Overlay,
        shape = QFunTheme.shapes.sheet,
        modifier = modifier
            .padding(horizontal = 10.dp)
            .navigationBarsPadding()
            .padding(bottom = 10.dp)
            .fillMaxWidth()
            .widthIn(max = 560.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 14.dp)
                    .width(36.dp)
                    .height(4.5.dp)
                    .clip(CircleShape)
                    .background(colors.textTertiary.copy(alpha = 0.45f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingHeader != null) {
                    leadingHeader()
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = typography.titleLarge,
                        color = colors.textPrimary
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            style = typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                if (trailingHeader != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    trailingHeader()
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val bodyModifier = if (scrollable) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            }

            CompositionLocalProvider(LocalInGlassOverlay provides true) {
                Column(
                    modifier = bodyModifier,
                    content = content
                )
            }

            if (bottomBar != null) {
                Spacer(modifier = Modifier.height(16.dp))
                QFunDivider()
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = bottomBar
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

/**
 * In-window animated centered glass dialog so Backdrop refracts the live screen underneath.
 * Retains the last non-null [state] while playing exit animation.
 */
@Composable
fun <T : Any> QFunGlassDialogHost(
    state: T?,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    content: @Composable (T) -> Unit
) {
    var cached by remember { mutableStateOf(state) }
    if (state != null) cached = state

    QFunGlassDialog(
        visible = state != null,
        onDismiss = onDismiss,
        dismissOnClickOutside = dismissOnClickOutside
    ) {
        cached?.let { content(it) }
    }
}

/**
 * In-window animated glass bottom sheet host retaining last non-null [state] during exit animation.
 */
@Composable
fun <T : Any> QFunGlassSheetHost(
    state: T?,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    content: @Composable (T) -> Unit
) {
    var cached by remember { mutableStateOf(state) }
    if (state != null) cached = state

    QFunGlassBottomSheet(
        visible = state != null,
        onDismiss = onDismiss,
        dismissOnClickOutside = dismissOnClickOutside
    ) {
        cached?.let { content(it) }
    }
}

@Composable
private fun resolvedOverlayScrim(): Color {
    val colors = QFunTheme.colors
    return if (GlassCapability.current.usesBackdropCapture) {
        colors.scrim
    } else {
        if (colors.isDark) Color.Black.copy(alpha = 0.58f) else Color(0xFF0A1020).copy(alpha = 0.34f)
    }
}

/**
 * In-window animated centered glass dialog so Backdrop refracts the live screen underneath.
 */
@Composable
fun QFunGlassDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    handleBack: Boolean = true,
    content: @Composable () -> Unit
) {
    if (visible && handleBack) {
        BackHandler(onBack = onDismiss)
    }

    val scrimColor = resolvedOverlayScrim()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(QFunMotion.fastTween()),
        exit = fadeOut(QFunMotion.fastTween())
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .systemBarsPadding()
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = dismissOnClickOutside,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.88f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f)
                ) + fadeIn(QFunMotion.standardTween()),
                exit = scaleOut(
                    targetScale = 0.94f,
                    animationSpec = QFunMotion.fastTween()
                ) + fadeOut(QFunMotion.fastTween())
            ) {
                Box(
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * In-window animated glass bottom sheet refracting the live screen behind it,
 * with tactile iOS drag-to-dismiss rubber-band physics.
 */
@Composable
fun QFunGlassBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    handleBack: Boolean = true,
    content: @Composable () -> Unit
) {
    if (visible && handleBack) {
        BackHandler(onBack = onDismiss)
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val scrimFadeDistancePx = with(density) { 260.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
        }
    }

    val baseScrim = resolvedOverlayScrim()
    val dragProgress = (dragOffsetY.value / scrimFadeDistancePx).coerceIn(0f, 1f)
    val dynamicScrim = baseScrim.copy(alpha = baseScrim.alpha * (1f - dragProgress * 0.85f))

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(QFunMotion.fastTween()),
        exit = fadeOut(QFunMotion.fastTween())
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dynamicScrim)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = dismissOnClickOutside,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = QFunMotion.emphasizedTween(),
                    initialOffsetY = { it }
                ) + fadeIn(QFunMotion.fastTween()),
                exit = slideOutVertically(
                    animationSpec = QFunMotion.standardTween(),
                    targetOffsetY = { it }
                ) + fadeOut(QFunMotion.fastTween())
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                        .pointerInput(dismissOnClickOutside) {
                            if (!dismissOnClickOutside) return@pointerInput
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY.value > dismissThresholdPx) {
                                        QFunHaptics.tick(haptic)
                                        onDismiss()
                                    } else {
                                        scope.launch {
                                            dragOffsetY.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.72f, stiffness = 480f)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.72f, stiffness = 480f)
                                        )
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    val current = dragOffsetY.value
                                    val next = if (current + dragAmount < 0f) {
                                        // Gentle iOS rubber-band resistance when pulling upward
                                        (current + dragAmount * 0.16f).coerceAtLeast(-28f)
                                    } else {
                                        current + dragAmount
                                    }
                                    scope.launch { dragOffsetY.snapTo(next) }
                                }
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun QFunConfirmDialog(
    visible: Boolean,
    title: String,
    message: String,
    confirmText: String = "确定",
    dismissText: String = "取消",
    confirmStyle: QFunButtonStyle = QFunButtonStyle.Primary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val resolvedConfirmStyle = if (confirmStyle == QFunButtonStyle.Danger) {
        QFunButtonStyle.DangerFilled
    } else {
        confirmStyle
    }
    QFunGlassDialog(visible = visible, onDismiss = onDismiss) {
        QFunDialogSurface(
            title = title,
            bottomBar = {
                if (dismissText.isNotEmpty()) {
                    QFunButton(
                        text = dismissText,
                        onClick = onDismiss,
                        style = QFunButtonStyle.Secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                QFunButton(
                    text = confirmText,
                    onClick = onConfirm,
                    style = resolvedConfirmStyle,
                    modifier = Modifier.weight(1f)
                )
            }
        ) {
            Text(
                text = message,
                style = QFunTheme.typography.bodyLarge,
                color = QFunTheme.colors.textSecondary
            )
        }
    }
}

@Composable
fun QFunTextInputDialog(
    visible: Boolean,
    title: String,
    initialValue: String,
    label: String = "",
    hint: String = "",
    helperText: String? = null,
    errorText: String? = null,
    validator: (String) -> Boolean = { true },
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    confirmText: String = "确定",
    dismissText: String = "取消",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    if (!visible) return
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val valid = validator(text)

    QFunGlassDialog(visible = true, onDismiss = onDismiss) {
        QFunDialogSurface(
            title = title,
            bottomBar = {
                QFunButton(
                    text = dismissText,
                    onClick = onDismiss,
                    style = QFunButtonStyle.Secondary,
                    modifier = Modifier.weight(1f)
                )
                QFunButton(
                    text = confirmText,
                    onClick = { if (valid) onConfirm(text) },
                    enabled = valid,
                    style = QFunButtonStyle.Primary,
                    modifier = Modifier.weight(1f)
                )
            }
        ) {
            QFunTextField(
                value = text,
                onValueChange = { text = it },
                label = label.ifEmpty { null },
                hint = hint,
                supportingText = if (!valid) errorText else helperText,
                isError = !valid,
                clearable = singleLine,
                keyboardType = keyboardType,
                singleLine = singleLine
            )
        }
    }
}
