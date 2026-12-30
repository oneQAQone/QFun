package me.yxp.qfun.ui.designsystem.components.lists

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.overlay.LocalInGlassOverlay
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSwitch
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam

/**
 * VisionOS Inset Grouped section card with optional trailing header slot and crisp atmospheric typography.
 */
@Composable
fun QFunSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val inOverlay = LocalInGlassOverlay.current
    val textHorizontalPadding = if (inOverlay) 6.dp else 18.dp
    val labelShadow = if (inOverlay) {
        null
    } else {
        Shadow(
            color = if (colors.isDark) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.88f),
            offset = Offset(0f, 0.5f),
            blurRadius = if (colors.isDark) 10f else 14f
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrEmpty() || trailingHeader != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = textHorizontalPadding, bottom = 7.dp, end = textHorizontalPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!title.isNullOrEmpty()) {
                    Text(
                        text = title,
                        style = typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                            shadow = labelShadow
                        ),
                        color = if (inOverlay) colors.textSecondary else colors.textPrimary.copy(alpha = 0.80f)
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (trailingHeader != null) {
                    trailingHeader()
                }
            }
        }
        QFunCard(
            modifier = Modifier.fillMaxWidth(),
            shape = QFunTheme.shapes.cardLarge
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(QFunTheme.shapes.cardLarge),
                content = content
            )
        }
        if (!footer.isNullOrEmpty()) {
            Text(
                text = footer,
                style = typography.bodySmall.copy(shadow = labelShadow),
                color = colors.textSecondary,
                modifier = Modifier.padding(start = textHorizontalPadding, top = 8.dp, end = textHorizontalPadding)
            )
        }
    }
}

@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: Painter? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    SettingRowContent(
        title = AnnotatedString(title),
        subtitle = subtitle?.let { AnnotatedString(it) },
        modifier = modifier,
        leadingIcon = leadingIcon,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        onClick = onClick,
        enabled = enabled
    )
}

@Composable
fun SettingRow(
    title: AnnotatedString,
    modifier: Modifier = Modifier,
    subtitle: AnnotatedString? = null,
    leadingIcon: Painter? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    SettingRowContent(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        leadingIcon = leadingIcon,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        onClick = onClick,
        enabled = enabled
    )
}

