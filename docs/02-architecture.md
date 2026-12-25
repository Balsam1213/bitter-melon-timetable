# 技术架构

> 面向开发者的实现说明。需求见 [01-requirements.md](01-requirements.md)。

## 1. 技术栈

| 层 | 选型 |
|---|---|
| 语言 | Kotlin，Java 11 兼容 |
| UI | Jetpack Compose + Material 3（五种强调配色与独立三档外观，默认兰紫/跟随系统，不用动态取色） |
| 架构 | 单模块 `:app`，MVVM（Screen + ViewModel + Repository），`Graph.kt` 手写 DI，无 Hilt |
| 数据 | Room（`timetable.db`，version 4）+ DataStore Preferences（`settings`） |
| 小组件 | Glance 1.2（今日课程、本周课程、下一节课） |
| 后台任务 | WorkManager（每日自动备份） |
| OCR | ML Kit 中文识别（模型内置，ABI 拆分省体积） |
| HTML 解析 | Jsoup（教务网导入） |
| 序列化 | kotlinx-serialization（JSON 备份/导出） |
| 构建 | Gradle version catalog（`gradle/libs.versions.toml`）；AGP lint 纳入门禁（错误零容忍） |
| SDK | minSdk 26 / targetSdk 36 / compileSdk 37，AGP 9.x + Kotlin 2.x + KSP |

## 2. 代码结构

```
app/src/main/java/com/balsam/timetable/
├── TimetableApplication.kt   # 入口；onCreate 挂每日节假日同步 + 自动备份排期
├── Graph.kt                  # 全局依赖容器；repository.onDataChanged 统一触发重排提醒+Widgets.updateAll
├── data/
│   ├── db/        Entities / Daos / AppDatabase（Room，Flow + suspend 双份 DAO）
│   ├── model/     Types(枚举/调色板/AppSettings/HomeViewMode/Appearance) / DailySchedule(历史、今日、未来单日排课) / WeekLogic(周次与冲突) / WeeksCodec(周次集合编解码与标签) / HolidayLogic(节假日差集与解析) / SemesterDefaults(学期默认值口径) / TodayLogic(今日视图三态与倒计时)
│   ├── repo/      TimetableRepository(课程/学期/节次/导入合并/导出/恢复) / SettingsRepository(设置+节假日存储)
│   ├── holiday/   HolidaySyncClient（holiday-cn 联网拉取，镜像 URL 全 https 常量）
│   ├── update/    UpdateChecker（GitHub Releases 检查更新：版本比较/解析/ABI 选包纯函数 + 匿名 GET，URL 全 https 常量）
│   ├── backup/    AutoBackup（每日备份 Worker + MediaStore 读写与滚动清理 + 恢复前快照）/ BackupValidator（备份 JSON 校验）
│   ├── html/      HtmlTimetableParser（教务网选课页 → 导入模型）
│   └── importer/  XlsxParser / SpreadsheetGrid（周网格及教务清单） / TextParsers(CSV,TSV,JSON) / OcrParser / ImportPlanner(校验/去重/冲突/入库计划) / ImportModels
├── remind/        ReminderPlanner(排课决策纯函数) / ReminderScheduler(取数+排闹钟) / AlarmReceiver / BootReceiver / Notifier
├── ui/
│   ├── MainActivity(+MainViewModel) / AppNavHost（11 条路由：home / onboarding / course / courses / slots / semesters / settings / holidays / import / webimport / restore；起始路由按「未完成引导且无学期」动态决定）
│   ├── timetable/ TimetableScreen(骨架+今日/本周分段切换) / TodayHome(今日视图：状态卡+节次时间轴) / TimetableGrid+LessonCard(网格) / GridMetrics(字号与行高度量) / SemesterSwitchDialog / ShareImageSheet
│   ├── Glass.kt / GlassOptics.kt（悬浮玻璃与降级）、ScrollPageInsets.kt、TimetableMotion.kt（选择底片、页面过渡）
│   ├── course/    CourseEditScreen(表单) / CourseEditSheet(弹层+详情) / CourseEditFormParts / CourseListScreen(搜索)
│   ├── importflow/ webimport/ semester/ slots/ settings/ holidays/ restore/ onboarding/
│   ├── components/Common.kt（表单小组件）+ WeeksPicker
│   └── theme/     Theme.kt(五种强调色×浅深配色) / HolidayBadgeColors.kt（徽章语义色）
└── widget/        TodayWidget / WeekWidget / NextClassWidget(下一节课，闹钟定点翻面) / WidgetRefreshScheduler+Receiver(自续链) / WidgetColors(应用主题→Glance 色板) / Widgets.updateAll(统一刷新入口)
```

