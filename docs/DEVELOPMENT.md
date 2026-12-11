# Development status and build instructions

## Local build prerequisites

- JDK 17
- Android Studio / Android SDK Platform 36
- Android Build Tools 36.0.0
- Gradle 8.13
- Network access for Gradle/Maven dependencies and the checksum-pinned sherpa-onnx Android runtime AAR on first build

Run:

```bash
./gradlew clean
./gradlew test
./gradlew lint
./gradlew assembleDebug
```

The `gradlew` launcher bootstraps the pinned Gradle distribution and verifies its official SHA-256 checksum. Android SDK installation remains the developer's responsibility.

## Current scope

Implemented in this foundation: Kotlin/Compose adaptive navigation, core screens, local Room/DataStore persistence, model ZIP import validation, voice sample import and normalization, WAV/MediaCodec decoding, sherpa-onnx PocketTTS/ZipVoice adapter, WAV export, local diagnostics, and privacy-oriented defaults.

Not yet acceptance-tested here: full Android Gradle build, installation on a physical device, native ONNX model load, reference-conditioned generation with real model weights, output listening/quality, memory/thermal benchmarks, microphone recording, localization, and release signing.

## Release gate

Do not call the app production-ready until a compatible model package passes actual reference-conditioned inference on supported devices, offline tests pass, the model license is reviewed, and Android lint/instrumentation tests are clean.
