# 动态主题、液态玻璃导航与书架交互重构说明

本文档记录 PacilRead Mobile 在 `dev` 分支上围绕动态主题体系、悬浮液态玻璃导航以及书架文件夹导入 / 标签筛选重构的核心设计与文件分布，便于后续维护与实机问题排查。

## 一、动态主题体系

设计原则：**保留 PacilRead 原生卡片与主题语言（`AppChromeSectionLabel` + `bg_app_card` + `AppChromeCompactToggleButton` + `bg_app_input`）**，所有高频配置直接平铺在设置页「个性化与显示」卡片内，高阶细调与方案管理在同卡片内原地折叠展开，无多余跳转页面。

### 关键模块
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemeConfig.kt`：完整主题配置模型，解耦 `floatingNavBar`（布局形态）与 `liquidGlassMode`（`none` / `standard` / `ultra`），支持 `classicPaletteLocked`、7 种 HCT 配色算法、圆角/材质/边框/阴影/玻璃参数及自定义色板。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/DynamicPaletteEngine.kt`：基于 Material `1.9.0` 内置 HCT 色彩工具实现 7 种 `Scheme*` 动态配色算法与纯黑 OLED 阶梯，并锁定保护云白、曜白、夜幕、极夜 4 套经典原味配色。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemeStylist.kt`：运行时将 `AppThemeTokens` 应用于 Activity、Dialog、按钮、输入框与标签胶囊（标签/徽章圆角严格跟随 `tokens.buttonRadiusDp`，曜白保持 `0dp` 直角）。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/ThemeBridgeSyncHelper.kt`：应用界面主题与阅读正文主题一键双向同步，均保存撤销快照。
- `app/src/main/kotlin/com/metahumanz/pacilread/theme/AppThemePresetRecord.kt`：用户自定义主题方案持久化与单方案 JSON 导入导出（`importFromJsonString` / `exportStandaloneJson`），随 WebDAV 同步。
- `app/src/main/kotlin/com/metahumanz/pacilread/SettingsAppearanceController.kt` & `app/src/main/res/layout/include_settings_appearance.xml`：设置页「个性化与显示」卡片控制器与布局，内嵌可点按切页的 `PacilMiniScreenView` 实时微缩预览；除字体缩放变化需重建 Activity 外，其余主题项均为原地实时刷新。

## 二、悬浮液态玻璃导航（对标 `chen08209/prism_ui`）

布局形态与材质严格解耦：**全宽停靠底栏始终保持干净实色不穿玻璃，仅悬浮胶囊底栏启用液态玻璃**。同时完整保留 `HomePagerController` 左右滑动切换标签页，并与底栏拖拽预览双向联动。

### 关键模块
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/DampedSpring.kt`：纯 Kotlin 解析解阻尼谐振弹簧（支持欠阻尼/临界阻尼/过阻尼及大 `dt` 钳位），对齐 `navigation_dock.dart` 的 `TRACK`、`PRESS`、`FOLLOW`、`LIFT`、`TRAVEL`、`JELLY`、`GLOW_IN`、`GLOW_OUT` 参数。
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/LiquidGlassAgslShader.kt`：API 33+ AGSL `RuntimeShader`（编译或运行时异常自动兜底返回 `null` 降级）：
  - **底栏着色器 `BAR_AGSL`**：边缘环形斜面折射挤压、28% 清晰 + 72% 宽雾混合、高饱和透光（浅色 `2.1x` / 深色 `1.925x`）、5 点背景亮度自适应对比度染色、法线驱动上下缘镜面高光、浅色 `0.67dp` 外缘细暗线（深色不画外黑线）及触控光晕扩散。
  - **透镜着色器 `LENS_AGSL`**：反向外折、`ultra` 档红蓝色散（`6.5dp`）、两端轻微压暗、深色 `1.33x` 提亮与外缘细暗线。