## 3. 数据模型（Room v4）

- `semesters`：`startDate`（第 1 周周一 "yyyy-MM-dd"）+ `totalWeeks` → 周次按日期计算，不存储
- `time_slots`：每学期节次起止时间（午休/晚休由上下午空档自动推导，不落库）
- `courses`：学期、名称、教师、`colorArgb`、备注、`reminderMode`（GLOBAL/OFF，字符串存枚举名）
- `lessons`：课程 id、`dayOfWeek` 1-7（**周一=1..周日=7，java.time 约定**）、节次区间、**`weeks` 周次集合单列**（升序逗号分隔 "1,2,...,8,11"，编解码见 `WeeksCodec`；v1.1 及以前是「区间+每周/单周/双周」三列，v4 迁移展开）、地点（地点在 Lesson 级）
- 无 ForeignKey，级联删除在 Repository 手工实现；schema 历史存档在 `app/schemas/`
- v1.8.0 继续使用 Room v4。三项候选索引未稳定达到读写门槛，详见[对照数据和复测命令](../devlog/2026-12-21.md)。
- **导入侧规则**：超出已有节次数的课程自动按 45 分钟顺延补行；周次超出学期总周数的部分在入库时收敛（`TimetableRepository`）

## 4. 核心机制

### 4.1 周次计算（`WeekLogic` + `WeeksCodec`）
- `weekOf(date, startDate, totalWeeks)`：开学前/超总周返回 null
- `WeeksCodec`：周次集合 ↔ 字符串编解码、`fromRange/toRange` 与旧「区间+单双周」互转、游程分段展示标签（全学期返回 null 不显示）
- `lessonActive(week, weekSet)`：集合包含即上课
- `conflicts`：同星期 + 节次相交 + 周集合交集非空（不再逐周循环）
- `WeekContent` 按学期 ID、课程列表和动画页实际显示的周次缓存 `weekGroups`。每一天按开始节次稳定排序，用整组最晚结束节次合并链式重叠。代表课优先取本周 ID 最大者，否则取组内首项。行高和手势命中都依赖 `GridMetrics`。

### 4.2 提醒调度（纯通知模式）
- **决策在 `ReminderPlanner`（纯函数，与 AlarmManager 解耦，单测覆盖）**：输入学期/节次/课程/节假日与 now，输出未来 **7×24 小时**（完整时间戳窗口 `now..now+7d`，边界含；不是自然日，避免把第 8 天的晚间课纳入）的提醒事件（排序、上限 50 截断都在这里）；`ReminderScheduler` 只负责取数与真正排布闹钟
- 逐日：放假日跳过（受开关控制）→ `dow = holidayCal.effectiveDayOfWeek(date)`（调休映射周几，默认自然星期）→ 按该周几匹配 lesson + `lessonActive` → `上课时间 − 提前量` 排闹钟 → `remindAt` 落在 `now..horizon` 之外的不排
- `setAlarmClock`（Doze 免疫）优先，最多 50 个；无精确权限降级
- 触发时 `AlarmReceiver` 二次拦截放假日，触发后全量重排
- 启动和回前台在调度互斥锁内共用 `ResumeGate`。距上次成功不足五分钟，且日期、时区、权限均未改变，墙上时钟与单调时钟的增量相差不足一秒时，跳过提醒重排。数据和设置变更、重启、覆盖安装、精确权限广播、闹钟触发不受此限制。失败或取消后下次重试。
- 通知 id = 闹钟序号（0..49），**不要**用课程名哈希（同名课程互顶，v1.0 的坑）
- 边界单测覆盖：恰好 7 天（含）、超 7 天 1 分钟（不含）、跨周末、跨月、跨年

