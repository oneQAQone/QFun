package me.yxp.qfun.ui.feature.plugin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.yxp.qfun.R
import me.yxp.qfun.ui.designsystem.components.chrome.FloatingLiquidTabBar
import me.yxp.qfun.ui.designsystem.components.chrome.QFunGlassCircleAction
import me.yxp.qfun.ui.designsystem.components.chrome.ScrollToTopFab
import me.yxp.qfun.ui.designsystem.components.chrome.rememberCollapseProgress
import me.yxp.qfun.ui.designsystem.components.overlay.QFunConfirmDialog
import me.yxp.qfun.ui.designsystem.components.overlay.QFunDialogSurface
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassDialogHost
import me.yxp.qfun.ui.designsystem.components.overlay.QFunGlassSheetHost
import me.yxp.qfun.ui.designsystem.components.overlay.QFunSheetSurface
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButton
import me.yxp.qfun.ui.designsystem.components.primitives.QFunButtonStyle
import me.yxp.qfun.ui.designsystem.components.primitives.QFunCard
import me.yxp.qfun.ui.designsystem.components.primitives.QFunTextField
import me.yxp.qfun.ui.designsystem.components.templates.QFunLargeTitleScaffold
import me.yxp.qfun.ui.designsystem.theme.QFunHaptics
import me.yxp.qfun.ui.designsystem.theme.QFunMotion
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig
import me.yxp.qfun.ui.feature.appearance.UiTuningPage
import me.yxp.qfun.ui.navigation.QFunNavHost
import me.yxp.qfun.ui.navigation.rememberQFunNavigator
import me.yxp.qfun.utils.qq.Toasts

