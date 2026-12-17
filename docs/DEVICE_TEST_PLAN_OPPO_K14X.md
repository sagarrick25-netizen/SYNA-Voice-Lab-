# OPPO K14x 5G physical-device test plan

Target: OPPO K14x 5G, MediaTek Dimensity 6300, 4 GB RAM, ColorOS 15 / Android 15
(`lowMemory=true`).

This plan has **not** been executed in the development environment. No latency,
memory, thermal or audio-quality result in this plan is a measured claim. Record
real device results only after running the steps.

## Scope limit (keep the device test small)

Run only these six checks in one session, then stop:

1. One UI/import/load test (one model at a time).
2. One short Hindi generation.
3. One short Bengali generation.
4. One English PocketTTS regression.
5. One controlled memory observation.
6. One cleanup/unload test.

Stop immediately if the device overheats, Android reports memory pressure, the
app is killed or output becomes unstable. Fewer than 10 days of testing is
acceptable once these checks are complete.

## Before testing

- Install the debug APK from `app/build/outputs/apk/debug/app-debug.apk`
  (package `com.syna.voicelab.debug`).
- Prepare `syna-pockettts-english.zip` with
  `scripts/prepare-pockettts-model.sh` and
  `syna-dhvaani-0.5-hi-bn-mnn-3.6.1-v1.1.zip` with
  `scripts/prepare-dhvaani-model.sh <verified-source-dir>`.
- Prepare consented reference clips: one English 3–10 s, one Hindi 3–10 s and
  one Bengali 3–10 s; record exact transcripts for Hindi and Bengali. Use a
  quiet room and clean single speaker. Do not overwrite existing user samples
  (for example `Best Voice 1.wav`).
- Confirm at least 512 MB free internal storage (plus working space) before each
  import; keep battery above 30% and unplugged during thermal observation.
- Use Settings defaults: 2 CPU threads, low-memory mode ON, DhVaani steps 8.

## 1. UI, import and one load test

1. Launch the app; confirm dark/cyan UI and navigation render without clipped
   status-bar content.
2. Model Center: confirm no model is installed; check language/engine labels
   `PocketTTS — English`, `DhVaani — Hindi / Bengali (Experimental)`,
   `Hinglish — Experimental`, and DhVaani non-commercial warning/checksums.
3. Import PocketTTS and DhVaani packages one at a time; confirm preview shows
   source/estimated/available storage and rejects corrupted/tampered ZIPs with
   no partial install.
4. Confirm model cards show `ACTIVE`/`INSTALLED`, license/attribution,
   validation and checksum status. Confirm files are app-private
   (`files/models/<id>/`) and no weights are bundled in the APK.
5. Voice Studio: import English 3–10 s (no transcript), Hindi 3–10 s + exact
   transcript, Bengali 3–10 s + exact transcript. Confirm blank transcript and
   >10 s / <3 s (for DhVaani) are rejected clearly, and profile language/engine
   tags are separate.
6. Tap Generate once with the engine unloaded and confirm lazy load, progress,
   and engine status `LOADED` for only the selected engine.

## 2–4. Language regression checks

For each route: select the matching language and voice, keep 2 threads and
low-memory ON, generate one short sentence, listen, export WAV.

1. **Hindi (DhVaani):** generate one short Hindi sentence from `benchmarks/hi.txt`
   with its exact transcript. Confirm non-empty, plausible-duration, intelligible
   output or record the exact failure. Confirm engine did not load PocketTTS.
2. **Bengali (DhVaani):** unload Hindi/engine if needed, select Bengali voice and
   generate one short Bengali sentence from `benchmarks/bn.txt`. Confirm output
   or record failure honestly.
3. **English regression (PocketTTS):** unload DhVaani, select English and a
   3–10 s English profile, generate one short sentence from `benchmarks/en.txt`.
   Confirm existing PocketTTS behavior still works, playback, WAV export and
   history. Confirm DhVaani is not loaded simultaneously.
4. **Hinglish:** do not include in the six core checks unless needed. If
   optionally tested, enable the explicit opt-in checkbox, confirm the warning,
   generate one line from `benchmarks/hinglish_experimental.txt`, and label the
   result experimental/non-native. If opt-in is off, generation must be blocked.

## 5. One controlled memory observation

1. Unload engine from Model Center; confirm status `UNLOADED`.
2. Open several memory-heavy apps, return, and observe Model Center/Voice Lab
   memory warnings and that generation refuses or unloads safely instead of
   crashing.
3. Record before/during/after for one short DhVaani low-memory generation:

```bash
adb shell dumpsys meminfo com.syna.voicelab.debug | head -40
adb shell cat /proc/meminfo | head -20
adb logcat -c
# run generation, then:
adb logcat -d | grep -iE 'syna|dhvaani|MNN|lowmemory|ActivityManager' | tail -200
adb shell dumpsys meminfo com.syna.voicelab.debug | head -40
adb shell dumpsys thermalservice | head -40
```

Compare with the published upstream Linux x86 planning estimate (~1154 MB
low-memory / ~1433 MB default peak RSS for a 4 s utterance) — do not report the
estimate as an Android measurement. Record real PSS/native heap/Java heap/free
RAM, battery temperature and wall-clock time. Stop if the device overheats,
reports memory pressure, or kills the app.

## 6. Cleanup / unload test

1. Tap Unload engine; confirm status returns to `UNLOADED` and memory is
   released (record post-unload `dumpsys meminfo`).
2. Start generation and cancel; confirm cancellation is reported and next
   generation reloads/reuses cleanly without crash.
3. Rotate/background the app during a short run; confirm no crash and honest
   state. Trigger `onTrimMemory` by opening heavy apps; confirm engine unloads.
4. Remove one model while unloaded; confirm its app-private files are deleted.
   Delete a test profile; confirm sample files and derived history are removed.
5. Confirm no audio/script/profile/model data left the device (airplane mode
   test after import; app has no `INTERNET` permission).

## Acceptance criteria (hybrid update)

- Debug APK installs and launches on ColorOS 15 / Android 15.
- PocketTTS package validates and English regression still works.
- DhVaani package validates pinned v1.1 checksums/total bytes, rejects v1.0 or
  tampered files, shows non-commercial warning, and imports/loads independently.
- Hindi and Bengali each produce non-empty intelligible speech on device (or
  failure is documented honestly).
- Hinglish stays blocked without explicit opt-in and is clearly experimental.
- Only one engine is ever loaded; low-memory defaults are active; no crash on
  memory pressure; unload/cancel/remove leave a safe state.
- No weights/audio leave the device; no fabricated performance number is added
  to docs.

## Results to record

Use real measurements only; leave cells blank when not measured.

| Check | Route/script | Threads/steps/lowMem | Load time | Wall time / RTF | Peak PSS | Native heap | Java heap | Temp/battery | Listening result | Notes |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | --- | --- | --- |
| UI/import/load |  |  |  |  |  |  |  |  | n/a |  |
| Short Hindi | hi line 1 | 2 / 8 / on |  |  |  |  |  |  |  |  |
| Short Bengali | bn line 1 | 2 / 8 / on |  |  |  |  |  |  |  |  |
| English regression | en line 1 | 2 / - / on |  |  |  |  |  |  |  |  |
| Memory observation |  | 2 / 8 / on |  |  |  |  |  |  | n/a |  |
| Cleanup/unload | n/a |  |  |  |  |  |  |  | n/a |  |

If tests cannot be run, state that explicitly. Do not invent device results.
