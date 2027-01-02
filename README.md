<div align="center">

<a href="docs/screenshots/icon.png">
  <img src="docs/screenshots/icon.png" alt="PacilRead Mobile 应用图标" width="148" />
</a>

<h1>PacilRead Mobile</h1>

<p>
  <a href="https://github.com/Metahumanz/PacilReadMobile/stargazers"><img src="https://img.shields.io/github/stars/Metahumanz/PacilReadMobile?style=flat-square&logo=github&label=Stars&color=FFD313&labelColor=1F2937" alt="GitHub Stars" /></a>
  <a href="https://github.com/Metahumanz/PacilReadMobile/releases/latest"><img src="https://img.shields.io/github/v/release/Metahumanz/PacilReadMobile?style=flat-square&logo=android&logoColor=white&label=Release&color=2036CD&labelColor=1F2937" alt="Latest Release" /></a>
  <a href="#安装"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=1F2937" alt="Android 8.0+" /></a>
  <a href="#自己编译"><img src="https://img.shields.io/badge/Kotlin-Android-7F52FF?style=flat-square&logo=kotlin&logoColor=white&labelColor=1F2937" alt="Kotlin" /></a>
  <a href="#阅读与听书"><img src="https://img.shields.io/badge/Formats-TXT%20%C2%B7%20EPUB%20%C2%B7%20PDF-2E7D32?style=flat-square&labelColor=1F2937" alt="TXT · EPUB · PDF" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue?style=flat-square&labelColor=1F2937" alt="License: GPLv3" /></a>
  <a href="https://github.com/Metahumanz/PacilReadMobile/issues"><img src="https://img.shields.io/github/issues/Metahumanz/PacilReadMobile?style=flat-square&label=Issues&color=D97706&labelColor=1F2937" alt="Issues" /></a>
</p>

<p><strong>安静地读自己的本地书 —— 原生 Kotlin 打造的 Android 手机与平板本地阅读器。</strong></p>

<p>
  <a href="https://github.com/Metahumanz/PacilReadMobile/releases/latest">下载 APK</a> ·
  <a href="#界面预览">界面预览</a> ·
  <a href="#安装">安装</a> ·
  <a href="#和桌面ios-版一起用">多端协同</a> ·
  <a href="#自己编译">自己编译</a> ·
  <a href="https://github.com/Metahumanz/PacilRead">桌面版</a> ·
  <a href="https://github.com/Metahumanz/PacilRead-iOS">iOS 版</a>
</p>

</div>

---

PacilRead Mobile 是一款用 Kotlin 编写的 Android 本地阅读器，支持手机和平板。把 TXT、EPUB 或 PDF 放进书架，就能离线阅读。没有广告，也不接入在线书源。

## 界面预览

[![PacilRead Mobile](docs/screenshots/hero-android.png)](docs/screenshots/hero-android.png)

## 书架

在封面网格和列表之间切换，置顶正在读的书，或者用书名、作者和标签搜索。点搜索框旁的漏斗，可以把标签、系列和阅读状态组合起来筛选。

<table>
  <tr>
    <td width="33%"><a href="docs/screenshots/shelf-grid.png"><img src="docs/screenshots/shelf-grid.png" alt="双列封面书架，山海经已置顶，搜索框下方有常用标签"></a></td>
    <td width="33%"><a href="docs/screenshots/shelf-list.png"><img src="docs/screenshots/shelf-list.png" alt="点选经典标签，列表显示 12 本中的 6 本"></a></td>
    <td width="33%"><a href="docs/screenshots/shelf-filter.png"><img src="docs/screenshots/shelf-filter.png" alt="书架筛选面板中同时勾选经典和小说，匹配 3 本"></a></td>
  </tr>
  <tr>
    <td align="center">封面与置顶</td>
    <td align="center">快捷标签</td>
    <td align="center">多标签筛选</td>
  </tr>
</table>

例如，同时选中「经典」和「小说」，用「同时包含」就能找出经典小说，换成「包含任一」则会列出带有其中任意标签的书。长按漏斗可以清空筛选。在「设置 → 书架与首页」里，还可以分别开关常用标签、系列和阅读状态的快捷入口。

