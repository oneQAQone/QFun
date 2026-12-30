package me.yxp.qfun.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.lists.ActionRow
import me.yxp.qfun.ui.designsystem.components.lists.QFunAppearanceSection
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.lists.SwitchRow
import me.yxp.qfun.ui.designsystem.components.overlay.QFunConfirmDialog
import me.yxp.qfun.ui.designsystem.components.primitives.QFunBadgeGlyph
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDivider
import me.yxp.qfun.ui.designsystem.components.primitives.QFunDrawableBadge
import me.yxp.qfun.ui.designsystem.components.primitives.QFunSquircleBadge
import me.yxp.qfun.ui.designsystem.components.primitives.QFunStatusCard
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig
import me.yxp.qfun.ui.feature.appearance.UiTuningPage
import me.yxp.qfun.ui.navigation.QFunNavHost
import me.yxp.qfun.ui.navigation.rememberQFunNavigator

private sealed interface HomeRoute {
    data object Main : HomeRoute
    data object UiTuning : HomeRoute
}

@Composable
fun HomeScreen(
    versionName: String,
    versionCode: Int,
    isActivated: Boolean,
    frameworkInfo: String,
    isIconVisible: Boolean,
    showHideConfirm: Boolean,
    themeMode: Int,
    onThemeModeSelect: (Int) -> Unit,
    backgroundMode: Int,
    customBgPreview: ImageBitmap?,
    onBackgroundModeSelect: (Int) -> Unit,
    onPickCustomBackground: () -> Unit,
    styleConfig: UiStyleConfig,
    onStyleConfigChange: (UiStyleConfig) -> Unit,
    onToggleIconClick: () -> Unit,
    onDismissHideConfirm: () -> Unit,
    onConfirmHideIcon: () -> Unit,
    onTelegramClick: () -> Unit,
    onGithubClick: () -> Unit,
    onQQGroupClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navigator = rememberQFunNavigator<HomeRoute>(HomeRoute.Main)

    QFunNavHost(
        navigator = navigator,
        modifier = modifier.fillMaxSize()
    ) { route ->
        when (route) {
            HomeRoute.UiTuning -> {
                UiTuningPage(
                    styleConfig = styleConfig,
                    onStyleConfigChange = onStyleConfigChange,
                    onBack = { navigator.pop() }
                )
            }

            HomeRoute.Main -> {
                val scrollState = rememberScrollState()
                val collapseProgress by rememberCollapseProgress(scrollState)

                QFunLargeTitleScaffold(
                    title = "QFun",
                    collapseProgress = collapseProgress,
                    overlays = {
                        QFunConfirmDialog(
                            visible = showHideConfirm,
                            title = "隐藏桌面图标",
                            message = "隐藏后需通过模块管理器进入本页面，应用将重启以刷新状态。",
                            confirmText = "隐藏",
                            dismissText = "取消",
                            confirmStyle = QFunButtonStyle.Danger,
                            onDismiss = onDismissHideConfirm,
                            onConfirm = onConfirmHideIcon
                        )
                    }
                ) { contentPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(contentPadding),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        QFunLargeTitleHeader(
                            title = "QFun",
                            subtitle = "v$versionName ($versionCode)",
                            collapseProgress = collapseProgress
                        )

                        ActivationHeroCard(
                            isActivated = isActivated,
                            frameworkInfo = frameworkInfo
                        )

                        QFunAppearanceSection(
                            themeMode = themeMode,
                            autoThemeLabel = "跟随系统",
                            onThemeModeSelect = onThemeModeSelect,
                            backgroundMode = backgroundMode,
                            customBgPreview = customBgPreview,
                            onBackgroundModeSelect = onBackgroundModeSelect,
                            onPickCustomBackground = onPickCustomBackground,
                            sectionTitle = "偏好设置",
                            onOpenUiTuning = { navigator.navigate(HomeRoute.UiTuning) },
                            extraTopContent = {
                                SwitchRow(
                                    title = "显示桌面图标",
                                    description = if (isIconVisible) "已显示在系统桌面" else "已隐藏，可通过模块管理器打开",
                                    checked = isIconVisible,
                                    leadingContent = { QFunSquircleBadge(QFunBadgeGlyph.LauncherIcon) },
                                    onCheckedChange = { onToggleIconClick() }
                                )
                                QFunDivider(startIndent = 58.dp)
                            }
                        )

                        QFunSection(title = "社区与仓库") {
                            ActionRow(
                                title = "Telegram 频道",
                                leadingContent = {
                                    QFunDrawableBadge(R.drawable.ic_logo_telegram, Color(0xFF2AABEE))
                                },
                                onClick = onTelegramClick
                            )
                            QFunDivider(startIndent = 58.dp)
                            ActionRow(
                                title = "GitHub 仓库",
                                leadingContent = {
                                    QFunDrawableBadge(
                                        R.drawable.ic_logo_github,
                                        Color(0xFF24292F)
                                    )
                                },
                                onClick = onGithubClick
                            )
                            QFunDivider(startIndent = 58.dp)
                            ActionRow(
                                title = "QQ 交流群",
                                leadingContent = {
                                    QFunDrawableBadge(R.drawable.ic_logo_qq, Color(0xFF12B7F5))
                                },
                                onClick = onQQGroupClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivationHeroCard(
    isActivated: Boolean,
    frameworkInfo: String
) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography
    val statusColor = if (isActivated) colors.success else colors.danger

    QFunStatusCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = if (colors.isDark) 0.16f else 0.11f))
                    .border(
                        0.6.dp,
                        statusColor.copy(alpha = if (colors.isDark) 0.28f else 0.20f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (isActivated) R.drawable.ic_logo_check else R.drawable.ic_logo_unchecked
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = statusColor
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isActivated) "模块已激活" else "模块未激活",
                    style = typography.headline,
                    color = colors.textPrimary
                )
                val displayInfo = if (!isActivated && (frameworkInfo.isBlank() || frameworkInfo.equals("None", ignoreCase = true))) {
                    "请在模块管理器中启用"
                } else {
                    frameworkInfo
                }
                if (displayInfo.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayInfo,
                        style = typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
