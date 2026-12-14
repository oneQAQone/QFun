package me.yxp.qfun.ui.components.molecules

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.shapes.Capsule
import me.yxp.qfun.R
import me.yxp.qfun.ui.core.theme.QFunTheme

data class TopBarMenuItem(
    val title: String,
    val iconRes: Int,
    val onClick: () -> Unit
)

@Composable
fun SearchTopBar(
    title: String,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    isSearchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    themeMode: Int,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    menuItems: List<TopBarMenuItem> = emptyList(),
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    searchHint: String = "搜索...",
    compactSearch: Boolean = false
) {
    val colors = QFunTheme.colors
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showBackButton) GlassBack(onBackClick)
            Text(title, Modifier.weight(1f).padding(start = if (showBackButton) 10.dp else 4.dp),
                fontSize = if (title.length > 4) 26.sp else 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            if (compactSearch && !isSearchActive) IconButton(onClick = { onSearchActiveChange(true) }) {
                Icon(painterResource(R.drawable.ic_search), "搜索", Modifier.size(22.dp), tint = colors.textPrimary)
            }
            if (!compactSearch) IconButton(onClick = onThemeToggle) {
                val icon = if (themeMode != 0) R.drawable.ic_theme_auto
                    else if (isDarkTheme) R.drawable.ic_sun else R.drawable.ic_moon
                Icon(painterResource(icon), "切换外观", tint = colors.textPrimary)
            }
            if (menuItems.isNotEmpty()) Box {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), "更多", tint = colors.textPrimary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    menuItems.forEach { item ->
                        DropdownMenuItem(text = { Text(item.title) }, leadingIcon = {
                            Icon(painterResource(item.iconRes), null, Modifier.size(22.dp))
                        }, onClick = {
                            menu = false
                            item.onClick()
                        })
                    }
                }
            }
        }
        if (compactSearch && !isSearchActive) return@Column
        Spacer(Modifier.height(8.dp))
        LiquidCapsule(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .then(if (isSearchActive) Modifier else Modifier.clickable { onSearchActiveChange(true) })
                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), tint = colors.textSecondary)
                Spacer(Modifier.width(8.dp))
                if (isSearchActive) {
                    BasicTextField(searchQuery, onQueryChange, Modifier.weight(1f).focusRequester(focus),
                        singleLine = true, textStyle = TextStyle(color = colors.textPrimary, fontSize = 17.sp),
                        decorationBox = { field ->
                            Box { if (searchQuery.isEmpty()) Text(searchHint, color = colors.textSecondary)
                                field()
                            }
                        })
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    IconButton(onClick = {
                        onQueryChange("")
                        onSearchActiveChange(false)
                    }) { Icon(painterResource(R.drawable.ic_close), "取消搜索", tint = colors.textPrimary) }
                } else Text(searchHint, color = colors.textSecondary, fontSize = 17.sp)
            }
        }
    }
}

@Composable
internal fun GlassBack(back: () -> Unit) {
    val colors = QFunTheme.colors
    LiquidCapsule(Modifier.size(48.dp)) {
        IconButton(onClick = back) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colors.textPrimary)
        }
    }
}

@Composable
private fun LiquidCapsule(modifier: Modifier, content: @Composable () -> Unit) {
    val layer = rememberLayerBackdrop()
    val colors = QFunTheme.colors
    val tint = colors.cardBackground.copy(alpha = if (colors.isDark) 0.74f else 0.54f)
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(layer).background(colors.background))
        Box(Modifier.drawBackdrop(
            backdrop = layer,
            shape = { Capsule() },
            effects = {
                blur(6.dp.toPx())
                lens(8.dp.toPx(), 10.dp.toPx())
            },
            onDrawSurface = { drawRect(tint) }
        ), contentAlignment = Alignment.Center) { content() }
    }
}