**批量导入**时，点书架右上角的加号，选择「导入文件夹」。应用会扫描子文件夹，你可以先查看清单、挑选书目、设置重复文件的处理方式，也可以用文件夹名自动打标签。书籍分批保存，写入失败时可以只重试尚未保存的部分。

## 液态玻璃

在「设置 → 底栏与液态玻璃」里选择「悬浮胶囊」，再选「标准」或「极致」。滑动书架时，封面的颜色会透过底栏。按住底栏拖动，选中的图标随透镜抬起，页面也会跟着移动。

<table>
  <tr>
    <td width="33%"><a href="docs/screenshots/glass-menu.png"><img src="docs/screenshots/glass-menu.png" alt="书架加号展开半透明菜单，可选择文件或导入文件夹"></a></td>
    <td width="33%"><a href="docs/screenshots/glass-lens.png"><img src="docs/screenshots/glass-lens.png" alt="深色书架上按住书架图标，透镜抬起并折射下方的封面颜色"></a></td>
    <td width="33%"><a href="docs/screenshots/glass-options.png"><img src="docs/screenshots/glass-options.png" alt="手机设置中选中悬浮胶囊和极致模式，下方可调不透明度、染色强度和标签"></a></td>
  </tr>
  <tr>
    <td align="center">快捷菜单</td>
    <td align="center">按压透镜</td>
    <td align="center">玻璃设置</td>
  </tr>
</table>

在「流动」动效下，按住加号可以直接滑到选项上松手。关闭玻璃或改用「全宽停靠」，主界面会恢复原有按钮、菜单和弹窗动效。阅读器里的菜单与选字栏始终保留原有样式。

## 偏好设置

手机上点分类进入下一级，返回时子页沿原路退出。宽屏下，左侧保留分类，右侧直接调整选项。你可以分别设置浅色和深色外观，选择主题色、字体、材质与圆角，再把常用搭配保存为主题方案；默认使用蓝色书签图标，也可在「设置 → 主题与配色 → 使用经典桌面图标」切回旧版图标。

<a href="docs/screenshots/settings-wide.png"><img src="docs/screenshots/settings-wide.png" alt="宽屏设置页左侧按类别排列，右侧展示主题预览、明暗模式和配色选项" width="100%"></a>

## 阅读与听书

阅读页内置纸控、护眼和夜航三套预设，另外还能调整字体、字号、行距、页边距和背景图。

<table>
  <tr>
    <td><img src="docs/screenshots/reader-paper.jpg" alt="纸控主题"></td>
    <td><img src="docs/screenshots/reader-green.jpg" alt="护眼主题"></td>
    <td><img src="docs/screenshots/reader-night.jpg" alt="夜航主题"></td>
  </tr>
  <tr>
    <td align="center">纸控</td>
    <td align="center">护眼</td>
    <td align="center">夜航</td>
  </tr>
</table>

- **阅读**支持自动翻页，也可选择平移、覆盖、仿真卷页、上下滚动或无动画翻页。横屏或平板可以双页阅读，也能用音量键、键盘和鼠标滚轮翻页。
- **查找与摘录**支持目录、全文搜索、书签和替换规则。选中文字后可以复制、搜索、替换、从这里朗读或生成引用分享卡。
- **听书**支持系统 TTS 和小米 MiMo。锁屏后可继续播放，通知栏可以暂停、继续和停止，也可以设置睡眠定时。
- **阅读统计**按日、周、月、年查看阅读时长，支持导出图片报告。
- **书库管理**支持提取 EPUB 封面、自定义封面和批量导出原书。应用外观和阅读主题可以独立设置，也可以双向同步并撤销。

## 和桌面、iOS 版一起用

[![PacilRead 多端预览](docs/screenshots/multi-platform.png)](docs/screenshots/multi-platform.png)

