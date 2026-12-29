# 从源码构建听读

Windows 和 Android 共用 `site/` 中的页面、交互代码和课程数据。源码包含两端应用的业务代码和 1000 句课程。语音模型、预制音频、桌面运行时及二进制依赖从首个发行版和上游仓库取得，以便保持 Git 历史精简。

以下命令在 Windows x64、PowerShell 7 中执行。先将仓库克隆到一个可写目录，进入仓库根目录。准备 Python 3.11 或更新版本，确保 `python` 在 PATH 中。推荐在干净的工作副本中构建。

## Windows

1. 从 [v1.0.0 下载 Windows 资源包](https://github.com/jiaziyi6666-dot/TingDu/releases/download/v1.0.0/TingDu-Windows-x64.zip)。保留 ZIP 文件。
2. 准备 .NET Framework 4.x 的 64 位 C# 编译器与 Edge WebView2 Runtime。
3. 在仓库根目录执行以下命令，参数改为实际下载路径。

```powershell
python tools/prepare.py --windows "D:\Downloads\TingDu-Windows-x64.zip"
```

脚本根据 [SHA-256 清单](tools/SHA256SUMS.txt) 校验文件。它从发行包取得嵌入式 Python、第三方运行库、模型、音频和说明文件，复制本地 Python 代码和网页，使用 `desktop/Listen.cs` 重新编译 `build/听读-Windows/听读.exe`。无需在全局环境安装应用依赖。

先启动程序，搜索 151 并试播两种声音。导入自己的文字前请运行输出目录中的 `安装朗读组件.cmd`。如果目标机器不能联网，可以按 [安装脚本](desktop/install_media.py) 中的 URL 在其他电脑下载两个 wheel，保留文件原名，放到程序的 `appdata` 下，再运行安装脚本。两个包均需通过哈希校验。

自检可使用 `python tools/check_course.py`。如需对成品运行界面回归测试，另行准备带有 Playwright 的 Python 和 Microsoft Edge，先安装朗读组件并关闭应用，再运行下列命令。测试使用临时练习目录。

```powershell
python tools/check_windows.py
```

## Android

1. 从 [v1.0.0 下载 APK](https://github.com/jiaziyi6666-dot/TingDu/releases/download/v1.0.0/TingDu-Android.apk)，只作为音频、词典和模型的来源，无需安装。
2. 配置 JDK，确保 `java`、`javac` 和 `jar` 可用。本次构建使用 JDK 25、Android SDK Platform 35、Build Tools 35.0.0。
3. 执行以下命令。首次准备资源时会从 Maven Central 下载 ONNX Runtime Android 1.22.0。

```powershell
$env:ANDROID_HOME = "D:\Android\Sdk"
python tools/prepare.py --android "D:\Downloads\TingDu-Android.apk"
./android/build.ps1
```

如果已下载 [ONNX Runtime Android AAR](https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar)，可以给准备命令增加 `--aar "D:\Downloads\onnxruntime-android-1.22.0.aar"`。脚本会验证 APK 和 AAR 的哈希。

执行上述步骤后，请使用专门的开发签名库，在 PowerShell 7 里运行下列命令，修改路径和别名为实际值。签名脚本读取 `android/stage/unsigned.apk`，将 JAR 签名清单和证书放在归档开头，完成 ZIP 对齐后由 Android Build Tools 35.0.0 的 apksig 生成 v2、v3 签名块，随后执行兼容性验证。

```powershell
./android/sign.ps1 -Keystore "D:\Signing\developer.jks" -Alias developer
python tools/check_apk.py android/stage/TingDu-Android.apk
```

生成的 `android/stage/TingDu-Android.apk` 为四种 ABI 共用的完整包。检查脚本会核验顺序读取、签名、ELF 对齐和音频索引。使用 `--min-sdk-version 21` 仅在验签时触发 v1 检查，实际最低系统仍是 Android 8.0。测试者请用自己的开发密钥签名，在测试设备上验证。调试签名与项目正式签名不同，不要在存有重要练习数据的设备上卸载正式版做测试。

## 更新测试与发布

参阅 [正式版发布](docs/RELEASE.md)。使用构建中的 Python 可以离线运行以下测试。

```powershell
& ".\build\听读-Windows\appdata\runtime\python.exe" -B -X utf8 tools/check_updates.py
```

测试使用临时密钥与本地文件，包括版本顺序、签名校验、下载续传、静态资源变化、更新文件边界及安装回滚。构建脚本中的 v1.0.0 是固定的依赖来源，不会随 Latest 改变。

## 代码地图

| 路径 | 用途 |
| --- | --- |
| `site/ui.js`、`site/index.html`、`site/style.css` | 练习界面、播放队列与平台交互 |
| `site/course.json` | 句子、分组、听辨提示、波形和录音时长 |
| `app/` | 桌面本地服务、存储、配对、语音与视频生成 |
| `desktop/` | Windows 启动器、图标和可选组件安装脚本 |
| `android/src/` | Android 界面桥接、数据、语音、视频和同步 |
| `android/bundle.py`、`CourseAudio.java` | 将 2000 个 MP3 按顺序存入一个可定位的资源，用索引读取原始字节 |
| `tools/SignApk.java`、`tools/check_apk.py` | 使用 SDK 签名引擎排列签名文件、验签和检查四种架构 |
| `modelbuild.py`、`androidmodel.py`、`dictionary.py` | 原始模型转换和词典生成过程，保留用于核对来源，日常构建无需运行 |

原始转换脚本依赖制作环境中的上游文件。日常开发应使用已校验的发行版资源。准备脚本会更新输出目录和预制音频，个人作品应另行保管。分发新版本时从干净副本开始，不要直接打包已使用过的目录。

## 界面验证

1.4.0 的界面沿用已有页面入口。主题保存在练习偏好中，默认深色。电脑和 Android 完整模式使用相同的样式和交互，Android 无可用 WebView 时进入原生基础模式。应用图标的源图形在 `site/logo.svg`，原生图标已随源码提交。调整图形后可按相同几何参数修改 `desktop/icon.py` 并在已安装 Pillow 的环境运行 `python desktop/icon.py`。

使用隔离的测试目录核对三种外观、重启后的偏好、侧栏折叠、Ctrl + K 跨组检索、手机按层返回和长句显示。用正常签名的旧版在模拟器建立测试收藏，再用同一签名的新版覆盖，核对版本、短句位置、星标和掌握记录。请勿把测试数据或个人资料放进发行包。
