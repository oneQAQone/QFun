package me.yxp.qfun.ui.designsystem.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.theme.QFunColors
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig

/**
 * Neutral 5-tier liquid-glass optical hierarchy:
 * - Low blur + SDF lens refraction so underlying content bends cleanly near rounded edges.
 * - Pure neutral tints paired with crisp 0.55–0.65dp native optical highlights and soft shadows.
 */
enum class GlassTier {
    /** Everyday spatial glass panels (cards, Bento tiles & grouped sections). */
    Panel,

    /** Highlighted hero/status cards with ultra-clear refraction and deeper lens depth. */
    StatusCard,

    /** Collapsed top navigation bar pill refracting live scrolling content beneath it. */
    TopBar,

    /** Floating liquid capsules, circle action buttons, search pill & FABs. */
    FloatingBar,

    /** Centered dialogs and draggable bottom sheets matching Kyant0 DialogContent optics. */
    Overlay
}

@Immutable
data class GlassSpec(
    val blurRadius: Dp,
    val lensHeight: Dp,
    val lensAmount: Dp,
    val useDepthEffect: Boolean,
    val saturation: Float,
    val brightness: Float,
    val contrast: Float,
    val surfaceTint: Color,
    val blurOnlyRadius: Dp,
    val blurOnlySurfaceTint: Color,
    val fallbackSurface: Color,
    val fallbackBorderColor: Color,
    val highlightColor: Color,
    val highlightWidth: Dp,
    val highlightAlpha: Float,
    val highlightFalloff: Float,
    val useDirectionalHighlight: Boolean,
    val shadowElevation: Dp,
    val shadowColor: Color,
    val shadowAlpha: Float
)

object GlassTokens {
    fun specFor(
        tier: GlassTier,
        colors: QFunColors,
        style: UiStyleConfig = UiStyleConfig.Default
    ): GlassSpec {
        val base = baseSpecFor(tier, colors)
        if (style.blurScale == 1.0f && style.tintScale == 1.0f && style.refractionScale == 1.0f) {
            return base
        }
        return base.copy(
            blurRadius = (base.blurRadius.value * style.blurScale).dp,
            blurOnlyRadius = (base.blurOnlyRadius.value * style.blurScale).dp,
            surfaceTint = base.surfaceTint.copy(
                alpha = (base.surfaceTint.alpha * style.tintScale).coerceIn(0.08f, 0.85f)
            ),
            blurOnlySurfaceTint = base.blurOnlySurfaceTint.copy(
                alpha = (base.blurOnlySurfaceTint.alpha * style.tintScale).coerceIn(0.18f, 0.90f)
            ),
            lensHeight = if (style.refractionScale <= 0.01f) {
                0.dp
            } else {
                (base.lensHeight.value * style.refractionScale).dp
            },
            lensAmount = if (style.refractionScale <= 0.01f) {
                0.dp
            } else {
                (base.lensAmount.value * style.refractionScale).dp
            }
        )
    }

