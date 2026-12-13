# OPPO K14x 5G physical-device test plan

Target: OPPO K14x 5G, MediaTek Dimensity 6300, 4 GB RAM, ColorOS 15 / Android 15.

This plan has **not** been executed in the development environment. No latency, memory, thermal, or audio-quality result in this plan is a measured claim. Record real device results only after running the steps.

## Before testing

- Install the debug APK from `app/build/outputs/apk/debug/app-debug.apk`.
- Prepare `syna-pockettts-english.zip` with `scripts/prepare-pockettts-model.sh`.
- Prepare one consented English reference clip of 3–10 seconds, recorded in a quiet room. PocketTTS rejects longer clips rather than trimming them silently.
- Confirm the phone has at least 600 MB free internal storage for the model plus working space.
- Keep the phone above 30% battery and unplugged from a charger during thermal observation.
- Note the ColorOS build number and Android security patch level.

## Installation and import checks

1. Launch the app. Confirm the dark/cyan UI renders without clipped status-bar content.
2. Open Model Center. Confirm no model is installed and the import button is available.
3. Copy the ZIP to internal storage, then repeat from an SD card if one is available.
4. Tap Import, select the ZIP, and confirm the dialog shows source size, estimated internal storage, and available internal storage.
5. Confirm the SD card is described as an import source only.
6. Confirm import succeeds and the model shows `ACTIVE`, `File validation: passed`, and the expected file-checksum status.
7. Confirm the license note and CC-BY-4.0 attribution are visible.
8. Remove the model and confirm its files are deleted; import it again.

## Failure-path checks

1. Select a non-ZIP file. Confirm a clear error and no partial install.
2. Select a ZIP without `syna-model.json`. Confirm rejection.
3. Select a ZIP with a manifest that omits one required file. Confirm rejection.
4. Select a ZIP whose declared SHA-256 does not match its file. Confirm rejection and no activation.
5. Fill internal storage below the reserve limit and confirm import is blocked before extraction.
6. Rotate the phone and background the app during import. Confirm no crash and no partially activated model.

## Voice sample checks

1. Import a 3-second mono reference sample. Confirm normalization and profile creation.
2. Try a sample shorter than 3 seconds and one longer than 30 seconds. Confirm clear rejection.
3. Import an 11–30 second clip, activate PocketTTS, and confirm Voice Lab marks the reference as too long and disables generation with an explicit message.
4. Delete a profile and confirm its sample file and derived history are removed.
5. Confirm generation is disabled when the model or reference audio is missing.

## First inference on the OPPO K14x 5G

Use Settings → Inference performance → **2 threads**.

1. Enter one short English sentence (for example, eight to twelve words).
2. Tap Generate. Confirm the UI stays responsive and a progress indicator appears.
3. Confirm the result appears with duration and sample rate.
4. Play the result and confirm intelligible, non-empty English speech.
5. Export WAV to a user-selected destination and verify the file opens in another player.
6. Repeat with a 30–60 word script and confirm sentence-by-sentence generation completes.

Record before each run:

```bash
adb shell dumpsys meminfo com.syna.voicelab | head -40
adb shell cat /proc/meminfo | head -20
```

Record during and after generation:

```bash
adb logcat -c
# run generation, then:
adb logcat -d | grep -iE 'syna|sherpa|onnx|lowmemory|ActivityManager' | tail -200
adb shell dumpsys meminfo com.syna.voicelab | head -40
```

Measure wall-clock time from tapping Generate to the result appearing with a stopwatch or screen recording. Do not estimate from progress animations.

## Concurrency and lifecycle checks

1. Tap Generate twice quickly. Confirm only one generation runs and the second tap is ignored while busy.
2. Start generation, leave Voice Lab, and return. Confirm no crash and the app reports the request state honestly.
3. Start generation and rotate the phone. Confirm the app does not crash and any cancelled request is reported.
4. Background the app during generation, then return. Confirm the engine can be reused or cleanly reloaded.
5. Remove the active model while no generation is running, then start a generation. Confirm a clear "install a model" error.

## Memory-pressure and thermal checks

1. Open several memory-heavy apps, then return and attempt generation. Confirm the memory warning or a clear failure instead of a crash.
2. Repeat generation five times with two threads and observe:
   - free RAM after each run,
   - device temperature,
   - whether ColorOS kills the app,
   - whether output remains non-empty.
3. Switch to four threads and repeat one short and one longer script. Compare completion time, memory, and heat. Treat this as observation, not a recommendation.
4. Confirm the app never loads the model at startup or in the background.

## Acceptance criteria

- The app installs and launches on ColorOS 15 / Android 15.
- The official English PocketTTS package imports only after path, required-file, and checksum validation.
- Model Center displays model state, validation, license, storage estimate, and memory warnings.
- Voice Lab displays model/reference readiness, generation progress, playback, export, and clear errors.
- Two-thread inference produces non-empty intelligible English output on the physical device.
- No concurrent native generation occurs.
- Cancellation and model removal do not crash the app or leave the engine in an unusable state.
- No audio, script, profile, or model data leaves the device.
- No fabricated performance number is entered into the project documentation.

## Results to record

Use a table like this with real measurements only:

| Case | Script length | Threads | Result | Wall-clock time | Peak app memory | Notes |
| --- | ---: | ---: | --- | ---: | ---: | --- |
| First short run | 10 words | 2 |  |  |  |  |
| Medium run | 50 words | 2 |  |  |  |  |
| Four-thread run | 50 words | 4 |  |  |  |  |
| Repeat run 5 | 50 words | 2 |  |  |  |  |
| Memory-pressure run | 10 words | 2 |  |  |  |  |

If tests cannot be run, state that explicitly. Do not invent device results.
