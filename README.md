# SYNA Voice Lab

A Kotlin-native, offline-first Android workstation for consent-based,
reference-audio voice synthesis. Android phones and tablets are the first
target. The UI and domain boundaries are kept platform-independent so a future
desktop client can reuse logic without leaking Android APIs into the domain.

> **Implementation status:** the English PocketTTS INT8 path was previously
> built and CI-verified on `main` (`5967208`). The hybrid update adds a
> DhVaani-0.5 MNN backend, manual language routing, per-language voice
> profiles, Hinglish explicit opt-in, memory planning/unload controls, tests,
> docs and CI changes. **The hybrid changes still need a fresh CI run and
> physical-device verification on the target OPPO K14x 5G (4 GB RAM, Android
> 15).** No Android runtime/memory/quality claim is made for DhVaani before
> that test. No model weights are bundled in this repository or APK.

## Language and engine routes

Routing is manual and explicit. The app never guesses a language from the text
and never silently falls back to a different engine.

| UI selector label | Selection | Engine | Reference transcript | Status |
| --- | --- | --- | --- | --- |
| `PocketTTS — English` | English (`en`, `en-US`) | sherpa-onnx PocketTTS INT8 | Not required | Existing English path preserved; logic tested in JVM; physical re-test pending |
| `DhVaani — Hindi / Bengali (Experimental)` | Hindi (`hi`, `hi-IN`) / Bengali (`bn`, `bn-IN`) | Custom JNI + MNN 3.6.1 DhVaani-0.5 | Exact non-empty transcript required | Added; native compile and physical inference not yet verified |
| `Hinglish — Experimental` | `hinglish` explicit opt-in | DhVaani only | Exact non-empty transcript required | Experimental; not natively trained/supported; no auto transliteration |

- Unsupported language requests are rejected with a clear error and are never
  routed to another model.
- Hinglish requires an explicit checkbox opt-in in Voice Lab and inherits
  DhVaani's non-commercial license restriction. It is not presented as model
  ready before opt-in.
- Pronunciations are language-scoped rules applied in one left-to-right pass
  with longest match, no cascading replacements, whole-word boundaries, NFC
  normalization of input/rules/replacements, and support for `en`/`en-US`,
  `hi`/`hi-IN`, `bn`/`bn-IN` variants. See `docs/MODEL_SETUP.md` and
  `app/src/test/java/com/syna/voicelab/domain/TextProcessingTest.kt`.

## Architecture

```text
Compose UI (dark/cyan theme preserved)
  └─ MainViewModel (StateFlow, coroutines, cancellation, progress)
      ├─ Domain: manual LanguageRouting, language/engine-aware profiles,
      │          LanguageSupport, TextProcessing, memory planning policy
      ├─ Data: Room v2 (voice profile engine/version/validation state)
      │        + DataStore settings
      ├─ Model package installer: SAF ZIP → SafeZip → contract → app-private files
      ├─ VoiceCloningEngine (TtsEngine abstraction, Kotlin Mutex, one loaded model)
      │    ├─ PocketTtsEngine → sherpa-onnx OfflineTts (PocketTTS/ZipVoice)
      │    └─ DhVaaniMnnEngine → DhVaaniNativeBridge JNI → libdhvaani.so
      │                              → libMNN.so + libMNN_Express.so (ARM64 CPU)
      ├─ Audio: 24 kHz mono PCM16 normalization, playback, WAV export
      └─ DeviceMemoryGuard/DeviceMemoryPolicy/DhVaani estimates + unload
```

Common `TtsEngine` interface: `initialize`, `loadModel`, `generate`,
`unloadModel`, `release`, `isReady`, `getCapabilities`. Native handles stay
private inside each engine; Kotlin `Mutex` serializes non-thread-safe native
backends. Only one model/engine is loaded at a time; PocketTTS and DhVaani are
never loaded simultaneously. `SynaApplication.onTrimMemory` unloads the native
engine under memory pressure. No `INTERNET` permission and no
`android:largeHeap`.

## Model packages, provenance and storage

No model files, weights, ZIPs, voice samples or generated WAVs are committed.
Users explicitly import packages through the Storage Access Framework; files
are extracted atomically into app-private `files/models/<id>/`. Model Center
shows checksums, license and validation status.

- **PocketTTS English INT8:** official archive SHA-256
  `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`; seven
  files total `198,313,229` bytes. Prepare locally with
  `sh scripts/prepare-pockettts-model.sh`.
- **DhVaani-0.5 MNN v1.1:** pinned conversion revision
  `9ecccbbba2d6269dc083ab1975800de8b0dbe1c1` (v1.0 is rejected because it
  produced silence); six required files total `145,643,949` bytes. The ZIP must
  contain `syna-model.json` at its root; optional `model.json` is pinned
  conversion metadata (SHA-256 checked when present). Prepare locally from a
  verified source directory with `sh scripts/prepare-dhvaani-model.sh <source-dir>`;
  the app never downloads weights.
