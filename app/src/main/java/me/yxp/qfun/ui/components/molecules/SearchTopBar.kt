package me.yxp.qfun.ui.components.molecules

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
    searchHint: String = "搜索..."
) {
    val colors = QFunTheme.colors
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBackButton) IconButton(onClick = onBackClick,
                modifier = Modifier.background(colors.cardBackground, CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colors.textPrimary)
            }
            Text(title, Modifier.weight(1f).padding(horizontal = 10.dp),
                fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            IconButton(onClick = onThemeToggle) {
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
                        }, onClick = { menu = false
                            item.onClick()
                        })
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().background(colors.cardBackground, CircleShape)
            .heightIn(min = 48.dp).clickable(enabled = !isSearchActive) { onSearchActiveChange(true) }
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
                IconButton(onClick = { onQueryChange("")
                    onSearchActiveChange(false)
                }) { Icon(painterResource(R.drawable.ic_close), "取消搜索", tint = colors.textPrimary) }
            } else Text(searchHint, color = colors.textSecondary, fontSize = 17.sp)
        }
    }
}
