package me.yxp.qfun.ui.components.molecules

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
fun FloatingLiquidTabs(
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors

    Box(
        modifier = modifier.width(276.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidBottomTabs(
            selectedTabIndex = { selectedIndex },
            onTabSelected = onOptionSelected,
            backdrop = backdrop,
            darkTheme = colors.isDark,
            tabsCount = options.size.coerceAtLeast(1)
        ) {
            options.forEachIndexed { index, title ->
                LiquidBottomTab(
                    onClick = { onOptionSelected(index) },
                    modifier = Modifier.fillMaxHeight().semantics { selected = selectedIndex == index }
                ) {
                    val tint = if (index == selectedIndex) colors.accentBlue else colors.textPrimary
                    val icon = when (index) {
                        0 -> Icons.Filled.Home
                        1 -> Icons.Filled.Settings
                        else -> Icons.Filled.List
                    }
                    Icon(icon, null, tint = tint)
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = tint
                    )
                }
            }
        }
    }
}
