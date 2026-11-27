# DroidForce

DroidForce is an Android 10+ offline chat application. Conversations are stored in a local Room database. Inference uses Google's LiteRT-LM Kotlin API on CPU; after the model is installed, chat generation does not make network requests.

## Build

Open the project in Android Studio or run:

```sh
./gradlew :app:assembleDebug
```

## Real-device chat flow test

`ChatGenerationFlowTest` is an instrumented UI integration test. It launches DroidForce,
starts a fresh chat, sends the Urdu Pakistan population question, stops the first response,
then sends the same question again and checks that generation starts and completes without
the “A response is already being generated” error. It uses the real on-device model, so
install the model on each phone before running it. It does not require the model to produce
the zero loop every run; it exercises recovery after stopping generation.

Connect and authorize the phones with USB debugging, then run the test on every connected
device with:

```sh
./gradlew :app:connectedDebugAndroidTest
```

Install the model once in the app on each phone first. The test checks `files/models/` and
fails before opening a chat if the model is missing; it never starts the download flow.
`connectedDebugAndroidTest` installs/updates the debug app and test APKs. Keep the same
package (`com.msusman.droidforce`) and signing key, and do not uninstall DroidForce or clear
its storage between runs: the model is in app-private `files/models/`, which Android deletes
when the app is uninstalled or its data is cleared. You can check a phone before and after a
run with `adb -s DEVICE_SERIAL shell run-as com.msusman.droidforce ls -lh files/models`.

Alternatively, open `ChatGenerationFlowTest` in Android Studio and run the test on the
selected device or devices. Each phone needs enough memory to initialize the model.

The configured Android `minSdk` is 29. LiteRT-LM is pinned in `gradle/libs.versions.toml`; the Kotlin compiler is 2.4.x, which satisfies the Kotlin metadata requirement documented for LiteRT-LM 0.18.x.

## Model artifact

The configured artifact is Google's Gemma 3 1B IT int4 LiteRT-LM file:

- Format: `.litertlm` (not GGUF or MediaPipe `.task`)
- File: `gemma3-1b-it-int4.litertlm`
- Size: 584,417,280 bytes
- SHA-256: `1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be`
- Source revision: `litert-community/Gemma3-1B-IT` at `6d54daa71cfbffba6b2843c08eeb1a27e7430bf0`

The model repository requires the account to accept Google's Gemma terms before downloading. Open **Accept model terms** in the model dialog, sign in to Hugging Face, and accept the terms. Put the token in the ignored, machine-local `local.properties` file at the project root:

```properties
HF_ACCESS_TOKEN=hf_your_replacement_token
```

Gradle reads this property and puts it in the generated app `BuildConfig`; the token is not stored in tracked source. Rebuild and install the app; the model download dialog does not ask for a token. The app sends the configured value only in the HTTPS Bearer authorization header, never in WorkManager input data or application logs.

**The token is included in the APK and can be extracted from it.** This protects the token from accidental source control exposure, but does not make a distributed APK secret. Use a narrow read token and only distribute builds to people you trust. Revoke and replace any token that was committed or otherwise exposed; deleting it from the latest source does not remove it from Git history or old APKs.

The downloader reports a specific 401 or 403 message when the token is invalid, lacks read access, or the Gemma terms have not been accepted. For an independently hosted artifact, update the `defaultModel` manifest in `data/repository/ModelRepositoryImpl.kt` with the HTTPS URL, exact file size, and SHA-256 for the hosted bytes. Do not disable checksum validation.

The model listing reports a 6 GB minimum device memory target. Although the model file is roughly 584 MB, runtime memory also includes weights, KV cache, and the Android process. A 4 GB phone may fail to initialize or may be terminated under memory pressure; the project does not claim reliable support for all 4 GB devices. CPU inference is selected as the compatibility baseline. No conversion is needed when using the verified `.litertlm` artifact.

The UI requests the model only when a new chat or an existing chat is opened without an installed model. Downloads use HTTPS, retain a `.part` file for range-based retry, check the exact size and SHA-256, and only then atomically move the model into app-private `files/models/` storage.

## Architecture

- `domain`: business models, repository interfaces, and use cases
- `data`: Room persistence, model manifest and downloader
- `inference`: LiteRT-LM engine wrapper
- `ui`: Compose screens and ViewModels

The runtime `ConversationConfig` and `initialMessages` APIs apply the model's embedded conversation template. The app does not hand-assemble Gemma special tokens. A single LiteRT-LM engine is reused, while each response gets a conversation reconstructed from persisted turns.

## Optional offline voice models

Voice input and spoken replies use sherpa-onnx on CPU. The first tap on the microphone offers an optional download; declining it leaves text chat available. The pack is about 146 MB to download and needs roughly 230 MB free while installing. It contains int8 multilingual Whisper tiny for Urdu/English transcription and int8 Piper Urdu (Fasih) and English (Lessac) voices for speech output. The installer uses a separate WorkManager pipeline, resumes partial downloads, verifies pinned SHA-256 hashes, and stores model files in app-private `files/voice-models/`. After installation, speech inference works without network access. Microphone access is requested only when recording begins; captured audio is discarded after transcription, while generated reply audio is kept in app cache for playback.
