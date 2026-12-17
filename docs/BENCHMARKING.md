# Benchmark methodology

All results in this document are instructions or planning context unless a row
explicitly cites a physical-device run recorded after making the change. The
current repository has **not** been benchmarked on the target OPPO K14x 5G.

## Datasets

Use the fixed sentence lists under `benchmarks/`:

- `benchmarks/en.txt` — English (PocketTTS)
- `benchmarks/hi.txt` — Hindi (DhVaani)
- `benchmarks/bn.txt` — Bengali (DhVaani)
- `benchmarks/hinglish_experimental.txt` — experimental Hinglish opt-in (DhVaani only)

Run each line individually (one sentence per generation) and record the
language/route separately. Keep sentence count, inference threads, DhVaani
steps, low-memory mode, model version and reference clip duration fixed across
comparisons. Never combine English, Hindi, Bengali and Hinglish into a single
average.

## What to measure per run

| Metric | How to capture |
| --- | --- |
| Model load / initialization time | Wall clock from tapping Generate on an unloaded engine to first progress message; note whether JavaScript heap/native load was cold or warm |
| Inference time and RTF | Wall clock per sentence; RTF = wall seconds / generated audio seconds |
| Generated duration | Shown by Voice Lab / history row |
| Peak native/RSS memory | `adb shell dumpsys meminfo com.syna.voicelab.debug` before, during and after; record total PSS, native heap and Dalvik heap |
| Java heap | `dumpsys meminfo` Dalvik/ART heap columns and `meminfo` Java heap usage |
| Process memory / free RAM | `dumpsys meminfo` TOTAL PSS and `cat /proc/meminfo` |
| Thermal/battery | Battery temperature and `dumpsys thermalservice` before/after; battery percentage drop over the run set |
| Audio quality | Listening check on device speaker/headphones: intelligible or not, duration plausible or not, artifacts; no laughter/emotion/expressive claims |
| Stability | Crash count, OOM occurrences, app kills, output empty count |

## Procedure

1. Reboot the phone or close other apps; note free RAM and battery temperature.
2. Install the debug APK and import only the model package under test.
3. Configure 2 CPU threads and low-memory mode ON (defaults for 4 GB target).
4. For English: run `benchmarks/en.txt` line by line. Save the output and
   measure each line. Repeat once after an explicit Unload.
5. Unload the English engine completely from Model Center. Confirm engine
   status is UNLOADED.
6. Import/activate DhVaani and a 3–10 s Hindi reference clip with its exact
   transcript. Run `benchmarks/hi.txt` line by line. Unload the engine.
7. Repeat with a Bengali reference clip for `benchmarks/bn.txt`.
8. Optionally, for the explicit experimental Hinglish mode only, enable the
   opt-in and run `benchmarks/hinglish_experimental.txt`; label results
   experimental and do not infer native support.
9. For DhVaani, record default mode vs low-memory mode on one short sentence
   only if memory and thermal conditions stay safe; unload between modes.
10. Stop the test immediately if the device overheats, Android reports memory
    pressure, the app is killed, or output becomes unstable. Report the stop
    reason instead of continuing.

## Reference planning numbers (not Android measurements)

Published upstream DhVaani-0.5 MNN README Linux x86 CPU measurements for a 4 s
utterance with 2 threads:

- Default mode: peak RSS ~1433 MB, RTF ~7.0.
- `lowMemory=true`: peak RSS ~1154 MB, RTF ~8.7 (~20% less RAM, ~24% slower).

These figures are used only for `EngineMemoryEstimator` planning/warnings in
the app. They are not measurements of ARM64 Android behavior and must not be
presented as such. The target 4 GB device needs physical verification before
any support claim.

## Result table template

Record only real measurements; leave blank if not run.

| Date/build | Device / Android | Route | Dataset line | Threads/steps/lowMem | Load time | Wall time | RTF | Peak PSS | Native heap | Java heap | Temp/battery | Listening result | Notes |
| --- | --- | --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- | --- |