@Composable
private fun SettingRowContent(
    title: AnnotatedString,
    subtitle: AnnotatedString?,
    modifier: Modifier,
    leadingIcon: Painter?,
    leadingContent: (@Composable () -> Unit)?,
    trailingContent: (@Composable () -> Unit)?,
    onClick: (() -> Unit)?,
    enabled: Boolean
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .qfunRowGleam(enabled = enabled)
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(12.dp))
        } else if (leadingIcon != null) {
            Icon(
                painter = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = colors.textPrimary
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.titleSmall,
                color = colors.textPrimary
            )
            if (subtitle != null && subtitle.text.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailingContent()
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: Painter? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    SettingRow(
        title = title,
        subtitle = description,
        leadingIcon = icon,
        leadingContent = leadingContent,
        modifier = modifier,
        enabled = enabled,
        onClick = {
            if (enabled) {
                QFunHaptics.tick(haptic)
                onCheckedChange(!checked)
            }
        },
        trailingContent = {
            QFunSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    )
}

@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    valueText: String? = null,
    countBadge: String? = null,
    countActive: Boolean = false,
    icon: Painter? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = QFunTheme.colors
    SettingRow(
        title = title,
        subtitle = description,
        leadingIcon = icon,
        leadingContent = leadingContent,
        modifier = modifier,
        enabled = enabled,
        onClick = onClick,
        trailingContent = trailingContent ?: {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!countBadge.isNullOrEmpty()) {
                    Text(
                        text = countBadge,
                        style = QFunTheme.typography.bodyMedium.copy(
                            fontWeight = if (countActive) FontWeight.Medium else FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        color = when {
                            countActive -> colors.accentContent
                            else -> colors.textSecondary
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                } else if (!valueText.isNullOrEmpty()) {
                    Text(
                        text = valueText,
                        style = QFunTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                ChevronRightIcon(tint = colors.textTertiary)
            }
        }
    )
}

/**
 * Native iOS 26 Inset Grouped feature row:
 * - Clean 16dp-aligned typography with subtle weight emphasis when enabled.
 * - Quiet borderless sliders icon + hairline divider separating config tap from switch tap.
 */
@Composable
fun GroupedFeatureRow(
    title: AnnotatedString,
    subtitle: AnnotatedString?,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isAvailable: Boolean = true,
    isNeedRestart: Boolean = false,
    isConfigurable: Boolean = false,
    onConfigClick: (() -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    val alpha by animateFloatAsState(
        targetValue = if (isAvailable) 1f else 0.45f,
        animationSpec = QFunMotion.fastTween(),
        label = "featureRowAlpha"
    )

    val clickableConfig = isAvailable && isConfigurable && onConfigClick != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (!isConfigurable && isAvailable) {
                    Modifier
                        .qfunRowGleam(enabled = true)
                        .clickable(
                            enabled = true,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                QFunHaptics.tick(haptic)
                                onCheckedChange(!isChecked)
                            }
                        )
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (isConfigurable) {
                        Modifier
                            .qfunRowGleam(enabled = isAvailable)
                            .clickable(
                                enabled = isAvailable,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (clickableConfig) {
                                        onConfigClick()
                                    } else {
                                        QFunHaptics.tick(haptic)
                                        onCheckedChange(!isChecked)
                                    }
                                }
                            )
                    } else {
                        Modifier
                    }
                )
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = typography.titleSmall.copy(
                            fontWeight = if (isChecked && isAvailable) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .alpha(alpha)
                    )
                    if (!isAvailable) {
                        FeatureStatusBadge(
                            iconRes = R.drawable.ic_logo_unchecked,
                            label = "不可用",
                            tint = if (colors.isDark) Color(0xFFFF8A80) else Color(0xFFB9382C),
                            container = if (colors.isDark) Color(0x26FF453A) else Color(0x18FF3B30)
                        )
                    } else if (isNeedRestart) {
                        FeatureStatusBadge(
                            iconRes = R.drawable.ic_dex_refresh,
                            label = "需重启",
                            tint = if (colors.isDark) Color(0xFFFFB84D) else Color(0xFFB45309),
                            container = if (colors.isDark) Color(0x24FFA51F) else Color(0x1AD97706)
                        )
                    }
                }
                if (subtitle != null && subtitle.text.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.alpha(alpha)
                    )
                }
            }

            if (isConfigurable) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .alpha(alpha)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sliders),
                        contentDescription = "配置",
                        modifier = Modifier.size(16.dp),
                        tint = when {
                            !isAvailable -> colors.textTertiary
                            else -> colors.accentContent
                        }
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .alpha(alpha)
                        .width(0.55.dp)
                        .height(20.dp)
                        .background(colors.divider)
                )
            }
        }

        Box(
            modifier = Modifier
                .alpha(alpha)
                .padding(start = 4.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            QFunSwitch(
                checked = isChecked,
                onCheckedChange = { if (isAvailable) onCheckedChange(it) },
                enabled = isAvailable
            )
        }
    }
}

@Composable
private fun FeatureStatusBadge(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color,
    container: Color
) {
    val shape = QFunTheme.shapes.scaled(6.dp)
    Row(
        modifier = Modifier
            .alpha(0.92f)
            .clip(shape)
            .background(container)
            .padding(horizontal = 5.5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(10.5.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 10.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun SelectionRow(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    roleType: Role = Role.RadioButton,
    subtitleContent: (@Composable () -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    val selectedAccent = colors.accentContent
    val titleColor by animateColorAsState(
        targetValue = if (isSelected) selectedAccent else colors.textPrimary,
        animationSpec = QFunMotion.fastTween(),
        label = "selectionTitle"
    )
    val circleFill by animateColorAsState(
        targetValue = if (isSelected) colors.accent else Color.Transparent,
        animationSpec = QFunMotion.fastTween(),
        label = "selectionCircleFill"
    )
    val circleBorder by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.textTertiary.copy(alpha = 0.48f),
        animationSpec = QFunMotion.fastTween(),
        label = "selectionCircleBorder"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .semantics {
                role = roleType
                selected = isSelected
            }
            .qfunRowGleam(enabled = true)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    QFunHaptics.tick(haptic)
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.titleSmall.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = titleColor
            )
            if (subtitleContent != null) {
                Spacer(modifier = Modifier.height(4.dp))
                subtitleContent()
            } else if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(circleFill)
                .border(1.4.dp, circleBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                CheckmarkIcon(tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
fun InputRow(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    supportingText: String? = null,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onDone: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        QFunTextField(
            value = value,
            onValueChange = onValueChange,
            label = title,
            hint = placeholder,
            supportingText = supportingText,
            isError = isError,
            singleLine = singleLine,
            keyboardType = keyboardType,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
            onImeAction = onDone
        )
    }
}

@Composable
fun ChevronRightIcon(
    tint: Color = QFunTheme.colors.textTertiary,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(14.dp)
    )
}

@Composable
fun CheckmarkIcon(
    tint: Color = QFunTheme.colors.accent,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(R.drawable.ic_check),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(14.dp)
    )
}
