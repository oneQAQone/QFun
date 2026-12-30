# QFun UI 架构与开发指南

面向开发者的 QFun Compose UI 速查参考，描述当前目录结构、核心机制、组件清单与扩展方式。具体色值、光学参数与尺寸以对应源码为准。

---

## 1. 目录结构与分层边界

根目录：`app/src/main/java/me/yxp/qfun/`

| 目录 / 文件 | 职责 |
| --- | --- |
| `activity/BaseComposeActivity.kt` | Compose 页面统一基类（Edge-to-Edge、稳定 Density、主题/背景/`UiStyleConfig` 同步与写入防抖） |
| `utils/ui/` | 公共 UI 偏好与辅助：`UiPreferences`、`ThemeHelper`、`BackgroundHelper`、`HighlightUtils` |
| `ui/designsystem/theme/` | 主题令牌与交互：`QFunColors`、`QFunTypography`、`QFunShapes`、`QFunSpacing`、`QFunMotion`、`QFunInteractions`、`UiStyleConfig`、`QFunTheme` |
| `ui/designsystem/glass/` | 液态玻璃引擎：`GlassBackdrop`、`GlassCapability`、`GlassTokens`、`GlassSurface` |
| `ui/designsystem/components/` | 通用组件：`primitives/`、`lists/`、`chrome/`、`overlay/`、`templates/` |
| `ui/navigation/QFunNavigator.kt` | 轻量状态栈导航（`QFunNavigator` / `QFunNavHost`，含左滑返回手势） |
| `ui/host/` | 宿主弹窗桥接与参数契约：`HostUiBridge`、`QFunHostDialog`、`HostWindowBackdrop`、`HostDialogTemplates` |
| `ui/feature/` | 业务页面：`home/`、`settings/`、`plugin/`、`storage/`、`crash/`、`appearance/`、`hostui/`、`config/{ConfigCatalog,pages,overlays}` |

**硬性边界：**
- `hook/**` 与 `plugin/**` 仅通过 `ui/host/*`（`HostUiBridge`、`ProgressDialogHandle`、`TroopManagementParams`、`PluginMenuActionUi`、`PluginMenuBlockUi`）与 `ConfigCatalog` 交互，不直接依赖 `ui/feature/**`。
- `conf/**` 不依赖 Compose 或 UI；`conf.*`、`ObjectStore` / `SharedPreferences` 键及备份格式只增不减。
- `ui/designsystem/**` 不反向导入 `hook/**`、`conf/**` 或 `ui/feature/**`。
- 保持资源包 ID `0x44`、现有 Activity 全限定类名、`LiquidBottomTabs.kt` 与 `LiquidGlassTabBar` 入口不变。

---

## 2. 渲染与光学体系

- **三层 Backdrop（`GlassBackdrop.kt`）**：`QFunBackdropContainer` 划分为 Layer 0（背景：`LocalAmbientBackdrop`）、Layer 1（页面内容，`LocalQFunBackdrop = null`）、Layer 2（浮层：`LocalQFunBackdrop` 合成下层画面）。悬浮顶底栏、FAB、弹窗与抽屉**必须放在 Layer 2 槽位**，避免自采样循环；`QFunSwitch` 与 `QFunSegmentedControl` 等内部折射控件使用局部 `rememberLayerBackdrop()`。
- **五级液态玻璃（`GlassTokens.kt` / `GlassSurface.kt`）**：按层级选用 `Panel`（常规卡片）、`StatusCard`（状态/总览主卡）、`TopBar`（折叠顶栏）、`FloatingBar`（搜索胶囊、圆钮、底栏、独立分段条）、`Overlay`（弹窗与悬浮抽屉）。卡片与容器优先使用 `QFunCard` / `QFunGlassSurface`。
- **能力分级与降级收敛（`GlassCapability.kt`）**：硬件分级 `FULL_REFRACTION`（API 33+）/ `BLUR_ONLY`（API 31–32）/ `TRANSLUCENT_FALLBACK`（API 26–30 或用户关闭液态玻璃）。调用方统一读取语义属性 `usesBackdropCapture`、`usesOpticalRefraction`、`usesBlurOnly`、`usesHostLiveBackdrop`，不做裸枚举比对。
- **动态圆角与超长卡片优化（`GlassSurface.kt`）**：`QFunGlassSurface` 将背景 `.qfunGlass(...)` 拆为独立兄弟节点并以 `key(shape)` 包裹（`TallGlassBackdropSlice` 同理用 `key(sliceShape)`），规避 `kyant0:backdrop` `DrawBackdropNode` 固定 `layoutLayerBlock` 导致的圆角裁剪滞后，同时保证前景内容与手势不中断、阴影不被外层裁切。超长卡片自动切换视口切片滞回渲染。
- **宿主弹窗实时采样（`ui/host/`）**：`QFunHostCenterDialog` / `QFunHostBottomSheetDialog` 通过 `HostWindowBackdropController` 使用事件驱动（`OnDrawListener`）的后台线程双缓冲 `0.35×` `PixelCopy`（限频约 20fps、空闲零开销）采样宿主窗口，直接复用主界面的 `QFunGlassDialog` / `QFunGlassBottomSheet` 动效与手势；降级模式下跳过 `PixelCopy`。

