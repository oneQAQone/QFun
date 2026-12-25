package me.yxp.qfun.ui.components.biz

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.yxp.qfun.common.ModuleScope
import me.yxp.qfun.ui.components.atoms.LoadingIndicator
import kotlinx.coroutines.CancellationException
import me.yxp.qfun.ui.components.atoms.DialogButton
import me.yxp.qfun.ui.components.molecules.EmptyStateView
import me.yxp.qfun.ui.components.dialogs.BaseDialogSurface
import me.yxp.qfun.ui.components.dialogs.CenterDialog
import me.yxp.qfun.ui.components.dialogs.SelectionItem
import me.yxp.qfun.ui.components.dialogs.SelectorDialogContent

@Composable
fun <T> AsyncSelectorDialog(
    title: String,
    currentSelection: Set<String>,
    dataLoader: () -> List<T>,
    mapper: (T) -> SelectionItem,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    CenterDialog(visible = true, onDismiss = onDismiss) {
        AsyncSelectorContent(
            title, onDismiss,
            load = { dataLoader().map(mapper).sortedByDescending { it.id in currentSelection } }
        ) { items ->
            SelectorDialogContent(
                title = title, items = items, selectedIds = currentSelection,
                onSelectionChange = onConfirm, onDismiss = onDismiss, onConfirm = {}
            )
        }
    }
}

/** Loading belongs to the composition, including selectors shown inside an existing host dialog. */
@Composable
internal fun AsyncSelectorContent(
    title: String,
    onDismiss: () -> Unit,
    load: suspend () -> List<SelectionItem>,
    content: @Composable (List<SelectionItem>) -> Unit
) {
    var items by remember { mutableStateOf<List<SelectionItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            items = ModuleScope.onIO { load() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val loaded = items
    if (loaded != null) {
        content(loaded)
        return
    }
    BaseDialogSurface(title, bottomBar = { DialogButton("关闭", onDismiss, false) }) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            if (failed) EmptyStateView("加载失败，点此重试") { attempt++ }
            else LoadingIndicator(message = "数据加载中...")
        }
    }
}