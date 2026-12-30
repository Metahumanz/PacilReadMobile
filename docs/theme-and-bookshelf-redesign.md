# 动态主题、液态玻璃导航与书架交互重构说明

本文档记录 PacilRead Mobile 在 `dev` 分支上围绕动态主题体系、悬浮液态玻璃导航以及书架文件夹导入 / 标签筛选重构的核心设计与文件分布，便于后续维护与实机问题排查。

## 一、动态主题体系

设置分为「外观显示、阅读与听书、阅读统计、云同步、关于」五类。同类入口共用圆角背景和缩进分隔线，列表从固定标题下方渐隐。窄屏下，点击分类进入详情，可继续进入子页。可用宽度达到 700dp 后，左侧显示分类，右侧显示详情。放大字体时，双栏所需的宽度随之增加。内嵌设置与独立设置共用 `include_settings_content.xml`。

`ui/SettingsSection.kt` 保留各级滚动位置，`ui/SettingsTransition.kt` 统一进出场与预测返回的位移。详情页从右侧进入，左右两侧的返回手势都让详情页向右退出。中断入场或撤回手势时，画面从当前进度继续。简洁模式缩短时长和上级页面的位移。仅宽屏切换同级分类时使用淡入淡出。

### 关键模块
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemeConfig.kt`：完整主题配置模型，解耦 `floatingNavBar`（布局形态）与 `liquidGlassMode`（`none` / `standard` / `ultra`），支持 `classicPaletteLocked`、7 种 HCT 配色算法、圆角/材质/边框/阴影/玻璃参数及自定义色板。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/DynamicPaletteEngine.kt`：基于 Material `1.9.0` 内置 HCT 色彩工具实现 7 种 `Scheme*` 动态配色算法与纯黑 OLED 阶梯，并锁定保护云白、曜白、夜幕、极夜 4 套经典原味配色。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemeStylist.kt`：运行时将 `AppThemeTokens` 应用于 Activity、Dialog、按钮、输入框与标签胶囊（标签/徽章圆角严格跟随 `tokens.buttonRadiusDp`，曜白保持 `0dp` 直角）。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/ThemeBridgeSyncHelper.kt`：应用界面主题与阅读正文主题一键双向同步，均保存撤销快照。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemePresetRecord.kt`：用户自定义主题方案持久化与单方案 JSON 导入导出（`importFromJsonString` / `exportStandaloneJson`），随 WebDAV 同步。
- `SettingsAppearanceController.kt` 和 `include_settings_appearance.xml` 提供主题、底栏、书架与首页、字体与动效、材质与圆角、主题方案。明暗模式、底栏形态和玻璃材质均可点按缩略图选择。拖动玻璃参数时刷新预览，松手时保存。字号和资源主题切换会重建页面，恢复当前设置页和滚动位置。

## 二、悬浮液态玻璃导航（对标 `chen08209/prism_ui`）

**全宽停靠底栏始终保持干净实色不穿玻璃，仅悬浮胶囊底栏启用液态玻璃**。同时完整保留 `HomePagerController` 左右滑动切换标签页，并与底栏拖拽预览双向联动。

玻璃底栏按入口数居中，三个入口时宽度上限为 274dp，四个入口时为 360dp。图标和文字按各自位置的模糊底图、玻璃染色和选中底色估算对比度。玻璃模式使用独立的实心图标。四个短标签按可用宽度共享透镜边缘，点击位置、图标中心和透镜中心使用同一组间距。

`GlassDockLayout` 根据系统底部可点击区域区分手势导航和三键导航。手势导航下，首页的滚动区域延伸到屏幕底部，胶囊距屏幕下边缘至少 21dp，并保留系统手势所需的空间。三键导航下，胶囊与系统按键区之间另留 12dp。列表的底部留白放在最后一项之后。停靠、侧栏和关闭玻璃时，首页恢复原有的系统边距。

底栏背景与页面在同一轮绘制中更新。滚动、翻页和设置卡片动画只标记背景需要更新，底栏绘制时读取最新页面位置，避免固定的 28/40 毫秒等待。静止时复用上次采样。

书架长按菜单根据实际高度避开底栏与屏幕边缘，空间不足时可在菜单内滚动。全宽停靠使用 58dp 实色底栏和整格选中样式，书架菜单、主界面弹窗同步关闭玻璃，保留悬浮模式的玻璃档位、染色、不透明度和图文偏好。阅读器沿用原来的菜单和选字栏。

### 关键模块
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/DampedSpring.kt`：纯 Kotlin 解析解阻尼谐振弹簧（支持欠阻尼/临界阻尼/过阻尼及大 `dt` 钳位），对齐 `navigation_dock.dart` 的 `TRACK`、`PRESS`、`FOLLOW`、`LIFT`、`TRAVEL`、`JELLY`、`GLOW_IN`、`GLOW_OUT` 参数。
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/LiquidGlassAgslShader.kt`：API 33+ AGSL `RuntimeShader`（编译或运行时异常自动兜底返回 `null` 降级）：
  - **底栏着色器 `BAR_AGSL`**：边缘环形斜面折射挤压、14% 清晰 + 86% 宽雾混合（减弱书名透字）、高饱和透光（浅色 `2.1x` / 深色 `1.925x`）、5 点背景亮度自适应对比度染色、法线驱动上下缘镜面高光、浅色 `0.67dp` 外缘细暗线（深色不画外黑线）及触控光晕扩散。
  - **透镜着色器 `LENS_AGSL`** 在胶囊内折射雾化底图，伸出胶囊时采样同一帧预留的 14dp 页面边缘。图标和文字单独折射，按槽位中心放大，边缘分离颜色通道。极致模式还对背景做红蓝色散。
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/LiquidGlassNavBarView.kt`：
  - **渲染分级降级**：API 33+ 走 AGSL `RuntimeShader`；API 31–32 降级为 `RenderEffect` 模糊 + Canvas 光学高光与透镜；API 26–30 降级为快速两遍 Box Blur 宽雾小图 + 光学高光与物理动画。
  - **背景采样** 只读取同级的 `page_container`。AGSL 模式先采样底栏和边缘所需的清晰图，再从同一帧生成模糊底图。Canvas 与 RenderEffect 路径直接绘制到小尺寸缓冲区。模糊底图的采样间隔由屏幕密度和玻璃档位决定，亮度取五点估算。
  - **物理交互** 使用弹簧处理按压、拖动与释放。图文轮廓按布局缓存。透镜内部直接替换原始图文，抬升进度控制放大、折射和选中底色，避免横滑页面时两套图文叠在一起。底栏拖动时由手指控制透镜，页面跟随预览，松手后从当前位置补间到目标页。
  - **手势分配** 由 `HomeNavigationController` 在按下时识别滑条和横向滚动区，当前手势持续交给控件，其余区域保留横滑切页。
  - **防阴影污染**：解除父容器裁剪以允许抬升透镜溢出边界，底栏和透镜用 `clipOutPath` 限定外部柔影，保持玻璃内部通透。

