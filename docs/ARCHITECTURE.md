# Architecture

## Boundaries

The app is an Android client with Kotlin-only handwritten application logic.
Android-specific APIs remain under `core/audio`, `core/storage`, `core/model`
(installer/preview), `core/diagnostics` and `app`; domain models, routing and
text processing do not depend on Android.

```text
Compose UI (dark/cyan theme)
  └─ MainViewModel (StateFlow, coroutines, progress, cancellation)
      ├─ Domain: manual LanguageRouting, LanguageSupport, requests,
      │          language/engine-specific voice profiles, TextProcessing
      ├─ Data: Room v2 repositories (migration 1→2) + DataStore settings
      ├─ Model package installer: SAF URI → preview → validated ZIP →
      │                            app-private files/models/<id>/
      ├─ Audio: MediaCodec/WAV decode → mono PCM → 24 kHz resample → WAV
      ├─ VoiceCloningEngine orchestrator (TtsEngine abstraction)
      │    ├─ PocketTtsEngine → sherpa-onnx OfflineTts (PocketTTS/ZipVoice)
      │    └─ DhVaaniMnnEngine → DhVaaniNativeBridge JNI
      │                              → libdhvaani.so + libMNN.so + libMNN_Express.so
      ├─ DeviceMemoryGuard / DeviceMemoryPolicy / EngineMemoryEstimator
      └─ Playback: Android AudioTrack
```

## Engine abstraction

`engine/TtsEngine.kt` defines the common contract:

- `initialize()`
- `loadModel(TtsModelLoadRequest)`
- `generate(TtsEngineRequest, onProgress)` → `TtsEngineAudio`
- `unloadModel()`
- `release()`
- `isReady()`
- `getCapabilities()`

Native handles stay private behind each implementation; callers only exchange
immutable Kotlin data and float arrays. Non-thread-safe native engines are
serialized with Kotlin `Mutex` inside each adapter and by the orchestrator.
`VoiceCloningEngine` holds one active model at a time, releases the old engine
before loading another, validates pinned file checksums before load, applies
engine-specific memory estimates, recovers from unhealthy/out-of-memory
generations, and exposes load status.

DhVaani uses the Android NDK/C++17 MNN 3.6.1 `Module` API through
`app/src/main/cpp/dhvaani.cpp` and `dhvaani_jni.cpp` (`libdhvaani.so`). JNI never
exposes raw pointers to Kotlin; all allocations are freed on destroy and
`ModuleResetGuard` resets loaded modules after low-memory mode. No C++ exception
crosses JNI; errors return readable Kotlin exceptions.

## Packages

- `domain/model`: manifests, installed models, voice profiles, requests,
  `LanguageSupport`, `LanguageRouting` (routes, labels, transcript rules).
- `domain/usecase`: Unicode-safe normalization, sentence/chunk splitting and
  pronunciation substitutions.
- `data/db`: Room entities, DAOs and database (`MIGRATION_1_2` adds engine,
  model version and validation state to voice profiles).
- `data/repository`: persistence mapping and repository API.
- `core/model`: contract, `DhvaaniModelSpec` pinned metadata, safe ZIP
  extraction, installer and preview.
- `core/audio`: decode, downmix, resample, PCM WAV, voice sample storage.
- `engine`: common TTS contract, PocketTTS adapter, DhVaani MNN adapter/JNI
  bridge, memory guard/policy/estimator.
- `core/diagnostics`: bounded local diagnostics; never log scripts, voice audio
  or profile contents.
- `ui`: adaptive Compose screens and state-driven navigation.

## TTS request path

1. Validate non-empty script, thread count, step count and selected model.
2. Normalize Unicode to NFC and collapse whitespace (preserve original script
   in history).
3. Apply enabled language-scoped pronunciation rules for the selected route
   in a single left-to-right longest-match pass with no cascades.
4. Validate the engine/language pairing (English → PocketTTS; Hindi/Bengali →
   DhVaani; Hinglish → DhVaani only with explicit opt-in). Never silently fall
   back to another engine.
5. Select a language/engine-compatible consent-confirmed voice profile and
   normalized 24 kHz mono PCM16 reference WAV.
6. For DhVaani/Hinglish require 3–10 s reference audio and the exact non-empty
   transcript. PocketTTS retains the existing 3–30 s import rule and rejects
   >10 s at generation.
7. Split text into bounded (~240-char) chunks; load the single required engine
   lazily under the orchestrator mutex; check memory headroom.
8. Synthesize each chunk, assemble PCM, play through `AudioTrack`, optionally
   save history, and export WAV only when the user chooses a destination.

No generic phonemizer is imposed on all engines. Text normalization is not a
substitute for model-specific tokenization or phonemization. Reference
conditioning is not training.

## Lifecycle and memory

Only one engine/model is loaded at a time. Switching, removing the active model,
explicit Unload, cancellation cleanup or `SynaApplication.onTrimMemory` releases
the native engine. Inference runs off the main thread. `DeviceMemoryPolicy`
produces pure-testable warnings; `EngineMemoryEstimator` uses published upstream
Linux x86 planning numbers for DhVaani (~1433 MB default / ~1154 MB
`lowMemory=true` peak RSS for a 4 s utterance) rather than the generic model-size
estimate. These are not Android measurements; actual device memory, thermal and
battery behavior are unverified until the physical test in
`DEVICE_TEST_PLAN_OPPO_K14X.md` is run.

## Desktop future

A future desktop client should implement platform adapters for file access,
audio playback and app lifecycle. Android `Uri`, `AudioTrack`, Room, MediaCodec
and `Context` types must not enter the domain package. Desktop support is not
part of the initial Android release.
