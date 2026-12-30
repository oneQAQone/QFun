package me.yxp.qfun.ui.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam

@Immutable
data class DropdownOption<T>(
    val value: T,
    val label: String
)

@Composable
fun <T> DropdownRow(
    title: String,
    selected: T,
    options: List<DropdownOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val density = LocalDensity.current
    var expanded by remember { mutableStateOf(false) }

    val currentLabel = options.firstOrNull { it.value == selected }?.label
        ?: options.firstOrNull()?.label.orEmpty()
    val highlightColor = if (expanded) colors.accent else colors.textSecondary

    val positionProvider = remember(density) {
        DropdownPositionProvider(
            screenMarginPx = with(density) { 12.dp.roundToPx() },
            verticalGapPx = with(density) { 6.dp.roundToPx() },
            endInsetPx = with(density) { 12.dp.roundToPx() }
        )
    }

    Box(modifier = modifier) {
        SettingRow(
            title = title,
            subtitle = description,
            enabled = enabled,
            onClick = { if (enabled) expanded = !expanded },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = currentLabel,
                        style = typography.bodyMedium.copy(
                            fontWeight = if (expanded) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = highlightColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_chevrons_up_down),
                        contentDescription = null,
                        tint = highlightColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        )

        if (expanded) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = true
                )
            ) {
                val shape = QFunTheme.shapes.menu
                val rimBrush = remember(colors.isDark) {
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (colors.isDark) 0.56f else 0.96f),
                            Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.36f),
                            Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.64f)
                        )
                    )
                }
                Column(
                    modifier = Modifier
                        .shadow(
                            elevation = if (colors.isDark) 16.dp else 18.dp,
                            shape = shape,
                            ambientColor = colors.textPrimary.copy(alpha = 0.10f),
                            spotColor = colors.textPrimary.copy(alpha = 0.16f)
                        )
                        .clip(shape)
                        .background(colors.glassTintStrong)
                        .drawBehind {
                            if (size.minDimension <= 0f) return@drawBehind
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.34f),
                                        Color.Transparent
                                    ),
                                    start = Offset.Zero,
                                    end = Offset(0f, size.height * 0.34f)
                                )
                            )
                        }
                        .border(0.95.dp, rimBrush, shape)
                        .widthIn(min = 168.dp, max = 260.dp)
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(6.dp)
                ) {
                    options.forEach { option ->
                        val isSelected = option.value == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(QFunTheme.shapes.button)
                                .qfunRowGleam()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        expanded = false
                                        if (option.value != selected) onSelect(option.value)
                                    }
                                )
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.label,
                                style = typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) colors.accent else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.size(12.dp))
                                CheckmarkIcon(tint = colors.accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

private class DropdownPositionProvider(
    private val screenMarginPx: Int,
    private val verticalGapPx: Int,
    private val endInsetPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - screenMarginPx)
            .coerceAtLeast(screenMarginPx)
        val x = (anchorBounds.right - endInsetPx - popupContentSize.width)
            .coerceIn(screenMarginPx, maxX)

        val spaceBelow = windowSize.height - anchorBounds.bottom - verticalGapPx - screenMarginPx
        val spaceAbove = anchorBounds.top - verticalGapPx - screenMarginPx
        val maxY = (windowSize.height - popupContentSize.height - screenMarginPx)
            .coerceAtLeast(screenMarginPx)
        val y = when {
            popupContentSize.height <= spaceBelow -> anchorBounds.bottom + verticalGapPx
            popupContentSize.height <= spaceAbove -> anchorBounds.top - verticalGapPx - popupContentSize.height
            spaceAbove > spaceBelow -> anchorBounds.top - verticalGapPx - popupContentSize.height
            else -> anchorBounds.bottom + verticalGapPx
        }.coerceIn(screenMarginPx, maxY)

        return IntOffset(x, y)
    }
}
