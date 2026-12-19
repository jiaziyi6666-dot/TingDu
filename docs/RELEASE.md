# 听读正式版发布

## 用户怎样取得更新

Windows 和 Android 从 1.1.0 起都提供「检查更新」。1.1.0 和 1.1.1 的入口在首页右上角。从 1.2.0 开始，请点右上角「设置」→「检查更新」。打开设置时版本号来自本机。只有用户点按时，程序才通过已配置的线路获取本仓库的公开 Release 签名清单。检查不需要登录，也不提交个人练习、设备配对信息或原文。

- 旧版 1.0 第一次需要手动升级。Android 请用同签名的正式版 APK 覆盖安装，勿先卸载。Windows 请退出旧版，备份「我的练习」，将完整 ZIP 解压到新目录，再把「我的练习」放到新目录内的「听读.exe」旁。手动迁移至公开版后，自定义朗读需运行一次「安装朗读组件.cmd」。
- 以后点「检查更新」，在版本说明中确认下载。下载后仍需点「安装并重启」或「安装新版」。Android 会打开系统安装界面，首次可能要求允许听读安装此来源的应用。若系统不允许，保留原应用，使用项目发行页的正式 APK 手动更新。
- Windows 比对轻量包列出的每个复用文件的 SHA-256。缺少文件或某个文件不同，将提示改用完整包。安装会保留已有的朗读组件、「我的练习」和不在应用清单中的文件。在程序目录的 `.tingdu-update` 下会保留上一版备份。新版启动自检失败会尝试还原，确认使用正常后可在退出时清理不再需要的备份。请至少预留 1.5 GB 可用空间。
- GitHub 无法访问时，可在 1.2.1 或更新版本切换镜像，也可继续离线使用。不要通过关闭证书校验或安装第三方 APK 解决连接问题。

## 线路和进度

- 从 1.2.1 开始，可在设置中修改下载源。默认的自动模式比较从各线路实际收到并验证通过的清单，按最新版本测速，超时的线路不阻塞其他结果。手动指定的线路不通时，可返回下载源改选其他线路。Windows 优先测试轻量包，Android 测试 APK。
- 完整界面允许在本机添加最多 4 个 HTTPS 前缀镜像。只填域名，软件按 `https://镜像域名/https://github.com/jiaziyi6666-dot/TingDu/releases/…` 拼接。不要填写用户名、令牌、路径或端口。镜像不得重定向到其他域名。若只希望使用官方线路，请指定 GitHub 官方源，且不要点全线路测速。
- 测速使用安装包中间最多 64 KiB 的小段。对于支持新格式的清单，同时核对样本摘要。下载时每个文件以签名清单中的摘要标识，切换路线不改变文件身份与版本。暂停与换源都由同一下载任务控制。续传必须得到正确的 206 与 Content-Range，不能将 200 响应直接拼到已有文件上。
- 自动模式在失败时尝试其他可用源。手动换源失败时会尝试从上一次的线路继续。若网络均不可用，保留部分文件，稍后可再次选择线路。若缓存本身出现损坏，要重取损坏部分。
- 正式发布的三个程序包在清单内记录每 2 MiB 一段的 SHA-256 和测速样本摘要，保留完整文件的 SHA-256、签名和原有应用身份。清单仍使用原始封装，最大 65536 字节，以兼容旧客户端。签名清单仅描述发行文件，不能改变客户端认可的域名。

## 维护者准备版本

建立新分支，按 [构建说明](../BUILD.md) 从干净目录准备依赖。更新流程适用于项目管理员批准的正式版本。

1. 同步修改 `site/release.json` 的 version 与 code 和 `android/AndroidManifest.xml` 的 versionName 与 versionCode。版本用三段数字，例如 1.2.0。安卓构建号必须递增。保留已发布的包名和验证公钥，修改它们会导致旧版无法接受更新。
2. 构建 Windows 公开版以及 Android APK。用项目原始签名身份运行 `android/sign.ps1` 签署 APK。必须保留顺序读取校验，避免打包工具把 JAR 签名条目移回末尾。签名材料单独保存在本机，禁止放到仓库、构建输出或发行附件。开发者自己的签名仅适合独立测试。
3. 使用未启动、未安装可选组件的全新 Windows 构建目录打包。回归测试、个人练习和朗读组件的安装只在副本中完成。先运行 `python tools/check_course.py`。安卓产物还要用 `python tools/check_apk.py android/stage/TingDu-Android.apk` 复核，并测试首次安装和保留资料的覆盖安装。安装了 cryptography 的 Python 可运行 `python tools/check_updates.py`，无需联网或正式私钥。
4. 在仓库以外的新目录预放 `TingDu-1000.pdf`、`TingDu-1000-Audio.zip` 和 `TingDu-Guide.pdf`。请同时将新版指南复制到 `build/听读-Windows/使用指南.pdf`，确保与独立下载的文件一致。Prepare 步骤可沿用 v1.0.0 的依赖基线，`tools/SHA256SUMS.txt` 只用于校验那一版。
5. 准备 UTF-8 更新说明，每行一项，最多十行。设置 Android SDK 的 ANDROID_HOME，在 PowerShell 使用以下命令。可使用构建中自带的 Python。签名口令按提示输入，项目签名库别名默认为 listening。工具会核对 APK 的公开密钥、版本号和两端的页面文件。

```powershell
& ".\build\听读-Windows\appdata\runtime\python.exe" -B -X utf8 tools/package_release.py --output "D:\Release\1.2.0" --apk "D:\ReleaseInput\TingDu-Android.apk" --keystore "D:\Signing\release.jks" --notes "D:\ReleaseInput\changes.txt"
```

## 发布与核对

通过审阅并合并到主分支后，以合并提交创建 `v版本号` 标签。准备非预发布的 GitHub Release 草稿，并保留下面八个名称。不要用 GitHub 自动生成的源码压缩包代替应用文件。

| 附件 | 用途 |
| --- | --- |
| TingDu-Windows-x64.zip | 全新安装或完整更新 |
| TingDu-Windows-core.zip | 已有软件自动复用资源，只供应用内下载 |
| TingDu-Android.apk | 已签名安卓包 |
| TingDu-update.json | 应用内读取的版本、更新说明、附件大小和 SHA-256，含独立签名 |
| SHA256SUMS.txt | 其余七个文件的校验值 |
| TingDu-Guide.pdf | 使用指南 |
| TingDu-1000.pdf | 练习册 |
| TingDu-1000-Audio.zip | 音频、字幕、索引 |

发布前逐个核对远端文件大小及 SHA-256。将正式版标记为 Latest 后，检查 [公开清单](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-update.json) 和两端的「检查更新」。同步检查内置镜像能否返回同一份清单、正确的范围和与原件一致的字节。镜像同步可能滞后，不要把网页或过期文件当成更新包。如果更新被拒绝，优先检查标签、文件名、签名、构建号、网络和磁盘空间。不要用低版本号回退已发布的软件，修复后以更高版本发布。

GitHub 中的源码合并不会触发客户端安装。只有发布了签名清单和相配套的附件，用户才能在应用内取得新版本。
