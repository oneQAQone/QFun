package me.yxp.qfun.ui.designsystem.components.chrome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSpinner
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import kotlin.math.roundToInt

@Composable
fun QFunEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val liftShadow = Shadow(
        color = if (colors.isDark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.88f),
        offset = Offset(0f, 0.5f),
        blurRadius = if (colors.isDark) 10f else 14f
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (onAction != null && actionLabel == null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onAction
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (iconRes != null) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.glassTint)
                    .border(
                        0.6.dp,
                        if (colors.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.58f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
        Text(
            text = message,
            style = typography.titleSmall.copy(shadow = liftShadow),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            QFunButton(
                text = actionLabel,
                onClick = onAction,
                style = QFunButtonStyle.Secondary
            )
        }
    }
}

@Composable
fun QFunLoadingState(
    modifier: Modifier = Modifier,
    message: String = ""
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val pillShape = QFunTheme.shapes.pill
    val rimBrush = remember(colors.isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (colors.isDark) 0.50f else 0.94f),
                Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.34f),
                Color.White.copy(alpha = if (colors.isDark) 0.24f else 0.58f)
            )
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .shadow(
                    elevation = 6.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .clip(pillShape)
                .background(colors.glassTint)
                .border(
                    0.65.dp,
                    if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.62f),
                    pillShape
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            QFunSpinner(size = 24.dp, strokeWidth = 2.8.dp)
            if (message.isNotEmpty()) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = message,
                    style = typography.labelLarge,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
fun QFunPullRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTopOffset: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colors = QFunTheme.colors

    val thresholdPx = with(density) { 64.dp.toPx() }
    val maxOffsetPx = with(density) { 140.dp.toPx() }

    val state = remember(thresholdPx, maxOffsetPx) {
        PullRefreshState(
            scope = scope,
            onRefresh = onRefresh,
            threshold = thresholdPx,
            maxOffset = maxOffsetPx
        )
    }

    LaunchedEffect(isRefreshing) {
        state.setRefreshing(isRefreshing)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(state.connection)
    ) {
        content()

        val progress = (state.offsetY.value / thresholdPx).coerceIn(0f, 1f)
        val indicatorRim = remember(colors.isDark) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (colors.isDark) 0.54f else 0.95f),
                    Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.34f),
                    Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.62f)
                )
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = indicatorTopOffset)
                .offset {
                    IntOffset(0, (state.offsetY.value - 42.dp.toPx()).roundToInt())
                }
                .alpha(if (isRefreshing) 1f else progress)
                .size(38.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = colors.textPrimary.copy(alpha = 0.10f),
                    spotColor = colors.textPrimary.copy(alpha = 0.16f)
                )
                .clip(CircleShape)
                .background(colors.glassTintStrong)
                .border(0.85.dp, indicatorRim, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isRefreshing) {
                QFunSpinner(size = 20.dp, strokeWidth = 2.4.dp, color = colors.success)
            } else {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(20.dp),
                    color = colors.success,
                    strokeWidth = 2.4.dp,
                    trackColor = colors.success.copy(alpha = 0.16f)
                )
            }
        }
    }
}

private class PullRefreshState(
    private val scope: CoroutineScope,
    private val onRefresh: () -> Unit,
    private val threshold: Float,
    private val maxOffset: Float
) {
    val offsetY = Animatable(0f)
    private var refreshing = false

    fun setRefreshing(value: Boolean) {
        refreshing = value
        if (!value && offsetY.value > 0f) {
            scope.launch { offsetY.animateTo(0f) }
        }
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            return if (source == NestedScrollSource.UserInput && available.y < 0f && offsetY.value > 0f) {
                val next = (offsetY.value + available.y).coerceAtLeast(0f)
                val consumed = next - offsetY.value
                scope.launch { offsetY.snapTo(next) }
                Offset(0f, consumed)
            } else {
                Offset.Zero
            }
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            return if (source == NestedScrollSource.UserInput && available.y > 0f && !refreshing) {
                val next = (offsetY.value + available.y * 0.5f).coerceAtMost(maxOffset)
                scope.launch { offsetY.snapTo(next) }
                Offset(0f, available.y)
            } else {
                Offset.Zero
            }
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val hadOffset = offsetY.value > 0f
            if (offsetY.value >= threshold) {
                onRefresh()
                offsetY.animateTo(threshold)
            } else if (offsetY.value > 0f) {
                offsetY.animateTo(0f)
            }
            return if (hadOffset) available else Velocity.Zero
        }
    }
}
