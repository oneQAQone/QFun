package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress

enum class QFunButtonStyle {
    Primary,
    Secondary,
    Success,
    Danger,
    DangerFilled,
    Ghost
}

@Composable
fun QFunButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: QFunButtonStyle = QFunButtonStyle.Primary,
    enabled: Boolean = true,
    shape: Shape = QFunTheme.shapes.button,
    minHeight: Dp = 46.dp,
    leadingIcon: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val isDark = colors.isDark

    val bgColor: Color
    val contentColor: Color
    val borderColor: Color?
    val borderWidth: Dp

    when (style) {
        QFunButtonStyle.Primary -> {
            bgColor = colors.accent
            contentColor = Color.White
            borderColor = Color.White.copy(alpha = 0.22f)
            borderWidth = 0.5.dp
        }

        QFunButtonStyle.DangerFilled -> {
            bgColor = colors.danger
            contentColor = Color.White
            borderColor = Color.White.copy(alpha = 0.22f)
            borderWidth = 0.5.dp
        }

        QFunButtonStyle.Secondary -> {
            bgColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
            contentColor = colors.textPrimary
            borderColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
            borderWidth = 0.6.dp
        }

        QFunButtonStyle.Success -> {
            bgColor = colors.success.copy(alpha = if (isDark) 0.28f else 0.14f)
            contentColor = if (isDark) Color(0xFF5CE682) else colors.success
            borderColor = null
            borderWidth = 0.dp
        }

        QFunButtonStyle.Danger -> {
            bgColor = colors.danger.copy(alpha = if (isDark) 0.28f else 0.14f)
            contentColor = if (isDark) Color(0xFFFF7A72) else colors.danger
            borderColor = null
            borderWidth = 0.dp
        }

        QFunButtonStyle.Ghost -> {
            bgColor = Color.Transparent
            contentColor = colors.accent
            borderColor = null
            borderWidth = 0.dp
        }
    }

    Box(
        modifier = modifier
            .qfunSpatialPress(enabled = enabled, pressedScale = 0.965f, shape = shape)
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = minHeight)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderColor != null) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

enum class QFunTone {
    Accent,
    Success,
    Danger,
    Neutral
}

@Composable
fun QFunCompactButton(
    text: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tone: QFunTone = QFunTone.Accent,
    enabled: Boolean = onClick != null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val isDark = colors.isDark
    val shape = QFunTheme.shapes.pill
    val tintAlpha = if (isDark) 0.30f else 0.15f

    val (bgColor, fgColor) = when (tone) {
        QFunTone.Accent -> colors.accent.copy(alpha = tintAlpha) to colors.accentContent
        QFunTone.Success -> colors.success.copy(alpha = tintAlpha) to (if (isDark) Color(0xFF5CE682) else colors.success)
        QFunTone.Danger -> colors.danger.copy(alpha = tintAlpha) to (if (isDark) Color(0xFFFF7A72) else colors.danger)
        QFunTone.Neutral -> (if (isDark) Color.White.copy(alpha = 0.16f) else Color(0x160A1224)) to colors.textSecondary
    }

    Box(
        modifier = modifier
            .qfunSpatialPress(enabled = enabled && onClick != null, pressedScale = 0.94f, shape = shape)
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = 30.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (onClick != null && enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 13.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
