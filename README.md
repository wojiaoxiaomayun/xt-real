# XtReal (随译) · Offline screen translation and text-to-speech for Android

**English** · [简体中文](./README.zh-CN.md)

Translate a message or listen to the original text without leaving the app you're using. Tap the translation bubble or the speaker, then choose the text. You can also copy a passage and tap **Paste**. Everything runs on your phone.

XtReal supports **ARM64 phones running Android 9 or later**. Translation and speech work independently. Import the models you need, then choose which apps can show each floating button. The APK includes a small fastText language detector. Translation models, speech models and additional voices are separate downloads.

<p align="center">
  <a href="./docs/screenshots/en/translate.png"><img src="./docs/screenshots/en/translate.png" width="32%" alt="Translate English to Simplified Chinese by tapping or pasting text"></a>
  <a href="./docs/screenshots/en/read-aloud.png"><img src="./docs/screenshots/en/read-aloud.png" width="32%" alt="Read English aloud with the Easton voice at 1.2× speed"></a>
  <a href="./docs/screenshots/en/settings.png"><img src="./docs/screenshots/en/settings.png" width="32%" alt="Settings for accessibility, color theme and app language"></a>
</p>

<details>
<summary>See a sample translation, available voices and color themes</summary>

<p align="center">
  <a href="./docs/screenshots/en/translation-example.png"><img src="./docs/screenshots/en/translation-example.png" width="32%" alt="Sample translation of a coffee invitation from English to Chinese"></a>
  <a href="./docs/screenshots/en/voices.png"><img src="./docs/screenshots/en/voices.png" width="32%" alt="English voice picker with Easton selected"></a>
  <a href="./docs/screenshots/en/themes.png"><img src="./docs/screenshots/en/themes.png" width="32%" alt="Six color themes with Rose selected"></a>
</p>

</details>

## Quick start

