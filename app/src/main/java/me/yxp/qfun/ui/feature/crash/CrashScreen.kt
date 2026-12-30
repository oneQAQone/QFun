package me.yxp.qfun.ui.feature.crash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.overlay.QFunDialogSurface
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.glass.QFunBackdropContainer
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.qfunRowGleam
import java.io.File

@Composable
fun CrashScreen(
    payload: CrashPayload,
    viewModel: CrashViewModel,
    onRestart: () -> Unit
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val context = LocalContext.current
    val chevronAngle by animateFloatAsState(
        targetValue = if (viewModel.isStackExpanded) 90f else 0f,
        animationSpec = QFunMotion.fastTween(),
        label = "crashChevron"
    )
    val stackShape = QFunTheme.shapes.input

    QFunBackdropContainer(
        content = {},
        overlay = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.Center
            ) {
                QFunDialogSurface(
                    title = "${payload.hostName} 停止运行",
                    bottomBar = {
                        QFunButton(
                            text = "复制堆栈",
                            onClick = { viewModel.copyStackTrace(context, payload.stackTrace) },
                            style = QFunButtonStyle.Secondary,
                            modifier = Modifier.weight(1f)
                        )
                        QFunButton(
                            text = "重启应用",
                            onClick = onRestart,
                            style = QFunButtonStyle.Primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.danger.copy(alpha = if (colors.isDark) 0.22f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_logo_unchecked),
                                contentDescription = null,
                                tint = if (colors.isDark) Color(0xFFFF7A72) else colors.danger,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = payload.exceptionType,
                                style = typography.titleMedium,
                                color = if (colors.isDark) Color(0xFFFF7A72) else colors.danger,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "来源: ${payload.blamedModule}",
                                style = typography.bodySmall,
                                color = if (payload.blamedModule.contains("QFun")) {
                                    if (colors.isDark) Color(0xFFFF7A72) else colors.danger
                                } else {
                                    colors.textSecondary
                                }
                            )
                        }
                    }

                    if (payload.summary.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = payload.summary,
                            style = typography.bodyMedium,
                            color = colors.textPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    QFunDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(stackShape)
                            .background(
                                if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.045f)
                            )
                            .border(
                                0.6.dp,
                                if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                                stackShape
                            )
                            .qfunRowGleam()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { viewModel.copyReportPath(context, payload.reportPath) }
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "日志文件",
                                style = typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = File(payload.reportPath).name,
                                style = typography.bodyMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "复制",
                            style = typography.labelMedium,
                            color = colors.accentContent
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(QFunTheme.shapes.chip)
                            .qfunRowGleam()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = viewModel::toggleStackExpanded
                            )
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "详细堆栈",
                            style = typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (viewModel.isStackExpanded) "收起" else "展开",
                                style = typography.labelMedium,
                                color = colors.accentContent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier
                                    .size(13.dp)
                                    .rotate(chevronAngle)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = viewModel.isStackExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(stackShape)
                                .background(
                                    if (colors.isDark) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.52f)
                                )
                                .border(
                                    0.6.dp,
                                    if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                                    stackShape
                                )
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = payload.stackTrace,
                                style = typography.mono,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    )
}
