# 守界 / Shoujie

守界 Android 工程的构建、测试和 GitHub Release 发布入口。更新清单和 APK 发布在
[Agile-shaoqi/shoujie](https://github.com/Agile-shaoqi/shoujie)。

## 环境

- JDK 17（`javac`、`java` 在 `PATH` 中，或设置 `JAVA_HOME`）
- Android SDK：platform `android-33`、build-tools `35.0.0`（包含 `aapt2`、`aidl`、`apksigner`）
- Python 3、Git Bash（Windows）

`build.sh` 默认先查找 `/usr/lib/android-sdk`，再查找 `/d/AndroidSdk`；也可设置
`ANDROID_SDK`、`BUILD_TOOLS`、`AIDL`。Windows 下 `apksigner.bat` 需要 `JAVA_HOME`，
`release.sh` 会从已有环境或 `javac` 自动推导。

### 本机签名口令（首次）

签名文件和签名身份不变，但 `build.sh` 不再内置口令。Windows 上将口令以当前用户的
DPAPI 加密保存一次，后续构建自动取用：

```bash
python tools/signing_store.py --store-password
python tools/signing_store.py --status           # 可选：只检查是否存在
python tools/signing_store.py --forget-password  # 可选：解除本机保存
```

非 Windows 或 CI 请用环境变量 `SHOUJIE_KEY_PASS`；`SHOUJIE_KEYSTORE`（默认 `keystore.jks`）、
`SHOUJIE_KEY_ALIAS`（默认 `shoujie`）可按需覆盖。不要把口令写进脚本、仓库或日志。

## 一条命令：构建、测试、更新清单

```bash
./release.sh            # 同 ./release.sh --local
```

脚本固定按以下顺序执行，任何一步失败都会停止：

1. `./build.sh`：从 `version.properties` 读取版本，编译、对齐、签名，产出 APK 和 `dist/latest.json` 的输入。
2. `./tests/run-logic-tests.sh`：编译并运行 Java 逻辑测试、Python 回归/审计检查；需要先构建，所以不要跳过第 1 步。
3. `python3 tools/release_github.py --manifest-only`：校验包名、版本、签名与更新日志，重新计算 SHA-256 和大小，生成 `dist/latest.json`。

发布前可单独运行后两步结果做确认；只改文档时至少运行 `./release.sh --local`。

## 发布到 GitHub Release

先保存一个有目标仓库 **Contents: Read and write** 权限的细粒度 PAT（令牌只在本地输入，不回显、不进仓库）：

```bash
python3 tools/release_github.py --store-token
```

Windows 上会先调用 GitHub API 校验仓库读取权限，再用当前 Windows 用户的 **DPAPI**
（`CryptProtectData`）加密保存到 `%LOCALAPPDATA%\ShoujieRelease\github_token.dpapi`。
文件不包含明文令牌，只保存在本机。`GH_TOKEN` / `GITHUB_TOKEN` 环境变量优先于该存储；
没有存储时回退到 `gh auth token`。

```bash
./release.sh --publish
python3 tools/release_github.py --forget-token   # 需要时清除本机保存的令牌
```

发布前先提交并推送要发布的源码（`git push origin main`）；`--publish` 不代替源码推送。
`--publish` 会先完成上面的本地构建与测试，再通过 GitHub API：

1. 校验本地没有未提交的已跟踪文件，并要求本地 `HEAD` 与线上默认分支 `HEAD` 一致；
2. 预检仓库、线上最新 `versionCode` 和标签，拒绝降级或覆盖已有版本；
3. 创建指向该提交的 draft release，上传 APK 和 `latest.json`，再发布为 latest；
4. 从线上 `releases/latest/download/latest.json` 和 `apkUrl` 下载校验，确认清单、大小、SHA-256 与本地产物一致，并确认 `v<版本>` 标签指向同一提交。

上传失败时会尝试删除尚未发布的 draft。发布记录使用 `v<versionName>` 作为标签。
`.github/workflows/android.yml` 在推送到 `main` 时用临时签名密钥跑构建和测试，
不读取个人 keystore；正式 APK 仍只由本机同一签名密钥产出。

## 更新版本

1. 编辑 `version.properties` 的 `VERSION_NAME`（如 `3.2.0`）和 `VERSION_CODE`（必须递增，如 `312`）。
2. 在 `src/main/assets/changelog_zh.txt` 与 `changelog_en.txt` 顶部各加同名 `v3.2.0` 段。
3. 运行 `./release.sh` 做本地验证，再运行 `./release.sh --publish`。

版本只从 `version.properties` 读取；不需要在 `build.sh` 手改版本，APK 文件名自动为
`shoujie-<版本>.apk`。更新日志缺失时发布工具会拒绝操作。

## 测试覆盖

- `tests/UpdatePolicyTest.java`：版本比较、同版本不更新、自动检查 24 小时窗口与失败退避
  （15/30/60 分钟）、更新清单字段、HTTPS/GitHub 域名与重定向、下载大小上限/截断/超限、
  SHA-256 不一致、签名集合不一致，以及下载速度与剩余时间（82 checks）。
- `tests/release_tool_test.py`：版本唯一来源、更新日志段、DPAPI 令牌与签名口令加密往返
  （不以明文出现、损坏文件被拒绝）。
- `tests/GrowthTest.java`：等级阈值、阶段外观切换、下一阶段目标、摸摸/喂草每日上限；
  `tests/growth_asset_check.py`：176 张小羊阶段动作帧的尺寸、镜像与四档完整性。
- `tests/SessionRecoveryTest.java`、`tests/QuietModeTest.java`：锁机结束闹钟的重启恢复决策，以及轻声陪伴不静音安全提醒、停止轮换话语的边界。
- `tests/PowerPolicyTest.java`：首页、其他标签页与无障碍兜底服务的自适应轮询节奏。
- `tests/GrowthGoalPolicyTest.java`、`tests/ReviewInsightPolicyTest.java`：按等级生成的每周成长目标阈值、进度与完成态，以及复盘洞察的排序、空数据、无专注和温和建议边界。
- `tools/adb_smoke.sh`：连接设备/模拟器后的冒烟检查（安装、冷启动、前台状态、截图、内存快照、崩溃扫描）；不消耗 CI 时间，也不替代真机测试。
- `UI audit`、`Translation audit`、`Design audit`：更新页的新状态文字、文案和布局随工程审计一起运行。
- 其余现有 Java/Python 测试与审计保持并纳入 `./tests/run-logic-tests.sh`。

## 源码与签名安全

- `.gitignore` 排除 `build/`、`dist/`、APK、`keystore.jks` 及常见密钥文件。**签名密钥和密码不得提交到公开仓库。**
- 更新包签名必须与已安装应用一致，否则应用拒绝安装；`keystore.jks`、别名和签名身份不要改动。
- 推送前确认 `git ls-files` 中没有 keystore、APK、build 或 dist；若历史提交中出现过口令，应清理历史后再推送。
