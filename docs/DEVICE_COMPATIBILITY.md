# Device compatibility

Minimum Android API: 24. This is a platform floor, not a guarantee that every model fits or runs acceptably.

Compatibility is determined per model and device using:

- Android API level and ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64` where packaged).
- Available RAM and storage, including model load peak memory.
- Native runtime ABI and ONNX operator compatibility.
- Audio decoder support for the selected input codec.
- Inference latency, real-time factor, thermal throttling and battery drain.

Suggested evaluation tiers:

- Tier 1: model fits with safe headroom and completes inference reliably.
- Tier 2: model works with reduced thread count, smaller model or slower generation.
- Tier 3: model is unsupported due to ABI, memory, operator or runtime limits.

Do not label a device as supported based only on Android API or CPU family. Record test device, Android version, ABI, model hash, load time, peak memory, output duration, inference time and thermal/battery observations.
