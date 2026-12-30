package me.yxp.qfun.ui.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class QFunSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    val xxxl: Dp = 32.dp,
    val screenHorizontal: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val sectionGap: Dp = 18.dp,
    val listItemGap: Dp = 10.dp,
    val bottomBarClearance: Dp = 112.dp,
    val iconSm: Dp = 18.dp,
    val iconMd: Dp = 22.dp,
    val iconLg: Dp = 28.dp
)