### 4.3 节假日/调休（`HolidayLogic` + `SettingsRepository` + `HolidaySyncClient`）
- DataStore 6 集合 + 1 映射：放假/调休各一套 `official / added / removed`，另 `makeup_weekdays`（"yyyy-MM-dd=4"）
- **生效 = (官方 ∪ 手动) − 手动删**；同日期冲突放假优先；`makeup_weekdays` 只由用户写入
- 在线同步：`HolidaySyncClient` 依次尝试 3 个 CDN 的 holiday-cn `{year}.json`（当年+次年），宽松递归解析（`isOffDay/holiday` 双字段名兼容）；Repository 负责每日限次与按年替换官方集合
- 预置：`DEFAULT_HOLIDAYS`（2026-2027 两年，放假 62 天）、`DEFAULT_MAKEUP_DAYS`（调休 11 天），与 holiday-cn 2026/2027.json 核对一致（2027 为国办 2026-11 发布安排，有单测守门 `SettingsDefaultsTest`）
- 任何节假日写操作后必须 `reschedule()` + 刷新小组件（`HolidayViewModel.onDataChanged`）

### 4.4 数据变更联动
`Graph` 在数据提交后通过 `onDataChanged` 重排课前提醒并刷新三个小组件，两项刷新分别处理失败。提醒重排串行执行。精确闹钟不可用时课前提醒使用 `setAndAllowWhileIdle`。「下一节课」组件精确翻面闹钟使用请求码 1001，权限不足时由系统周期更新和回前台刷新补位。重启、覆盖安装和开启精确闹钟权限后会重新安排。

- 应用主动刷新时，`Widgets.updateAll` 先查各接收器已安装的实例。无组件时不读取课表和设置。有组件时用一个 Room 事务取当前学期、节次和课程，再从同一份 DataStore 偏好计算设置和节假日。一次刷新共用一个时间点，只构建已安装类型的展示数据。
- `Widgets.views` 用进程内 StateFlow 通知活跃的 Glance 会话，组件更新请求唤起其他实例。系统添加、周期更新、调整大小及移除最后一个同类组件会使旧结果失效。进程重启后首次展示重新加载。下一节课内容和翻面时刻来自同一次扫描，无翻面需求则取消旧闹钟。

### 4.5 导入管线
所有来源（xlsx/CSV/TSV/PDF/JSON/OCR/教务网）解析成统一导入模型（`ParsedEntry`，v1.2 起周次为集合）→ `ImportScreen` 预览（逐条勾选可编辑，周次编辑用 `WeeksPicker`，**无效条目由 `ImportPlanner.validate`（公开纯函数）逐条红字标注并默认不勾选**；**条目间时间冲突由 `ImportPlanner.conflictsAmong` 琥珀色标注——同天 + 节次相交 + 周次相交，仅提示不拦截**）→ **`ImportPlanner` 统一校验（星期/节次/周次）、周次收敛、与已有课程完全重复的条目跳过** → `TimetableRepository` 在 `db.withTransaction` 事务里执行入库，返回 `ImportResult`（新增/跳过重复/无效条目），完成反馈逐项展示。**无学期时导入先弹「先建个学期」确认窗（`pendingNewSemester`，预填可改）再入库，不静默拍开学日期**。多表 XLSX 先选工作表；网格/清单解析保留合并结构，列识别失败可手动对应。PDF 经 Android PdfRenderer 按所选页面本地 OCR；表格和截图同样走预览确认。模板在 `app/src/main/assets/templates/`（清单 CSV/XLSX、周网格 XLSX，各有空白和示例）。新导入方式继续转成统一导入模型。解析异常统一经 `friendlyParseError` 翻译成中文。JSON 备份为 v2 双写格式（weeks 为主 + 旧区间字段推导），旧版本 App 可导入。

**首启向导（`ui/onboarding/`，v1.5）**：`AppNavHost` 起始路由按「`onboarding_done` 未落 **且** 无任何学期」进向导（自愈：已有学期/标记直接进 HOME）。三步——创建学期（`SemesterDefaults` 统一预填口径：名称按月份推学年学期、开学日=本周一、20 周）→ 选导入方式（复用 ImportScreen/教务网/恢复页，从导入返回时课程数 > 0 自动进就绪页）→ 就绪页（提醒开关引导）。完成或跳过落 `onboarding_done`。学期默认值原为 `ImportViewModel`/`SemesterScreen` 各一份私有实现，已收敛到 `SemesterDefaults`。

