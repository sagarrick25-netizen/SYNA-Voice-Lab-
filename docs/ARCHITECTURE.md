# Architecture

## Boundaries

The app is an Android client with Kotlin-only handwritten application logic. Android-specific APIs remain under `core/audio`, `core/storage`, and `app`; domain models and text processing do not depend on Android.

```text
Compose UI
  └─ MainViewModel (StateFlow, coroutines)
      ├─ Domain: requests, model capability checks, text processing
      ├─ Data: Room repositories + DataStore preferences
      ├─ Model package installer: SAF URI → validated ZIP → app-private files
      ├─ Audio: MediaCodec/WAV decode → mono PCM → resample → WAV export
      ├─ TTS adapter: sherpa-onnx OfflineTts → GeneratedAudio
      └─ Playback: Android AudioTrack
```

## Packages

- `domain/model`: manifests, installed models, voice profiles, generation requests/results.
- `domain/usecase`: Unicode-safe text normalization, sentence splitting and pronunciation substitutions.
- `data/db`: Room entities, DAOs and database.
- `data/repository`: persistence mapping and repository API.
- `core/model`: safe model package extraction and validation.
- `core/audio`: audio decode, downmix, resample, PCM WAV and voice sample storage.
- `engine`: sherpa-onnx PocketTTS/ZipVoice adapter. One loaded engine at a time.
- `core/diagnostics`: bounded local diagnostics; never log scripts, voice audio or profile contents.
- `ui`: adaptive Compose screens and state-driven navigation.

## TTS request path

1. Validate non-empty script and selected model.
2. Normalize Unicode to NFC and whitespace; preserve original script.
3. Apply language-scoped custom pronunciation substitutions.
4. Check the requested language against the active model manifest.
5. Load a consented voice profile and normalized reference WAV.
6. For ZipVoice, require the exact transcript of the reference sample.
7. Split the script into bounded sentence batches, then pass reference samples and sample rate through sherpa-onnx `GenerationConfig`.
8. Concatenate local PCM with short inter-batch pauses, play through `AudioTrack`, optionally save history, and export WAV only when the user selects a destination.

No generic phonemizer is imposed on all engines. Text normalization is not a substitute for model-specific tokenization or phonemization.

## Lifecycle and memory

Only one native `OfflineTts` instance is held at a time. Switching or removing the active model releases it first. Inference runs off the main thread. Model load time, inference time, real-time factor, peak memory, thermal impact and battery use still need device measurements.

## Desktop future

A future desktop client should implement platform adapters for file access, audio playback and app lifecycle. Android `Uri`, `AudioTrack`, Room and MediaCodec types must not enter the domain package. Desktop support is not part of the initial Android release.
