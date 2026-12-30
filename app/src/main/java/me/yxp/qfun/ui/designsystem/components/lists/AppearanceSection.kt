package me.yxp.qfun.ui.designsystem.components.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSegmentedControl
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress
import me.yxp.qfun.utils.ui.BackgroundHelper
import me.yxp.qfun.utils.ui.ThemeHelper

/**
 * Shared VisionOS appearance & visual wallpaper gallery card used across Home, SettingsTools,
 * and PluginManage.
 */
@Composable
fun QFunAppearanceSection(
    themeMode: Int,
    autoThemeLabel: String,
    onThemeModeSelect: (Int) -> Unit,
    backgroundMode: Int,
    customBgPreview: ImageBitmap?,
    onBackgroundModeSelect: (Int) -> Unit,
    onPickCustomBackground: () -> Unit,
    modifier: Modifier = Modifier,
    sectionTitle: String = "外观",
    onOpenUiTuning: (() -> Unit)? = null,
    extraTopContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = QFunTheme.colors
    val haptic = LocalHapticFeedback.current

    QFunSection(
        title = sectionTitle,
        modifier = modifier
    ) {
        if (extraTopContent != null) {
            extraTopContent()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_glyph_palette),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "主题模式",
                    style = QFunTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            QFunSegmentedControl(
                options = listOf(autoThemeLabel, "浅色", "深色"),
                selectedIndex = when (themeMode) {
                    ThemeHelper.MODE_LIGHT -> 1
                    ThemeHelper.MODE_DARK -> 2
                    else -> 0
                },
                embedded = true,
                onSelected = { idx ->
                    val mode = when (idx) {
                        1 -> ThemeHelper.MODE_LIGHT
                        2 -> ThemeHelper.MODE_DARK
                        else -> ThemeHelper.MODE_AUTO
                    }
                    onThemeModeSelect(mode)
                }
            )
        }

        QFunDivider(startIndent = 16.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_glyph_media),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "背景风格",
                    style = QFunTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BackdropPreviewTile(
                    label = "默认壁纸",
                    selected = backgroundMode == BackgroundHelper.MODE_WALLPAPER,
                    onClick = {
                        QFunHaptics.tick(haptic)
                        onBackgroundModeSelect(BackgroundHelper.MODE_WALLPAPER)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(
                            if (colors.isDark) R.drawable.bg_liquid_dark else R.drawable.bg_liquid_light
                        ),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                BackdropPreviewTile(
                    label = "动态极光",
                    selected = backgroundMode == BackgroundHelper.MODE_AURORA,
                    onClick = {
                        QFunHaptics.tick(haptic)
                        onBackgroundModeSelect(BackgroundHelper.MODE_AURORA)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val s = size
                                if (s.minDimension <= 0f) return@drawBehind
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(colors.canvasTop, colors.canvas, colors.canvasBottom)
                                    )
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(colors.canvasAccentTop.copy(alpha = 0.78f), Color.Transparent),
                                        center = Offset(s.width * 0.25f, s.height * 0.22f),
                                        radius = s.maxDimension * 0.65f
                                    ),
                                    radius = s.maxDimension * 0.65f,
                                    center = Offset(s.width * 0.25f, s.height * 0.22f)
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(colors.canvasAccentMid.copy(alpha = 0.70f), Color.Transparent),
                                        center = Offset(s.width * 0.80f, s.height * 0.55f),
                                        radius = s.maxDimension * 0.60f
                                    ),
                                    radius = s.maxDimension * 0.60f,
                                    center = Offset(s.width * 0.80f, s.height * 0.55f)
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(colors.canvasAccentBottom.copy(alpha = 0.62f), Color.Transparent),
                                        center = Offset(s.width * 0.25f, s.height * 0.86f),
                                        radius = s.maxDimension * 0.58f
                                    ),
                                    radius = s.maxDimension * 0.58f,
                                    center = Offset(s.width * 0.25f, s.height * 0.86f)
                                )
                            }
                    )
                }

                BackdropPreviewTile(
                    label = "自定义",
                    selected = backgroundMode == BackgroundHelper.MODE_CUSTOM,
                    useDarkLabelScrim = customBgPreview != null,
                    onClick = {
                        QFunHaptics.tick(haptic)
                        if (backgroundMode == BackgroundHelper.MODE_CUSTOM && customBgPreview != null) {
                            onPickCustomBackground()
                        } else {
                            onBackgroundModeSelect(BackgroundHelper.MODE_CUSTOM)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (customBgPreview != null) {
                        Image(
                            bitmap = customBgPreview,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (colors.isDark) Color(0x28FFFFFF) else Color(0x16101E38)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add_circle),
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .padding(bottom = 14.dp)
                                    .size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = backgroundMode == BackgroundHelper.MODE_CUSTOM,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
            ) + fadeIn(QFunMotion.standardTween()),
            exit = shrinkVertically(QFunMotion.fastTween()) + fadeOut(QFunMotion.fastTween())
        ) {
            Column {
                QFunDivider(startIndent = 16.dp)
                ActionRow(
                    title = "更换背景图片",
                    description = if (customBgPreview != null) "已设置自定义图片" else "从相册选择一张图片",
                    onClick = onPickCustomBackground
                )
            }
        }

        if (onOpenUiTuning != null) {
            val style = QFunTheme.style
            val glassTier = GlassCapability.current
            val summary = when {
                !glassTier.usesBackdropCapture -> "已降级"
                style.isDefault -> "默认"
                else -> "已自定义"
            }
            QFunDivider(startIndent = 16.dp)
            ActionRow(
                title = "界面调校",
                valueText = summary,
                onClick = onOpenUiTuning
            )
        }
    }
}

@Composable
private fun BackdropPreviewTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useDarkLabelScrim: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = QFunTheme.colors
    val shape = QFunTheme.shapes.innerCard
    val borderColor = if (selected) colors.accent else colors.glassBorder
    val borderWidth = if (selected) 2.dp else 0.8.dp
    val labelColor = if (useDarkLabelScrim) Color.White else colors.textPrimary

    Box(
        modifier = modifier
            .qfunSpatialPress(enabled = true, pressedScale = 0.94f, shape = shape)
            .height(96.dp)
            .clip(shape)
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        content()

        if (useDarkLabelScrim) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.58f)
                            )
                        )
                    }
            )
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .border(1.2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CheckmarkIcon(tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }

        Text(
            text = label,
            style = QFunTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                shadow = if (useDarkLabelScrim) {
                    Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 4f)
                } else {
                    null
                }
            ),
            color = labelColor,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 7.dp)
        )
    }
}
