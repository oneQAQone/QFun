package me.yxp.qfun.ui.designsystem.components.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.glass.GlassCapability
import me.yxp.qfun.ui.designsystem.glass.GlassTier
import me.yxp.qfun.ui.designsystem.glass.LocalQFunBackdrop
import me.yxp.qfun.ui.designsystem.glass.QFunGlassSurface
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

/**
 * Floating bottom capsule tab switcher backed by kyant0 liquid glass on API 31+
 * with an automatic frosted capsule fallback on older Android versions.
 */
@Composable
fun FloatingLiquidTabBar(
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalQFunBackdrop.current
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val supportsLiquidTabs = GlassCapability.current.usesOpticalRefraction

    Box(
        modifier = modifier.width(232.dp),
        contentAlignment = Alignment.Center
    ) {
        if (backdrop != null && supportsLiquidTabs) {
            LiquidBottomTabs(
                selectedTabIndex = { selectedIndex },
                onTabSelected = onOptionSelected,
                backdrop = backdrop,
                tabsCount = options.size.coerceAtLeast(1),
                isDarkTheme = colors.isDark
            ) {
                options.forEachIndexed { index, title ->
                    LiquidBottomTab(
                        onClick = { onOptionSelected(index) },
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Text(
                            text = title,
                            style = typography.labelLarge,
                            color = colors.textPrimary.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        } else {
            QFunGlassSurface(
                tier = GlassTier.FloatingBar,
                shape = CircleShape,
                modifier = Modifier
                    .width(232.dp)
                    .height(56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    options.forEachIndexed { index, title ->
                        val selected = index == selectedIndex
                        val pillColor by animateColorAsState(
                            targetValue = if (selected) colors.accentContainer else Color.Transparent,
                            animationSpec = QFunMotion.standardTween(),
                            label = "fallbackTabBg"
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (selected) colors.accent else colors.textSecondary,
                            animationSpec = QFunMotion.standardTween(),
                            label = "fallbackTabText"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(pillColor)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onOptionSelected(index) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                style = typography.labelLarge,
                                color = textColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScrollToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(QFunMotion.standardTween()) + scaleIn(
            initialScale = 0.84f,
            animationSpec = QFunMotion.standardTween()
        ),
        exit = fadeOut(QFunMotion.fastTween()) + scaleOut(
            targetScale = 0.84f,
            animationSpec = QFunMotion.fastTween()
        ),
        modifier = modifier
    ) {
        QFunGlassSurface(
            tier = GlassTier.FloatingBar,
            shape = CircleShape,
            onClick = onClick,
            pressedScale = 0.88f,
            modifier = Modifier.size(44.dp)
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_up),
                    contentDescription = "回到顶部",
                    modifier = Modifier.size(20.dp),
                    tint = QFunTheme.colors.textPrimary
                )
            }
        }
    }
}
