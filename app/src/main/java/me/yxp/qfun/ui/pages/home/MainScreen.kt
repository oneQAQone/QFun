package me.yxp.qfun.ui.pages.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import me.yxp.qfun.ui.components.molecules.*
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
fun MainScreen(
    versionName: String,
    versionCode: Int,
    isActivated: Boolean,
    frameworkInfo: String,
    isIconVisible: Boolean,
    onToggleIcon: () -> Unit,
    onTelegramClick: () -> Unit,
    onGithubClick: () -> Unit,
    onQQGroupClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize().background(QFunTheme.colors.background).systemBarsPadding()) {
        GlassPage {
            GlassTitle("QFun", logo = true)
            GroupPanel {
                GroupRow(if (isActivated) "模块已激活" else "模块未激活", frameworkInfo,
                    if (isActivated) "✓" else "")
                GroupRule()
                GroupRow("版本", value = "$versionName ($versionCode)")
                GroupRule()
                GroupRow("显示桌面图标", checked = isIconVisible, change = { onToggleIcon() })
            }
            GroupPanel {
                GroupRow("功能与脚本", "在 QQ 或 TIM 中打开 QFun，管理当前账号的功能与脚本。")
            }
            GroupPanel {
                GroupRow("GitHub", "查看源码和提交问题", action = onGithubClick)
                GroupRule()
                GroupRow("Telegram", "获取最新更新和公告", action = onTelegramClick)
                GroupRule()
                GroupRow("QQ 交流群", action = onQQGroupClick)
            }
        }
    }
}
