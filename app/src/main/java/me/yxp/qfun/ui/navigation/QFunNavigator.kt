package me.yxp.qfun.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import com.kyant.shapes.RoundedRectangle

enum class NavDirection {
    Push,
    Pop,
    Replace
}

/**
 * Lightweight, zero-dependency type-safe back-stack navigator with VisionOS spatial depth
 * transitions and interactive left-edge swipe-back gesture.
 */
@Stable
class QFunNavigator<R : Any>(initialRoute: R) {
    private val stack = mutableStateListOf(initialRoute)

    var lastDirection: NavDirection by mutableStateOf(NavDirection.Push)
        private set

    val current: R
        get() = stack.last()

    val depth: Int
        get() = stack.size

    val canPop: Boolean
        get() = stack.size > 1

    fun navigate(route: R) {
        if (stack.lastOrNull() == route) return
        lastDirection = NavDirection.Push
        stack.add(route)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        lastDirection = NavDirection.Pop
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun replace(route: R) {
        if (stack.lastOrNull() == route) return
        lastDirection = NavDirection.Replace
        if (stack.isNotEmpty()) {
            stack[stack.lastIndex] = route
        } else {
            stack.add(route)
        }
    }

    fun popToRoot() {
        if (stack.size <= 1) return
        lastDirection = NavDirection.Pop
        while (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        }
    }
}

@Composable
fun <R : Any> rememberQFunNavigator(initialRoute: R): QFunNavigator<R> =
    remember(initialRoute) { QFunNavigator(initialRoute) }

@Composable
fun <R : Any> QFunNavHost(
    navigator: QFunNavigator<R>,
    modifier: Modifier = Modifier,
    handleBackPress: Boolean = true,
    enableEdgeSwipeBack: Boolean = true,
    content: @Composable (R) -> Unit
) {
    if (handleBackPress) {
        BackHandler(enabled = navigator.canPop) {
            navigator.pop()
        }
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragOffsetPx = remember { Animatable(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val popThresholdPx = widthPx * 0.28f
        val swipeFraction = (dragOffsetPx.value / widthPx).coerceIn(0f, 1f)
        val cornerRadius = (28f * swipeFraction).dp

        // Dynamic dark dimming backdrop visible behind the dragged screen
        if (swipeFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f * (1f - swipeFraction)))
            )
        }

        AnimatedContent(
            targetState = navigator.current,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragOffsetPx.value
                    val scale = 1f - 0.045f * swipeFraction
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (cornerRadius > 0.dp) {
                        Modifier.clip(RoundedRectangle(cornerRadius, QFunTheme.shapes.style))
                    } else {
                        Modifier
                    }
                ),
            transitionSpec = {
                when (navigator.lastDirection) {
                    NavDirection.Push -> ContentTransform(
                        targetContentEnter = slideInHorizontally(QFunMotion.emphasizedTween()) { it } +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = QFunMotion.emphasizedTween()
                            ) +
                            fadeIn(QFunMotion.fastTween()),
                        initialContentExit = slideOutHorizontally(QFunMotion.emphasizedTween()) {
                            -(it * 0.20f).toInt()
                        } +
                            scaleOut(
                                targetScale = 0.94f,
                                animationSpec = QFunMotion.emphasizedTween()
                            ) +
                            fadeOut(
                                animationSpec = QFunMotion.standardTween(),
                                targetAlpha = 0.5f
                            ),
                        targetContentZIndex = 1f
                    )

                    NavDirection.Pop -> ContentTransform(
                        targetContentEnter = slideInHorizontally(QFunMotion.emphasizedTween()) {
                            -(it * 0.20f).toInt()
                        } +
                            scaleIn(
                                initialScale = 0.94f,
                                animationSpec = QFunMotion.emphasizedTween()
                            ) +
                            fadeIn(
                                animationSpec = QFunMotion.standardTween(),
                                initialAlpha = 0.5f
                            ),
                        initialContentExit = slideOutHorizontally(QFunMotion.emphasizedTween()) { it } +
                            fadeOut(QFunMotion.fastTween()),
                        targetContentZIndex = 0f
                    )

                    NavDirection.Replace -> {
                        fadeIn(QFunMotion.standardTween()) togetherWith fadeOut(QFunMotion.fastTween())
                    }
                }
            },
            label = "qfunNavHost"
        ) { route ->
            content(route)
        }

        // Left-edge interactive swipe-back strip when navigation stack can pop
        if (enableEdgeSwipeBack && navigator.canPop) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(navigator.depth, widthPx) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                val next = (dragOffsetPx.value + dragAmount).coerceAtLeast(0f)
                                if (dragAmount > 0f || dragOffsetPx.value > 0f) {
                                    change.consume()
                                    scope.launch { dragOffsetPx.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                if (dragOffsetPx.value > popThresholdPx) {
                                    QFunHaptics.tick(haptic)
                                    scope.launch {
                                        dragOffsetPx.snapTo(0f)
                                        navigator.pop()
                                    }
                                } else {
                                    scope.launch {
                                        dragOffsetPx.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.72f, stiffness = 460f)
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffsetPx.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.72f, stiffness = 460f)
                                    )
                                }
                            }
                        )
                    }
            )
        }
    }
}