**教务网导入的网络边界**：平台层保留明文许可（http 校园站兼容是既定需求，networkSecurityConfig 无法白名单用户动态输入的域名），风险控制在 WebView 交互层——scheme 只放行 http/https、明文加载前确认（含服务端重定向兜底）、同注册域外跳转确认、证书异常按 host 会话级记忆确认；`allowFileAccess`/`allowContentAccess` 关闭；**混合内容（https 页面加载 http 子资源）默认禁止、第三方 Cookie 默认关闭**，确有需要的校园系统在教务网导入页「⋮」菜单打开（持久化到 DataStore `web_import_allow_mixed_content` / `web_import_third_party_cookies`，默认 false）；非网页 scheme 白名单只放行 `tel:`/`mailto:`/`sms:`/`geo:`，其余（尤其 `intent:`，可拉起任意组件）一律不交给系统；「清除教务网登录状态」菜单项清 Cookie + 站点存储 + 缓存。**安全取舍记录**：`usesCleartextTraffic="true"` 是应用级配置，作用域大于教务网页面本身——接受它是因为WebView 层已有上述多层确认兜底，而其他网络组件必须且只使用 https（教务网之外的网络调用点是节假日同步 `HolidaySyncClient` 与检查更新 `UpdateChecker` 两个，数据源 URL 均为 https 常量并有单测守门）。教务网解析结果自 v1.6 起经导航 SavedStateHandle 一次性传递（替代原 `WebImportBus` 全局变量，后者已删除），**新增导入入口一律走导航参数 / ViewModel，不得引入全局可变交接**。

### 4.6 课表分享图片（`TimetableImageExporter`）
Canvas 自绘当前查看周（1080 宽浅色长图、重叠课左右分栏、文字色按底色亮度自适应，**文字上对齐**）；经 FileProvider（`cache/share/`）走系统分享，MediaStore 保存相册（API 29+）。入口在课表页 ⋮ 菜单，弹层 `skipPartiallyExpanded` 打开即全展开。**排版与配色固定**，不随字号/紧凑/主题设置变化。

### 4.7 显示设置（`GridMetrics` + `Theme.kt`，v1.3）
- 设置项存 DataStore（`text_scale` / `compact_grid` / `color_theme` / `appearance_mode`），枚举字符串名 + `from()` 兜底
- `GridMetrics.of(TextScale, compact)` 集中生成网格行高与字号：字号档位影响文字（小 10/标准 12/大 14sp 基准），紧凑只压行高（×0.82）与留白，两者正交；WeekContent 的 layout `remember` 必须以 metrics 为 key
- 五种强调配色各有浅/深色板。`Appearance` 在 DataStore 持久化，未知值回到 SYSTEM；MainActivity 等待初次设置加载后，应用有效外观、正文色与系统栏图标，避免首帧错误色板。
- 课程色板、节假日徽章语义色和分享图独立配色。Glance 小组件跟随应用主题及外观；固定浅/深时两套 ColorProviders 采用相同配色，跟随系统则按系统显示。周、日页面各使用真实 `HorizontalPager`，相邻预览与拖动连续；`TimetableMotion.kt` 统一顶部/底栏底片与短距离页面过渡。

### 4.8 自动备份与从备份恢复（`data/backup/`，v1.3 备份 / v1.5 恢复）

