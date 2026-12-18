# 随译 · Android 屏幕翻译与离线朗读

[English](./README.md) · **简体中文**

随译可以在当前应用里翻译屏幕文字，或用扬声器浮钮朗读原文。翻译和朗读可以单独开启，各自使用独立的应用名单和触发方式。

适用于 Android 9 及以上的 ARM64 手机。应用包名为 `dev.xt.real`。翻译和语音合成模型由用户按需导入。APK 内置用于识别原文语言的 fastText 小模型。

<p align="center">
  <a href="./docs/screenshots/zh-CN/translate.png"><img src="./docs/screenshots/zh-CN/translate.png" width="32%" alt="翻译页，点选或粘贴英文翻译成简体中文"></a>
  <a href="./docs/screenshots/zh-CN/read-aloud.png"><img src="./docs/screenshots/zh-CN/read-aloud.png" width="32%" alt="语音合成页，使用 Easton 以 1.2 倍速朗读英语"></a>
  <a href="./docs/screenshots/zh-CN/settings.png"><img src="./docs/screenshots/zh-CN/settings.png" width="32%" alt="通用设置中的无障碍服务、主题配色和界面语言"></a>
</p>

<details>
<summary>查看试译结果、发音人和主题配色</summary>

<p align="center">
  <a href="./docs/screenshots/zh-CN/translation-example.png"><img src="./docs/screenshots/zh-CN/translation-example.png" width="32%" alt="试译一句，将英文咖啡邀约译成中文"></a>
  <a href="./docs/screenshots/zh-CN/voices.png"><img src="./docs/screenshots/zh-CN/voices.png" width="32%" alt="英语发音人列表，当前选择 Easton"></a>
  <a href="./docs/screenshots/zh-CN/themes.png"><img src="./docs/screenshots/zh-CN/themes.png" width="32%" alt="六种主题配色预览"></a>
</p>

</details>

## 设置入口

- **翻译**　分别点「翻译应用」和「翻译方式」选择应用与触发方式。
- **语音合成**　点「朗读应用」选择应用。点「朗读方式」可选择「点选朗读」「选中文本朗读」或默认的「点选 + 粘贴」。前两种分别在点扬声器后点选文字、选中文字后点扬声器时朗读。长按和三击不会触发朗读。
- **通用设置**　查看无障碍服务状态，设置主题配色和界面语言。

打开「通用设置 → 界面语言」（Settings → App language），点「简体中文」或「English」即可切换。首次打开时，应用会优先使用系统支持的语言。选择会自动保存，翻译方向和朗读语言包保持不变。

升级时，两项功能沿用原有的应用名单。修改某项功能的名单后，只需重新开启这一项。每个应用只显示为它开启的浮钮，两个名单都勾选的应用可以同时显示两枚浮钮。

## 离线朗读

1. 打开「语音合成」，点顶部的「朗读语言」选择语言包。英语可选 Phonon 31M 或 40M。日语、韩语、法语、德语、西班牙语、葡萄牙语、意大利语、荷兰语、波兰语、瑞典语、挪威语、芬兰语、阿拉伯语、印地语分别使用对应的 40M 模型。无需先安装翻译模型。
2. 点「选择本地文件」，选中对应的 ZIP 包，例如 `Phonon-31M-English.zip`。也可以在系统文件选择器里一次选齐下表对应仓库的四个文件。ZIP 只需放入这四个文件，无需解压。
3. 点「试读一句」→「开始朗读」试听，支持输入或粘贴对应语种的原文。此步骤无需无障碍服务。修改原文、关闭面板或离开页面会停止播放。
4. 在「语音合成 → 朗读应用」选择应用。在「通用设置 → 无障碍服务」开启「随译 · 翻译与朗读」，再回到语音页点「开始朗读」。拖动浮钮可调整高度。
5. 默认方式下，点扬声器浮钮，再点一条消息。也可以先复制，点扬声器后直接点「粘贴」。只有点「粘贴」才会读取剪贴板。朗读使用原文，音频通过当前媒体设备播放。点「停止」或 × 可中止，切换应用或锁屏时也会停止。不会保存语音文件。
6. 点「语音模型」可切换或删除当前语种的模型。导入会在应用的私有目录保留一份副本，确认试读正常后可自行移除下载的 ZIP 以节省空间。应用内的「删除模型」只删除所选模型副本，保留翻译模型和原始下载文件。

### 语速和发音人

