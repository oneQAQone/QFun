package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.UnevenRoundedRectangle

@Immutable
data class QFunShapes(
    val cornerStyle: UiCornerStyle = UiCornerStyle.Continuous,
    val scale: Float = 1.0f,
    val style: RoundedCornerStyle = cornerStyle.toKyantStyle(),
    val inputCornerDp: Dp = 14.dp,
    val small: Shape = RoundedRectangle(10.dp, style),
    val chip: Shape = RoundedRectangle(12.dp, style),
    val input: Shape = RoundedRectangle(14.dp, style),
    val button: Shape = RoundedRectangle(14.dp, style),
    val innerCard: Shape = RoundedRectangle(16.dp, style),
    val menu: Shape = RoundedRectangle(18.dp, style),
    val card: Shape = RoundedRectangle(20.dp, style),
    val cardLarge: Shape = RoundedRectangle(24.dp, style),
    val sheet: Shape = RoundedRectangle(28.dp, style),
    val dialog: Shape = RoundedRectangle(30.dp, style),
    val pill: Shape = Capsule(style)
) {
    fun scaled(baseDp: Dp, minDp: Dp = 2.dp): RoundedRectangle =
        RoundedRectangle((baseDp.value * scale).dp.coerceAtLeast(minDp), style)

    fun uneven(
        topStart: Dp,
        topEnd: Dp,
        bottomEnd: Dp,
        bottomStart: Dp
    ): UnevenRoundedRectangle = UnevenRoundedRectangle(
        topStart = (topStart.value * scale).dp,
        topEnd = (topEnd.value * scale).dp,
        bottomEnd = (bottomEnd.value * scale).dp,
        bottomStart = (bottomStart.value * scale).dp,
        style = style
    )

    companion object {
        fun from(cornerStyle: UiCornerStyle, cornerScale: Float): QFunShapes {
            val s = cornerScale.coerceIn(0.60f, 1.25f)
            val kyantStyle = cornerStyle.toKyantStyle()
            val inputDp = (14f * s).dp
            return QFunShapes(
                cornerStyle = cornerStyle,
                scale = s,
                style = kyantStyle,
                inputCornerDp = inputDp,
                small = RoundedRectangle((10f * s).dp, kyantStyle),
                chip = RoundedRectangle((12f * s).dp, kyantStyle),
                input = RoundedRectangle(inputDp, kyantStyle),
                button = RoundedRectangle((14f * s).dp, kyantStyle),
                innerCard = RoundedRectangle((16f * s).dp, kyantStyle),
                menu = RoundedRectangle((18f * s).dp, kyantStyle),
                card = RoundedRectangle((20f * s).dp, kyantStyle),
                cardLarge = RoundedRectangle((24f * s).dp, kyantStyle),
                sheet = RoundedRectangle((28f * s).dp, kyantStyle),
                dialog = RoundedRectangle((30f * s).dp, kyantStyle),
                pill = Capsule(kyantStyle)
            )
        }
    }
}
