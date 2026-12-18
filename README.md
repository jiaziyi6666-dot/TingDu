# 听读 · 英语连读 1000 句

用一句话练习听辨和跟读。先听自然语速，再听慢速，留出时间自己读一遍。Windows 和 Android 都可以离线练习，也可以在同一个局域网里手动同步。

**[下载 Windows x64 版](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-Windows-x64.zip)　·　[下载 Android 版](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-Android.apk)　·　[安装与同步指南](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-Guide.pdf)**

[全部发行版](https://github.com/jiaziyi6666-dot/TingDu/releases)　｜　[练习册 PDF](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-1000.pdf)　｜　[分组与逐句音频](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/TingDu-1000-Audio.zip)　｜　[文件校验值](https://github.com/jiaziyi6666-dot/TingDu/releases/latest/download/SHA256SUMS.txt)

![听读 Windows 版，第 001 句 Pick it up. 的连读提示、波形和练习列表](docs/home.png)

## 选择练习组与设置

<p>
  <img src="docs/practice.png" width="29%" alt="安卓手机第 024 句 Dig in!，标题位于状态栏下方">
  <img src="docs/groups.png" width="29%" alt="按主题筛选、搜索练习组并查看每组掌握进度">
  <img src="docs/settings.png" width="29%" alt="听读设置页，显示版本、练习偏好和同步更新入口">
</p>

- **换一组**　点击手机播放卡片上方的组名，或电脑左栏的「分组练习」。按主题筛选，或输入组名、中文、英文例句。输入 `01` 选第 1 组，输入 `024` 定位第 24 句。每组显示掌握进度。
- **设置**　点击右上角的齿轮，查看版本、同步学习数据、检查更新、了解备份方式或打开使用说明。默认声音、英文字号和留白跟读时长会自动保存。
- **手机适配**　安卓完整界面根据系统栏、屏幕开孔和键盘位置调整可用空间。基础模式提供分组搜索、更新、同步和帮助，部分练习偏好仅在完整界面可用。

## 第一次使用

- **Windows x64**　将 ZIP 完整解压到可写目录，双击 `听读.exe`。保留旁边的 `appdata` 目录。如果缺少 WebView2，可以双击 `浏览器模式.cmd`。
- **生成自己的音视频**　Windows 公开版首次使用这项功能时，请先关闭听读，双击 `安装朗读组件.cmd`，联网下载并校验两个可选组件。完成后即可离线生成。内置课程无需安装这些组件。
- **Android 8.0 及以上**　下载并安装 APK，同一个 APK 覆盖 arm64-v8a、armeabi-v7a、x86_64、x86。音频、词典和本地语音模型已内置。
- **只想听录音**　下载上面的分组与逐句音频包，内含分组跟读音频、LRC 字幕、逐句 MP3 和中英索引。无需安装应用。

## 安卓安装提示

从发行页下载 `TingDu-Android.apk`。若浏览器提示解析或签名错误，请先检查是否下载完整，再从系统文件管理器的「下载」打开。仍有问题时，可在电脑校验 SHA-256 后用 USB 传到手机。保留原应用和系统安全检查。

1.1.1 起，APK 同时接受 Android 官方签名检查与顺序读取的 JAR 验签。若系统 WebView 缺失或部分旧组件不兼容，听读会使用基础模式，提供搜索、听课、收藏、粘贴朗读、作品导出、同步和更新。完整界面需要可用的系统 WebView。支持上述架构不代表已经在所有厂商机型上实测。

## 在软件里更新

**从 1.2.0 开始，点击右上角「设置」→「检查更新」。** 使用 1.1.0 或 1.1.1 时直接点首页右上角「检查更新」。查看新版说明并确认下载，完成校验后再点安装。Windows 优先复用本机的模型与音频，安卓由系统确认覆盖安装。只在检查和下载更新时需要连接 GitHub，日常练习仍可离线使用。

第一次从 1.0 升级，请先下载上方的完整安装包。安卓直接覆盖安装，别卸载旧应用。Windows 请先关闭旧版，备份「我的练习」，把新版解压到新目录，再将原「我的练习」复制到新版「听读.exe」旁边。请不要单独解压发行附件中的 core 轻量包。

「同步学习数据」用于交换学习资料，「检查更新」用于安装软件版本。详见 [更新步骤与维护者发布说明](docs/RELEASE.md)。

## 从第 151 句试一遍

1. 在练习页搜索 `151`，听一下 *Did you hear that?* 里面的 *did you*。
2. 切换快女声和慢男声，比较两个词衔接时的发音。选择「留白跟读」，在间隔中自己复述。
3. 切到「盲听练习」隐藏文字，听完再看答案。收藏没听清的句子，下次从「收藏」复习。

全套共 40 组，每组 25 句。前 12 组练发音，后 28 组覆盖出行、校园、工作和生活场景。每句有中文、连读标记和听辨提示。示范音为合成语音，具体读法随语速和口音变化。

## 导入自己的英文

<img src="docs/dplay2.png" width="245" align="right" alt="Android 逐词高亮视频与导出按钮">

粘贴英文或导入 TXT、Markdown、DOCX、SRT、LRC。Windows 还支持有文字层的 PDF。选择声音后生成朗读，可以按句定位、收藏、回放或导出带逐词高亮的 MP4。

Windows 导出 MP3，Android 导出 WAV。高亮时间由语音模型估算，连读处可能略有偏差。人名、数字或缩写发音不理想时，可以改写成英文单词再生成。

### 多端使用与备份

日常练习无需账号。需要同步时，让两台设备接入同一个可信局域网，在电脑和手机上都打开「设置」→「同步学习数据」。先在电脑上点「开启本次同步」，再按提示在手机输入地址。确认两端数字一致且连接由自己发起，再允许同步。

同步会合并收藏、掌握状态、练习位置、练习偏好和已完成的作品。草稿留在本机。Windows 的个人资料保存在「我的练习」里。更新前先关闭应用，单独备份这个目录。卸载 Android 应用前请先同步或导出重要作品。同步不能代替备份。

<br clear="right">

## 参与开发

- [构建与调试](BUILD.md)　桌面端用 Python、C# 和 WebView2，Android 端用 Java，两端共享网页界面和课程数据。源码包中的模型与录音按构建说明获取。
- [提交修改](CONTRIBUTING.md)　请 Fork 后创建分支，向本仓库的 `main` 提交 Pull Request，等待项目所有者审阅。
- [反馈问题](https://github.com/jiaziyi6666-dot/TingDu/issues)　请说明设备、版本、操作步骤和预期效果，截图时遮挡私人信息。请勿附上配对信息或个人练习目录。
- [第三方组件与来源](THIRD_PARTY.md)　模型、词典和依赖保留各自的许可和声明。
