package me.yxp.qfun.plugin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import me.yxp.qfun.ui.components.atoms.DialogButton
import me.yxp.qfun.ui.components.molecules.EmptyStateView
import me.yxp.qfun.ui.components.molecules.FloatingLiquidTabs
import me.yxp.qfun.ui.components.molecules.PullRefreshBox
import me.yxp.qfun.ui.components.molecules.SearchTopBar
import me.yxp.qfun.ui.components.molecules.TopBarMenuItem
import me.yxp.qfun.ui.core.theme.Dimens
import me.yxp.qfun.ui.core.theme.QFunTheme

@Composable
internal fun PluginPage(
    spec: DialogSpec,
    state: FormState,
    submit: SubmitAction,
    choose: (DialogAction) -> Unit,
    edit: (String, Any) -> Unit,
    dismiss: () -> Unit,
    buttons: @Composable () -> Unit
) {
    val colors = QFunTheme.colors
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tabs = remember(spec) { spec.tabs.keys.toList() }
    val keyboardOpen = WindowInsets.isImeVisible
    val floating = tabs.size in 2..3 && !keyboardOpen
    val backdrop = rememberLayerBackdrop()
    val fields = remember(spec, tab, query, if (spec.conditions.isEmpty()) null else state.values) {
        spec.fields(tab, query.trim(), state.values)
    }

    Column(
        Modifier.fillMaxSize().background(colors.background).systemBarsPadding().imePadding()
    ) {
        SearchTopBar(
            title = spec.title,
            searchQuery = query, onQueryChange = { query = it },
            isSearchActive = searching, onSearchActiveChange = { searching = it },
            themeMode = 0, isDarkTheme = colors.isDark, onThemeToggle = null,
            menuItems = spec.menus.map { item ->
                TopBarMenuItem(item.action.label, item.icon.resource()) { choose(item.action) }
            },
            showBackButton = true, onBackClick = dismiss, searchHint = "搜索当前页面"
        )
        if (tabs.size > 3 && !keyboardOpen) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.PaddingMedium),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tabs) { index, title ->
                    DialogButton(title, { tab = index }, index == tab)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val content: @Composable () -> Unit = {
                key(tab) {
                    if (fields.isEmpty() && query.isNotBlank()) {
                        EmptyStateView("没有匹配的内容")
                    } else {
                        PluginFields(
                            fields, state, choose, edit, Modifier.fillMaxSize(),
                            PaddingValues(
                                start = Dimens.PaddingMedium, end = Dimens.PaddingMedium,
                                bottom = Dimens.PaddingMedium
                            )
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                val refresh = spec.refresh
                if (refresh == null) {
                    content()
                } else {
                    PullRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = {
                            if (!refreshing) {
                                refreshing = true
                                val job = submit(refresh, spec.window.state.value.values)
                                scope.launch {
                                    // Even an immediate callback must let the indicator enter refresh state.
                                    withFrameNanos { }
                                    job?.join()
                                    refreshing = false
                                }
                            }
                        },
                        content = content
                    )
                }
            }
        }
        if (floating) {
            // Reserve the actual height. On short screens a floating overlay can intercept form controls.
            FloatingLiquidTabs(
                options = tabs, selectedIndex = tab, onOptionSelected = { tab = it },
                backdrop = backdrop, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)
            )
        }
        if (spec.confirm != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.PaddingMedium, vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) { buttons() }
        }
    }
}
