package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.LocalGlassCapability

private val DefaultQFunTypography = QFunTypography()
private val DefaultQFunShapes = QFunShapes()
private val DefaultQFunSpacing = QFunSpacing()

val LocalQFunColors = staticCompositionLocalOf { LightQFunColors }
val LocalQFunTypography = staticCompositionLocalOf { DefaultQFunTypography }
val LocalQFunShapes = staticCompositionLocalOf { DefaultQFunShapes }
val LocalQFunSpacing = staticCompositionLocalOf { DefaultQFunSpacing }

@Composable
fun QFunTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    styleConfig: UiStyleConfig = UiStyleConfig.Default,
    content: @Composable () -> Unit
) {
    QFunMotion.durationScale = styleConfig.motionSpeed.durationScale

    val target = if (darkTheme) DarkQFunColors else LightQFunColors
    val preset = styleConfig.accentPreset
    val targetAccent = if (darkTheme) preset.darkColor else preset.lightColor
    val targetAccentContent = if (darkTheme) preset.darkContentColor else preset.lightColor
    val targetAccentContainer = targetAccent.copy(alpha = if (darkTheme) 0.24f else 0.14f)

    @Composable
    fun animated(color: Color): Color =
        animateColorAsState(
            targetValue = color,
            animationSpec = QFunMotion.standardTween(),
            label = "themeColor"
        ).value

    val colors = target.copy(
        canvasTop = animated(target.canvasTop),
        canvas = animated(target.canvas),
        canvasBottom = animated(target.canvasBottom),
        canvasAccentTop = animated(target.canvasAccentTop),
        canvasAccentBottom = animated(target.canvasAccentBottom),
        canvasAccentMid = animated(target.canvasAccentMid),
        canvasAccentWarm = animated(target.canvasAccentWarm),
        surface = animated(target.surface),
        surfaceSubtle = animated(target.surfaceSubtle),
        glassTint = animated(target.glassTint),
        glassTintStrong = animated(target.glassTintStrong),
        textPrimary = animated(target.textPrimary),
        textSecondary = animated(target.textSecondary),
        textTertiary = animated(target.textTertiary),
        accent = animated(targetAccent),
        accentContent = animated(targetAccentContent),
        accentContainer = animated(targetAccentContainer)
    )

    val shapes = remember(styleConfig.cornerStyle, styleConfig.cornerScale) {
        QFunShapes.from(styleConfig.cornerStyle, styleConfig.cornerScale)
    }
    val effectiveGlassTier = GlassCapability.effectiveTier(styleConfig.liquidGlassEnabled)

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            secondary = colors.success,
            onSecondary = Color.White,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSubtle,
            onSurfaceVariant = colors.textSecondary,
            error = colors.danger,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            secondary = colors.success,
            onSecondary = Color.White,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSubtle,
            onSurfaceVariant = colors.textSecondary,
            error = colors.danger,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalQFunColors provides colors,
        LocalQFunTypography provides DefaultQFunTypography,
        LocalQFunShapes provides shapes,
        LocalQFunSpacing provides DefaultQFunSpacing,
        LocalUiStyleConfig provides styleConfig,
        LocalGlassCapability provides effectiveGlassTier,
        LocalContentColor provides colors.textPrimary
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}

object QFunTheme {
    val colors: QFunColors
        @Composable
        @ReadOnlyComposable
        get() = LocalQFunColors.current

    val typography: QFunTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalQFunTypography.current

    val shapes: QFunShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalQFunShapes.current

    val spacing: QFunSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalQFunSpacing.current

    val style: UiStyleConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalUiStyleConfig.current
}