- 系统云备份由两套 Android XML 备份规则关闭。Android 12+ 设备间直迁仍包含课程数据库和 DataStore。
- 普通导入、课程及时间段保存、节次删除、备份恢复各自通过 Room 事务提交。恢复和导入共用事务内的校验、去重和写入逻辑，提交后只通知一次。恢复无目标学期时，同一事务内新建学期并写入备份。
- `AutoBackupWorker`（CoroutineWorker）每日周期任务，`Application` 启动按开关 `enqueueUniquePeriodicWork(KEEP)`；设置页可关（cancel）/「立即备份」（one-time 插队）
- `backupNow` 返回 `BackupOutcome`（Success/NoSemester/Failed）：当前学期 → `exportDoc` → JSON 写 `Documents/苦瓜课表/课程表备份-yyyyMMdd-HHmmss.json`；API 29+ MediaStore（免权限），26–28 应用外部私有目录兜底；序列化与 MediaStore 写入包 runCatching，失败不再让 Worker 静默 FAILED
- 状态写入 DataStore（`last_backup_time` + `last_backup_ok`）：Success → 时间+ok；NoSemester（新装机属正常）→ 不动状态不误报；Failed → ok=false，设置页三态展示（尚未备份/成功/失败红字+引导手动导出）
- 滚动保留最近 7 份（按时间倒序删旧；**恢复前快照也计入**）
- **从备份恢复**（`ui/restore/RestoreScreen`）：`listBackupMetas` 扫描两个存储通道，逐文件校验版本和学期字段。用户预览后选择学期和模式。`restoreDoc` 在单个事务中执行，合并恢复保留学期字段，完整恢复按备份替换学期字段和课程，有节次数据时一并替换。
- **完整恢复前自动快照**：`AutoBackup.writeSnapshot` 把已有目标学期写为 `恢复前快照-<学期名>-yyyyMMdd-HHmmss.json`。快照写失败直接中止恢复。恢复到新学期时直接事务写入备份。

## 5. 测试与静态检查

- `app/src/test`（纯逻辑单测，无 Android 依赖）：HolidayLogicTest、WeekLogicTest、WeeksCodecTest、TextParsersTest、RowMapperTest、JsonImporterTest、OcrParserTest、WeekWidgetDataTest、ImportPlannerTest（含 `conflictsAmong` 冲突检测与 `shiftWeeksIntoRange` 平移）、ReminderPlannerTest（含 7×24h 边界：恰好 7 天/超 1 分钟/跨周末/跨月/跨年）、BackupValidatorTest（v1/v2 兼容、版本过新拒绝、字段校验）、HolidaySyncClientTest（镜像 URL https 守门）、SettingsDefaultsTest（节假日预置守门）、TodayLogicTest（今日视图三态/倒计时）、NextClassLogicTest（下一节课跨天/调休/翻面）、XlsxParserTest（ZipOutputStream 现场造最小 xlsx）、UpdateCheckerTest（版本比较/解析/ABI 选包/每日节流 + https 守门）、HomeBannerTest（首页横幅优先级）、AlarmFallbackTest（精确闹钟权限降级）、WeekGroupsTest（重叠与代表课）、ResumeGateTest（重排条件和失败重试）、WidgetBatchTest（共享读取、调休和翻面）等。
- `app/src/androidTest`：MigrationTest（MigrationTestHelper，v3→v4 迁移在真实旧库上验证；schema 存档挂 androidTest assets）、ImportRepositoryTest（in-memory Room：重复导入跳过/无效过滤/节次补行/clearExisting/**restoreDoc 合并恢复/完整恢复/失败回滚**）、**Compose UI 测试（依赖 ui-test-junit4 + `Graph.swapForTest` 换内存库）**：RestoreScreenUiTest（恢复预览/合并执行/完整恢复二次确认）、OnboardingScreenUiTest（向导预填/创建/导入方式/就绪页）、ImportPreviewUiTest（无效与冲突标注、一键平移超界周次、**font_scale 1.5 回归线**）、TimetableGridTest（重叠课弹窗、切周、修改显示设置后拖选且不再遍历课程）。UI 测试 Screen 需暴露 `vm` 默认参数注入；跑法 `connectedDebugAndroidTest -PdisableSplits`
- **规则**：动 `WeekLogic` / `WeeksCodec` / `HolidayLogic` / `ReminderPlanner` / `ImportPlanner` / 解析器 / 备份校验 / 小组件数据构建必须先补/改对应单测；数据迁移必须写转换函数单测 + instrumented 迁移测试
- lint 和 Detekt：本地自查与 CI 分别执行 `:app:lintDebug` 和 `:app:detektMain`。
- 模拟器冒烟：`timetable_test` AVD（x86_64，装 `app-universal-debug.apk`）；涉及 DB 迁移的版本要实测「装旧版 release → 覆盖升级 → 核对数据」；instrumented 测试遇 ABI 安装冲突加 `-PdisableSplits`
