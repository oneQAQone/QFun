package me.yxp.qfun.plugin.ui

import android.app.Dialog
import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import me.yxp.qfun.ui.components.atoms.DialogButton
import me.yxp.qfun.ui.components.biz.AsyncSelectorContent
import me.yxp.qfun.ui.components.molecules.EmptyStateView
import me.yxp.qfun.ui.components.dialogs.BaseDialogSurface
import me.yxp.qfun.ui.components.dialogs.SelectionItem
import me.yxp.qfun.ui.components.dialogs.SelectorDialogContent
import me.yxp.qfun.ui.core.compatibility.QFunBottomDialog
import me.yxp.qfun.ui.core.compatibility.QFunCenterDialog
import me.yxp.qfun.ui.core.compatibility.XposedComposeDialog
import me.yxp.qfun.ui.core.theme.Dimens
import me.yxp.qfun.ui.core.theme.QFunTheme
import me.yxp.qfun.utils.qq.QQCurrentEnv

internal object QFunDialogPresenter : DialogPresenter {
    override fun show(spec: UiSpec, submit: SubmitAction, onDismiss: () -> Unit): () -> Unit {
        val activity = QQCurrentEnv.activity
        check(activity != null && !activity.isFinishing && !activity.isDestroyed) {
            "当前没有可显示脚本界面的前台 Activity"
        }
        val decor = activity.window.decorView
        val dialog = createPluginDialog(activity, spec, submit)
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = dialog.dismiss()
        }
        dialog.setOnDismissListener {
            decor.removeOnAttachStateChangeListener(listener)
            onDismiss()
        }
        dialog.show()
        decor.addOnAttachStateChangeListener(listener)
        return dialog::dismiss
    }
}

internal fun createPluginDialog(context: Context, spec: UiSpec, submit: SubmitAction): Dialog =
    when (spec) {
        is SelectorSpec -> QFunCenterDialog(context) { dismiss ->
            Selector(spec, submit, dismiss)
        }
        is DialogSpec -> when (spec.layout) {
            Layout.DIALOG -> QFunCenterDialog(context) { Form(spec, submit, it) }
            Layout.SHEET -> QFunBottomDialog(context) { Form(spec, submit, it) }
            Layout.PAGE -> object : XposedComposeDialog(context) {
                override fun configureWindow() {
                    super.configureWindow()
                    window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
                }

                @Composable
                override fun DialogContent() {
                    Form(spec, submit, ::dismiss)
                }
            }
        }
    }

@Composable
private fun Selector(spec: SelectorSpec, submit: SubmitAction, dismiss: () -> Unit) {
    val source = spec.source
    if (source == null) {
        val items = remember(spec) { spec.options.map { SelectionItem(it.key, it.value) } }
        PickerItems(spec, items, submit, dismiss)
    } else {
        AsyncSelectorContent(spec.title, dismiss, load = { source().map { SelectionItem(it.key, it.value) } }) {
            PickerItems(spec, it, submit, dismiss)
        }
    }
}

@Composable
private fun PickerItems(
    spec: SelectorSpec, items: List<SelectionItem>, submit: SubmitAction, dismiss: () -> Unit
) {
    if (items.isEmpty()) {
        BaseDialogSurface(spec.title, bottomBar = { DialogButton("关闭", dismiss, false) }) {
            EmptyStateView("暂无可选项", Modifier.height(160.dp))
        }
        return
    }
    val options = remember(items) { items.associate { it.id to it.name } }
    val selected = remember(options) { spec.selected.intersect(options.keys) }
    SelectorDialogContent(
        title = spec.title, items = items, selectedIds = selected, single = spec.single,
        onSelectionChange = { val _ = submit(spec.confirm, spec.result(it, options)) },
        onDismiss = dismiss, onConfirm = dismiss
    )
}

@Composable
private fun Form(spec: DialogSpec, submit: SubmitAction, dismiss: () -> Unit) {
    val state by spec.window.state.collectAsState()
    fun choose(action: DialogAction) {
        val job = submit(action, spec.window.state.value.values)
        if (action.close && job != null) dismiss()
    }
    fun edit(key: String, value: Any) {
        if (spec.window.edit(key, value)) spec.changes[key]?.let(::choose)
    }

    val buttons: @Composable () -> Unit = {
        if (spec.confirm != null) {
            DialogButton(spec.cancel, dismiss, false)
            Spacer(Modifier.width(12.dp))
            DialogButton(spec.confirm.label, { choose(spec.confirm) }, true)
        } else {
            DialogButton(spec.cancel, dismiss, true)
        }
    }
    when (spec.layout) {
        Layout.PAGE -> PluginPage(spec, state, submit, ::choose, ::edit, dismiss, buttons)
        Layout.SHEET -> Column(
            Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(Dimens.PaddingMedium)
        ) {
            Text(
                spec.title, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = QFunTheme.colors.textPrimary, modifier = Modifier.padding(bottom = 12.dp)
            )
            PluginFields(spec.fields(0, "", state.values), state, ::choose, ::edit, Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.End
            ) { buttons() }
        }
        Layout.DIALOG -> BaseDialogSurface(spec.title, bottomBar = buttons) {
            PluginFields(spec.fields(0, "", state.values), state, ::choose, ::edit, Modifier.weight(1f, fill = false))
        }
    }
}
