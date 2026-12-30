package me.yxp.qfun.ui.feature.config.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import me.yxp.qfun.conf.TimeConfig
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.primitives.QFunChip
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSlider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunStatusCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.components.templates.ConfigPageScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val PRESET_TIME_COLORS = listOf(
    "#FF8E8E93",
    "#FFFFFFFF",
    "#FF1C1C1E",
    "#FF007AFF",
    "#FF34C759",
    "#FFFF9500",
    "#FFFF3B30",
    "#FFAF52DE"
)

private val PRESET_TIME_FORMATS = listOf(
    "HH:mm:ss",
    "HH:mm",
    "MM-dd HH:mm"
)

@Composable
fun ShowMsgTimeConfigPage(
    currentConfig: TimeConfig,
    onSave: (TimeConfig) -> Unit,
    onBack: () -> Unit
) {
    var formatText by remember(currentConfig) { mutableStateOf(currentConfig.format) }
    var colorText by remember(currentConfig) {
        mutableStateOf(String.format("#%08X", currentConfig.color))
    }
    var textSize by remember(currentConfig) { mutableStateOf(currentConfig.textSize) }

    val colors = QFunTheme.colors
    val parsedColor = parseHexColor(colorText)
    val effectiveColor = Color(parsedColor ?: currentConfig.color)
    val isFormatValid = formatText.isNotEmpty() && isValidDateFormat(formatText)
    val parsedSize = textSize.toFloatOrNull()?.takeIf { it in 6f..40f }
    val allValid = parsedColor != null && isFormatValid && parsedSize != null

    val previewText = if (isFormatValid) {
        SimpleDateFormat(formatText, LocalLocale.current.platformLocale).format(Date())
    } else {
        "格式无效"
    }

    val bubbleShape = QFunTheme.shapes.uneven(16.dp, 16.dp, 6.dp, 16.dp)
    val bubbleFill = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.82f)
    val bubbleBorder = if (colors.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.06f)

    ConfigPageScaffold(
        title = "显示消息时间",
        saveEnabled = allValid,
        onBack = onBack,
        onSave = {
            onSave(
                TimeConfig(
                    format = if (isFormatValid) formatText else currentConfig.format,
                    color = parsedColor ?: currentConfig.color,
                    textSize = textSize
                )
            )
        }
    ) {
        // Mirrors ShowMsgTime's Gravity.END | Gravity.BOTTOM placement inside chat bubble
        QFunStatusCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .clip(bubbleShape)
                        .background(bubbleFill)
                        .border(0.6.dp, bubbleBorder, bubbleShape)
                        .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "今晚八点群里见",
                            style = QFunTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(end = 18.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = previewText,
                            fontSize = (parsedSize ?: 12f).sp,
                            lineHeight = ((parsedSize ?: 12f) + 2f).sp,
                            color = effectiveColor
                        )
                    }
                }
            }
        }

        QFunSection(title = "显示样式") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QFunTextField(
                    value = colorText,
                    onValueChange = { colorText = it },
                    label = "颜色（十六进制）",
                    hint = "#FF007AFF",
                    isError = colorText.isNotEmpty() && parsedColor == null,
                    supportingText = if (colorText.isNotEmpty() && parsedColor == null) {
                        "请输入 6 位或 8 位十六进制色值"
                    } else {
                        null
                    },
                    leadingContent = {
                        val swatchShape = QFunTheme.shapes.scaled(6.dp)
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(swatchShape)
                                .background(effectiveColor)
                                .border(
                                    0.6.dp,
                                    if (colors.isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.14f),
                                    swatchShape
                                )
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PRESET_TIME_COLORS.forEach { hex ->
                        val dotColor = Color(hex.toColorInt())
                        val isSelected = parsedColor == hex.toColorInt()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.dp else 0.dp,
                                    color = if (isSelected) colors.accent else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { colorText = hex }
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    width = 0.6.dp,
                                    color = if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.12f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            QFunDivider(startIndent = 16.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QFunTextField(
                    value = formatText,
                    onValueChange = { formatText = it },
                    label = "时间格式",
                    hint = "HH:mm:ss",
                    isError = formatText.isNotEmpty() && !isFormatValid,
                    supportingText = if (formatText.isNotEmpty() && !isFormatValid) {
                        "时间格式语法无效"
                    } else {
                        null
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_TIME_FORMATS.forEach { fmt ->
                        QFunChip(
                            text = fmt,
                            selected = formatText == fmt,
                            onClick = { formatText = fmt }
                        )
                    }
                }
            }

            QFunDivider(startIndent = 16.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QFunTextField(
                    value = textSize,
                    onValueChange = { textSize = it },
                    label = "字号（sp）",
                    hint = "10.0",
                    keyboardType = KeyboardType.Decimal,
                    isError = textSize.isNotEmpty() && parsedSize == null,
                    supportingText = if (textSize.isNotEmpty() && parsedSize == null) {
                        "请输入 6 ~ 40 之间的数字"
                    } else {
                        null
                    }
                )
                QFunSlider(
                    value = (parsedSize ?: 12f).coerceIn(6f, 36f),
                    onValueChange = { raw ->
                        val snapped = (raw * 2f).toInt() / 2f
                        textSize = if (abs(snapped - snapped.toInt()) < 0.01f) {
                            snapped.toInt().toString()
                        } else {
                            String.format(Locale.US, "%.1f", snapped)
                        }
                    },
                    valueRange = 6f..36f,
                    stepSize = 0.5f
                )
            }
        }
    }
}

private fun parseHexColor(input: String): Int? = runCatching {
    val clean = input.replace(Regex("[^a-fA-F0-9]"), "")
    when (clean.length) {
        6 -> "#FF$clean".toColorInt()
        8 -> "#$clean".toColorInt()
        else -> null
    }
}.getOrNull()

private fun isValidDateFormat(pattern: String): Boolean = runCatching {
    SimpleDateFormat(pattern, Locale.getDefault())
    true
}.getOrDefault(false)
