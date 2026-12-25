守界 3.1.3 源码工作副本说明

一、包含内容
- src/：应用源码、资源、assets、AIDL
- libs/：Shizuku 依赖 jar
- tests/：Java/Python 测试和一致性检查
- build.sh：构建脚本，已支持 ANDROID_SDK 环境变量和包内 tools/r8.jar
- keystore.jks：APK 签名密钥（必须保留！）
- tools/signing_store.py：使用 Windows DPAPI 加密保存本机签名口令
- tools/release_github.py / release.sh：本地验证与 GitHub Release 发布入口
- .github/workflows/android.yml：用临时签名密钥运行 CI 构建和测试
- tools/r8.jar：D8/R8 构建依赖
- 说明类文档

不包含：dist/、build/、promo/、art_work/、mockups/ 等宣传和构建产物。

二、在电脑 DSH 中使用
1. 解压源码包到电脑，例如 D:\shoujie 或 ~/shoujie。
2. 用电脑上的 DSH 打开这个文件夹作为工作区。
3. 在 DSH 里让它先运行：
   ./tests/run-logic-tests.sh
   ./build.sh
   （如果 build/ 还没有编译产物，先运行 ./build.sh，再运行逻辑测试。）
4. 如果 build.sh 找不到 Android SDK，设置 ANDROID_SDK 环境变量指向 SDK 目录；需要：
   - JDK（javac/java）
   - Android SDK platform 33（android-33/android.jar）
   - build-tools 里的 aidl；PATH 里的 aapt2、zipalign、apksigner
   - zip、unzip、bash
5. 本包已带 tools/r8.jar，无需再找 R8。如果电脑系统的 Android SDK 路径不同，让 DSH 修改 build.sh 顶部的 SDK/AIDL 路径即可。

三、签名注意（非常重要）
- keystore.jks 必须长期保存，以后所有新版本都要用同一个密钥签名，否则已安装用户无法覆盖更新。
- 密钥别名：shoujie。签名口令不再写在 build.sh 中；首次构建前运行
  `python tools/signing_store.py --store-password` 将口令以本机 Windows 用户 DPAPI 加密保存。
  CI 或其他系统使用 SHOUJIE_KEY_PASS、SHOUJIE_KEYSTORE、SHOUJIE_KEY_ALIAS 环境变量。
- 这个压缩包含密钥，只能私人保存/传输，不要上传到公开 GitHub 仓库。

四、发版
- 版本只改 version.properties 的 VERSION_NAME、VERSION_CODE；同步在两个 changelog 顶部加同名 vX.Y.Z 段。
- `./release.sh` 一条命令完成构建 → 全量逻辑测试 → APK 校验 → dist/latest.json。
- 先提交并推送源码到 GitHub；配置 GitHub 凭证后运行 `./release.sh --publish`。脚本会拒绝脏工作区或本地 HEAD 与远端默认分支不一致的情况，再创建 draft、上传 APK 和 latest.json、发布为 latest，并在线校验标签和产物；详见 README.md。
- Windows 上可用 `python tools/release_github.py --store-token` 将细粒度 PAT 以当前用户 DPAPI 加密保存到仓库之外；`--forget-token` 清除。不要提交 keystore.jks、密码、令牌或构建产物。
