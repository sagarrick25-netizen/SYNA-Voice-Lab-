# Device compatibility

Minimum Android API: 24. Current packaged native ABI: `arm64-v8a` only (the
hybrid build filters ABIs to ARM64 and packages MNN/libdhvaani ARM64 libraries).
This is a platform floor, not a guarantee that every model fits or runs
acceptably.

Compatibility is determined per model and device using:

- Android API level and ABI (`arm64-v8a` only in this build).
- Available RAM and storage, including model load peak memory. Installing a
  model package requires at least 512 MB free internal storage. DhVaani requires
  a declared 3072 MB minimum RAM and must be treated as experimental on 4 GB
  devices.
- Native runtime ABI and operator compatibility (MNN 3.6.1 ARM64 CPU for
  DhVaani; sherpa-onnx 2.0.4 for PocketTTS/ZipVoice).
- Audio decoder support for the selected input codec; stored reference audio is
  normalized mono PCM16 24 kHz.
- Inference latency, real-time factor, thermal throttling and battery drain.

Suggested evaluation tiers:

- Tier 1: model fits with safe headroom and completes inference reliably.
- Tier 2: model works with reduced thread count, low-memory mode, smaller/short
  scripts or slower generation.
- Tier 3: model is unsupported due to ABI, memory, operator or runtime limits.

Do not label a device as supported based only on Android API or CPU family.
Record test device, Android version, ABI, model hashes, load time, peak memory,
output duration, inference time and thermal/battery observations using
`DEVICE_TEST_PLAN_OPPO_K14X.md` and `BENCHMARKING.md`.

## Target device status

OPPO K14x 5G (MediaTek Dimensity 6300, 4 GB RAM, ColorOS 15 / Android 15,
`lowMemory=true`): target of the limited physical test plan. **Not yet
verified** for the hybrid update. Defaults of 2 CPU threads, low-memory mode ON,
8 DhVaani steps and short chunks are chosen for this memory class. Published
upstream Linux x86 DhVaani planning estimates (~1433 MB default / ~1154 MB
low-memory peak RSS for a 4 s utterance) are not Android measurements and
indicate real risk on a 4 GB phone.

## No largeHeap

The manifest does not enable `android:largeHeap`. Native MNN allocation occurs
outside the Java heap; app heap limits and native/process RSS are recorded
separately in benchmarks. Memory pressure triggers safe unload rather than
relying on a larger Java heap.
