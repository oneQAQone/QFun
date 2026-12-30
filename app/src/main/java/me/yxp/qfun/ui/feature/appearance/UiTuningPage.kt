package me.yxp.qfun.ui.feature.appearance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.lists.CheckmarkIcon
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCompactButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSegmentedControl
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSlider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTone
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.UiAccentPreset
import me.yxp.qfun.ui.designsystem.theme.UiCornerStyle
import me.yxp.qfun.ui.designsystem.theme.UiMotionSpeed
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig
import kotlin.math.roundToInt

/**
 * Secondary UI tuning screen unifying Liquid Glass degradation/optical parameters,
 * corner curvature/scale, accent palette, and motion tempo.
 */
@Composable
fun UiTuningPage(
    styleConfig: UiStyleConfig,
    onStyleConfigChange: (UiStyleConfig) -> Unit,
    onBack: () -> Unit,
    overlays: @Composable () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val collapseProgress by rememberCollapseProgress(scrollState)
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val haptic = LocalHapticFeedback.current
    val hardwareSupported = GlassCapability.isHardwareSupported
    val glassTier = GlassCapability.current

    QFunLargeTitleScaffold(
        title = "界面调校",
        collapseProgress = collapseProgress,
        showBackButton = true,
        onBackClick = onBack,
        topBarActions = {
            if (!styleConfig.isDefault) {
                QFunCompactButton(
                    text = "重置",
                    onClick = {
                        QFunHaptics.tick(haptic)
                        onStyleConfigChange(UiStyleConfig.Default)
                    },
                    tone = QFunTone.Neutral
                )
            }
        },
        overlays = { overlays() }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            QFunLargeTitleHeader(
                title = "界面调校",
                collapseProgress = collapseProgress
            )

            QFunSection(title = "玻璃材质") {
                SwitchRow(
                    title = "液态玻璃效果",
                    description = if (!hardwareSupported) "当前系统版本不支持，已自动降级" else null,
                    checked = hardwareSupported && styleConfig.liquidGlassEnabled,
                    enabled = hardwareSupported,
                    onCheckedChange = { enabled ->
                        onStyleConfigChange(styleConfig.copy(liquidGlassEnabled = enabled))
                    }
                )

                AnimatedVisibility(
                    visible = glassTier.usesBackdropCapture,
                    enter = expandVertically(QFunMotion.standardTween()) + fadeIn(QFunMotion.fastTween()),
                    exit = shrinkVertically(QFunMotion.fastTween()) + fadeOut(QFunMotion.fastTween())
                ) {
                    Column {
                        QFunDivider(startIndent = 16.dp)
                        TuningSliderRow(
                            title = "模糊强度",
                            value = styleConfig.blurScale,
                            valueRange = 0f..2f,
                            stepSize = 0.05f,
                            defaultValue = 1f,
                            valueText = "${(styleConfig.blurScale * 100).roundToInt()}%",
                            onValueChange = { onStyleConfigChange(styleConfig.copy(blurScale = it)) }
                        )
                        QFunDivider(startIndent = 16.dp)
                        TuningSliderRow(
                            title = "通透浓度",
                            value = styleConfig.tintScale,
                            valueRange = 0.5f..1.6f,
                            stepSize = 0.05f,
                            defaultValue = 1f,
                            valueText = "${(styleConfig.tintScale * 100).roundToInt()}%",
                            onValueChange = { onStyleConfigChange(styleConfig.copy(tintScale = it)) }
                        )
                        if (glassTier.usesOpticalRefraction) {
                            QFunDivider(startIndent = 16.dp)
                            TuningSliderRow(
                                title = "折射强度",
                                value = styleConfig.refractionScale,
                                valueRange = 0f..1.5f,
                                stepSize = 0.05f,
                                defaultValue = 1f,
                                valueText = "${(styleConfig.refractionScale * 100).roundToInt()}%",
                                onValueChange = { onStyleConfigChange(styleConfig.copy(refractionScale = it)) }
                            )
                        }
                    }
                }
            }

            QFunSection(title = "形状与色彩") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "圆角风格",
                        style = typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    QFunSegmentedControl(
                        options = UiCornerStyle.entries.map { it.label },
                        selectedIndex = styleConfig.cornerStyle.ordinal,
                        embedded = true,
                        onSelected = { idx ->
                            onStyleConfigChange(styleConfig.copy(cornerStyle = UiCornerStyle.entries[idx]))
                        }
                    )
                }

                QFunDivider(startIndent = 16.dp)

                TuningSliderRow(
                    title = "圆角大小",
                    value = styleConfig.cornerScale,
                    valueRange = 0.6f..1.25f,
                    stepSize = 0.05f,
                    defaultValue = 1f,
                    valueText = "${(styleConfig.cornerScale * 100).roundToInt()}%",
                    onValueChange = { onStyleConfigChange(styleConfig.copy(cornerScale = it)) }
                )

                QFunDivider(startIndent = 16.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "强调色",
                        style = typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UiAccentPreset.entries.forEach { preset ->
                            val swatchColor = if (colors.isDark) preset.darkColor else preset.lightColor
                            val selected = preset == styleConfig.accentPreset
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) swatchColor else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (!selected) {
                                                QFunHaptics.tick(haptic)
                                                onStyleConfigChange(styleConfig.copy(accentPreset = preset))
                                            }
                                        }
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = 0.6.dp,
                                        color = if (colors.isDark) {
                                            Color.White.copy(alpha = 0.24f)
                                        } else {
                                            Color.Black.copy(alpha = 0.12f)
                                        },
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    CheckmarkIcon(
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            QFunSection(title = "动效") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "动画节奏",
                        style = typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    QFunSegmentedControl(
                        options = UiMotionSpeed.entries.map { it.label },
                        selectedIndex = styleConfig.motionSpeed.ordinal,
                        embedded = true,
                        onSelected = { idx ->
                            onStyleConfigChange(styleConfig.copy(motionSpeed = UiMotionSpeed.entries[idx]))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TuningSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepSize: Float,
    defaultValue: Float,
    valueText: String,
    onValueChange: (Float) -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = typography.titleSmall,
                color = colors.textPrimary
            )
            Text(
                text = valueText,
                style = typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = colors.accentContent
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        QFunSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            stepSize = stepSize,
            defaultMarkerValue = defaultValue
        )
    }
}
