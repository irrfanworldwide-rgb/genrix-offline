# Genrix Offline 0.5.0

**Made by Syed Irrfan** · Android 10+ · ARM64

[Download the latest APK](https://github.com/irrfanworldwide-rgb/genrix-offline/releases/latest) · [Build from source](#build-from-source)

<p>
<img src="docs/home.webp" width="30%" alt="Genrix home">
<img src="docs/live05.webp" width="30%" alt="Hugging Face model browser">
<img src="docs/preferences.webp" width="30%" alt="Appearance and quick chat settings">
</p>

Private text and photo chat for Android 10+ on 64-bit ARM phones. Genrix runs GGUF models directly on the CPU with llama.cpp and libmtmd. Speed, memory use and answer quality vary by device and model.

## Get started

1. Open **Releases → Assets** and download the file ending in **.apk**. Install the signed APK. When updating the app, use the same signing certificate and keep app data. Genrix detects the original Qwen3.5 0.8B download and keeps your chats.
2. Open **Models** on first launch, tap the download icon on Home or choose **Settings → Hugging Face models**. You can also tap the model name above a chat.
3. Choose a featured model or search Hugging Face by name, public repository URL or owner/repo. Check the download size and whether photos are supported. You can switch apps during a download. Closing the task or Android process limits may interrupt it. Return to On device to resume. Pause and resume as needed. Genrix verifies each new file with SHA-256.
4. The first model activates automatically. To switch, open **On device** and tap **Use**. Turn on airplane mode and try a chat. For a photo model, tap **+** to choose a local image or use the camera. Download cloud photos first.
5. Use History to revisit or delete conversations. Use the trash icon in Models to remove individual downloads and keep your chats.

| Featured model | Download | Intended use |
| --- | ---: | --- |
| Qwen3.5 0.8B | 738 MB | Text and photos, original model |
| Qwen3 0.6B | 397 MB | Lighter text chat |
| SmolLM2 135M | 105 MB | Very basic English, smallest download |
| SmolLM2 360M | 271 MB | Short English replies |
| Qwen2.5 0.5B | 491 MB | Multilingual text |
| Qwen3.5 2B | 1.95 GB | Text and photos, higher memory use |

## Model compatibility and privacy

Featured revisions and file hashes are pinned in [models.json](app/src/main/assets/models.json). Tap + to explore Trending. Search runs after a short typing pause. Use the author and sort controls, or change GGUF to All models, Vision or Coding (a coder keyword search). The menu switches between Hub and local files, groups variants by type and resets the view. Hub listings include restricted and unsupported models. Vision labels describe Hub metadata, not local compatibility. Open one to check available variants. The picker filters according to reported architecture, file size, naming, and file metadata. Turn on **Compatible with my phone** to filter results. The search list uses the repository’s sample GGUF size and can miss variants. Open a repository with filtering off to check individual downloads. The suggested size is the smaller of 60% of total RAM and 80% of available RAM. CPU core count also informs speed warnings. File size is only an estimate of memory use.

Use **Review → Download anyway** for larger models. There is no fixed 3.5 GB RAM cap. Android may close the app under memory pressure. Downloads still require sufficient free space plus a 64 MB reserve. All parts of a standard numbered GGUF set in the repository root must be present with checksums. Each part is verified before activation. The engine loads the set from its first file. Split weight files do not imply photo support.

 Pick an instruction-tuned model from a trusted publisher and check its license. Some community files lack compatible chat templates or need more memory than the phone can provide. Private, gated and safetensors downloads are unsupported. Photo support requires a compatible Qwen3.5 model with its F16 projector.

Only explicit Hub searches, metadata lookups and model downloads need internet. Search text and requested repository names go to Hugging Face. No login, API key, server inference or telemetry is required. Photos and chats stay in app-private storage outside Android auto-backup. Clearing app data or uninstalling deletes all local conversations and models. Android's external camera and file picker have their own privacy settings.

The app uses up to five recent turns (two with Quick chat enabled in Settings), including the latest photo for compatible models. The vision encoder loads on demand. The context window is at most 3,072 tokens with up to 512 generated tokens per reply. Photos are scaled to 704 pixels on the longest side. Small text, factual details and Hinglish may be inaccurate.

## Verify the download

The SHA-256 checksum of Genrix-Offline-0.5.0.apk is `9f5bf2eb063d08634dc07750d8b3795aa0c723b502675c035898084c70b9ddbc`. No model is bundled. Select a model over Wi-Fi before going offline.

## Build from source

Use Linux x86-64, JDK 17, curl, CMake, Ninja, Android platform 35 and the Android SDK with ANDROID_HOME set. Install the pinned tools in Android Studio or run the following commands with sdkmanager on PATH.

```bash
sdkmanager "platforms;android-35" "build-tools;35.0.0" "build-tools;34.0.0" "ndk;27.0.12077973" "cmake;3.22.1"
bash build-native.sh
bash gradlew :app:assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. To build your own release use `bash gradlew :app:assembleRelease` and sign the unsigned APK with your own Android signing key. The project contains no signing keys. Android requires the same signing certificate for in-place updates.

## Test the native engine and model files

Download the two files listed in ModelPack.java from the [pinned model revision](https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/tree/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0) to a local directory. After running the native build above, run the following on an x86-64 machine with AVX2, JAVA_HOME set and CMake and Ninja on PATH.

```bash
cmake -S native -B build/host -G Ninja -DLLAMA_DIR="$PWD/build/llama.cpp-1.2.0" -DCMAKE_BUILD_TYPE=Release
cmake --build build/host --target genrix -j 3
javac -d build/host app/src/main/java/app/genrix/offline/*.java tests/*.java
java -cp build/host app.genrix.offline.PackTest /path/to/model
java -Djava.library.path=build/host -cp build/host Smoke /path/to/model
```

Run `java -cp build/host app.genrix.offline.ShardTest` for multipart resume, verification and removal. PackTest checks pause, complete partial files, both checksums and a corrupt projector. Smoke prints the generated answers for arithmetic and solid red and blue images, plus a cancellation check. Inspect the responses as sampling can vary.

SwitchTest exercises model switching. Place the SmolLM2 135M and Qwen3 0.6B Q4_K_M downloads in separate folders as model.gguf, then run the following command.

```bash
java -Djava.library.path=build/host -cp build/host SwitchTest /path/to/smol /path/to/qwen3
```

## Dependencies and credits

- [llama.cpp v1.2.0](https://github.com/ggml-org/llama.cpp/tree/v1.2.0) and libmtmd, MIT. See LLAMA-LICENSE.txt.
- [Qwen3.5 0.8B](https://huggingface.co/Qwen/Qwen3.5-0.8B) by Qwen, Apache 2.0. The app downloads Unsloth's Q4_K_M GGUF and matching F16 projector separately. Model weights are excluded from the repository and APK.
- AndroidX, Kotlin and Jetpack Compose.

## Interface

Home opens a new conversation, a photo picker or an editable writing prompt. The Chat tab returns to the current thread. The back arrow returns home. History filters saved conversations by title. Settings remembers dark mode and motion preferences. A new installation defaults to the light theme.

The chat composer supports a direct gallery action and a separate attachment menu for gallery or camera. Tap a sent photo to expand it. Replies support headings, bold emphasis, bullets and monospace code. Copy grabs the original response including Markdown.

The animated sculpture uses a perspective projection of a trefoil curve with shaded cross-sections. It is drawn on the device. Switch off **3D motion** in Settings to keep the sculpture still.

The bundled Plus Jakarta Sans fonts and Lucide icons work offline. The SIL Open Font License and icon license are included in app/src/main/assets.