---

## 3. 主题、圆角与界面调校

- **统一令牌**：统一通过 `QFunTheme.{colors,typography,shapes,spacing,style}` 读取设计令牌；数值类文本使用 `tnum` 等宽特性；暗色玻璃上的强调前景色读取 `colors.accentContent`（随强调色预设动态切换），不写死色值，也不靠抬高玻璃不透明度凑对比度。
- **统一圆角（`QFunShapes.kt`）**：全站圆角收敛至 `com.kyant.shapes`（`RoundedRectangle` / `Capsule` / `UnevenRoundedRectangle`），支持连续曲率与标准圆弧两种风格及同心缩放（`QFunShapes.from` / `scaled()` / `uneven()`）。`ui/` 下禁止混用 Material `RoundedCornerShape`。
- **界面调校与持久化**：`UiStyleConfig` / `LocalUiStyleConfig` 收口液态玻璃开关、模糊/通透/折射倍率、圆角风格与大小、7 档强调色预设及 4 档动画节奏（联动 `QFunMotion.durationScale`）。`QFunAppearanceSection` 提供统一「界面调校」入口，跳入二级页 `UiTuningPage`（首页 / 设置工具页 / 脚本管理页三栈共用）。
- **偏好与壁纸路径**：`UiPreferences` 统一解析 `SharedPreferences`（读写直通，不做重复读缓存）；`BaseComposeActivity` 在拖动滑条调参时对磁盘写入做 `220ms` 防抖，并在 `onPause` / `onDestroy` 补刷落盘。自定义背景图存放在宿主 `global/ui/custom_bg.jpg`（独立进程 `<filesDir>/ui/custom_bg.jpg`）。

---

## 4. 视觉与交互规范

- **无水波纹反馈**：`ui/` 下禁用 Material `ripple(...)`。点击统一传 `indication = null`，卡片/按钮/胶囊用 `Modifier.qfunSpatialPress(shape = ...)`，列表行用 `Modifier.qfunRowGleam()`；普通点击调 `QFunHaptics.tick`，错误或危险确认调 `QFunHaptics.confirm`。
- **浮层防双层玻璃**：`QFunDialogSurface` 与 `QFunSheetSurface` 会提供 `LocalInGlassOverlay provides true`，其中的 `QFunCard`、`QFunSection`、`QFunMultiSelectorBody` 自动退化为轻量内凹容器；不要在浮层内再手动套 `GlassTier.Panel` / `Overlay`。
- **顶栏与搜索**：页面统一使用 `QFunLargeTitleScaffold` + `QFunLargeTitleHeader` + `rememberCollapseProgress`；不要给悬浮玻璃控件包一层会裁切外阴影的 `expandHorizontally` / `shrinkHorizontally`。
- **行状态微标与图标**：`GroupedFeatureRow` 通过 `isAvailable` 与 `isNeedRestart` 渲染独立微标（`不可用` / `需重启`），不拼在描述末尾。UI 图标统一采用 `24dp` 极简单色线性矢量 XML（`1.85–2.0` 圆头描边、纯白着色通道，由 `QFunTheme.colors` 实时适配亮/暗模式）；分类与工具入口使用中性单色微透玻璃徽章 `QFunSquircleBadge` / `QFunDrawableBadge`（仅在明确状态语义时传 `tint`），宿主悬浮球图标 `ic_float_ball.xml` 保持独立原样。

---

## 5. 组件与模板速查

| 类别 | 组件 | 层级 / 备注 |
| --- | --- | --- |
| **Primitives** | `QFunButton`、`QFunCompactButton`、`QFunSwitch`、`QFunSlider`、`QFunSegmentedControl`、`QFunChip`、`QFunCountPill`、`QFunDivider`、`QFunSpinner`、`QFunCard`、`QFunStatusCard`、`QFunTextField`、`QFunSquircleBadge`、`QFunDrawableBadge` | Layer 1 或浮层内；卡片内分段条传 `embedded = true` |
| **Lists** | `QFunSection`、`SettingRow`、`SwitchRow`、`ActionRow`、`GroupedFeatureRow`、`SelectionRow`、`InputRow`、`DropdownRow`、`QFunAppearanceSection` | 放入 `QFunSection` 内使用 |
| **Chrome** | `QFunCollapsibleNavBar`、`QFunLargeTitleHeader`、`QFunGlassCircleAction`、`FloatingLiquidTabBar`、`ScrollToTopFab`、`QFunEmptyState`、`QFunLoadingState`、`QFunPullRefreshBox` | 悬浮顶底栏与 FAB 须在 Layer 2 |
| **Overlays** | `QFunDialogSurface`、`QFunSheetSurface`、`LocalInGlassOverlay`、`QFunGlassDialogHost`、`QFunGlassSheetHost`、`QFunGlassDialog`、`QFunGlassBottomSheet`、`QFunConfirmDialog`、`QFunTextInputDialog`、`QFunMultiSelectorBody` | Host / Dialog / Sheet 须在 Layer 2 |
| **Templates & Nav** | `QFunLargeTitleScaffold`、`ConfigPageScaffold`、`ConfigSheetScaffold`、`ConfigDialogScaffold`、`QFunNavigator` / `QFunNavHost` | 页面骨架与栈内转场 |

