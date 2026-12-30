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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.theme.BrandBlueLight
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.SemanticCyan
import me.yxp.qfun.ui.designsystem.theme.SemanticGreenLight
import me.yxp.qfun.ui.designsystem.theme.SemanticIndigo
import me.yxp.qfun.ui.designsystem.theme.SemanticOrangeLight
import me.yxp.qfun.ui.designsystem.theme.SemanticPink
import me.yxp.qfun.ui.designsystem.theme.SemanticPurple
import me.yxp.qfun.ui.designsystem.theme.SemanticTeal

enum class QFunBadgeGlyph {
    Chat,
    Message,
    Group,
    Purify,
    File,
    Device,
    Social,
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
 * Restrained dual-mode frosted squircle icon badge backed by official Phosphor vectors.
 * Light mode: frosted ceramic tint with crisp white hairline rim and deep ink-tinted glyph.
 * Dark mode: obsidian-tinted glass squircle with luminous hue-tinted glyph.
 */
@Composable
fun QFunSquircleBadge(
    glyph: QFunBadgeGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp
) {
    val iconRes = iconResForGlyph(glyph)
    val accent = badgeColorFor(glyph)
    QFunDrawableBadge(
        iconRes = iconRes,
        color = accent,
        modifier = modifier,
        size = size
    )
}

/**
 * Restrained dual-mode frosted squircle badge wrapping a vector drawable resource.
 */
@Composable
fun QFunDrawableBadge(
    @DrawableRes iconRes: Int,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp
) {
    val isDark = QFunTheme.colors.isDark
    val shape = QFunTheme.shapes.scaled(size * 0.265f)
    val neutral = isNeutralColor(color)

    val bgBrush = if (isDark) {
        val base = if (neutral) Color(0xFF202738) else lerp(Color(0xFF141C2E), color, 0.16f)
        Brush.verticalGradient(
            listOf(
                lerp(base, Color.White, 0.05f).copy(alpha = 0.86f),
                base.copy(alpha = 0.82f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                lerp(Color.White, color, if (neutral) 0.04f else 0.12f).copy(alpha = 0.80f),
                lerp(Color(0xFFF2F5FA), color, if (neutral) 0.06f else 0.18f).copy(alpha = 0.72f)
            )
        )
    }
    val rimColor = if (isDark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.84f)
    val borderWidth = if (isDark) 0.6.dp else 0.65.dp
    val glyphTint = when {
        isDark && neutral -> Color(0xFFF2F5FA)
        isDark -> lerp(color, Color.White, 0.30f)
        neutral -> Color(0xFF1C2330)
        else -> lerp(color, Color(0xFF0B1324), 0.30f)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgBrush)
            .border(borderWidth, rimColor, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = glyphTint,
            modifier = Modifier.size(size * 0.58f)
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
    QFunBadgeGlyph.Other -> R.drawable.ic_glyph_other
    QFunBadgeGlyph.Palette -> R.drawable.ic_glyph_palette
    QFunBadgeGlyph.Import -> R.drawable.ic_file_import
    QFunBadgeGlyph.Export -> R.drawable.ic_file_export
    QFunBadgeGlyph.Dex -> R.drawable.ic_dex_refresh
    QFunBadgeGlyph.Log -> R.drawable.ic_update_log
    QFunBadgeGlyph.Heart -> R.drawable.ic_logo_donate
    QFunBadgeGlyph.Script -> R.drawable.ic_script_entry
    QFunBadgeGlyph.Floating -> R.drawable.ic_float_ball
    QFunBadgeGlyph.Docs -> R.drawable.ic_glyph_docs
    QFunBadgeGlyph.StorageMedia -> R.drawable.ic_glyph_media
    QFunBadgeGlyph.StorageDecor -> R.drawable.ic_glyph_decor
    QFunBadgeGlyph.StorageFeed -> R.drawable.ic_glyph_feed
    QFunBadgeGlyph.StorageWeb -> R.drawable.ic_glyph_web
    QFunBadgeGlyph.StorageSystem -> R.drawable.ic_glyph_system
    QFunBadgeGlyph.LauncherIcon -> R.drawable.ic_glyph_launcher
}

private fun badgeColorFor(glyph: QFunBadgeGlyph): Color = when (glyph) {
    QFunBadgeGlyph.Chat -> BrandBlueLight
    QFunBadgeGlyph.Message -> SemanticIndigo
    QFunBadgeGlyph.Group -> SemanticGreenLight
    QFunBadgeGlyph.Purify -> SemanticTeal
    QFunBadgeGlyph.File -> SemanticOrangeLight
    QFunBadgeGlyph.Device -> SemanticCyan
    QFunBadgeGlyph.Social -> SemanticPink
    QFunBadgeGlyph.Other -> SemanticPurple
    QFunBadgeGlyph.Palette -> SemanticIndigo
    QFunBadgeGlyph.Import -> SemanticGreenLight
    QFunBadgeGlyph.Export -> BrandBlueLight
    QFunBadgeGlyph.Dex -> SemanticOrangeLight
    QFunBadgeGlyph.Log -> SemanticTeal
    QFunBadgeGlyph.Heart -> SemanticPink
    QFunBadgeGlyph.Script -> BrandBlueLight
    QFunBadgeGlyph.Floating -> SemanticPurple
    QFunBadgeGlyph.Docs -> SemanticCyan
    QFunBadgeGlyph.StorageMedia -> BrandBlueLight
    QFunBadgeGlyph.StorageDecor -> SemanticPurple
    QFunBadgeGlyph.StorageFeed -> SemanticOrangeLight
    QFunBadgeGlyph.StorageWeb -> SemanticTeal
    QFunBadgeGlyph.StorageSystem -> Color(0xFF636366)
    QFunBadgeGlyph.LauncherIcon -> SemanticGreenLight
}

private fun isNeutralColor(color: Color): Boolean {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    return (max - min) < 0.08f
}