- `app/src/main/kotlin/com/metahumanz/pacilread/ui/LiquidGlassNavBarView.kt`：
  - **渲染分级降级**：API 33+ 走 AGSL `RuntimeShader`；API 31–32 降级为 `RenderEffect` 模糊 + Canvas 光学高光与透镜；API 26–30 降级为快速两遍 Box Blur 宽雾小图 + 光学高光与物理动画。
  - **双路背景采样**：仅抓取兄弟视图 `page_container`（防递归），`sharpBitmap`（`ultra` 1/2、`standard` 1/3 采样）与 `hazeBitmap`（1/6 采样 + 2 遍 Box Blur + 5 点亮度采样）。
  - **物理交互**：7 组弹簧驱动整栏按压膨胀、边缘橡皮筋拉伸、100ms 速度投影甩动惯性切页、加速拉伸/刹车压扁果冻形变、抬升 `8dp`（内容放大 `16%`）并按 UIKit 规则在抵达目标且升满后回落。
  - **防阴影污染**：解除父容器裁剪以允许抬升透镜溢出边界，透镜外部底影使用 `EVEN_ODD` 裁剪，绝不污染透明玻璃内部。

## 三、书架标签多选筛选与文件夹批量导入

遵循 PacilRead 原生交互规范：**轻量操作用简洁原生 `AlertDialog`（`bg_app_dialog`），重列表界面用全屏页面（仿 `dialog_toc.xml`），彻底摒弃臃肿的居中大弹窗**。

### 标签筛选与展示
- `app/src/main/res/layout/include_home_bookshelf_section.xml`：搜索栏下方直接横向平铺常用标签条（无标签时隐藏），已选标签置顶高亮；选中 ≥ 2 个标签时右侧紧贴一键切换 `且 / 或` 按钮；标签数 > 8 时末尾显示 `全部 ▾`。
- `app/src/main/kotlin/com/metahumanz/pacilread/BookshelfTagFilterHelper.kt`：轻量原生「全部标签」多选 `AlertDialog`（超过 12 个标签才显示搜索框 + 并排 `且 / 或` 切换按钮 + 原生多选 `ListView`），并提供遵循当前主题圆角的「已有标签快捷点选」。
- `app/src/main/kotlin/com/metahumanz/pacilread/BookGridAdapter.kt` & `BookListAdapter.kt`：卡片（最多 2 个 + `+N`）与列表（最多 3 个 + `+N`）统一展示带缓存的主题色标签，无标签时不占空白行。

### 文件夹批量导入
- `app/src/main/kotlin/com/metahumanz/pacilread/importer/BookImportService.kt`：新增可取消递归扫描 `scanBooksInDirectory(...)`（单游标读取大小、跳过 `.` 隐藏目录与无权限子目录、按目录与文件名排序）和子目录标签提取 `extractFolderTags(...)`，优化 `prepareFromUri(...)` 减少 SAF IPC。
- `app/src/main/kotlin/com/metahumanz/pacilread/storage/JsonDatabase.kt`：`insertImportedBook(..., saveImmediately, initialTags)` 支持入库直接写入初始标签。
- `app/src/main/kotlin/com/metahumanz/pacilread/BookshelfFolderImportController.kt`：
  1. **第一级（极简原生确认框）**：仅展示文件数量/格式摘要、按子文件夹名自动打标签勾选框以及「查看或筛选清单」按钮，原生三按钮 `取消 / 发现重复询问 / 跳过重复导入`；
  2. **第二级（按需全屏清单页）**：全屏 `MATCH_PARENT` 布局并适配系统栏 `WindowInsets`，提供搜索、全选/反选、附加标签、查重三选一及 `ListView` ViewHolder 流畅勾选；
  3. **可取消流式导入**：进度弹窗展示横向进度条、当前书名与取消按钮，`finally` 中强制调用 `flushDirtyNow()` 确保中途取消不丢失已入库书籍。

## 四、相关单元测试
- `app/src/test/kotlin/com/metahumanz/pacilread/theme/DynamicPaletteEngineTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/theme/ThemeBridgeSyncHelperTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/ui/DampedSpringTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/BookshelfFilterTest.kt`
- `app/src/test/kotlin/com/metahumanz/pacilread/importer/BookFolderTagExtractorTest.kt`
