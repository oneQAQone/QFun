package me.yxp.qfun.ui.host

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.components.lists.ChevronRightIcon
import me.yxp.qfun.ui.designsystem.components.overlay.QFunDialogSurface
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSegmentedControl
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSpinner
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam
import me.yxp.qfun.ui.designsystem.theme.qfunSpatialPress

internal enum class MuteDurationUnit(
    val shortLabel: String,
    val fullLabel: String,
    val secondsMultiplier: Long
) {
    Second("秒", "秒", 1L),
    Minute("分", "分钟", 60L),
    Hour("时", "小时", 3600L),
    Day("天", "天", 86400L);

    val maxAmount: Long
        get() = MAX_MUTE_SECONDS / secondsMultiplier
}

internal const val MAX_MUTE_SECONDS = 30L * 86400L
private val MAX_MUTE_INPUT_DIGITS = MAX_MUTE_SECONDS.toString().length

internal fun computeMuteSeconds(amountText: String, unit: MuteDurationUnit): Long? {
    val value = amountText.trim().toLongOrNull() ?: return null
    if (value <= 0L) return null
    if (value > unit.maxAmount) return null
    return value * unit.secondsMultiplier
}

@Composable
private fun neutralRecessedFill(): Color =
    if (QFunTheme.colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)

@Composable
private fun neutralRecessedBorder(): Color =
    if (QFunTheme.colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

@Composable
internal fun SingleChoiceDialogBody(
    title: String,
    options: List<String>,
    onSelect: (Int) -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val fill = neutralRecessedFill()
    val border = neutralRecessedBorder()
    val useGrid = options.size >= 5 && options.all { it.length <= 5 }

    QFunDialogSurface(
        title = title,
        scrollable = !useGrid
    ) {
        if (useGrid) {
            val buttonShape = QFunTheme.shapes.button
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEachIndexed { colIdx, item ->
                            val index = rowIdx * 2 + colIdx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .qfunSpatialPress(enabled = true, pressedScale = 0.96f, shape = buttonShape)
                                    .clip(buttonShape)
                                    .background(fill)
                                    .border(0.6.dp, border, buttonShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onSelect(index) }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item,
                                    style = typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            val groupShape = QFunTheme.shapes.card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(fill)
                    .border(0.6.dp, border, groupShape)
            ) {
                options.forEachIndexed { index, item ->
                    if (index > 0) QFunDivider(startIndent = 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .qfunRowGleam()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(index) }
                            )
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item,
                            style = typography.titleSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        ChevronRightIcon(tint = colors.textTertiary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TextInputDialogBody(
    title: String,
    label: String,
    hint: String,
    initialValue: String,
    numericOnly: Boolean,
    minNumber: Int?,
    maxNumber: Int?,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val parsed = text.toIntOrNull()
    val rangeError = if (numericOnly) {
        when {
            text.isEmpty() -> null
            parsed == null -> "请输入有效数字"
            minNumber != null && parsed < minNumber -> "不能小于 $minNumber"
            maxNumber != null && parsed > maxNumber -> "不能大于 $maxNumber"
            else -> null
        }
    } else {
        null
    }
    val canConfirm = !numericOnly || (parsed != null && rangeError == null)
    val submit: () -> Unit = {
        if (canConfirm) {
            onDismiss()
            onConfirm(text)
        }
    }

    QFunDialogSurface(
        title = title,
        bottomBar = {
            QFunButton(
                text = "取消",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
            QFunButton(
                text = confirmText,
                onClick = submit,
                enabled = canConfirm,
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        QFunTextField(
            value = text,
            onValueChange = { raw ->
                text = if (numericOnly) raw.filter { it.isDigit() } else raw
            },
            label = label.ifEmpty { null },
            hint = hint,
            isError = rangeError != null,
            supportingText = rangeError,
            clearable = true,
            keyboardType = if (numericOnly) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Done,
            onImeAction = submit
        )
    }
}

@Composable
internal fun MuteDurationDialogBody(
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var unitIdx by remember { mutableIntStateOf(MuteDurationUnit.Minute.ordinal) }
    var amountText by remember { mutableStateOf("10") }
    val unit = MuteDurationUnit.entries[unitIdx]
    val seconds = computeMuteSeconds(amountText, unit)
    val rawAmount = amountText.trim().toLongOrNull()
    val exceedsMax = rawAmount != null && rawAmount > unit.maxAmount
    val errorText = when {
        amountText.isEmpty() -> null
        rawAmount == null || rawAmount <= 0L -> "请输入大于 0 的整数"
        exceedsMax -> "超出上限，最大 ${unit.maxAmount} ${unit.fullLabel}"
        else -> null
    }
    val submit: () -> Unit = {
        seconds?.let {
            onDismiss()
            onConfirm(it)
        }
    }

    QFunDialogSurface(
        title = "设置禁言时长",
        bottomBar = {
            QFunButton(
                text = "取消",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
            QFunButton(
                text = "禁言",
                onClick = submit,
                enabled = seconds != null,
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            QFunSegmentedControl(
                options = MuteDurationUnit.entries.map { it.shortLabel },
                selectedIndex = unitIdx,
                onSelected = { unitIdx = it }
            )
            QFunTextField(
                value = amountText,
                onValueChange = { amountText = it.filter(Char::isDigit).take(MAX_MUTE_INPUT_DIGITS) },
                label = "时长（${unit.fullLabel}）",
                hint = "1 ~ ${unit.maxAmount}",
                isError = errorText != null,
                supportingText = errorText ?: "上限 ${unit.maxAmount} ${unit.fullLabel}",
                clearable = true,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
                onImeAction = submit
            )
        }
    }
}

@Composable
internal fun MultiTextEditDialogBody(
    title: String,
    initialItems: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val values = remember(initialItems) {
        mutableStateListOf<String>().apply { addAll(initialItems) }
    }

    QFunDialogSurface(
        title = title,
        scrollable = initialItems.size == 1,
        bottomBar = {
            QFunButton(
                text = "取消",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
            QFunButton(
                text = "确定",
                onClick = {
                    onDismiss()
                    onConfirm(values.toList())
                },
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        if (initialItems.size == 1) {
            QFunTextField(
                value = values[0],
                onValueChange = { values[0] = it },
                hint = initialItems[0],
                singleLine = false
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(initialItems) { index, original ->
                    QFunTextField(
                        value = values[index],
                        onValueChange = { values[index] = it },
                        label = "第 ${index + 1} 段",
                        hint = original,
                        singleLine = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProgressDialogBody(
    title: String,
    message: String,
    current: Int = -1,
    total: Int = 0,
    matched: Int = -1
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val hasDeterminateProgress = total > 0 && current >= 0
    val rawFraction = if (hasDeterminateProgress) {
        (current.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = QFunMotion.fastTween(),
        label = "dexKitProgress"
    )
    val percent = (rawFraction * 100f).toInt().coerceIn(0, 100)
    val trackColor = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    QFunDialogSurface(title = title) {
        if (hasDeterminateProgress) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (matched >= 0) "$current / $total · 命中 $matched" else "$current / $total",
                        style = typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "$percent%",
                        style = typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.accentContent
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(trackColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedFraction.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(colors.accent)
                    )
                }

                Text(
                    text = message,
                    style = typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QFunSpinner(size = 24.dp, strokeWidth = 2.6.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message,
                        style = typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
