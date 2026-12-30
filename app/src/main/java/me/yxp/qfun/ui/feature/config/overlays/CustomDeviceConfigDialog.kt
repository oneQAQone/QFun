package me.yxp.qfun.ui.feature.config.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import me.yxp.qfun.conf.DeviceConfig
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.components.templates.ConfigDialogScaffold

@Composable
fun CustomDeviceConfigDialog(
    currentConfig: DeviceConfig,
    onSave: (DeviceConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var fakeModel by remember(currentConfig) { mutableStateOf(currentConfig.fakeModel) }

    ConfigDialogScaffold(
        title = "伪装机型",
        onDismiss = onDismiss,
        onSave = { onSave(DeviceConfig(fakeModel = fakeModel)) }
    ) {
        QFunTextField(
            value = fakeModel,
            onValueChange = { fakeModel = it },
            label = "机型名称",
            hint = "请输入机型",
            clearable = true
        )
    }
}
