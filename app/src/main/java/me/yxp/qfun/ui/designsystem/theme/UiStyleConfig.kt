package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.kyant.shapes.RoundedCornerStyle
import kotlin.math.abs
import kotlin.math.roundToInt

enum class UiCornerStyle(val key: Int, val label: String) {
    Continuous(0, "连续曲率"),
    Circular(1, "标准圆弧");

    fun toKyantStyle(): RoundedCornerStyle = when (this) {
        Continuous -> RoundedCornerStyle.Continuous
        Circular -> RoundedCornerStyle.Circular
    }

    companion object {
        fun fromKey(key: Int): UiCornerStyle =
            entries.firstOrNull { it.key == key } ?: Continuous
    }
}

enum class UiAccentPreset(
    val key: Int,
    val label: String,
    val lightColor: Color,
    val darkColor: Color,
    val darkContentColor: Color
) {
    Blue(0, "默认蓝", Color(0xFF007AFF), Color(0xFF0A84FF), Color(0xFF66B2FF)),
    Indigo(1, "靛蓝", Color(0xFF5856D6), Color(0xFF5E5CE6), Color(0xFF9B99FF)),
    Teal(2, "青绿", Color(0xFF00A89E), Color(0xFF00C2B8), Color(0xFF5EEAD4)),
    Mint(3, "薄荷", Color(0xFF28B44D), Color(0xFF30D158), Color(0xFF5CE682)),
    Amber(4, "琥珀", Color(0xFFE07A00), Color(0xFFFF9F0A), Color(0xFFFFC45C)),
    Rose(5, "玫红", Color(0xFFE53156), Color(0xFFFF375F), Color(0xFFFF859D)),
    Graphite(6, "石墨", Color(0xFF485266), Color(0xFF8E9AAF), Color(0xFFD2DAE8));

    companion object {
        fun fromKey(key: Int): UiAccentPreset =
            entries.firstOrNull { it.key == key } ?: Blue
    }
}

enum class UiMotionSpeed(
    val key: Int,
    val label: String,
    val durationScale: Float
) {
    Fast(0, "利落", 0.65f),
    Standard(1, "标准", 1.0f),
    Relaxed(2, "舒缓", 1.35f),
    Off(3, "关闭", 0f);

    companion object {
        fun fromKey(key: Int): UiMotionSpeed =
            entries.firstOrNull { it.key == key } ?: Standard
    }
}

@Immutable
data class UiStyleConfig(
    val liquidGlassEnabled: Boolean = true,
    val cornerStyle: UiCornerStyle = UiCornerStyle.Continuous,
    val cornerScale: Float = 1.0f,
    val blurScale: Float = 1.0f,
    val tintScale: Float = 1.0f,
    val refractionScale: Float = 1.0f,
    val accentPreset: UiAccentPreset = UiAccentPreset.Blue,
    val motionSpeed: UiMotionSpeed = UiMotionSpeed.Standard
) {
    val isDefault: Boolean
        get() {
            val n = normalized()
            return n.liquidGlassEnabled == Default.liquidGlassEnabled &&
                n.cornerStyle == Default.cornerStyle &&
                abs(n.cornerScale - Default.cornerScale) < 0.005f &&
                abs(n.blurScale - Default.blurScale) < 0.005f &&
                abs(n.tintScale - Default.tintScale) < 0.005f &&
                abs(n.refractionScale - Default.refractionScale) < 0.005f &&
                n.accentPreset == Default.accentPreset &&
                n.motionSpeed == Default.motionSpeed
        }

    fun normalized(): UiStyleConfig = copy(
        cornerScale = cornerScale.coerceIn(0.60f, 1.25f).roundToTwoDecimals(),
        blurScale = blurScale.coerceIn(0.0f, 2.0f).roundToTwoDecimals(),
        tintScale = tintScale.coerceIn(0.50f, 1.60f).roundToTwoDecimals(),
        refractionScale = refractionScale.coerceIn(0.0f, 1.50f).roundToTwoDecimals()
    )

    companion object {
        val Default = UiStyleConfig()

        private fun Float.roundToTwoDecimals(): Float =
            (this * 100f).roundToInt() / 100f
    }
}

val LocalUiStyleConfig = staticCompositionLocalOf { UiStyleConfig.Default }