---

## 6. 常见扩展做法

### 新增 Hook 配置

按复杂度声明 `configPresentation`：`DIALOG`（1–2 字段，`ConfigDialogScaffold`）、`SHEET`（开关/单选/短列表，`ConfigSheetScaffold`）、`PAGE`（多分组或复杂预览，`ConfigPageScaffold`）。页面放 `ui/feature/config/pages/`，抽屉与弹窗放 `ui/feature/config/overlays/`，在 `ConfigCatalog.kt` 注册：

```kotlin
object MyFeatureHook : BaseClickableHookItem<MyFeatureConfig>(MyFeatureConfig.serializer()) {
    override val defaultConfig = MyFeatureConfig()
    override val configPresentation = ConfigPresentation.SHEET
}

// ConfigCatalog.kt
Entry(MyFeatureHook) { _, onClose ->
    MyFeatureConfigSheet(
        currentConfig = MyFeatureHook.config,
        onSave = { MyFeatureHook.updateConfig(it); onClose() },
        onDismiss = onClose
    )
}
```

### 新增页面、路由与 Activity

独立 Activity 继承 `BaseComposeActivity` 并调用 `setQFunContent { ... }`。页面内路由使用 `rememberQFunNavigator` + `QFunNavHost`：

```kotlin
val listState = rememberLazyListState()
val collapseProgress by rememberCollapseProgress(listState)

QFunLargeTitleScaffold(
    title = "页面标题",
    collapseProgress = collapseProgress,
    showBackButton = true,
    onBackClick = onBack,
    floatingBottomContent = { /* 底栏 / FAB（Layer 2） */ },
    overlays = { /* 弹窗 / 抽屉（Layer 2） */ }
) { contentPadding ->
    LazyColumn(state = listState, contentPadding = contentPadding) {
        item(key = "title") {
            QFunLargeTitleHeader(title = "页面标题", badgeText = "4/12", collapseProgress = collapseProgress)
        }
        item(key = "group") {
            QFunSection(title = "分组") {
                ActionRow(title = "示例项", onClick = onItemClick)
            }
        }
    }
}
```

### 拉起宿主弹窗

统一调用 `HostUiBridge`：`showSingleChoice`、`showTextInput`、`showNumberInput`、`showMuteDurationInput`、`showMultiTextEdit`、`showProgress`、`showTroopManagement`、`showPluginMenuSheet`。扩展新宿主面板时，界面写在 `ui/feature/hostui/`（外包 `QFunSheetSurface` / `QFunDialogSurface`），纯 Kotlin 参数契约放 `HostUiBridge.kt` 并提供门面方法。

### 多选列表与图标

- **多选筛选**：复用 `QFunMultiSelectorBody(items, isLoading, selectedIds, onSelectionChange, categoryFilters = ...)`；全页传 `horizontalPadding = 16.dp`，抽屉内传 `0.dp`。
- **新增图标**：矢量 XML 放入 `app/src/main/res/drawable/`；如需徽章样式，在 `QFunIconBadge.kt` 的 `QFunBadgeGlyph`、`iconResForGlyph`、`badgeColorFor` 中登记。

---

## 7. 提交前校验

- [ ] `ui/` 下无 `ripple(`、无 `RoundedCornerShape`、无硬编码 `#66B2FF` / `#70B8FF`（仅 `UiStyleConfig` / `QFunColors` 允许定义预设）。
- [ ] `hook/`、`plugin/` 无 `ui.feature` 依赖；`ui/designsystem/` 无 `hook` / `conf` / `ui.feature` 依赖；浮层与悬浮底栏/FAB 位于 Layer 2。
- [ ] 改动文件 0 Kotlin 编译警告，构建与测试通过：
  ```powershell
  ./gradlew.bat :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleRelease --console=plain
  ```
- [ ] Release 包 `app/build/outputs/apk/release/app-release.apk` 经 `apksigner verify` 确认 v2 签名有效，经 `aapt2 dump resources` 确认 `Package name=me.yxp.qfun id=44`。
