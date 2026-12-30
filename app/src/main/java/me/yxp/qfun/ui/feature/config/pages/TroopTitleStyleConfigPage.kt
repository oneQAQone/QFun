package me.yxp.qfun.ui.feature.config.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonPrimitive
import me.yxp.qfun.conf.TroopTitlePalette
import me.yxp.qfun.conf.TroopTitleStyle
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SelectionRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunStatusCard
import me.yxp.qfun.ui.designsystem.components.templates.ConfigPageScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

private data class TitleBadgePreview(
    val label: String,
    val background: Brush,
    val text: Color
)

@Composable
fun TroopTitleStyleConfigPage(
    currentConfig: TroopTitleStyle,
    onSave: (TroopTitleStyle) -> Unit,
    onBack: () -> Unit
) {
    var selected by remember(currentConfig) { mutableStateOf(currentConfig) }
    val dark = QFunTheme.colors.isDark

    val previews by produceState<Map<TroopTitleStyle, List<TitleBadgePreview>>>(emptyMap(), dark) {
        value = withContext(Dispatchers.IO) {
            TroopTitleStyle.entries.associateWith { style ->
                runCatching { buildTitlePreviews(style.palette, dark) }.getOrDefault(emptyList())
            }
        }
    }

    val activeBadges = previews[selected].orEmpty()

    ConfigPageScaffold(
        title = "群头衔外观",
        onBack = onBack,
        onSave = { onSave(selected) }
    ) {
        if (activeBadges.isNotEmpty()) {
            QFunStatusCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val sampleUsers = listOf(
                        "星河" to "今晚九点发新版",
                        "拾光" to "收到，马上更新"
                    )
                    activeBadges.take(2).forEachIndexed { idx, badge ->
                        val (nick, message) = sampleUsers.getOrElse(idx) { "群友" to "你好" }
                        SimulatedGroupMessageLine(
                            badge = badge,
                            nickname = nick,
                            message = message,
                            dark = dark
                        )
                    }
                    activeBadges.getOrNull(2)?.let { customBadge ->
                        SimulatedGroupMessageLine(
                            badge = customBadge,
                            nickname = "晚风",
                            message = "头衔配色很舒服",
                            dark = dark
                        )
                    }
                }
            }
        }

        QFunSection(
            title = "样式方案",
            modifier = Modifier.selectableGroup()
        ) {
            TroopTitleStyle.entries.forEachIndexed { index, style ->
                if (index > 0) QFunDivider(startIndent = 16.dp)
                SelectionRow(
                    title = style.label,
                    isSelected = selected == style,
                    onClick = { selected = style },
                    subtitleContent = {
                        FlowRow(
                            modifier = Modifier.padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            previews[style].orEmpty().forEach { badge ->
                                Text(
                                    text = badge.label,
                                    color = badge.text,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .background(badge.background, QFunTheme.shapes.scaled(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SimulatedGroupMessageLine(
    badge: TitleBadgePreview,
    nickname: String,
    message: String,
    dark: Boolean
) {
    val colors = QFunTheme.colors
    val avatarColor = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    val bubbleShape = QFunTheme.shapes.uneven(4.dp, 14.dp, 14.dp, 14.dp)
    val bubbleBg = if (dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.78f)
    val bubbleBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(avatarColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = badge.label,
                    color = badge.text,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .background(badge.background, QFunTheme.shapes.scaled(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                )
                Text(
                    text = nickname,
                    style = QFunTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(bubbleShape)
                    .background(bubbleBg)
                    .border(0.55.dp, bubbleBorder, bubbleShape)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = message,
                    style = QFunTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }
    }
}

private fun buildTitlePreviews(palette: TroopTitlePalette, dark: Boolean): List<TitleBadgePreview> {
    val samples = listOf("300" to "群主", "301" to "管理员", "302" to "专属头衔")
    return samples.mapNotNull { (id, label) ->
        val colors = palette.titles[id] ?: return@mapNotNull null
        fun pickColor(dayKey: String, nightKey: String): Color {
            val raw = if (dark) colors[nightKey] ?: colors.getValue(dayKey) else colors.getValue(dayKey)
            return Color(raw.jsonPrimitive.content.toColorInt())
        }
        val start = pickColor("start", "darkStart")
        val end = pickColor("end", "darkEnd")
        val text = colors[if (dark) "darkTextColor" else "textColor"]
        val foreground = text?.let { Color(it.jsonPrimitive.content.toColorInt()) } ?: Color.White
        TitleBadgePreview(label, Brush.horizontalGradient(listOf(start, end)), foreground)
    }
}