- **MNN 3.6.1 runtime:** headers and Apache-2.0 license are pinned in
  `app/src/main/cpp/mnn/`; ARM64 libraries are fetched and SHA-256 verified at
  build time or via `sh scripts/fetch-mnn-android.sh`.

Package rules: every ZIP must contain the mandatory `syna-model.json` package
manifest at its root (not inside a nested folder). The installer rejects path
traversal, duplicate entries, unsafe/oversized archives, missing/empty files,
invalid manifests, checksum mismatches and v1.0 DhVaani conversions. Require at least `512 MB` free internal storage before
installing; preview source size/estimated internal bytes/available space first.
PocketTTS and DhVaani checks preserve existing samples/assets and never
overwrite `Best Voice 1.wav` or user assets.

## Reference audio rules

- **PocketTTS (English):** import retains the existing 3–30 s rule; clips over
  10 s are rejected at generation (no silent trimming). Transcript not required.
- **DhVaani / Hinglish:** clean single-speaker audio **3–10 s**, normalized to
  PCM16 24 kHz mono; exact **non-empty transcript** required; blank transcripts
  and clips >10 s are rejected. Reference conditioning is not training and does
  not establish speaker identity across engines or users.
- Voice profiles are language/engine specific with id, name, language, engine,
  reference audio/transcript where required, timestamp, model version and
  validation state.

## Memory and performance

Target: OPPO K14x 5G (MediaTek Dimensity 6300, 4 GB RAM, Android 15, low-RAM).

- Defaults: 2 CPU threads, low-memory mode ON, DhVaani 8 inference steps,
  bounded ~240-character chunks, lazy load at generation, safe unload/cancel.
- DhVaani-specific planning estimates replace the generic size estimate:
  published upstream Linux x86 4 s utterance measurements are ~1433 MB peak RSS
  default and ~1154 MB `lowMemory=true` (~20% less RAM, ~24% slower). These are
  planning estimates only, **not Android measurements**. The 4 GB phone is at
  risk and requires physical measurement; low-memory mode is the recommended
  default. Out-of-memory and native failures unload the engine instead of
  crashing where recoverable.
- PocketTTS keeps the existing generic estimate.
- Benchmark protocol and fixed per-language datasets:
  `docs/BENCHMARKING.md` and `benchmarks/`.

## Licensing — read before distribution

- **DhVaani-0.5 upstream weights are CC-BY-NC-4.0: experimental,
  non-commercial only.** Community repository metadata marked Apache-2.0 does
  not override the upstream weights license. Never bundle DhVaani weights in a
  commercial release.
- PocketTTS archive declares CC-BY-4.0 weights and Apache-2.0 export code;
  preserve archive `LICENSE`/`README.md` and attribution; commercial
  redistribution has not been independently cleared.
- MNN and sherpa-onnx runtimes are Apache-2.0.
- See `MODEL_LICENSES.md` and `THIRD_PARTY_NOTICES.md` for full details,
  attribution and pinned hashes.

## Build and CI

Requirements: JDK 17, Android SDK Platform 36, Build Tools 36.0.0, NDK
`27.2.12479018`, CMake `3.22.1`, ARM64 device/emulator, Gradle 8.13 bootstrap
script (`./gradlew`). First build downloads and SHA-256 verifies the official
sherpa-onnx 2.0.4 AAR and MNN 3.6.1 ARM64 libraries (ignored by Git).

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

GitHub Actions `Android CI` installs JDK 17, Android SDK packages (platform 36,
build-tools 36.0.0, NDK 27.2.12479018, CMake 3.22.1), checks shell-only model
scripts, compiles Kotlin, runs unit tests/lint, compiles native C++, builds the
debug APK, verifies ARM64-only ABI libs (`libdhvaani.so`, `libMNN.so`,
`libMNN_Express.so`, `libc++_shared.so`) and packaging hygiene, and uploads the
debug APK. Model weights, ZIPs, downloads, build folders and secrets are never
committed.

## Documentation

- `docs/ARCHITECTURE.md`
- `docs/DEVELOPMENT.md`
- `docs/MODEL_SETUP.md`
- `docs/MODEL_EVALUATION.md`
- `docs/MODEL_LICENSE_REPORT.md`
- `docs/DEVICE_COMPATIBILITY.md`
- `docs/DEVICE_TEST_PLAN_OPPO_K14X.md`
- `docs/BENCHMARKING.md`
- `docs/OFFLINE_MODE.md`
- `docs/PRIVACY.md`
- `MODEL_LICENSES.md`, `THIRD_PARTY_NOTICES.md`
