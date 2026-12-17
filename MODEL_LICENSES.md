# Model licenses and distribution warnings

This document records licenses and provenance for the model formats the app
supports. It is not a legal opinion.

## Summary

| Model / component | License | Commercial use | Status in this app |
| --- | --- | --- | --- |
| PocketTTS English INT8 weights | CC-BY-4.0 (per official archive README/LICENSE) | Not independently cleared; review required | English route, user-imported only |
| PocketTTS ONNX export code | Apache-2.0 (per official archive README) | Allowed under Apache-2.0 terms | Export attribution preserved |
| ZipVoice (legacy manifest support) | CC-BY-NC upstream per model card | Non-commercial only unless separately cleared | No package bundled; no route assigned |
| DhVaani-0.5 upstream weights | **CC-BY-NC-4.0** | **Non-commercial only** | Experimental Hindi/Bengali (+ explicit Hinglish opt-in), user-imported only |
| `Bbkblo/DhVaani-0.5-MNN` conversion metadata | Apache-2.0 (community metadata) | Does not override weights license | Conversion is treated as CC-BY-NC-4.0 |
| MNN 3.6.1 runtime and headers | Apache-2.0 | Allowed under Apache-2.0 terms | Runtime libs downloaded/verified at build; headers committed |
| sherpa-onnx 2.0.4 AAR | Apache-2.0 | Allowed under Apache-2.0 terms | Runtime AAR downloaded/verified at build |

## DhVaani-0.5 — critical non-commercial restriction

- Upstream repository: `ARTPARK-IISc/DhVaani-0.5`, pinned upstream revision in
  project metadata `582a342b3eb310f973a8e0af06798b453234b6ab`.
- Conversion repository: `Bbkblo/DhVaani-0.5-MNN`, pinned v1.1 revision
  `9ecccbbba2d6269dc083ab1975800de8b0dbe1c1`.
- Upstream DhVaani-0.5 model weights are **CC-BY-NC-4.0**: experimental,
  non-commercial use only. The community conversion repository's Apache-2.0
  metadata does not relicense the weights.
- The app enforces a manifest check requiring `modelVersion == "1.1-mnn-3.6.1"`
  and a license string containing `CC-BY-NC`. The UI shows a non-commercial
  warning on Model Center, installed model cards, and Voice Lab.
- **Never bundle DhVaani weights in a commercial release.** The repository and
  APK contain no `.mnn` / model weights; users import packages explicitly.
- Provenance caveat: the conversion timestamp (2026-09-01) precedes the
  upstream snapshot referenced in project metadata (2026-10-20); revision
  alignment between conversion and upstream weights has not been independently
  verified. Treat this as an unresolved blocker before any wider use.
- v1.0 MNN conversions were rejected because the original `MNNConvert` ONNX
  QDQ folding produced silence; v1.1 was rebuilt from the fp32 ONNX export with
  `mnnconvert --weightQuantBits 8 --weightQuantAsym`.

## PocketTTS — CC-BY-4.0 weights

- Official archive: `sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`, SHA-256
  `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`; seven
  model files total `198,313,229` bytes.
- The archive README states model weights are CC-BY-4.0 (inherited from Kyutai
  PocketTTS) and code is Apache-2.0; archive `LICENSE` is CC-BY-4.0.
- Preserve `LICENSE` and `README.md` with the weights and retain attribution to
  Kyutai PocketTTS, KevinAHM's ONNX export, and k2-fsa/sherpa-onnx packaging.
- Commercial redistribution of the weights has not been independently cleared.

## Hinglish and Hinglish licensing boundary

Hinglish is an explicit experimental opt-in that uses the DhVaani engine only.
Because DhVaani weights are CC-BY-NC-4.0, Hinglish use inherits the
non-commercial restriction. No automatic transliteration, natively trained
Hinglish model, or cross-engine speaker identity claim is made.

## Repository hygiene

- Weights, model ZIPs, ONNX/MNN/BIN assets, audio samples and generated WAVs are
  excluded from Git (`.gitignore`).
- The APK packages only runtime libraries and app code; no model weights or
  voice samples are bundled.
- Reproducible preparation scripts:
  - `scripts/prepare-pockettts-model.sh` (PocketTTS, verified archive)
  - `scripts/prepare-dhvaani-model.sh` (local verified DhVaani v1.1 source dir)
  - `scripts/fetch-mnn-android.sh` (pinned MNN 3.6.1 ARM64 runtime libraries)
- See `THIRD_PARTY_NOTICES.md` for attribution text and pinned checksums.
