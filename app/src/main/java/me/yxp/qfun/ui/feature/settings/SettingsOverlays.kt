package me.yxp.qfun.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.components.chrome.QFunEmptyState
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLoadingState
import me.yxp.qfun.ui.designsystem.components.lists.QFunSection
import me.yxp.qfun.ui.designsystem.components.overlay.QFunConfirmDialog
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassDialogHost
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassSheetHost
import me.yxp.qfun.ui.designsystem.components.overlay.QFunSheetSurface
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.feature.config.ConfigCatalog
import me.yxp.qfun.ui.feature.config.ConfigHostActions

@Composable
internal fun SettingsOverlayHost(
    overlay: SettingsOverlay?,
    updateLogState: UpdateLogState,
    configActions: ConfigHostActions,
    onDismiss: () -> Unit,
    onIgnoreUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onFinishWithoutRestart: () -> Unit,
    onConfirmRestart: () -> Unit
) {
    val sheetOverlay = when (overlay) {
        is SettingsOverlay.ConfigSheet, SettingsOverlay.UpdateLog -> overlay
        else -> null
    }
    QFunGlassSheetHost(state = sheetOverlay, onDismiss = onDismiss) { state ->
        when (state) {
            is SettingsOverlay.ConfigSheet -> ConfigCatalog.Render(
                configKey = state.configKey,
                actions = configActions,
                onClose = onDismiss
            )

            SettingsOverlay.UpdateLog -> UpdateLogSheetContent(state = updateLogState)

            else -> Unit
        }
    }

    val dialogConfig = overlay as? SettingsOverlay.ConfigDialog
    QFunGlassDialogHost(state = dialogConfig, onDismiss = onDismiss) { state ->
        ConfigCatalog.Render(
            configKey = state.configKey,
            actions = configActions,
            onClose = onDismiss
        )
    }

    QFunConfirmDialog(
        visible = overlay is SettingsOverlay.Donate,
        title = "支持作者",
        message = "如果您觉得模块好用，欢迎请作者喝一杯咖啡。",
        confirmText = "前往支持",
        dismissText = "下次一定",
        onDismiss = onDismiss,
        onConfirm = {
            onDismiss()
            onOpenUrl("http://127.0.0.1/")
        }
    )

    QFunConfirmDialog(
        visible = overlay is SettingsOverlay.RestartPrompt,
        title = "保存并重启",
        message = "已修改需重启生效的配置，是否立即重启宿主？",
        confirmText = "立即重启",
        dismissText = "稍后重启",
        onDismiss = {
            onDismiss()
            onFinishWithoutRestart()
        },
        onConfirm = onConfirmRestart
    )

    val update = overlay as? SettingsOverlay.AppUpdate
    if (update != null) {
        QFunConfirmDialog(
            visible = true,
            title = "${update.releaseDate} ${update.latestVersion}",
            message = update.releaseNotes,
            confirmText = "前往更新",
            dismissText = "忽略此版本",
            onDismiss = onIgnoreUpdate,
            onConfirm = {
                onDismiss()
                onOpenUrl(update.downloadUrl)
            }
        )
    }
}

@Composable
private fun UpdateLogSheetContent(state: UpdateLogState) {
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    QFunSheetSurface(
        title = "更新日志",
        scrollable = false
    ) {
        when {
            state.isLoading -> {
                QFunLoadingState(
                    message = "正在获取更新日志...",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )
            }

            state.error != null -> {
                QFunEmptyState(
                    message = state.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )
            }

            state.logs.isEmpty() -> {
                QFunEmptyState(
                    message = "暂无更新记录",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.logs.forEach { (version, detail) ->
                        QFunSection(title = version) {
                            Text(
                                text = detail,
                                style = typography.bodyMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
