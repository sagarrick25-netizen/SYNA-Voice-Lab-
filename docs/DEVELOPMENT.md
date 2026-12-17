# Development status and build instructions

## Local build prerequisites

- JDK 17
- Android SDK Platform 36
- Android Build Tools 36.0.0
- Android NDK `27.2.12479018`
- CMake `3.22.1`
- Gradle 8.13 launcher (`./gradlew`, checksum-pinned bootstrap)
- Network access for Gradle/Maven dependencies and the checksum-pinned
  sherpa-onnx 2.0.4 AAR and MNN 3.6.1 ARM64 libraries on first build

Run:

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

The `gradlew` launcher downloads and SHA-256 verifies Gradle 8.13 when the
standard wrapper JAR is absent. Android SDK installation remains the developer's
responsibility.

## Current scope

Implemented in the repository (hybrid update pending fresh CI/device run):

- Kotlin/Compose adaptive navigation and existing dark/cyan styling.
- Manual language selector (`PocketTTS — English`, `DhVaani — Hindi / Bengali
  (Experimental)`, `Hinglish — Experimental`), engine indicator, language/
  engine-scoped voice selector and profiles, explicit Hinglish opt-in warning.
- Core screens, local Room v2/DataStore persistence, model ZIP preview/import
  validation, voice sample import and 24 kHz mono PCM16 normalization,
  WAV/MediaCodec decoding, WAV export, local diagnostics and privacy defaults.
- Common `TtsEngine` abstraction; sherpa-onnx PocketTTS/ZipVoice adapter;
  DhVaani MNN JNI backend (`app/src/main/cpp/`) with ARM64-only packaging;
  `VoiceCloningEngine` single-engine mutex orchestrator with cancellation and
  unhealthy/OOM recovery.
- Pinned model/runtime checksums, exact DhVaani total bytes, mandatory root
  `syna-model.json` package manifest, optional `model.json` conversion-metadata
  validation, v1.0 rejection, 512 MB free-storage install gate.
- DhVaani-specific memory planning estimates, low-memory default, 2-thread
  default, 8 steps default, bounded chunking, manual unload and
  `onTrimMemory` unload (no `android:largeHeap`).
- JVM tests for routing, package contracts, memory policy/estimates, Unicode
  normalization, pronunciation rules and chunking.
- Docs/licensing (`README.md`, `MODEL_LICENSES.md`, `THIRD_PARTY_NOTICES.md`)
  and benchmark datasets/protocol.
- GitHub Actions CI covering Kotlin compile, unit tests, lint, native C++
  compile, ARM64 ABI/packaging verification, dependency check and debug APK.

Not yet verified after the hybrid changes:

- Fresh local or CI Gradle test/lint/APK/native build result.
- Installation/launch on the target OPPO K14x 5G (Android 15, 4 GB RAM) and
  physical DhVaani load, Hindi/Bengali/Hinglish inference.
- Actual Android memory/thermal/battery numbers and listening quality.
- Microphone recording and instrumentation tests on device.
- DhVaani upstream/conversion revision alignment and legal review.

## Release gate

Do not call the app production-ready or claim Hindi/Bengali/Hinglish support
until the CI build succeeds, a compatible DhVaani package is verified on physical
devices with permission to use the weights, the non-commercial license is
respected, audio quality is listened to, stable memory/thermal behavior is
measured, and model licenses are reviewed. Never commit weights, ZIPs, voice
samples, build outputs, downloads or secrets.
