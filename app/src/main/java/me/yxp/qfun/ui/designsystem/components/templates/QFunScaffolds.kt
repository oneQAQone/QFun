package me.yxp.qfun.ui.designsystem.components.templates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.yxp.qfun.ui.designsystem.components.chrome.QFunCollapsibleNavBar
import me.yxp.qfun.ui.designsystem.components.chrome.QFunLargeTitleHeader
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.overlay.QFunDialogSurface
import me.yxp.qfun.ui.designsystem.components.overlay.QFunSheetSurface
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCompactButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTone
import me.yxp.qfun.ui.designsystem.glass.QFunBackdropContainer
import me.yxp.qfun.ui.designsystem.theme.QFunTheme

/**
 * Computes standard content padding for scrollable iOS Large-Title screens beneath [QFunCollapsibleNavBar].
 */
@Composable
fun qfunLargeTitleContentPadding(
    horizontal: Dp = QFunTheme.spacing.screenHorizontal,
    extraTop: Dp = 6.dp,
    extraBottom: Dp = 32.dp
): PaddingValues {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = horizontal,
        end = horizontal,
        top = statusBarTop + 58.dp + extraTop,
        bottom = navBarBottom + extraBottom
    )
}

/**
 * Authentic iOS Collapsible Large-Title scaffold:
 * - Content scrolls freely underneath the floating Liquid-Glass compact NavBar.
 * - Floating bottom chrome (e.g. FloatingLiquidTabBar, ScrollToTopFab) and in-window overlays
 *   are strictly hosted in Layer 2 so Backdrop refraction never self-samples.
 */
@Composable
fun QFunLargeTitleScaffold(
    title: String,
    collapseProgress: Float,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    isSearchExpanded: Boolean = false,
    onSearchExpandedChange: ((Boolean) -> Unit)? = null,
    searchHint: String = "搜索...",
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    floatingBottomContent: (@Composable BoxScope.() -> Unit)? = null,
    overlays: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.(PaddingValues) -> Unit
) {
    val contentPadding = qfunLargeTitleContentPadding(
        extraBottom = if (floatingBottomContent != null) QFunTheme.spacing.bottomBarClearance else 32.dp
    )

    QFunBackdropContainer(
        modifier = modifier,
        content = {
            content(contentPadding)
        },
        overlay = {
            QFunCollapsibleNavBar(
                title = title,
                collapseProgress = collapseProgress,
                showBackButton = showBackButton,
                onBackClick = onBackClick,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                isSearchExpanded = isSearchExpanded,
                onSearchExpandedChange = onSearchExpandedChange,
                searchHint = searchHint,
                actions = topBarActions,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            if (floatingBottomContent != null) {
                floatingBottomContent()
            }

            overlays()
        }
    )
}

/**
 * Full-page configuration template for complex feature settings.
 * Uses the unified iOS 26 [QFunLargeTitleScaffold] with floating back and save actions.
 */
@Composable
fun ConfigPageScaffold(
    title: String,
    onBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    saveText: String = "保存",
    saveEnabled: Boolean = true,
    scrollable: Boolean = true,
    overlays: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    if (scrollable) {
        val scrollState = rememberScrollState()
        val collapseProgress by rememberCollapseProgress(scrollState)

        QFunLargeTitleScaffold(
            title = title,
            collapseProgress = collapseProgress,
            modifier = modifier,
            showBackButton = true,
            onBackClick = onBack,
            topBarActions = {
                QFunCompactButton(
                    text = saveText,
                    onClick = onSave,
                    tone = QFunTone.Accent,
                    enabled = saveEnabled
                )
            },
            overlays = overlays
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(QFunTheme.spacing.sectionGap)
            ) {
                QFunLargeTitleHeader(
                    title = title,
                    collapseProgress = collapseProgress
                )
                content()
            }
        }
    } else {
        QFunLargeTitleScaffold(
            title = title,
            collapseProgress = 1f,
            modifier = modifier,
            showBackButton = true,
            onBackClick = onBack,
            topBarActions = {
                QFunCompactButton(
                    text = saveText,
                    onClick = onSave,
                    tone = QFunTone.Accent,
                    enabled = saveEnabled
                )
            },
            overlays = overlays
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(top = contentPadding.calculateTopPadding())
                    .navigationBarsPadding(),
                content = content
            )
        }
    }
}

/**
 * Bottom-sheet configuration template for medium-complexity settings (switches / single-choice / toggles).
 * Designed to be hosted inside [me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassSheetHost]
 * or [me.yxp.qfun.ui.host.QFunHostBottomSheetDialog].
 */
@Composable
fun ConfigSheetScaffold(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    confirmText: String = "保存",
    dismissText: String = "取消",
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    QFunSheetSurface(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        bottomBar = {
            if (dismissText.isNotEmpty()) {
                QFunButton(
                    text = dismissText,
                    onClick = onDismiss,
                    style = QFunButtonStyle.Secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            QFunButton(
                text = confirmText,
                onClick = {
                    onSave()
                    onDismiss()
                },
                enabled = confirmEnabled,
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(QFunTheme.spacing.md),
            content = content
        )
    }
}

/**
 * Centered glass dialog configuration template for minimal 1-2 field forms.
 * Designed to be hosted inside [me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassDialogHost]
 * or [me.yxp.qfun.ui.host.QFunHostCenterDialog].
 */
@Composable
fun ConfigDialogScaffold(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    confirmText: String = "保存",
    dismissText: String = "取消",
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    QFunDialogSurface(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        bottomBar = {
            if (dismissText.isNotEmpty()) {
                QFunButton(
                    text = dismissText,
                    onClick = onDismiss,
                    style = QFunButtonStyle.Secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            QFunButton(
                text = confirmText,
                onClick = {
                    onSave()
                    onDismiss()
                },
                enabled = confirmEnabled,
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(QFunTheme.spacing.md),
            content = content
        )
    }
}