## 三、主界面的操作与阅读器边界

「设置 → 底栏与液态玻璃」中选择悬浮并开启标准或极致，主界面才会使用下列样式。关闭玻璃或改用全宽停靠后，恢复原来的按钮、菜单、居中弹窗及进出动效。原有的明暗主题、材质和透明度设置仍然有效。

| 操作 | 开启玻璃时的呈现 | 主要实现 |
| --- | --- | --- |
| 添加书籍、书籍长按、批量分类、主题色和方案操作 | 小菜单从所点控件展开，显示图标和选项。靠近下边缘时向上展开。 | `AppActionMenu.kt` |
| 筛选、分类、确认、颜色编辑、导入清单、报告预览 | 实色圆角面板从底部升起。可拉动标题栏，短拉回弹、继续下拉关闭。 | `AppDialogs.kt`、`ui/HomeSheet.kt` |
| 书架工具、时长周期、书签和设置按钮 | 圆形按钮和胶囊共用透光底色、明暗边缘与按压反馈。按下抬升，松开回弹，宽按钮和分段控件限制放大幅度。 | `ui/HomeControls.kt`、`ui/HomeButtonGlass.kt`、`ui/ControlLift.kt` |
| 书架管理操作条 | 位于导航栏上方，末项可滚动到操作条以上。 | `ui/ShelfActionInsets.kt` |

玻璃模式下，书架右上角用直径 44 dp 的铅笔和加号。点铅笔进入管理，加号淡出，对勾靠到右侧。点对勾退出后，两枚按钮回到原位。搜索框旁的漏斗在启用筛选时显示条件数量，长按清除筛选。已保存的主题方案用同样大小的对勾和三点按钮表示应用和更多操作。图标都有无障碍名称。关闭玻璃或切到全宽停靠时，按钮恢复原来的布局和文字。

流动模式下按下加号即展开，可直接滑到选项松手。原地松手会保留菜单。键盘或读屏仍走点击路径。控件在按下时测量四周可见范围，给回弹留出空间，避免被工具栏、分段控件或滚动容器裁切。

首页的翻页和侧栏拖动避开 Android 系统返回手势区。书架管理和滑出侧栏使用与设置子页相同的系统返回分发。侧栏打开时先关侧栏，退出管理时才清除勾选。取消手势会保留原来的选择。普通书架首页仍可直接返回桌面。

`ShelfEmptyState` 根据搜索词和筛选条件决定空结果页的图标、提示及按钮操作。书架为空时可以添加书籍，搜索或筛选未命中时可以清除对应条件。空结果卡片、网格和列表共用底部留白，放大字号后可以滚动到操作按钮。

