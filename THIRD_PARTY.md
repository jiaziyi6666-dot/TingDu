# 资源与依赖

- [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) 与 [Kokoro ONNX](https://github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0) 提供本地合成语音。桌面端用 FP32，Android 用 INT8。模型额外输出已有的时长向量，用于逐词高亮。保留原权重，提取 af_heart 和 am_michael 两种声音。见 [Apache 2.0](notice/Apache-2.0.txt) 和 [导出工具许可](notice/Kokoro-ONNX.txt)。
- Android 词典基于 [CMUdict](https://github.com/cmusphinx/cmudict)，转换为音标后做了补充和调整。[版权声明](notice/CMUdict.txt)
- [ONNX Runtime](https://github.com/microsoft/onnxruntime) 用于离线推理。[许可](notice/ONNX-Runtime.txt) 和 [第三方声明](notice/ONNX-Notices.txt)
- Windows 界面使用 [WebView2 SDK](https://www.nuget.org/packages/Microsoft.Web.WebView2/1.0.2903.40)。更多组件说明见 [Windows 清单](desktop/Windows-components.txt)、[许可目录](licenses) 和 Windows 包内的 `appdata/runtime`。
- Windows 导入朗读功能需要用户另行安装 [eSpeak NG](https://github.com/espeak-ng/espeak-ng) 和 [FFmpeg](https://ffmpeg.org/)。安装工具从 PyPI 获取 [espeakng-loader 0.2.4](https://pypi.org/project/espeakng-loader/0.2.4/) 和 [imageio-ffmpeg 0.6.0](https://pypi.org/project/imageio-ffmpeg/0.6.0/)，校验 SHA-256 后在应用目录中解包。FFmpeg 以单独进程运行。

本仓库及发行包中的第三方资源各自适用其许可。上列许可不代表对整个项目、课程或全部录音的统一授权。
