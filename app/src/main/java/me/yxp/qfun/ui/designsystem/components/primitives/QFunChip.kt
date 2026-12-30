package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress

@Composable
fun QFunChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingDotColor: Color? = null,
    onClick: () -> Unit
) {
    val colors = QFunTheme.colors
    val shape = CircleShape
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> colors.accent
            colors.isDark -> Color.White.copy(alpha = 0.12f)
            else -> Color.White.copy(alpha = 0.46f)
        },
        animationSpec = QFunMotion.fastTween(),
        label = "chipBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else colors.textPrimary,
        animationSpec = QFunMotion.fastTween(),
        label = "chipFg"
    )
    val rimColor = if (colors.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.56f)

    Box(
        modifier = modifier
            .qfunSpatialPress(enabled = true, pressedScale = 0.94f, shape = shape)
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (!selected) {
                    Modifier.border(0.55.dp, rimColor, shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else leadingDotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = QFunTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Restrained borderless tabular-numeral count badge for headers and sheets.
 */
@Composable
fun QFunCountPill(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    val colors = QFunTheme.colors
    val bgColor = when {
        active -> colors.accent.copy(alpha = if (colors.isDark) 0.34f else 0.20f)
        colors.isDark -> Color.White.copy(alpha = 0.16f)
        else -> Color.White.copy(alpha = 0.56f)
    }
    val fgColor = when {
        active -> colors.accentContent
        colors.isDark -> colors.textSecondary
        else -> colors.textPrimary.copy(alpha = 0.78f)
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 2.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = QFunTheme.typography.labelSmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = fgColor,
            maxLines = 1
        )
    }
}

@Composable
fun QFunDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
    endIndent: Dp = 0.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(0.55.dp)
            .background(QFunTheme.colors.divider)
    )
}

@Composable
fun QFunSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    strokeWidth: Dp = 3.dp,
    color: Color = QFunTheme.colors.accent
) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinnerAngle"
    )

    Canvas(modifier = modifier.size(size)) {
        drawArc(
            color = color.copy(alpha = 0.16f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = rotation,
            sweepAngle = 220f,
            useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
    }
}
