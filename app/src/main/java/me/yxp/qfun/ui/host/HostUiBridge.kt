package me.yxp.qfun.ui.host

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.ui.feature.hostui.PluginMenuSheetContent
import me.yxp.qfun.ui.feature.hostui.TroopManagementSheetContent

data class TroopManagementParams(
    val memberUin: String,
    val memberNick: String,
    val isOwner: Boolean,
    val onEnterProfile: () -> Unit,
    val onRecall: () -> Unit,
    val onSetAdmin: () -> Unit,
    val onCancelAdmin: () -> Unit,
    val onSetMute: (Long) -> Unit,
    val onCancelMute: () -> Unit,
    val onSetTitle: (String) -> Unit,
    val onSetCard: (String) -> Unit,
    val onKick: () -> Unit,
    val onKickBlock: () -> Unit,
    val onMuteAll: () -> Unit,
    val onUnmuteAll: () -> Unit
)

data class PluginMenuActionUi(
    val name: String,
    val onClick: () -> Unit
)

data class PluginMenuBlockUi(
    val pluginId: String,
    val name: String,
    val actions: List<PluginMenuActionUi>
)

/**
 * Pure Kotlin handle returned by [HostUiBridge.showProgress], allowing Hook/Utils code
 * to update progress counts/text and dismiss without touching any Compose APIs.
 */
interface ProgressDialogHandle {
    fun update(message: String)
    fun updateProgress(current: Int, total: Int, message: String, matched: Int = -1) {
        update(message)
    }
    fun dismiss()
}

/**
 * Single UI facade for all Hook, Utils, and Plugin runtime code running inside the host process.
 * Keeps business layers 100% free of Jetpack Compose imports.
 */
object HostUiBridge {

    fun showSingleChoice(
        context: Context,
        title: String,
        options: List<String>,
        onSelect: (Int) -> Unit
    ) {
        QFunHostCenterDialog(context) { dismiss ->
            SingleChoiceDialogBody(
                title = title,
                options = options,
                onSelect = { index ->
                    dismiss()
                    onSelect(index)
                }
            )
        }.show()
    }

    fun showTextInput(
        context: Context,
        title: String,
        label: String = "",
        hint: String = "",
        initialValue: String = "",
        confirmText: String = "确定",
        onConfirm: (String) -> Unit
    ) {
        QFunHostCenterDialog(context) { dismiss ->
            TextInputDialogBody(
                title = title,
                label = label,
                hint = hint,
                initialValue = initialValue,
                numericOnly = false,
                minNumber = null,
                maxNumber = null,
                confirmText = confirmText,
                onDismiss = dismiss,
                onConfirm = onConfirm
            )
        }.show()
    }

    fun showNumberInput(
        context: Context,
        title: String,
        label: String = "",
        hint: String = "",
        initialValue: Int = 1,
        min: Int? = 1,
        max: Int? = null,
        confirmText: String = "确定",
        onConfirm: (Int) -> Unit
    ) {
        QFunHostCenterDialog(context) { dismiss ->
            TextInputDialogBody(
                title = title,
                label = label,
                hint = hint,
                initialValue = initialValue.toString(),
                numericOnly = true,
                minNumber = min,
                maxNumber = max,
                confirmText = confirmText,
                onDismiss = dismiss,
                onConfirm = { raw ->
                    onConfirm(raw.toIntOrNull() ?: (min ?: 0))
                }
            )
        }.show()
    }

    fun showMuteDurationInput(
        context: Context,
        onConfirm: (Long) -> Unit
    ) {
        QFunHostCenterDialog(context) { dismiss ->
            MuteDurationDialogBody(
                onDismiss = dismiss,
                onConfirm = onConfirm
            )
        }.show()
    }

    fun showMultiTextEdit(
        context: Context,
        title: String,
        initialItems: List<String>,
        onConfirm: (List<String>) -> Unit
    ) {
        QFunHostCenterDialog(context) { dismiss ->
            MultiTextEditDialogBody(
                title = title,
                initialItems = initialItems,
                onDismiss = dismiss,
                onConfirm = onConfirm
            )
        }.show()
    }

    fun showProgress(
        context: Context,
        title: String,
        initialMessage: String = "准备中..."
    ): ProgressDialogHandle {
        val holder = ProgressMessageHolder(initialMessage)
        val dialog = QFunHostCenterDialog(
            context = context,
            dismissOnTouchOutside = false
        ) {
            ProgressDialogBody(
                title = title,
                message = holder.message,
                current = holder.current,
                total = holder.total,
                matched = holder.matched
            )
        }.apply {
            setCancelable(false)
            show()
        }

        return object : ProgressDialogHandle {
            override fun update(message: String) {
                holder.message = message
            }

            override fun updateProgress(current: Int, total: Int, message: String, matched: Int) {
                holder.current = current
                holder.total = total
                holder.matched = matched
                holder.message = message
            }

            override fun dismiss() {
                ModuleScope.launchMain {
                    try {
                        dialog.dismiss()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun showTroopManagement(
        activity: Activity,
        params: TroopManagementParams
    ) {
        QFunHostBottomSheetDialog(activity) { dismiss ->
            TroopManagementSheetContent(
                activity = activity,
                params = params,
                onDismiss = dismiss
            )
        }.show()
    }

    fun showPluginMenuSheet(
        activity: Activity,
        blocks: List<PluginMenuBlockUi>,
        onReloadPlugin: (String) -> Unit,
        onOrderChanged: (List<String>) -> Unit
    ) {
        QFunHostBottomSheetDialog(activity) { dismiss ->
            PluginMenuSheetContent(
                initialBlocks = blocks,
                onDismiss = dismiss,
                onReloadPlugin = onReloadPlugin,
                onOrderChanged = onOrderChanged
            )
        }.show()
    }
}

private class ProgressMessageHolder(initial: String) {
    var message by mutableStateOf(initial)
    var current by mutableIntStateOf(-1)
    var total by mutableIntStateOf(0)
    var matched by mutableIntStateOf(-1)
}