- 桌面版（Windows / macOS）：[Metahumanz/PacilRead](https://github.com/Metahumanz/PacilRead)
- iOS 版：[Metahumanz/PacilRead-iOS](https://github.com/Metahumanz/PacilRead-iOS)

各端配置同一个 WebDAV 目录后，可以共享阅读进度、书签、替换规则和阅读统计等数据。桌面端和移动端的界面偏好各自保存，不会因为同步把另一端的布局和操作习惯覆盖掉。

WebDAV 也可以用来做完整备份。除了书架记录，还能同步章节正文、封面和原始书籍文件，换设备时不必重新整理一遍。

## 安装

支持 Android 8.0（API 26）及以上。在 [Releases](https://github.com/Metahumanz/PacilReadMobile/releases/latest) 下载以 `-release.apk` 结尾的安装包。已安装官方版本可直接覆盖升级，也可以在「设置 → 关于与更新」里检查更新。

如果设备上已经装过使用另一套签名打包的旧版本，Android 会拒绝直接覆盖。需要保留旧数据时，不要急着卸载，先在旧版本里做好备份。

## 自己编译

应用包名为 `com.metahumanz.pacilread`。编译需要以下环境。

- JDK 17
- Android SDK，compileSdk 35
- Windows 命令行或 PowerShell，也可以在 macOS 上使用 [pack.sh](pack.sh)

仓库统一使用 Gradle Wrapper，不需要单独安装 Gradle。

```powershell
.\gradlew.bat assembleDebug --no-daemon --console plain
.\gradlew.bat assembleRelease --no-daemon --console plain
.\gradlew.bat bundleRelease --no-daemon --console plain
```

也可以使用根目录里的 `pack.bat`：

```powershell
.\pack.bat debug
.\pack.bat release
.\pack.bat bundle
.\pack.bat install
```

构建结果默认在：

```text
app/build/outputs/apk/debug/
app/build/outputs/apk/release/
app/build/outputs/bundle/release/
```

### Android SDK 路径

如果仓库根目录没有 `local.properties`，可以自己创建：

```properties
sdk.dir=C\:\\Android\\SDK
```

`pack.bat` 也会尝试从 `ANDROID_HOME`、`ANDROID_SDK_ROOT`、Android Studio 和几个常见目录里寻找 SDK。

### 发布签名

没有配置签名时，Release 构建会生成未签名 APK。需要生成可以持续升级的正式包时，先创建自己的 keystore：

```powershell
keytool -genkeypair -v -keystore .\pacilread-release.jks -storetype PKCS12 -alias pacilread -keyalg RSA -keysize 2048 -validity 10000
```

然后把 `keystore.properties.example` 复制为 `keystore.properties`，填写路径、别名和密码。

`keystore.properties`、`local.properties` 和 `*.jks` 都已被 Git 忽略。keystore 一定要另外备份好；如果以后换了一把签名，同一个包名就不能直接覆盖更新。

## 听书

系统 TTS 使用设备里已经安装的语音服务，可以离线工作。小米 MiMo 使用 `mimo-v2.5-tts`，需要自己配置 API Key，目前内置冰糖、茉莉、苏打和白桦四种中文音色。

听书由前台媒体服务承载，切到后台或锁屏后不会立刻停止。睡眠定时支持快速滑块和精确到时分秒的设置，两种方式共用同一个一次性倒计时。

## 数据放在哪里

应用数据保存在 Android 私有目录的 `files/database/`。章节正文单独压缩后放在 `files/chapter_text/`，JSON 文件是当前唯一数据源，旧版 SQLite 数据库不再参与启动和迁移。

仓库里主要目录：

- `app/src/main/kotlin/`：Kotlin 源码
- `app/src/main/res/`：布局、主题、图标和其他 Android 资源
- `app/src/test/`：本地单元测试

## 开源与反馈

本项目与桌面版、iOS 版一样，使用 [GPLv3](LICENSE) 许可证。

遇到 Bug 或者同步问题，可以在仓库里提 Issue。最好顺手写上 Android 版本、PacilRead 版本和复现步骤，这样会比较好查。

## 致谢 / 灵感来源

以下项目为阅读和界面交互提供了参考。

- [Legado（阅读）](https://github.com/gedoor/legado)
- [ReadAny](https://github.com/codedogQBY/ReadAny)
- [prism_ui](https://github.com/chen08209/prism_ui) 的悬浮底栏、快捷菜单与按压动效

感谢它们把代码和思路公开出来。

## Star 趋势

<a href="https://www.star-history.com/#Metahumanz/PacilReadMobile&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=Metahumanz/PacilReadMobile&type=Date&theme=dark" />
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=Metahumanz/PacilReadMobile&type=Date" />
    <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=Metahumanz/PacilReadMobile&type=Date" width="100%" />
  </picture>
</a>