`ShelfAddMotion` 分别计算展开和收回的弹簧轨迹，`ShelfAddMenu` 独立移动图标、选项和玻璃轮廓。触摸打开的加号菜单与书架共用一个窗口，以按下时间为起点，同一帧交接按钮与菜单。着色器合并两者的边界，整段动画共用一次背景采样。几何和时序参考了 [prism_ui 的弹出菜单](https://github.com/chen08209/prism_ui/blob/main/lib/popup.dart)和[按压反馈](https://github.com/chen08209/prism_ui/blob/main/lib/navigation_dock.dart)。

`HomeOverlay` 让书架加号临时优先接收返回手势，并在收回后恢复书架焦点和无障碍访问。其他菜单和面板使用独立窗口。两种方式均按系统栏、挖孔和软键盘的位置限制可用区域。Android 14 及以上的流动模式支持跟手预览、取消复位和继续关闭。简洁模式减少位移。不可取消的任务不显示关闭按钮，也不接管返回手势。关闭玻璃后，原有自定义弹窗继续使用 `PredictiveDialogDismissController`。

小菜单、批量操作条和系统下拉列表使用 `GlassPanel`。同一帧生成清晰底图和低分辨率模糊底图，边缘取清晰底图做折射，中央提高遮盖度以便识读。Android 13 及以上的硬件加速窗口运行 `GlassPanelShader`，其他情况使用 Canvas。书架系列补全从当前编辑窗口取样。设置和预览中的 `DropdownAdapter` 保留系统键盘选择、滚动与返回行为。

阅读器始终沿用原有菜单、双行选字操作栏、弹窗、排版和听书控件。主界面开关不会改变它们，旧配置中的阅读玻璃选项已忽略。选字操作栏通过 `PopupArea` 避开系统栏、刘海、键盘及选区手柄。原有瀑布展开、返回来源与预测返回由阅读器自身处理。

## 四、书架标签多选筛选与文件夹批量导入

### 标签筛选与展示
- 搜索栏旁的「筛选」始终可用，显示当前条件数量，长按可清空。设置 → 外观显示 → 书架与首页可分别控制常用标签、系列和阅读状态快捷入口。默认显示常用标签，隐藏系列和状态。关闭快捷入口会保留筛选条件。
- `BookshelfTagFilterHelper.kt` 在同一面板中切换标签、系列与状态，保留未提交选择，结合书架搜索词显示匹配本数。选择多个标签后可切换「同时包含」和「包含任一」。分类编辑支持点按已有标签进行添加和移除，系列名支持补全。
- `app/src/main/kotlin/com/metahumanz/pacilread/BookGridAdapter.kt` & `BookListAdapter.kt`：卡片（最多 2 个 + `+N`）与列表（最多 3 个 + `+N`）统一展示带缓存的主题色标签，无标签时不占空白行。

### 文件夹批量导入
- `app/src/main/kotlin/com/metahumanz/pacilread/importer/BookImportService.kt`：新增可取消递归扫描 `scanBooksInDirectory(...)`（单游标读取大小、跳过 `.` 隐藏目录与无权限子目录、按目录与文件名排序）和子目录标签提取 `extractFolderTags(...)`，优化 `prepareFromUri(...)` 减少 SAF IPC。
- `JsonDatabase.ImportBatch` 暂存书目、章节和标签，每 25 本提交一次，最后一批可以不足 25 本。只有提交成功的书才计入已保存数量。
- `BookCatalogFiles` 先写入并同步两份临时索引，再用 `catalog.pending` 标记替换过程。若启动时标记仍在，恢复替换前的书籍与章节索引。`ImportStaging` 按上次导入留下的记录检查文件，仅回收未被书库引用的临时副本、章节和封面。
- `app/src/main/kotlin/com/metahumanz/pacilread/BookshelfFolderImportController.kt`：
  1. **确认导入**。开启玻璃后从底部升起实色面板，关闭时沿用原生确认框。显示文件数量和格式、按文件夹名打标签的选项及「查看或筛选清单」入口，可选择「取消」「发现重复询问」或「跳过重复导入」。
  2. **选择导入书籍**。玻璃模式下使用高面板，搜索、标签和查重选项随清单一起滚动，取消与导入按钮固定在键盘或系统栏上方。关闭玻璃后沿用全屏清单和原有转场。两种模式均支持搜索、全选和反选。
  3. **取消与重试**。取消时停止处理后续书籍，并尝试保存已经解析的书。写入失败时，提示分别列出已保存、跳过重复、未保存和未处理的数量。重试仅处理后两类，并保留导入时选择的标签。

## 五、相关单元测试
- `app/src/test/kotlin/com/metahumanz/pacilread/storage/BookCatalogFilesTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/storage/ImportStagingTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/SettingsTransitionTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/theme/ClassicAppearanceTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/ShelfEmptyStateTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/ShelfAddMotionTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/HomeOverlayTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/GlassPanelStyleTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/GlassDockLayoutTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/PopupAreaTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/theme/DynamicPaletteEngineTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/theme/ThemeBridgeSyncHelperTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/DampedSpringTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/BookshelfFilterTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/importer/BookFolderTagExtractorTest.kt`
