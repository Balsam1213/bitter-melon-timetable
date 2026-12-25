# 发版清单与 Release Notes 模板

> 每次发布 GitHub Release 前照此执行。安装与升级说明是 Release notes 的**固定段落**，不要省略——用户经常只看 Release 页。

## 1. 发版前检查

1. **版本号**：`app/build.gradle.kts` 的 `versionCode`（高于所有已公开正式与预览版；v1.7.3-preview.1 用过 14，v1.8.0 正式版用 15）与 `versionName`（如 `1.8.0`）。
2. **CHANGELOG**：`devlog/CHANGELOG.md` 补对应版本条目。
3. **项目文档与截图**：需求、架构、设计、用户手册和双语 README 同步；截图必须真实运行、仅用虚构课程数据。
4. **质量门禁**（本机全部通过再继续）：
   - `./gradlew :app:lintDebug` —— 错误零容忍
   - `./gradlew :app:detektMain` —— 静态分析门禁
   - `./gradlew :app:testDebugUnitTest` —— 全绿
   - `./gradlew :app:connectedDebugAndroidTest` —— 独立模拟器实际交互回归
   - 涉及 DB 迁移的版本：先装上一版 release APK → 覆盖升级 → 核对数据完好（模拟器 `timetable_test` AVD）
5. **正式签名**。GitHub Actions 从仓库 Secrets 还原正式密钥。手工构建时使用仓库根目录的 `keystore.properties`（含 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`，不入库）。本机无正式配置时，回退 debug 签名只用于测试；现有 CI workflow_dispatch 同样不会使用正式密钥。不得将 debug 签名产物称为正式包。发布产物须通过正式签名校验，并与前版证书指纹一致。
6. **构建**：`./gradlew :app:assembleRelease`，产物在 `app/build/outputs/apk/release/`：
   - `app-arm64-v8a-release.apk`、`app-armeabi-v7a-release.apk`、`app-x86_64-release.apk`、`app-x86-release.apk`、`app-universal-release.apk`
   - 发 4 个：arm64-v8a / armeabi-v7a / x86_64 / universal（x86 直链在 README 下载表中未列，避免 404 误导）。
   - 上传前抽查签名：`apksigner verify --print-certs app-arm64-v8a-release.apk`。
7. **CI**。确认 main 分支待发布提交的 GitHub Actions 通过 Lint、Detekt 和单测。

## 2. 发布 Release（v1.5.1 起自动：打 tag 即发版）

**一次性配置**（签名密钥走 GitHub 加密 Secrets，不进仓库）：

```bash
# 在仓库根目录执行；KEYSTORE_FILE 指向密钥文件（见本地 keystore.properties 的 storeFile）
gh secret set ANDROID_KEYSTORE_BASE64 < <(base64 -w0 "$KEYSTORE_FILE")
gh secret set ANDROID_KEYSTORE_PASSWORD < <(grep -oP '^storePassword=\K.*' keystore.properties)
gh secret set ANDROID_KEY_ALIAS      < <(grep -oP '^keyAlias=\K.*' keystore.properties)
gh secret set ANDROID_KEY_PASSWORD   < <(grep -oP '^keyPassword=\K.*' keystore.properties)
```

**发版流程**：

1. 确认第 1 节的版本号 / CHANGELOG / 文档已就绪，提交并推送 main。
2. 确认授权正式公开发布后打 tag 并推送（此举自动触发发版）：`git tag v{versionName} && git push origin v{versionName}`。
3. `.github/workflows/release.yml` 校验标签与版本号，从 Secrets 还原正式签名，运行 Lint、Detekt 和单测，构建 Release 并核对 APK 与密钥库的证书指纹。发布说明来自 CHANGELOG 和双语安装、升级说明模板。通过后上传并发布四个 APK（arm64-v8a、armeabi-v7a、x86_64、universal）。
4. 发布后确认 Actions 通过、README 的四个 APK 下载链接可访问，并确认 Release 页含安装与升级说明。

**备用：手动发版**（CI 或 Secrets 不可用时）——按第 1 节构建，Release notes 按下面模板填写，**保留「安装说明」「升级说明」两个固定段落**，手动上传 4 个 APK（文件名保持构建产物原名）。

## 3. Release Notes 模板（中文）

```markdown
## 更新内容

- （逐条列新功能 / 修复，面向用户语言）

## 安装说明

要求 Android 8.0+。按设备架构选择 APK，绝大多数手机选 `app-arm64-v8a-release.apk`：

| 文件 | 适用设备 |
|---|---|
| app-arm64-v8a-release.apk | 绝大多数近年的手机（推荐） |
| app-armeabi-v7a-release.apk | 较老的 32 位手机 |
| app-x86_64-release.apk | 模拟器 / x86 设备 |
| app-universal-release.apk | 不确定架构时的通用包（体积更大） |

## 升级说明

- 从 v1.4 起均为正式签名：直接用新版 APK 覆盖安装，数据自动保留。
- v1.3 及更早版本为 debug 签名，**覆盖安装前必须先卸载**：先在旧版「设置 → 导出当前学期为 JSON」备份（或找到「文档 / 苦瓜课表」里的自动备份），卸载后装新版，再到「设置 → 从备份恢复」选文件恢复。
- 升级前建议先做一次手动备份（设置 → 立即备份）。
```

## 4. Release Notes 模板（英文）

```markdown
## What's new

- (User-facing changes, one bullet per item)

## Installation

Requires Android 8.0+. Pick the APK for your device architecture — most phones should take
`app-arm64-v8a-release.apk`:

| File | For |
|---|---|
| app-arm64-v8a-release.apk | Virtually all modern phones (recommended) |
| app-armeabi-v7a-release.apk | Older 32-bit phones |
| app-x86_64-release.apk | Emulators / x86 devices |
| app-universal-release.apk | Universal fallback if unsure (larger) |

## Upgrading

- v1.4 and later all use the formal signing key: install the new APK over the old one; your data is kept.
- v1.3 and earlier were signed with the debug key — **uninstall before covering-install**: first export
  your timetable (Settings → export JSON, or use the daily auto-backup under Documents/苦瓜课表),
  uninstall, install the new version, then restore via Settings → Restore from backup.
- A manual backup right before upgrading (Settings → Back up now) is always a good idea.
```

## 5. 发布后

1. README 下载表的直链按文件名自动指向 `releases/latest`，无需改动；确认无 404。
2. `devlog/TODO.md` 勾掉已完成项。
3. 如有影响用户迁移/数据的变化，同步更新 `docs/05-user-manual.md` 的「安装与升级」章节。
