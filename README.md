# SYNA Voice Lab

A Kotlin-native, offline-first Android workstation for consent-based, reference-audio voice cloning. Android phones and tablets are the first target. The UI and domain boundaries are designed so a future desktop client can reuse platform-independent logic without leaking Android APIs into the domain layer.

> **Current implementation status:** early foundation. The Compose UI, local model package contract, and sherpa-onnx inference adapter are being implemented. No model weights are bundled. The first Gradle build fetches the official sherpa-onnx 2.0.4 Android runtime AAR and verifies its published SHA-256; this is a code/runtime dependency, not a model download. Real voice cloning is only available after importing a compatible model package and a voice sample you own or are authorized to use. Do not treat the concept image as a capability or model-compatibility specification.

## Non-negotiable implementation constraints

- Kotlin is the primary and only handwritten application/business-logic language.
- Native Android UI: Jetpack Compose + Material 3. No web UI, CSS, Python backend, Python runtime, Python training scripts, or Python dependencies.
- Local inference only. No mandatory account, cloud TTS, or automatic upload of audio, scripts, profiles, or embeddings.
- Model files are imported explicitly by the user and stored in app-private storage. No silent model downloads.
- Voice profiles require an explicit consent/authorization confirmation.
- No impersonation or deceptive identity workflows.
- Do not claim a language is supported unless the selected model manifest and verified model documentation both support it.

## Model integration

The first adapter targets sherpa-onnx `OfflineTts`:

- PocketTTS: reference audio is required; a reference transcript is not required. This phase ships and tests the English INT8 package only. Upstream lists additional languages, but they are not enabled here.
- ZipVoice: reference audio and its matching transcript are both required. Upstream model weights are marked CC-BY-NC; commercial use needs separate license clearance.

The engine API accepts `GenerationConfig.referenceAudio`, `referenceSampleRate`, and optional `referenceText`. English PocketTTS uses the official example values `numSteps = 5`, `temperature = 0.7`, and `chunk_size = 15`, with a configurable CPU thread count (default 2). See `docs/MODEL_SETUP.md`, `docs/MODEL_LICENSE_REPORT.md`, and `docs/DEVICE_TEST_PLAN_OPPO_K14X.md` before installing a model. The initial candidate models do not establish Hindi, Bengali, or Tamil support; those languages remain unavailable until a compatible reference-conditioned model is evaluated and packaged.

Prepare the English package locally with the shell-only script; it verifies the official archive SHA-256 and writes per-file checksums into `syna-model.json`:

```bash
sh scripts/prepare-pockettts-model.sh
```

The generated `models/syna-pockettts-english.zip` and all model weights are excluded from Git.

## Build

Requirements: Android Studio with Android SDK Platform 36, JDK 17, Gradle wrapper, Android NDK/native ABI support as required by the selected sherpa-onnx artifact.

```bash
./gradlew clean test lint assembleDebug
```

The debug APK, when the Android toolchain is installed and the build succeeds, is at `app/build/outputs/apk/debug/app-debug.apk`.

## Security and data

Voice data is sensitive. The app stores model files, samples, profiles, generated audio, and history in app-private storage. Exports are user initiated. Logs must not include raw audio, transcripts, or private profile content. Delete operations should remove derived artifacts associated with a profile as well as the profile record.

See `docs/PRIVACY.md`, `docs/ARCHITECTURE.md`, `docs/OFFLINE_MODE.md`, and `docs/DEVICE_COMPATIBILITY.md`.
