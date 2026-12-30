package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// VisionOS Spatial Light Palette — luminous aurora pearl + vivid optical pools
val LightCanvasTop = Color(0xFFD5E4FA)
val LightCanvas = Color(0xFFE2E0FA)
val LightCanvasBottom = Color(0xFFD0EEF6)
val LightCanvasAccentTop = Color(0xFF2E8BFF)
val LightCanvasAccentMid = Color(0xFF8B5CF6)
val LightCanvasAccentBottom = Color(0xFF00D6C6)
val LightCanvasAccentWarm = Color(0xFFFF6CA0)
val LightSurface = Color(0xD9FFFFFF)
val LightSurfaceSubtle = Color(0x52DCE5F6)
val LightGlassTint = Color(0x52FAFAFA)
val LightGlassTintStrong = Color(0xBDFAFAFA)
val LightGlassBorder = Color(0x66FFFFFF)
val LightDivider = Color(0x17141C30)
val LightTextPrimary = Color(0xFF090D16)
val LightTextSecondary = Color(0xFF2F3B52)
val LightTextTertiary = Color(0xFF5A6780)

// VisionOS Spatial Dark Palette — deep obsidian nebula + electric optical pools
val DarkCanvasTop = Color(0xFF070C1B)
val DarkCanvas = Color(0xFF0A0F22)
val DarkCanvasBottom = Color(0xFF050A16)
val DarkCanvasAccentTop = Color(0xFF1F6BFF)
val DarkCanvasAccentMid = Color(0xFF8A3FFC)
val DarkCanvasAccentBottom = Color(0xFF00D9C5)
val DarkCanvasAccentWarm = Color(0xFFE63B8C)
val DarkSurface = Color(0x881A2030)
val DarkSurfaceSubtle = Color(0x4D27334E)
val DarkGlassTint = Color(0x47121212)
val DarkGlassTintStrong = Color(0xB3141418)
val DarkGlassBorder = Color(0x3DFFFFFF)
val DarkDivider = Color(0x1EFFFFFF)
val DarkTextPrimary = Color(0xFFF5F7FA)
val DarkTextSecondary = Color(0xFFB8C4DC)
val DarkTextTertiary = Color(0xFF7E8BA6)

// Apple HIG Spatial Accents
val BrandBlueLight = Color(0xFF007AFF)
val BrandBlueDark = Color(0xFF0A84FF)
val SemanticGreenLight = Color(0xFF34C759)
val SemanticGreenDark = Color(0xFF30D158)
val SemanticOrangeLight = Color(0xFFFF9500)
val SemanticOrangeDark = Color(0xFFFFA51F)
val SemanticRedLight = Color(0xFFFF3B30)
val SemanticRedDark = Color(0xFFFF453A)
val SemanticIndigo = Color(0xFF5E5CE6)
val SemanticTeal = Color(0xFF00C2B8)
val SemanticPink = Color(0xFFFF375F)
val SemanticPurple = Color(0xFFBF5AF2)
val SemanticCyan = Color(0xFF32ADE6)

@Immutable
data class QFunColors(
    val canvasTop: Color,
    val canvas: Color,
    val canvasBottom: Color,
    val canvasAccentTop: Color,
    val canvasAccentBottom: Color,
    val canvasAccentMid: Color,
    val canvasAccentWarm: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val glassTint: Color,
    val glassTintStrong: Color,
    val glassBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContent: Color,
    val accentContainer: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val scrim: Color,
    val isDark: Boolean
)

val LightQFunColors = QFunColors(
    canvasTop = LightCanvasTop,
    canvas = LightCanvas,
    canvasBottom = LightCanvasBottom,
    canvasAccentTop = LightCanvasAccentTop,
    canvasAccentBottom = LightCanvasAccentBottom,
    canvasAccentMid = LightCanvasAccentMid,
    canvasAccentWarm = LightCanvasAccentWarm,
    surface = LightSurface,
    surfaceSubtle = LightSurfaceSubtle,
    glassTint = LightGlassTint,
    glassTintStrong = LightGlassTintStrong,
    glassBorder = LightGlassBorder,
    divider = LightDivider,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accent = BrandBlueLight,
    accentContent = BrandBlueLight,
    accentContainer = BrandBlueLight.copy(alpha = 0.14f),
    success = SemanticGreenLight,
    successContainer = SemanticGreenLight.copy(alpha = 0.15f),
    warning = SemanticOrangeLight,
    warningContainer = SemanticOrangeLight.copy(alpha = 0.15f),
    danger = SemanticRedLight,
    dangerContainer = SemanticRedLight.copy(alpha = 0.14f),
    scrim = Color(0xFF0A1020).copy(alpha = 0.24f),
    isDark = false
)

val DarkQFunColors = QFunColors(
    canvasTop = DarkCanvasTop,
    canvas = DarkCanvas,
    canvasBottom = DarkCanvasBottom,
    canvasAccentTop = DarkCanvasAccentTop,
    canvasAccentBottom = DarkCanvasAccentBottom,
    canvasAccentMid = DarkCanvasAccentMid,
    canvasAccentWarm = DarkCanvasAccentWarm,
    surface = DarkSurface,
    surfaceSubtle = DarkSurfaceSubtle,
    glassTint = DarkGlassTint,
    glassTintStrong = DarkGlassTintStrong,
    glassBorder = DarkGlassBorder,
    divider = DarkDivider,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accent = BrandBlueDark,
    accentContent = Color(0xFF66B2FF),
    accentContainer = BrandBlueDark.copy(alpha = 0.24f),
    success = SemanticGreenDark,
    successContainer = SemanticGreenDark.copy(alpha = 0.24f),
    warning = SemanticOrangeDark,
    warningContainer = SemanticOrangeDark.copy(alpha = 0.24f),
    danger = SemanticRedDark,
    dangerContainer = SemanticRedDark.copy(alpha = 0.24f),
    scrim = Color.Black.copy(alpha = 0.46f),
    isDark = true
)
