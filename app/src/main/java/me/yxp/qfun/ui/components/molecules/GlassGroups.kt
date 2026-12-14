package me.yxp.qfun.ui.components.molecules

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.yxp.qfun.R
import me.yxp.qfun.ui.components.atoms.QFunSwitch
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
internal fun GlassTitle(title: String, logo: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = QFunTheme.colors.textPrimary,
            fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold)
        if (logo) Image(painterResource(R.drawable.ic_launcher), null, Modifier.size(60.dp))
    }
}

@Composable
internal fun GroupPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(QFunTheme.colors.cardBackground), content = content)
}

@Composable
internal fun GroupRow(
    title: String, detail: String = "", value: String = "",
    action: (() -> Unit)? = null, checked: Boolean? = null,
    enabled: Boolean = true, change: (Boolean) -> Unit = {}
) {
    val colors = QFunTheme.colors
    val click = action ?: checked?.let { state -> { change(!state) } }
    Row(Modifier.fillMaxWidth().then(if (click == null) Modifier else
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = click))
        .heightIn(min = if (detail.isBlank()) 52.dp else 68.dp)
        .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, lineHeight = 22.sp,
                color = if (enabled) colors.textPrimary else colors.textSecondary)
            if (detail.isNotBlank()) Text(detail, color = colors.textSecondary,
                fontSize = 14.sp, lineHeight = 19.sp)
        }
        if (value.isNotBlank()) Text(value, Modifier.widthIn(max = 136.dp),
            color = colors.textSecondary, fontSize = 16.sp)
        if (checked != null) QFunSwitch(checked, change, enabled = enabled)
        else if (action != null) Text("›", fontSize = 24.sp, color = colors.textSecondary)
    }
}

@Composable
internal fun GroupRule() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp,
        color = QFunTheme.colors.textPrimary.copy(alpha = 0.13f))
}

@Composable
internal fun GlassPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp), content = content)
}
