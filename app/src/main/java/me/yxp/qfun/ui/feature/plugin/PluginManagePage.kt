package me.yxp.qfun.ui.feature.plugin

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.plugin.view.PluginEntryConfig
import me.yxp.qfun.plugin.view.PluginEntryMode
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.lists.ActionRow
import me.yxp.qfun.ui.designsystem.components.lists.QFunAppearanceSection
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.primitives.QFunBadgeGlyph
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSquircleBadge
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.utils.qq.QQCurrentEnv
import java.io.File

/**
 * Scalable secondary iOS screen for all JavaPlugin settings & 2-column developer quick actions.
 */
@Composable
fun PluginManagePage(
    themeMode: Int,
    customIconVersion: Int,
    onThemeModeSelect: (Int) -> Unit,
    backgroundMode: Int,
    customBgPreview: ImageBitmap?,
    onBackgroundModeSelect: (Int) -> Unit,
    onPickCustomBackground: () -> Unit,
    onOpenUiTuning: () -> Unit,
    onCreatePlugin: () -> Unit,
    onPickIcon: () -> Unit,
    onOpenDocs: () -> Unit,
    onBack: () -> Unit,
    overlays: @Composable () -> Unit
) {
    val scrollState = rememberScrollState()
    val collapseProgress by rememberCollapseProgress(scrollState)
    val colors = QFunTheme.colors
    var entryModes by remember { mutableStateOf(PluginEntryConfig.modes) }

    val customIconBitmap = remember(customIconVersion) {
        val file = File("${QQCurrentEnv.currentDir}data/plugin")
        if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
    }

    QFunLargeTitleScaffold(
        title = "脚本管理",
        collapseProgress = collapseProgress,
        showBackButton = true,
        onBackClick = onBack,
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
                title = "脚本管理",
                collapseProgress = collapseProgress
            )

            // 2-column Developer Quick Action Bento grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DevQuickBentoTile(
                    title = "创建模板",
                    subtitle = "新建本地脚本目录",
                    iconRes = R.drawable.ic_script_entry,
                    onClick = onCreatePlugin,
                    modifier = Modifier.weight(1f)
                )
                DevQuickBentoTile(
                    title = "开发文档",
                    subtitle = "JavaPlugin API 说明",
                    iconRes = R.drawable.ic_glyph_docs,
                    onClick = onOpenDocs,
                    modifier = Modifier.weight(1f)
                )
            }

            QFunSection(
                title = "聊天入口方式",
                footer = "修改后重新进入聊天界面生效"
            ) {
                PluginEntryMode.entries.forEachIndexed { index, entry ->
                    if (index > 0) QFunDivider(startIndent = 58.dp)
                    val glyph = if (entry == PluginEntryMode.FLOATING) {
                        QFunBadgeGlyph.Floating
                    } else {
                        QFunBadgeGlyph.Script
                    }
                    SwitchRow(
                        title = entry.title,
                        description = entry.description,
                        leadingContent = { QFunSquircleBadge(glyph) },
                        checked = entry in entryModes,
                        onCheckedChange = { checked ->
                            entryModes = if (checked) entryModes + entry else entryModes - entry
                            PluginEntryConfig.modes = entryModes
                        }
                    )
                }
            }

            QFunAppearanceSection(
                themeMode = themeMode,
                autoThemeLabel = "跟随宿主",
                onThemeModeSelect = onThemeModeSelect,
                backgroundMode = backgroundMode,
                customBgPreview = customBgPreview,
                onBackgroundModeSelect = onBackgroundModeSelect,
                onPickCustomBackground = onPickCustomBackground,
                onOpenUiTuning = onOpenUiTuning,
                extraTopContent = {
                    ActionRow(
                        title = "自定义悬浮图标",
                        description = if (customIconBitmap != null) "已设置自定义图标" else "当前使用默认图标",
                        leadingContent = { QFunSquircleBadge(QFunBadgeGlyph.StorageMedia) },
                        onClick = onPickIcon,
                        trailingContent = {
                            if (customIconBitmap != null) {
                                Icon(
                                    bitmap = customIconBitmap.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(QFunTheme.shapes.scaled(7.dp)),
                                    tint = Color.Unspecified
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_float_ball),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    )
                    QFunDivider(startIndent = 58.dp)
                }
            )
        }
    }
}

@Composable
private fun DevQuickBentoTile(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QFunTheme.colors
    QFunCard(
        modifier = modifier.height(92.dp),
        shape = QFunTheme.shapes.card,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = QFunTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = QFunTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