@Composable
fun PluginScreen(
    viewModel: PluginViewModel,
    themeMode: Int,
    onThemeModeSelect: (Int) -> Unit,
    backgroundMode: Int,
    customBgPreview: ImageBitmap?,
    onBackgroundModeSelect: (Int) -> Unit,
    onPickCustomBackground: () -> Unit,
    styleConfig: UiStyleConfig,
    onStyleConfigChange: (UiStyleConfig) -> Unit,
    onBackClick: () -> Unit,
    onPickIcon: () -> Unit,
    onOpenDocs: () -> Unit
) {
    val navigator = rememberQFunNavigator<PluginRoute>(PluginRoute.Browser)
    var selectedTab by remember { mutableIntStateOf(0) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val localListState = rememberLazyListState()
    val onlineListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = QFunTheme.colors

    val handleBack: () -> Unit = {
        when {
            viewModel.activeOverlay != null -> viewModel.dismissOverlay()
            navigator.canPop -> navigator.pop()
            isSearchExpanded || viewModel.searchQuery.isNotEmpty() -> {
                isSearchExpanded = false
                viewModel.searchQuery = ""
            }
            else -> onBackClick()
        }
    }

    BackHandler(onBack = handleBack)

    val renderOverlays: @Composable () -> Unit = {
        PluginOverlayHost(
            overlay = viewModel.activeOverlay,
            onDismiss = viewModel::dismissOverlay,
            onConfirmCreate = viewModel::createPlugin,
            onConfirmDelete = viewModel::confirmDelete,
            onConfirmUpload = viewModel::confirmUpload,
            onConfirmUpdate = viewModel::confirmUpdate
        )
    }

    QFunNavHost(
        navigator = navigator,
        handleBackPress = false,
        modifier = Modifier.fillMaxSize()
    ) { route ->
        when (route) {
            PluginRoute.UiTuning -> {
                UiTuningPage(
                    styleConfig = styleConfig,
                    onStyleConfigChange = onStyleConfigChange,
                    onBack = handleBack,
                    overlays = renderOverlays
                )
            }

            PluginRoute.Manage -> {
                PluginManagePage(
                    themeMode = themeMode,
                    customIconVersion = viewModel.customIconVersion,
                    onThemeModeSelect = onThemeModeSelect,
                    backgroundMode = backgroundMode,
                    customBgPreview = customBgPreview,
                    onBackgroundModeSelect = onBackgroundModeSelect,
                    onPickCustomBackground = onPickCustomBackground,
                    onOpenUiTuning = { navigator.navigate(PluginRoute.UiTuning) },
                    onCreatePlugin = viewModel::showCreateDialog,
                    onPickIcon = onPickIcon,
                    onOpenDocs = onOpenDocs,
                    onBack = handleBack,
                    overlays = renderOverlays
                )
            }

            PluginRoute.Browser -> {
                val activeListState = if (selectedTab == 0) localListState else onlineListState
                val collapseProgress by rememberCollapseProgress(activeListState)
                val isRefreshing = viewModel.isLocalRefreshing || viewModel.isOnlineRefreshing
                var isBottomBarVisible by remember { mutableStateOf(true) }

                val showScrollToTop by remember(selectedTab) {
                    derivedStateOf { activeListState.firstVisibleItemIndex > 2 }
                }

                val nestedScrollConnection = remember {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (available.y < -18f) isBottomBarVisible = false
                            else if (available.y > 12f) isBottomBarVisible = true
                            return Offset.Zero
                        }
                    }
                }

                val bottomBarOffsetDp by animateDpAsState(
                    targetValue = if (isBottomBarVisible || isRefreshing) 0.dp else 124.dp,
                    animationSpec = QFunMotion.emphasizedTween(),
                    label = "pluginBottomBar"
                )

                QFunLargeTitleScaffold(
                    title = if (selectedTab == 0) "本地脚本" else "在线脚本",
                    collapseProgress = collapseProgress,
                    showBackButton = true,
                    onBackClick = handleBack,
                    searchQuery = viewModel.searchQuery,
                    onSearchQueryChange = { viewModel.searchQuery = it },
                    isSearchExpanded = isSearchExpanded,
                    onSearchExpandedChange = { isSearchExpanded = it },
                    searchHint = if (selectedTab == 0) "搜索本地脚本..." else "搜索在线脚本...",
                    topBarActions = {
                        QFunGlassCircleAction(onClick = viewModel::showCreateDialog) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add_circle),
                                contentDescription = "创建脚本",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        QFunGlassCircleAction(onClick = { navigator.navigate(PluginRoute.Manage) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings_gear),
                                contentDescription = "脚本管理",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitPointerEvent(pass = PointerEventPass.Initial)
                                isBottomBarVisible = true
                            }
                        }
                        .nestedScroll(nestedScrollConnection),
                    floatingBottomContent = {
                        // Hosted in Layer 2 overlay so Backdrop refraction never self-samples!
                        ScrollToTopFab(
                            visible = showScrollToTop,
                            onClick = {
                                QFunHaptics.tick(haptic)
                                scope.launch { activeListState.animateScrollToItem(0) }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 18.dp, bottom = 104.dp)
                        )

                        FloatingLiquidTabBar(
                            options = listOf("本地脚本", "在线脚本"),
                            selectedIndex = selectedTab,
                            onOptionSelected = { idx ->
                                if (idx != selectedTab) QFunHaptics.tick(haptic)
                                selectedTab = idx
                                isBottomBarVisible = true
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset { IntOffset(0, bottomBarOffsetDp.roundToPx()) }
                                .padding(bottom = 22.dp)
                                .navigationBarsPadding()
                        )
                    },
                    overlays = { renderOverlays() }
                ) { contentPadding ->
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(QFunMotion.standardTween()) togetherWith fadeOut(QFunMotion.fastTween())
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "pluginTabContent"
                    ) { tab ->
                        when (tab) {
                            0 -> LocalPluginTab(
                                plugins = viewModel.filteredLocalPlugins,
                                isRefreshing = viewModel.isLocalRefreshing,
                                searchQuery = viewModel.searchQuery,
                                selectedFilter = viewModel.localFilter,
                                onFilterChange = { viewModel.localFilter = it },
                                collapseProgress = collapseProgress,
                                listState = localListState,
                                contentPadding = contentPadding,
                                onRunToggle = viewModel::togglePluginRun,
                                onAutoLoadToggle = viewModel::togglePluginAutoLoad,
                                onUpdate = viewModel::showUpdateConfirm,
                                onDelete = viewModel::showDeleteConfirm,
                                onReload = viewModel::reloadPlugin,
                                onUpload = viewModel::showUploadConfirm,
                                onRefresh = viewModel::reloadLocalPlugins
                            )

                            else -> OnlinePluginTab(
                                uiState = viewModel.filteredOnlineState,
                                isRefreshing = viewModel.isOnlineRefreshing,
                                searchQuery = viewModel.searchQuery,
                                collapseProgress = collapseProgress,
                                listState = onlineListState,
                                contentPadding = contentPadding,
                                onDownload = viewModel::downloadPlugin,
                                onRefresh = viewModel::reloadOnlinePlugins
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginOverlayHost(
    overlay: PluginOverlay?,
    onDismiss: () -> Unit,
    onConfirmCreate: (String, String, String, String) -> Unit,
    onConfirmDelete: (String) -> Unit,
    onConfirmUpload: (String) -> Unit,
    onConfirmUpdate: (String) -> Unit
) {
    val createSheet = overlay as? PluginOverlay.CreatePlugin
    QFunGlassSheetHost(state = createSheet, onDismiss = onDismiss) {
        CreatePluginSheetContent(
            onDismiss = onDismiss,
            onConfirm = onConfirmCreate
        )
    }

    val createdOverlay = overlay as? PluginOverlay.CreatedSuccess
    QFunGlassDialogHost(state = createdOverlay, onDismiss = onDismiss) { state ->
        PluginCreatedDialogContent(path = state.path, onDismiss = onDismiss)
    }

    val deleteOverlay = overlay as? PluginOverlay.ConfirmDelete
    if (deleteOverlay != null) {
        QFunConfirmDialog(
            visible = true,
            title = "删除脚本",
            message = "确定要删除此脚本吗？",
            confirmText = "删除",
            dismissText = "取消",
            confirmStyle = QFunButtonStyle.Danger,
            onDismiss = onDismiss,
            onConfirm = { onConfirmDelete(deleteOverlay.pluginId) }
        )
    }

    val uploadOverlay = overlay as? PluginOverlay.ConfirmUpload
    if (uploadOverlay != null) {
        QFunConfirmDialog(
            visible = true,
            title = "上传脚本",
            message = "确定上传到在线脚本库？上传后其他用户可下载使用。",
            confirmText = "确定上传",
            dismissText = "取消",
            onDismiss = onDismiss,
            onConfirm = { onConfirmUpload(uploadOverlay.pluginId) }
        )
    }

    val updateOverlay = overlay as? PluginOverlay.ConfirmUpdate
    if (updateOverlay != null) {
        QFunConfirmDialog(
            visible = true,
            title = "更新脚本",
            message = updateOverlay.message,
            confirmText = "下载并安装",
            dismissText = "取消",
            onDismiss = onDismiss,
            onConfirm = { onConfirmUpdate(updateOverlay.pluginId) }
        )
    }
}

@Composable
internal fun CreatePluginSheetContent(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var id by remember { mutableStateOf("example_${System.currentTimeMillis()}") }
    var name by remember { mutableStateOf("示例脚本") }
    var version by remember { mutableStateOf("1.0") }
    var author by remember { mutableStateOf("QFunDeveloper") }

    QFunSheetSurface(
        title = "创建脚本",
        bottomBar = {
            QFunButton(
                text = "取消",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
            QFunButton(
                text = "创建",
                onClick = { onConfirm(id, name, version, author) },
                enabled = id.isNotBlank() && name.isNotBlank(),
                style = QFunButtonStyle.Primary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            QFunTextField(value = id, onValueChange = { id = it }, label = "脚本 ID", hint = "唯一标识")
            QFunTextField(value = name, onValueChange = { name = it }, label = "脚本名称", hint = "文件夹名")
            QFunTextField(value = version, onValueChange = { version = it }, label = "版本号", hint = "1.0")
            QFunTextField(value = author, onValueChange = { author = it }, label = "作者", hint = "作者名称")
        }
    }
}

@Composable
private fun PluginCreatedDialogContent(
    path: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = QFunTheme.colors
    val typography = QFunTheme.typography

    QFunDialogSurface(
        title = "创建成功",
        bottomBar = {
            QFunButton(
                text = "关闭",
                onClick = onDismiss,
                style = QFunButtonStyle.Secondary,
                modifier = Modifier.weight(1f)
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_logo_check),
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = colors.success
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "脚本目录已创建",
                style = typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))
            QFunCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("Plugin Path", path))
                    Toasts.qqToast(2, "路径已复制")
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Text(
                        text = "存储路径（点击复制）",
                        style = typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = path,
                        style = typography.mono,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