    private fun baseSpecFor(tier: GlassTier, colors: QFunColors): GlassSpec {
        val dark = colors.isDark
        return when (tier) {
            GlassTier.Panel -> GlassSpec(
                blurRadius = if (dark) 5.dp else 6.dp,
                lensHeight = 16.dp,
                lensAmount = 32.dp,
                useDepthEffect = false,
                saturation = 1.5f,
                brightness = if (dark) -0.02f else 0.10f,
                contrast = 1f,
                surfaceTint = if (dark) {
                    Color(0xFF121212).copy(alpha = 0.34f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.34f)
                },
                blurOnlyRadius = 14.dp,
                blurOnlySurfaceTint = if (dark) {
                    Color(0xFF14161D).copy(alpha = 0.56f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.58f)
                },
                fallbackSurface = if (dark) Color(0xDC16181F) else Color(0xE8F8FAFD),
                fallbackBorderColor = if (dark) {
                    Color.White.copy(alpha = 0.14f)
                } else {
                    Color.White.copy(alpha = 0.72f)
                },
                highlightColor = Color.White.copy(alpha = if (dark) 0.38f else 0.48f),
                highlightWidth = 0.55.dp,
                highlightAlpha = if (dark) 0.72f else 0.84f,
                highlightFalloff = 1.2f,
                useDirectionalHighlight = false,
                shadowElevation = 12.dp,
                shadowColor = Color.Black,
                shadowAlpha = if (dark) 0.22f else 0.08f
            )

            GlassTier.StatusCard -> GlassSpec(
                blurRadius = 2.dp,
                lensHeight = 22.dp,
                lensAmount = 42.dp,
                useDepthEffect = true,
                saturation = 1.55f,
                brightness = if (dark) 0.02f else 0.06f,
                contrast = 1f,
                surfaceTint = if (dark) {
                    Color(0xFF121212).copy(alpha = 0.24f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.22f)
                },
                blurOnlyRadius = 14.dp,
                blurOnlySurfaceTint = if (dark) {
                    Color(0xFF14161D).copy(alpha = 0.50f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.54f)
                },
                fallbackSurface = if (dark) Color(0xE0161922) else Color(0xECF9FBFE),
                fallbackBorderColor = if (dark) {
                    Color.White.copy(alpha = 0.18f)
                } else {
                    Color.White.copy(alpha = 0.78f)
                },
                highlightColor = Color.White.copy(alpha = if (dark) 0.42f else 0.54f),
                highlightWidth = 0.6.dp,
                highlightAlpha = if (dark) 0.82f else 0.90f,
                highlightFalloff = 1.4f,
                useDirectionalHighlight = false,
                shadowElevation = 24.dp,
                shadowColor = Color.Black,
                shadowAlpha = if (dark) 0.26f else 0.10f
            )

            GlassTier.TopBar -> GlassSpec(
                blurRadius = if (dark) 5.dp else 6.dp,
                lensHeight = 20.dp,
                lensAmount = 32.dp,
                useDepthEffect = true,
                saturation = 1.5f,
                brightness = if (dark) 0f else 0.08f,
                contrast = 1f,
                surfaceTint = if (dark) {
                    Color(0xFF121212).copy(alpha = 0.34f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.36f)
                },
                blurOnlyRadius = 20.dp,
                blurOnlySurfaceTint = if (dark) {
                    Color(0xFF14161D).copy(alpha = 0.62f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.66f)
                },
                fallbackSurface = if (dark) Color(0xF6181B23) else Color(0xF7FAFBFD),
                fallbackBorderColor = if (dark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color(0x18141C30)
                },
                highlightColor = Color.White.copy(alpha = if (dark) 0.48f else 0.58f),
                highlightWidth = 0.6.dp,
                highlightAlpha = if (dark) 0.85f else 0.92f,
                highlightFalloff = 1.4f,
                useDirectionalHighlight = true,
                shadowElevation = 20.dp,
                shadowColor = Color.Black,
                shadowAlpha = if (dark) 0.24f else 0.10f
            )

            GlassTier.FloatingBar -> GlassSpec(
                blurRadius = 3.dp,
                lensHeight = 18.dp,
                lensAmount = 36.dp,
                useDepthEffect = true,
                saturation = 1.55f,
                brightness = if (dark) 0.02f else 0.06f,
                contrast = 1f,
                surfaceTint = if (dark) {
                    Color(0xFF121212).copy(alpha = 0.28f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.28f)
                },
                blurOnlyRadius = 20.dp,
                blurOnlySurfaceTint = if (dark) {
                    Color(0xFF14161D).copy(alpha = 0.60f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.64f)
                },
                fallbackSurface = if (dark) Color(0xF6181B23) else Color(0xF7FAFBFD),
                fallbackBorderColor = if (dark) {
                    Color.White.copy(alpha = 0.18f)
                } else {
                    Color(0x18141C30)
                },
                highlightColor = Color.White.copy(alpha = if (dark) 0.52f else 0.60f),
                highlightWidth = 0.65.dp,
                highlightAlpha = if (dark) 0.88f else 0.95f,
                highlightFalloff = 1.5f,
                useDirectionalHighlight = true,
                shadowElevation = 18.dp,
                shadowColor = Color.Black,
                shadowAlpha = if (dark) 0.24f else 0.10f
            )

            GlassTier.Overlay -> GlassSpec(
                blurRadius = if (dark) 5.dp else 6.dp,
                lensHeight = 22.dp,
                lensAmount = 44.dp,
                useDepthEffect = true,
                saturation = 1.55f,
                brightness = if (dark) 0.02f else 0.08f,
                contrast = 1f,
                surfaceTint = if (dark) {
                    Color(0xFF121212).copy(alpha = 0.30f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.34f)
                },
                blurOnlyRadius = 24.dp,
                blurOnlySurfaceTint = if (dark) {
                    Color(0xFF151821).copy(alpha = 0.68f)
                } else {
                    Color(0xFFFAFAFA).copy(alpha = 0.72f)
                },
                fallbackSurface = if (dark) Color(0xFC1A1D26) else Color(0xFCFAFBFD),
                fallbackBorderColor = if (dark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color(0x1A141C30)
                },
                highlightColor = Color.White.copy(alpha = if (dark) 0.46f else 0.56f),
                highlightWidth = 0.65.dp,
                highlightAlpha = if (dark) 0.85f else 0.92f,
                highlightFalloff = 1.3f,
                useDirectionalHighlight = false,
                shadowElevation = 28.dp,
                shadowColor = Color.Black,
                shadowAlpha = if (dark) 0.34f else 0.14f
            )
        }
    }
}
