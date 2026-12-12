# 发布指南

## 本地构建与校验

1. 在干净工作树上运行 `bash scripts/test.sh`。更新 `AndroidManifest.xml` 的 `versionName`（公开版本）与 `versionCode`（严格递增），同步 `scripts/build.sh` 的产物版本、`CHANGELOG.md` 和 README。
2. 使用专用发行签名密钥（PKCS12，默认 alias `penprobe`）。首次创建时用 `keytool -genkeypair -alias penprobe -keystore /path/to/penprobe-release.p12 -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 10000 -dname CN=PenProbe`，让工具提示输入密码。后续升级必须沿用同一个密钥和发行包 ID。离线备份密钥与密码，不要上传到 GitHub 或作为 Release 附件。
3. 设置 `ANDROID_SDK`、`RELEASE_KEYSTORE`，以交互方式传入密码并构建：

   ```bash
   read -rsp '发行签名密码: ' PENPROBE_SIGN_PASS; echo
   export PENPROBE_SIGN_PASS
   bash scripts/build.sh --release
   unset PENPROBE_SIGN_PASS
   ```

   构建验证 APK 签名、ZIP 对齐并生成 SHA-256。产物在 `.build/release/`。新签名的发行包和旧调试包可并存，首次安装需授权 Shizuku；真机冒烟时不要同时启用两版。
4. 提交到 `main`；创建与版本匹配的注解标签（如 `git tag -a v1.0.0 -m 'PenProbe 1.0.0'`）。从标签打包源码，而不是压缩整个工作目录：`git archive --format=zip --prefix=PenProbe-1.0.0/ -o PenProbe-1.0.0-source.zip v1.0.0`。对 ZIP 生成 SHA-256。先推送分支，再推送该标签，不强推或移动已发布标签。

## 在 GitHub 网站发布

1. 登录有写权限的 GitHub 账号，打开 `ermaotie6/penprobe`，在 **Code** 页确认分支为 `main`，最新提交与本地一致。
2. 打开 **Actions**，确认相应提交的回归工作流通过。打开 **Tags**，确认存在 `v1.0.0`，且指向该提交。
3. 打开 **Releases → Draft a new release**（或 **Create a new release**），在 **Choose a tag** 选择已有的 `v1.0.0`；不要再建一个同名标签。
4. 标题填 `PenProbe 1.0.0`，正文使用 `CHANGELOG.md` 的 1.0.0 条目，保留硬件限制、Shizuku 前置条件与实测范围。
5. 上传 `PenProbe-1.0.0.apk`、`PenProbe-1.0.0.apk.sha256`、`PenProbe-1.0.0-source.zip`、`PenProbe-1.0.0-source.zip.sha256`。GitHub 也会提供自动生成的源码 ZIP/TAR；不要上传密钥、密码、采样或日志。
6. 不勾选 **pre-release**，先保存草稿核对文件名、大小和标签，再点 **Publish release**。发布后重新下载 APK 和校验文件，在下载目录运行 `sha256sum -c PenProbe-1.0.0.apk.sha256`。

后续修复从最新 `main` 建分支，提交 PR，回归通过后合并；需要发布时递增版本并用新标签（例如 `v1.0.1`）。任何已经发布的 APK 不应被同名覆盖。
