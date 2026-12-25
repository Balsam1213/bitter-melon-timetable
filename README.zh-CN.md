[English](README.md) | **简体中文**

<div align="center">
  <img src="assets/app-icon.png" width="96" alt="苦瓜课表图标" />

  # 苦瓜课表

  **本地优先的安卓课程表 · 无账号 · 课前提醒 · 桌面小组件**

  导入一次课表，即可查看、编辑课程并在课前收到提醒。无需注册登录，课表数据保存在你自己的设备上；仅教务网导入、公开节假日同步及可选匿名更新检查需要联网（自动检查更新默认关闭）。

  [![Release](https://img.shields.io/github/v/release/Balsam1213/bitter-melon-timetable)](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest)
  [![CI](https://github.com/Balsam1213/bitter-melon-timetable/actions/workflows/ci.yml/badge.svg)](https://github.com/Balsam1213/bitter-melon-timetable/actions/workflows/ci.yml)
  [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
  ![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
  ![Kotlin](https://img.shields.io/badge/Kotlin%20·%20Compose%20·%20M3-7F52FF?logo=kotlin&logoColor=white)

  **[下载安装](#-下载安装) · [功能特性](#-功能特性) · [联网与隐私](#-联网与隐私) · [用户手册](docs/05-user-manual.md) · [从源码构建](#-从源码构建)**

</div>

## 📷 截图

<table align="center">
  <tr>
    <td align="center"><img src="assets/screenshot-today.png" width="200" alt="今日视图" /><br /><sub><b>今日视图</b>（每日状态 + 时间轴）</sub></td>
    <td align="center"><img src="assets/screenshot-week-light.png" width="200" alt="周课表视图" /><br /><sub><b>周课表</b>（浅色外观）</sub></td>
    <td align="center"><img src="assets/screenshot-week-dark.png" width="200" alt="深色周课表" /><br /><sub><b>周课表</b>（深色外观）</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="assets/screenshot-course-editor.png" width="200" alt="课程编辑" /><br /><sub><b>课程编辑</b>（任意周次集合）</sub></td>
    <td align="center"><img src="assets/screenshot-settings.png" width="200" alt="设置" /><br /><sub><b>设置</b>（外观模式 / 强调配色）</sub></td>
    <td align="center"><img src="assets/screenshot-import.png" width="200" alt="导入模板" /><br /><sub><b>导入</b>（模板与预览）</sub></td>
  </tr>
</table>

以上均为新版 Android 应用实际运行截图，课程为虚构演示数据。

## 📥 下载安装

前往 [**Releases 最新版**](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest)，按设备架构选择 APK（要求 Android 8.0 及以上）：

| APK | 适用设备 |
|---|---|
| [`app-arm64-v8a-release.apk`](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest/download/app-arm64-v8a-release.apk) | 绝大多数近年的手机（**推荐**） |
| [`app-armeabi-v7a-release.apk`](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest/download/app-armeabi-v7a-release.apk) | 较老的 32 位手机 |
| [`app-x86_64-release.apk`](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest/download/app-x86_64-release.apk) | 模拟器 / x86 设备 |
| [`app-universal-release.apk`](https://github.com/Balsam1213/bitter-melon-timetable/releases/latest/download/app-universal-release.apk) | 不确定架构时的通用包（体积更大） |

> [!IMPORTANT]
> v1.3 及更早版本为 debug 签名，v1.4 起改用正式签名：**从旧版本覆盖安装前需先卸载**，再通过 JSON 备份（手动导出的文件，或「文档 / 苦瓜课表」里的每日自动备份）恢复数据。此后签名保持不变，可正常覆盖升级。

## ✨ 功能特性

- **今日 / 本周双视图** — 首页默认今日视图：状态卡给出当前课与下一节倒计时 + 全天节次时间轴（进行中高亮）；左右滑动切换日期、日期选择与回今天；「本周」为周课表，拖动期间可预览相邻周，支持周次选择、快捷上一周/下一周与回本周；周末列可开关。

- **五种导入方式** — 全部先进入预览确认再写入：有问题的条目会红字标注原因并默认不勾选，修改后仍可勾选导入。
  - Excel (.xlsx)、CSV/TSV（UTF-8/GBK）、PDF（本地分页识别）；支持选课清单和周网格、多工作表/页选择及手动对应列
  - JSON 备份文件（本应用导出的格式）
  - 课表截图和照片离线识别（ML Kit 中文 OCR，识别模型内置 APK，不联网）
  - 手动添加
  - 教务网导入（需联网）

  <details>
  <summary>教务网导入的细节与安全措施</summary>

  在应用内 WebView 打开你学校的教务网（默认西南交大，可改为任意学校网址），手动登录后进入「我的选课记录」或「本学期周课表」页面，一键解析导入。明文 http 地址与证书异常都会先弹窗告知风险（凭据可能被窃听）、确认后才继续，跳转到其他网站同样需要确认；兼容 http 子站与自签证书的校内系统，支持双指缩放；个别学校后台首页 CSS 高度塌陷导致白屏的会自动修复。抓取的页面只在本地解析，课表数据不上传。

  </details>

- **课程管理** — 一门课可含多个时间段；**任意周次集合**（如「1-8, 11-16 周」，单双周只是快捷选择）；自定义颜色、教师、地点、备注；保存时自动检测时间冲突；「全部课程」页按名称 / 教师 / 地点快速搜索。

- **课前提醒** — 全局提前 0–120 分钟可调，单门课程可单独关闭。使用精确闹钟并在重启或覆盖安装后自动重排。精确闹钟不可用时，提醒可能延迟，「下一节课」小组件通过系统周期更新和打开应用时刷新。设置页会提示权限状态并提供开启入口。

- **节假日与调休** — 日历式管理（设置 → 节假日 → 日历管理）：放假日标「休」（红），当天不发提醒；调休上班日标「班」，按你指定的周几课表提醒（默认按当天星期）。数据按国务院 2026 年安排预置（含 6 天调休上班日），联网时自动同步最新官方安排（holiday-cn 数据源，次年安排公布后自动补全）；手动改动过的日期永不被同步覆盖。

- **桌面小组件** — 「今日课程」：今日课程列表、正在上的课高亮、点击进入 App，法定放假日显示「今天放假」，调休上班日按指定周几显示；「本周课程」（约 4×3）：一天一列的本周概览，今天列高亮，列数跟随「显示周末」设置；「下一节课」（v1.6）：课程名、地点、开课/下课时间与倒计时，课程结束/开课时刻自动翻面。三个组件跟随所选强调配色与外观模式，以适配 Android 桌面小组件的轻透风格展示；课表或应用主题变化时一起刷新。切换「显示周末」后，周组件会在五列和七列之间切换。

- **学期与节次** — 多学期管理（开学日期决定周次、总周数、设为当前 / 归档 / 删除 / 自定义排序与确认取消），新学期可复制旧学期节次；每节课的起止时间自由编辑、增删，适配不同学校作息。

- **备份与恢复** — 每天自动把当前学期备份为 JSON 到「文档 / 苦瓜课表」（保留最近 7 份），可在设置中关闭或立即备份，备份状态可见（成功时间 / 失败红字）；「从备份恢复」自动扫描备份目录并展示备份时间、学期与数据量，支持**合并恢复**（并入现有学期）与**完整恢复**（替换目标学期，执行前自动创建当前数据快照防误操作），也可选择任意位置的 JSON 文件用于换机迁移；课表可一键渲染为图片保存或分享。

- **显示与个性化** — 课表字号三档（与系统字体缩放叠加）；紧凑模式只压行高、不缩字号；五种强调配色（兰紫 / 靛蓝 / 松绿 / 玫粉 / 朱红）即时切换；独立三档外观（跟随系统 / 浅色 / 深色）并保存选择。悬浮玻璃风格控件、紧凑顶栏及顺滑的今日/本周、底栏过渡突出课表；较旧 Android 系统降级为轻透磨砂效果，并非原生 iOS Liquid Glass。

- **检查更新（v1.7）** — 设置 → 关于可随时手动检查新版本；「自动检查更新」**默认关闭**，开启后启动时每天至多一次匿名检查 GitHub Releases，发现新版弹应用内对话框（下载安装包 / 查看更新说明 / 忽略此版本），下载交给系统浏览器按设备架构直选安装包，不内置 APK 下载。

## 🚀 快速上手

1. 首次启动会进入三步向导：**创建学期**（学期名称 / 开学日期 / 总周数已按今天日期预填，可改）→ **选择导入方式** → **进入课表并开启提醒**；任意一步都可以跳过，之后随时在设置中调整。
2. 「导入 → 预览与保存导入模板」可选带多条示例/空白的选课清单（XLSX/CSV）、周课表（XLSX）模板；原 CSV 模板见 [模板/课程表导入模板.csv](模板/课程表导入模板.csv)，JSON 格式见 [模板/课程表示例.json](模板/课程表示例.json)。
3. 在「节次时间」里核对本校每节课的起止时间（内置一套常用模板，可自由增删改）。
4. 提醒设置在「设置」中；单门课程可在课程编辑页单独关闭提醒。
5. 换机 / 重装：新设备上把备份 JSON 传过来，在「设置 → 从备份恢复」里选择文件即可，支持合并或完整恢复。

## 🔒 联网与隐私

应用无需账号，课表存于本机数据库（`timetable.db`）。系统云备份已关闭。Android 12 及以上可在支持直迁的设备上通过系统换机流程迁移课表和设置，旧版本通过 JSON 备份换机。下表后三项使用网络。

| 功能 | 联网行为 |
|---|---|
| 课表查看 / 编辑 / 搜索 / 分享 | 完全本地运行 |
| 截图识别（OCR） | 中文识别模型内置 APK，不需要网络 |
| 备份与导出（JSON / 课表图片 / 每日自动备份） | 本地处理 |
| 教务网导入 | 用户主动触发：应用内 WebView 打开教务网。明文 http 地址会先弹风险确认（凭据可能被窃听），证书异常逐站确认，跳转其他网站需确认；抓取的页面只在本地解析，课表数据不上传 |
| 节假日同步 | 联网拉取 holiday-cn 公开数据（3 个 https CDN 镜像）；失败时静默跳过，继续使用内置的国务院预置数据；手动改动过的日期永不被同步覆盖 |
| 检查更新 | **默认关闭**。开启「自动检查更新」后，启动时每天至多一次匿名 GET GitHub Releases API（匿名请求，不发送任何数据，不携带设备信息）；手动「检查更新」按钮同样匿名，由你主动触发。下载安装包走系统浏览器直链 GitHub Releases |

## 🔨 从源码构建

- 环境：Android Studio（推荐用其内置 JBR 作为 Gradle JDK，JDK 17+ 均可）+ Android SDK
- 常用命令：
  - `./gradlew :app:assembleDebug` — 调试包（全 ABI，开发用）
  - `./gradlew :app:assembleRelease` — 发布包（R8 混淆 + 资源压缩 + ABI 拆分）
  - `./gradlew :app:testDebugUnitTest` — 单元测试
  - `./gradlew :app:lintDebug` — Lint 检查
  - `./gradlew :app:detektMain` — 静态分析
  - `./gradlew :app:connectedDebugAndroidTest` — 设备 UI 回归
- 发布签名：优先读取仓库根目录的 `keystore.properties`（含 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`）。该文件与 keystore 均不入仓库，请自行生成并妥善备份；文件缺失时回退 debug 签名（仅限本地调试，不可用于发版）。
- 若工作区路径包含非 ASCII 字符，AGP 会要求开启 `android.overridePathCheck=true`（本仓库已默认开启）。

## 🧱 技术栈

| 分类 | 技术 |
|---|---|
| 语言 / UI | Kotlin · Jetpack Compose + Material 3 |
| 数据 | Room（本地数据库 `timetable.db`）· DataStore |
| 后台 | WorkManager（每日自动备份）· 精确闹钟（课前提醒） |
| 小组件 | Glance（今日课程 / 本周课程 / 下一节课） |
| 识别 / 解析 | ML Kit 中文文字识别（离线模型内置）· Android PDF 渲染 · XLSX 网格/清单解析 · Jsoup（教务网页面解析） |
| 工程 | Gradle version catalog · Lint 和 Detekt · 单元测试覆盖解析与提醒核心逻辑 |

## 📂 项目文档

- [docs/05-user-manual.md](docs/05-user-manual.md) —— 用户使用手册（安装、导入、提醒、备份恢复、FAQ）
- [devlog/](devlog/) —— 更新日志（CHANGELOG）、待办事项（TODO）与按日开发日志
- [docs/](docs/) —— 需求说明、技术架构、设计规范、开发流程、发版清单

## ⚠️ 已知限制

- 旧版 `.xls`（非 xlsx）不支持，请先用 Office/WPS 另存为 `.xlsx`
- 截图识别效果取决于图片清晰度与排版规整度，识别结果务必人工确认
- 国产 ROM（小米/华为等）需要手动允许「自启动」与「后台弹出界面」，否则通知可能被延迟

## 🐛 问题反馈

欢迎通过 [Issues](https://github.com/Balsam1213/bitter-melon-timetable/issues) 反馈问题或功能建议，请尽量附上导入文件格式（脱敏后）、系统版本与复现步骤。

## 📄 许可证

本项目以 [MIT License](LICENSE) 开源。