- 点「语速」可在 0.5× 到 2.0× 之间调节，每档相差 0.1×。试读和浮钮使用同一倍速，默认 1.0×。
- 语言包自带默认发音人。点「发音人」→「导入音色」可以导入独立的音色 ZIP 包，或选择 [Gradium 官方音色库](https://huggingface.co/gradium/phonon-voices) 中的语种音色文件。音色是额外的声音特征，不能替代对应语言的推理模型。
- `Phonon-Voices-English.zip` 含 Zoey、Easton、Maeve、Alfie 四个英语音色。`Phonon-Voices-All.zip` 含 15 种语言的 34 个音色，包含前述四个英语音色。支持的 153 个官方语种音色及 SHA-256 见 `app/src/main/assets/phonon-speakers.tsv`，来自 [Gradium Phonon Voices](https://huggingface.co/gradium/phonon-voices/tree/48cc4f312168a83651a71485b58640f09ad4bc36)，Apache 2.0。APK 不含额外音色文件。
- 选择发音人或调整语速后可先试听。点「完成」保存，点 × 放弃本次改动。发音人按语种分别记录，两个英语模型可以共用英语音色。

### 模型版本

下表以英语为例。其他语种可在「朗读语言」里选中相应语言，再点「查看模型文件」访问 Gradium 官方页面。40M 采用 9 层 Transformer，31M 采用 6 层，具体听感和响应速度因设备、音色与文本而异。

| 英语模型 | 导入后占用 | 许可及下载 |
| --- | --- | --- |
| Phonon 31M | 约 62 MiB | [官方文件](https://huggingface.co/gradium/phonon-31m-en/tree/0a1604157a6c659480e779361a61f809451d0d49) · Apache 2.0 |
| Phonon 40M | 约 72 MiB | [官方文件](https://huggingface.co/gradium/phonon-40m-en/tree/7f272ab628805f627d4551034d9b7be3555723e9) · CC BY-NC 4.0，需先登录并确认访问条件 |

使用 [Gradium 官方 Android CPU 运行库](https://github.com/gradium-ai/xn-ptts/tree/0fbffa0444ec0b55190dc26397d476887fa16227/android) 的原生格式，包含 `config.json`、`tokenizer.json`、`model.q8.gguf` 和 `default-voice.safetensors`。Arm Compute Flow 的拆分包不兼容。导入时会对照 `assets/phonon-models.txt` 中的固定版本校验 JSON 的 Git 对象 ID 和两个大文件的 SHA-256。语音使用本地 24 kHz 单声道流式播放，空闲一分钟后释放语音模型。

## 翻译方式

- **仅手动**　点悬浮按钮，再点要翻译的消息。也可以长按或三击消息。点选支持历史消息和左右两侧气泡。
- **选中文本翻译**　选中一段可见的非输入框文字，再点右侧双气泡按钮。旧版的自动模式升级后使用此模式。
- **点选 + 粘贴**　点浮钮后，直接点消息就翻译那条消息，有可读取的选区时优先翻译该消息的选区。也可以事先复制文字，点浮钮后直接点「粘贴」。点粘贴会立即退出点选，译文显示在原浮窗里。长按复制不会发起翻译。

在「翻译」页点「翻译方式」，选中所需方式后点「完成」。三种方式都可以拖动双气泡按钮调整高度。新消息不会触发翻译。关闭面板不会保存未确认的选择。

## 其他功能

- **主题配色**　在「通用设置」点「主题配色」，可预览海岸蓝、鸢尾紫、蔷薇粉、琥珀橙、松石青和石墨灰。点「完成」后，首页、试译面板、浮钮和译文浮窗会一起换色。
- **试译一句**　输入或粘贴原文后点「翻译」，在同一面板查看和复制译文。修改原文会取消未完成的翻译并清空旧结果。
- **多个应用**　在「翻译应用」中按名称或包名搜索，勾选应用后可点「已选」核对名单。点「完成」保存。更改名单后请重新开始翻译。随译只处理当前前台的已选应用，切换应用时清空译文。
- **原文语言识别**　点击首页原文语言。只勾一种时固定源语言，勾选多种时在候选语言中识别，也可以点「自动识别全部支持的语言」。只有你发起翻译后才会识别语言。极短句、混合语言、专名和简繁体可能误判。fastText 不区分简繁体，需指定书写变体时请单选。模型支持 33 种语言和书写变体。
- **系统选词菜单**　若应用支持 Android 系统选词菜单，选中文字后也可在菜单或「更多」里点「随译」。此入口只处理你主动传入的片段，无需开启无障碍服务，不会替换原文。应用自绘菜单可能不提供该入口，也可能不向无障碍服务公开选区。

## 在微信里翻译一条消息

使用同一签名升级时请直接覆盖安装，保留已导入的模型。在「翻译 → 翻译应用」中勾选微信，在「翻译方式」选择「仅手动」，确认无障碍服务已开启，再开始翻译。已启动时可直接回到微信。

- **点选**。点屏幕右侧的双气泡按钮，再点消息文字中央。选择层只接收下一次点按，点顶部提示可取消，10 秒后自动关闭。
- **长按**。长按一条文字消息。如果微信弹出操作菜单，随译不会代你关闭菜单。
- **三击**。在 0.8 秒内快速连点同一条消息三次。若微信自行处理双击或长按，可能收不到完整事件，建议改用点选。

手动翻译支持历史消息和左右两侧气泡。点在文字边缘时，随译会检查附近 8 dp 内是否只有一个候选。两条消息之间的空隙可能无法判断，请尽量点文字中央。如果看不到浮钮，请检查已启动翻译、所选应用和模式，必要时在系统中重新开启随译无障碍服务。

### 微信选中了文字但随译读不到

微信 8.0.81 在一台 Android API 37 手机上显示了选区手柄和菜单，但多次向无障碍服务返回大小为 0、没有子节点的窗口。此时无法从坐标还原原文。手动操作遇到空窗口时，随译会在 150 毫秒后重试一次。

在「点选 + 粘贴」模式下，可在微信长按消息、调整选区、点「复制」，再点双气泡按钮 →「粘贴」。其他模式读不到文字时也会提供「粘贴」。进度和译文在原浮窗里显示，微信保持在前台。点 × 收起浮窗。只有点「粘贴」才读取一次剪贴板，不在后台监听，跳过标记为敏感的内容。原文超过 2000 个 UTF-16 代码单元时请分段复制。

## 安装和使用

1. 将 `dist/XtReal-0.3.0-arm64.apk` 传到手机并安装。预览版使用本机 Android 测试签名，已关闭调试。无需给应用联网、读取所有文件或普通悬浮窗权限。
2. 用手机浏览器前往 [VoxNexus 模型页](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF)，登录并自行审阅访问条件。取得访问权后，在 [Files](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF/tree/main) 下载 `VoxNexus-MT-0.6B-Q4_0.gguf`，约 346 MiB。APK 不含翻译模型。
3. 打开随译，点「导入离线模型」→「选择文件」，选中手机里的 GGUF。请另外留出约 400 MB 空间用于私有副本。导入时按模型卡公布的 SHA-256 校验，失败会保留原有模型。
4. 点「试译一句」检查本机推理。可直接使用英语示例。第一次加载通常更慢，这一步无需无障碍权限。
5. 点「翻译 → 翻译应用」，勾选愿意让随译读取的应用。点「通用设置 → 无障碍服务」，阅读用途说明后在系统设置中手动开启「随译 · 翻译与朗读」。回到「翻译」，点「开始翻译」，确认后进入聊天。
6. 拖动标题调整浮窗高度，长译文可上下滚动。点 × 隐藏当前译文，回随译首页可暂停整个服务的翻译功能。

## 隐私与识别范围

- 随译允许系统截图和录屏。浮钮、点选层、译文浮窗、试译和试读面板都可能出现在截图、录屏或共享画面中。分享前请检查是否含有私人内容。
- 屏幕翻译服务启动后只订阅所选应用的窗口、内容变化和滚动事件，并按模式订阅选区变化、点击及长按事件。三种模式都只在用户触发时获取要翻译的文字。服务通过包名和活动窗口限制读取范围，所选应用的其他页面也可能出现符合条件的文字。
- 屏幕读取仅处理暴露给无障碍的可见文本。跳过密码、输入框、隐藏节点以及系统标记为敏感的节点。手动粘贴和系统选词菜单只处理用户主动提供的片段。聊天内容短暂保存在内存中，不保存到文件，不写入日志，不上传。切换应用、锁屏或暂停会撤下浮窗并清空任务。没有截图、OCR、通知读取、自动发送或点击功能。
- 自绘、受保护或把整段聊天合并成一个节点的页面可能无法识别。单次最多处理 2000 个 UTF-16 代码单元，模型也有独立的 token 上限。两分钟空闲后释放模型，实际延迟受设备和消息长度影响。

## 构建与测试

仓库附带的 ARM64 语音推理库 `libptts_ffi.so` 来自 [Gradium xn-ptts 0.9.0](https://github.com/gradium-ai/xn-ptts/tree/0fbffa0444ec0b55190dc26397d476887fa16227)，MIT 许可见 `app/src/main/assets/Phonon-MIT.txt`。使用 Rust 1.97.1、NDK 28.2.13676358 和通用 ARM64 指令集构建，支持 16 KiB 页面。需要重编时，在仓库目录用 PowerShell 运行 `./Build-Phonon.ps1`，然后再构建 APK。该步骤不下载语音模型。

当前 Windows 工作区已在 `.local` 下准备本地构建工具。用 PowerShell 执行 `./Build-Preview.ps1` 可运行测试、Lint、构建并复制 APK 到 `dist`。其他电脑需安装 JDK 17、Android SDK Platform 35、Build Tools 35.0.0、NDK 28.2.13676358 和 CMake 3.22.1，设置 `ANDROID_HOME` 或在 Android Studio 打开项目。Gradle Wrapper 使用 8.11.1。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assemblePreview
```

产物在 `app/build/outputs/apk/preview/app-preview.apk`。正式发布应使用自己的签名，并检查目标应用商店对无障碍服务的披露、授权和用途要求。保留原签名才能直接覆盖安装同包名版本。

原签名不可用时，可用 Gradle 任务 `assembleDebug` 构建「随译调试版」并排测试。产物为 `app/build/outputs/apk/debug/app-debug.apk`，包名为 `dev.xt.real.debug`。模型、设置和无障碍授权与原版相互独立。建议先暂停旧版翻译，以免两个浮钮重叠。调试版仅供开发使用。

本机手机调试可用 `.\.local\sdk\platform-tools\adb.exe devices -l` 查看连接。需要数据线、手机解锁、USB 调试和手机端对本机的授权。只有设备状态为 `device` 且只有一部目标手机时才执行下面的命令。

```powershell
.\.local\sdk\platform-tools\adb.exe install -r .\dist\XtReal-0.3.0-arm64.apk
.\.local\sdk\platform-tools\adb.exe shell am start -n dev.xt.real/.MainActivity
```

测试覆盖三种翻译方式、主题预览和保存、试译与复制、应用搜索和多选、旧配置迁移、新消息不触发翻译、切换应用、敏感节点、长按菜单、三击、浮钮点选、选区、原浮窗粘贴、文件校验与原子替换。服务测试在 Robolectric 的 Android 9 和 Android 15 环境中用记录请求的替身验证，不执行 ARM64 推理。真实译文、延迟和目标聊天应用的节点结构仍要用手机和授权模型检查。

## 模型与原生库

- 自动识别使用 [fastText v0.9.2](https://github.com/facebookresearch/fastText/tree/v0.9.2) 和 [lid.176.ftz](https://fasttext.cc/docs/en/language-identification.html)。识别模型随 APK 原样分发，约 916 KiB，适用 [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)，SHA-256 为 `8f3472cfe8738a7b6099e8e999c3cbfae0dcd15696aac7d7738a8039db603e83`。识别在本机完成，VoxNexus 翻译模型仍需单独导入。归属及许可见 `assets/language-model.txt`、`assets/fastText-MIT.txt`。
- [模型卡及许可](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF)列出了访问条件、VoxNexus MT Community License 1.0 与 Gemma 条款。商用前请按自己的情况核对登记与许可要求。导入文件的 SHA-256 为 `8e5bb02399d158d5d4ddf0f9a705115b60d8c2af4f301de43d2bcea7e2b9cd97`。
- [voxnexus-mt.cpp v0.1.3](https://github.com/VoxNexusAI/voxnexus-mt.cpp/releases/tag/v0.1.3) 的 Android ARM64 预编译归档 SHA-256 为 `730957ec677ef5cd924a8b6421c73b41aec3ee2fa955d5111608aff4533a3029`。项目保留其 C 头文件、运行库和 7 个动态 CPU 后端，省略命令行、通用工具及量化工具。第三方声明在 `app/src/main/assets`，也可从「隐私与许可」打开。
- Java 服务调用 `Engine` 的单线程工作队列，JNI 通过 `voxnexus_mt_translate_stream` 传入原文及 FLORES 语言代码，增量返回标准 UTF-8。原生库通过 `nativeLibraryDir` 加载 CPU 模块，因此打包时启用了原生库解压。