1. Install the preview APK (`dist/XtReal-0.3.0-arm64.apk`, package `dev.xt.real`). To build it from source, see [Build and test](#build-and-test).
2. Choose [Translation](#translation) or [Text-to-speech](#text-to-speech), import a model and try a sample. Both sample panels work without accessibility access.
3. To use a floating button, choose the apps where you want it to appear. Open **Settings → Accessibility service** (通用设置 → 无障碍服务), review the disclosure and enable **XtReal · Translate and read aloud** (随译 · 翻译与朗读) in Android settings.
4. Return to the feature tab, tap **Start** and confirm. Drag a floating button up or down to reposition it. You can pause either feature from its tab.

Open **Settings → App language** (通用设置 → 界面语言) and tap **English** or **简体中文**. The app initially uses your device language when supported. Your choice is saved separately from the translation direction and the reading language.

| Tab | What you can change |
| --- | --- |
| Translate (翻译) | Source and target languages, model, apps (翻译应用) and translation mode (翻译方式) |
| Read aloud (语音合成) | Language pack, voice, speed, apps (朗读应用) and reading mode (朗读方式) |
| Settings (通用设置) | Accessibility service (无障碍服务), color theme (主题配色) and app language (界面语言) |

Each feature has its own app list. Search by name or package ID, check **Selected** (已选) and tap **Done** (完成). Changing a list pauses only that feature. Apps on both lists can show both buttons. When upgrading from a version with a shared list, both features inherit your previous choices.

## Translation

### Import the translation model

1. Open the [VoxNexus model card](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF) in a browser. Sign in and review the access terms. Once you have access, download `VoxNexus-MT-0.6B-Q4_0.gguf` (about 346 MiB) from [Files](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF/tree/main).
2. On the **Translate** tab, tap **Import translation model → Choose file** (导入离线模型 → 选择文件). Allow about 400 MB of extra space for the private copy. XtReal checks the SHA-256 digest before replacing an installed model.
3. Open **Try translation** (试译一句), use the English sample or enter your own text, then tap **Translate** (翻译). The first request loads the model and may take longer. You can copy the result in the same panel. Editing the input cancels a pending request and clears the previous result.

Tap the source language to pick one language, limit detection to several candidates or enable detection across all supported languages. Detection runs only when you request a translation. The app offers 33 language and script choices. Short messages, mixed languages and names can confuse detection. Select Simplified or Traditional Chinese explicitly when the distinction matters.

### Choose a translation mode

Open **Translation mode** (翻译方式), choose a mode and tap **Done** (完成). Closing the sheet discards unconfirmed changes. New messages never trigger a translation.

| Mode | How to use it |
| --- | --- |
| Manual (仅手动) | Tap the translation bubble, then tap a message. You can also long-press or triple-tap the message. |
| Translate selection (选中文本翻译) | Select visible text outside an input field, then tap the translation bubble. Older automatic modes migrate to this mode. |
| Tap or paste (点选 + 粘贴) | Tap the bubble, then tap a message or choose **Paste** (粘贴). A readable selection in that message takes priority. Paste exits picking immediately and shows the result in the same overlay. |

Drag the title bar to move the result, scroll through long translations and tap **×** to dismiss it. In apps that support Android's text selection menu, you can also select text and choose **XtReal** (随译) under **More**. That action receives only the selected passage, leaves the original text unchanged and works without the accessibility service.

### Using WeChat

Add WeChat to **Translation apps** (翻译应用) and start translation. In Manual mode, tap the floating bubble and aim for the middle of the message. This works with older messages on either side of the conversation. The picker accepts one tap and closes after 10 seconds. Tap the prompt to cancel.

A triple-tap requires three taps on the same message within 0.8 seconds. WeChat may consume gestures or open its own menu on a long press. If that happens, use the floating button. Near a text boundary, XtReal accepts a nearby candidate within 8 dp only when the match is unambiguous.

**If a visible selection returns no text**, use **Tap or paste**. Long-press the message, adjust the selection, copy it, tap the translation bubble and choose **Paste**. Other modes also offer Paste when reading fails. The progress indicator and result stay in the original overlay.

During testing on Android API 37, WeChat 8.0.81 sometimes exposed an empty, zero-size accessibility window even while selection handles were visible. XtReal retries once after 150 ms. If the window stays empty, coordinates alone cannot recover the text.

## Text-to-speech

### Choose a language pack

On the **Read aloud** tab, tap **Reading language** (朗读语言). English supports two models. To find files for another language, select it and tap **View model files** (查看模型文件).

| English model | Installed size | Download and license |
| --- | --- | --- |
| Phonon 31M | About 62 MiB | [Model files](https://huggingface.co/gradium/phonon-31m-en/tree/0a1604157a6c659480e779361a61f809451d0d49) · Apache 2.0 |
| Phonon 40M | About 72 MiB | [Model files](https://huggingface.co/gradium/phonon-40m-en/tree/7f272ab628805f627d4551034d9b7be3555723e9) · CC BY-NC 4.0 · Sign in and accept the access terms |

Phonon 31M has six Transformer layers and 40M has nine. Sound and latency depend on the device, voice and text. Separate 40M packs are available for Arabic, Dutch, Finnish, French, German, Hindi, Italian, Japanese, Korean, Norwegian, Polish, Portuguese, Spanish and Swedish.

Use the native [Gradium Android CPU runtime](https://github.com/gradium-ai/xn-ptts/tree/0fbffa0444ec0b55190dc26397d476887fa16227/android) format. The split Arm Compute Flow package is incompatible.

1. Tap **Choose local files** (选择本地文件). Select `config.json`, `tokenizer.json`, `model.q8.gguf` and `default-voice.safetensors` together, or import a ZIP containing those four files, such as `Phonon-31M-English.zip`.
2. Open **Try reading** (试读一句) and tap **Start reading** (开始朗读). You can enter or paste a sample in the selected language. Editing the sample, closing the panel or leaving the page stops playback.
3. Choose **Reading apps** (朗读应用) and **Reading mode** (朗读方式). After enabling the accessibility service, start reading from the speech tab.

The default **Tap or paste** mode lets you tap the speaker and then tap text or choose **Paste**. **Tap to read** (点选朗读) lets you point to text after tapping the speaker. **Read selection** (选中文本朗读) reads your selection when you tap the speaker. Long presses and triple-taps never start speech.

Audio plays through the current media output. Tap **Stop** (停止) or **×** to end playback. Switching apps or locking the screen also stops it. XtReal streams 24 kHz mono audio and saves no recordings.

Open **Speech model** (语音模型) to switch or delete a model. Once a sample plays correctly, you can remove the downloaded ZIP to save space. Deleting an installed speech model removes only its private copy and leaves the translation model and original download in place.

### Voices and speed

- **Speed** (语速) ranges from 0.5× to 2.0× in 0.1× steps. The default is 1.0×. Samples and floating buttons use the same speed.
- Each language model includes a default voice. Open **Voice → Import voices** (发音人 → 导入音色) to add a ZIP or individual files from the [Gradium voice catalog](https://huggingface.co/gradium/phonon-voices). A voice requires a matching language model.
- `Phonon-Voices-English.zip` contains Zoey, Easton, Maeve and Alfie. `Phonon-Voices-All.zip` contains 34 voices across 15 languages, including those four. The [voice manifest](./app/src/main/assets/phonon-speakers.tsv) lists 153 supported voices and their SHA-256 digests from [Gradium Phonon Voices](https://huggingface.co/gradium/phonon-voices/tree/48cc4f312168a83651a71485b58640f09ad4bc36) under Apache 2.0.
- Tap **Preview** (试听) to listen, **Done** (完成) to save or **×** to discard changes. The app remembers a voice for each language. Both English models share the same voice selection.

## Appearance and privacy

Under **Settings → Color theme** (通用设置 → 主题配色), preview one of six palettes and tap **Done** to apply it to the app, panels and floating buttons.

**Screenshots, screen recordings and screen sharing can include the floating buttons, original text and translations.** Check for private information before sharing.

- The accessibility service monitors window, content and scroll events for selected apps. Depending on the mode, it also listens for selection changes, taps and long presses. It checks the active window and package before reading text in response to your action. Other screens in an allowed app can also expose readable text.
- XtReal skips password fields, editable inputs, hidden nodes and nodes marked sensitive by Android. It reads the clipboard once when you tap **Paste**, skips clips marked sensitive and never monitors the clipboard in the background.
- Chat text stays in memory during processing. XtReal does not log, upload or save messages. It does not capture screenshots, run OCR, read notifications, send messages or tap controls for you. It needs no internet, broad file access or standard overlay permission.
- Custom-drawn or protected screens and conversations exposed as one large node can be difficult to read. Split passages longer than 2,000 UTF-16 code units. The translation model also has a token limit. The app releases the translation model after two idle minutes and the speech model after one.

## Build and test

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0, NDK 28.2.13676358 and CMake 3.22.1. Set `ANDROID_HOME` or open the project in Android Studio. The Gradle wrapper uses version 8.11.1.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assemblePreview
```

The preview APK is at `app/build/outputs/apk/preview/app-preview.apk`. On Windows, [Build-Preview.ps1](./Build-Preview.ps1) runs tests, lint and the preview build, then copies the APK and UI previews into `dist`. It uses the local toolchain under `.local` when available.

The preview build uses a local Android test key with debugging disabled. Keep the same signing key for upgrades that preserve imported models. For distribution, use your own key and review the target store's accessibility disclosure and consent requirements.

To test alongside an existing installation signed with a different key, run `.\gradlew.bat assembleDebug`. The debug build at `app/build/outputs/apk/debug/app-debug.apk` uses `dev.xt.real.debug` and has separate models, settings and accessibility permissions. Pause the other installation to avoid overlapping buttons.

### Install over USB

Unlock the phone, enable USB debugging and authorize the computer. With the local SDK, check that the intended phone is the only connected device listed as `device` before installing the preview build.

```powershell
.\.local\sdk\platform-tools\adb.exe devices -l
.\.local\sdk\platform-tools\adb.exe install -r .\dist\XtReal-0.3.0-arm64.apk
.\.local\sdk\platform-tools\adb.exe shell am start -n dev.xt.real/.MainActivity
```

Robolectric service tests run on Android 9 and 15 with a recording test double. They cover explicit gestures, app switching, selections, sensitive nodes, paste, floating buttons and separate feature settings. Other tests cover model verification and replacement, sample panels, voice and speed controls, themes and migration. Check inference quality, latency and accessibility support in target apps on a real ARM64 phone with the required models.

## Models and native libraries

- Language detection uses [fastText v0.9.2](https://github.com/facebookresearch/fastText/tree/v0.9.2) and the bundled [lid.176.ftz](https://fasttext.cc/docs/en/language-identification.html) model (about 916 KiB, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/)). See the [attribution](./app/src/main/assets/language-model.txt) and [fastText license](./app/src/main/assets/fastText-MIT.txt).
- The [VoxNexus model card](https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF) covers access, the VoxNexus MT Community License 1.0 and Gemma terms. Review registration and license requirements before commercial use.
- The [voxnexus-mt.cpp v0.1.3](https://github.com/VoxNexusAI/voxnexus-mt.cpp/releases/tag/v0.1.3) ARM64 build supplies the C header, runtime and seven CPU backends. The Java worker calls `voxnexus_mt_translate_stream` through JNI with FLORES language codes and receives UTF-8 text incrementally. Native libraries are extracted so the runtime can load CPU modules from `nativeLibraryDir`.
- The bundled `libptts_ffi.so` comes from [Gradium xn-ptts 0.9.0](https://github.com/gradium-ai/xn-ptts/tree/0fbffa0444ec0b55190dc26397d476887fa16227) under the [MIT license](./app/src/main/assets/Phonon-MIT.txt). It was built for generic ARM64 with Rust 1.97.1 and NDK 28.2.13676358, with 16 KiB page support. To rebuild, run [Build-Phonon.ps1](./Build-Phonon.ps1) before building the APK. This step downloads no models.
- The [speech model manifest](./app/src/main/assets/phonon-models.txt) pins the Git object IDs of both JSON files and the SHA-256 digests of the model and default voice. Third-party notices are in [assets](./app/src/main/assets/) and under **Privacy and licenses** (隐私与许可).

| File or archive | SHA-256 |
| --- | --- |
| `lid.176.ftz` | `8f3472cfe8738a7b6099e8e999c3cbfae0dcd15696aac7d7738a8039db603e83` |
| `VoxNexus-MT-0.6B-Q4_0.gguf` | `8e5bb02399d158d5d4ddf0f9a705115b60d8c2af4f301de43d2bcea7e2b9cd97` |
| voxnexus-mt.cpp Android ARM64 archive | `730957ec677ef5cd924a8b6421c73b41aec3ee2fa955d5111608aff4533a3029` |
