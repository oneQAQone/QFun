package me.yxp.qfun.ui.designsystem.components.primitives

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

enum class QFunBadgeGlyph {
    Chat,
    Message,
    Group,
    Purify,
    File,
    Device,
    Social,
    Ui,
    Other,
    Palette,
    Import,
    Export,
    Dex,
    Log,
    Heart,
    Script,
    Floating,
    Docs,
    StorageMedia,
    StorageDecor,
    StorageFeed,
    StorageWeb,
    StorageSystem,
    LauncherIcon
}

/**
 * Neutral monochrome frosted squircle icon badge backed by unified 24dp linear vectors.
 * Automatically adapts to light/dark themes through [QFunTheme.colors] and corner settings.
 */
@Composable
fun QFunSquircleBadge(
    glyph: QFunBadgeGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp
) {
    QFunDrawableBadge(
        iconRes = iconResForGlyph(glyph),
        modifier = modifier,
        size = size
    )
}

/**
 * Neutral monochrome frosted squircle badge wrapping a vector drawable resource.
 * Pass [tint] only when an explicit semantic status accent is required.
 */
@Composable
fun QFunDrawableBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    tint: Color? = null
) {
    val colors = QFunTheme.colors
    val isDark = colors.isDark
    val shape = QFunTheme.shapes.scaled(size * 0.265f)

    val bgColor = if (tint != null) {
        tint.copy(alpha = if (isDark) 0.18f else 0.11f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        Color(0xFF0A1224).copy(alpha = 0.055f)
    }
    val rimColor = if (tint != null) {
        tint.copy(alpha = if (isDark) 0.28f else 0.18f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.13f)
    } else {
        Color(0xFF0A1224).copy(alpha = 0.07f)
    }
    val glyphTint = when {
        tint != null && isDark -> lerp(tint, Color.White, 0.28f)
        tint != null -> tint
        else -> colors.textPrimary.copy(alpha = if (isDark) 0.92f else 0.86f)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(0.55.dp, rimColor, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = glyphTint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

fun badgeGlyphForCategory(category: String): QFunBadgeGlyph = when {
    category.contains("聊天") -> QFunBadgeGlyph.Chat
    category.contains("消息") -> QFunBadgeGlyph.Message
    category.contains("群") -> QFunBadgeGlyph.Group
    category.contains("净化") -> QFunBadgeGlyph.Purify
    category.contains("文件") -> QFunBadgeGlyph.File
    category.contains("设备") -> QFunBadgeGlyph.Device
    category.contains("社交") -> QFunBadgeGlyph.Social
    category.contains("界面") -> QFunBadgeGlyph.Ui
    else -> QFunBadgeGlyph.Other
}

@DrawableRes
private fun iconResForGlyph(glyph: QFunBadgeGlyph): Int = when (glyph) {
    QFunBadgeGlyph.Chat -> R.drawable.ic_glyph_chat
    QFunBadgeGlyph.Message -> R.drawable.ic_glyph_message
    QFunBadgeGlyph.Group -> R.drawable.ic_glyph_group
    QFunBadgeGlyph.Purify -> R.drawable.ic_glyph_purify
    QFunBadgeGlyph.File -> R.drawable.ic_glyph_file
    QFunBadgeGlyph.Device -> R.drawable.ic_glyph_device
    QFunBadgeGlyph.Social -> R.drawable.ic_glyph_social
    QFunBadgeGlyph.Ui -> R.drawable.ic_glyph_ui
    QFunBadgeGlyph.Other -> R.drawable.ic_glyph_other
    QFunBadgeGlyph.Palette -> R.drawable.ic_glyph_palette
    QFunBadgeGlyph.Import -> R.drawable.ic_file_import
    QFunBadgeGlyph.Export -> R.drawable.ic_file_export
    QFunBadgeGlyph.Dex -> R.drawable.ic_dex_refresh
    QFunBadgeGlyph.Log -> R.drawable.ic_update_log
    QFunBadgeGlyph.Heart -> R.drawable.ic_logo_donate
    QFunBadgeGlyph.Script -> R.drawable.ic_script_entry
    QFunBadgeGlyph.Floating -> R.drawable.ic_glyph_floating
    QFunBadgeGlyph.Docs -> R.drawable.ic_glyph_docs
    QFunBadgeGlyph.StorageMedia -> R.drawable.ic_glyph_media
    QFunBadgeGlyph.StorageDecor -> R.drawable.ic_glyph_decor
    QFunBadgeGlyph.StorageFeed -> R.drawable.ic_glyph_feed
    QFunBadgeGlyph.StorageWeb -> R.drawable.ic_glyph_web
    QFunBadgeGlyph.StorageSystem -> R.drawable.ic_glyph_system
    QFunBadgeGlyph.LauncherIcon -> R.drawable.ic_glyph_launcher
}
