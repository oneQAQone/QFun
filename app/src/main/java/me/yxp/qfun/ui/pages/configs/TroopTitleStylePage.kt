package me.yxp.qfun.ui.pages.configs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonPrimitive
import me.yxp.qfun.conf.TroopTitlePalette
import me.yxp.qfun.conf.TroopTitleStyle
import me.yxp.qfun.ui.components.listitems.SelectionGroup
import me.yxp.qfun.ui.components.listitems.SelectionItem
import me.yxp.qfun.ui.components.scaffold.ConfigPageScaffold
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
fun TroopTitleStylePage(
    currentConfig: TroopTitleStyle,
    onSave: (TroopTitleStyle) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(currentConfig) { mutableStateOf(currentConfig) }
    val dark = QFunTheme.colors.isDark
    val previews by produceState<Map<TroopTitleStyle, List<TitlePreview>>>(emptyMap(), dark) {
        value = withContext(Dispatchers.IO) {
            TroopTitleStyle.entries.associateWith { style ->
                runCatching { titlePreviews(style.palette, dark) }.getOrDefault(emptyList())
            }
        }
    }

    ConfigPageScaffold(
        title = "群头衔外观",
        configData = selected,
        onSave = onSave,
        onDismiss = onDismiss
    ) {
        SelectionGroup(Modifier.selectableGroup()) {
            TroopTitleStyle.entries.forEach { style ->
                val isSelected = selected == style
                SelectionItem(
                    modifier = Modifier.semantics {
                        role = Role.RadioButton
                        this.selected = isSelected
                    },
                    title = style.label,
                    isSelected = isSelected,
                    onClick = { selected = style }
                ) {
                    FlowRow(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        previews[style].orEmpty().forEach { preview ->
                            Text(
                                text = preview.label,
                                color = preview.text,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .background(preview.background, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TitlePreview(val label: String, val background: Brush, val text: Color)

private fun titlePreviews(palette: TroopTitlePalette, dark: Boolean): List<TitlePreview> {
    val samples = listOf("300" to "群主", "301" to "管理员", "302" to "专属头衔")
    return samples.mapNotNull { (id, label) ->
        val colors = palette.titles[id] ?: return@mapNotNull null
        fun color(day: String, night: String): Color {
            val value = if (dark) colors[night] ?: colors.getValue(day) else colors.getValue(day)
            return Color(value.jsonPrimitive.content.toColorInt())
        }
        val start = color("start", "darkStart")
        val end = color("end", "darkEnd")
        val text = colors[if (dark) "darkTextColor" else "textColor"]
        val foreground = text?.let { Color(it.jsonPrimitive.content.toColorInt()) } ?: Color.White
        TitlePreview(label, Brush.horizontalGradient(listOf(start, end)), foreground)
    }
}
