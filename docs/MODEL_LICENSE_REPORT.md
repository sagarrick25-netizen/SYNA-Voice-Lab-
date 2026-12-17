# Model and license report

Full notices and checksums are maintained in `MODEL_LICENSES.md` and
`THIRD_PARTY_NOTICES.md`. This report summarizes provenance for the two model
contracts and the native runtime.

## PocketTTS English INT8

- Source archive: `sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`
- URL: `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`
- Archive SHA-256: `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`
- Upstream model: `https://github.com/kyutai-labs/pocket-tts`
- ONNX export: `https://github.com/KevinAHM/pocket-tts-onnx-export`
- Runtime: sherpa-onnx Android AAR `2.0.4`, pinned and SHA-256 verified at
  build time (`1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc`).

Preserved files in the package: `lm_flow.int8.onnx`, `lm_main.int8.onnx`,
`encoder.onnx`, `decoder.int8.onnx`, `text_conditioner.onnx`, `vocab.json`,
`token_scores.json` (total `198,313,229` bytes), plus `LICENSE` and `README.md`.

License statements found in the official archive: model weights are CC-BY-4.0
(inherited from Kyutai PocketTTS) and code is Apache-2.0; `LICENSE` is the
Creative Commons Attribution 4.0 International text. Preserve `LICENSE` and
`README.md` and attribute Kyutai PocketTTS, KevinAHM and k2-fsa/sherpa-onnx.
Commercial redistribution of the weights has not been independently cleared.

## DhVaani-0.5 MNN v1.1 (experimental, non-commercial)

- Upstream: `ARTPARK-IISc/DhVaani-0.5`, pinned revision in project metadata
  `582a342b3eb310f973a8e0af06798b453234b6ab`.
- Conversion: `Bbkblo/DhVaani-0.5-MNN`, pinned v1.1 revision
  `9ecccbbba2d6269dc083ab1975800de8b0dbe1c1`, built with MNN `3.6.1`.
- Runtime: MNN 3.6.1 headers and Apache-2.0 `LICENSE.txt` committed under
  `app/src/main/cpp/mnn/`; ARM64 CPU libraries fetched from pinned release
  archive SHA-256
  `46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71`.
- Required files: `text_encoder_int8.mnn`, `fm_decoder_int8.mnn`,
  `vocoder_backbone.mnn`, `mel_fb.bin`, `vocos_head.bin`, `tokens.txt`
  (total `145,643,949` bytes) plus mandatory `syna-model.json` at the ZIP root.
  Optional `model.json` conversion metadata is 697 bytes, SHA-256
  `6aa1712ffa270a6f01885bdb51b2f466cf758e9489f62146faeb4113fc27dfaf`.
  Per-file pinned SHA-256 values are in `DhvaaniModelSpec.kt` and
  `docs/MODEL_SETUP.md`.

**License:** upstream DhVaani-0.5 weights are **CC-BY-NC-4.0, non-commercial
only**. Community repository metadata that declares Apache-2.0 does not
override the weights license; this app enforces a `CC-BY-NC` manifest
declaration and displays a non-commercial warning. Never bundle DhVaani weights
in a commercial release. Hinglish is experimental opt-in on DhVaani and
inherits this restriction.

**Provenance caveat:** the conversion's timestamp (2026-09-01) precedes the
upstream snapshot referenced in project metadata (2026-10-20); revision
alignment has not been independently verified. The v1.0 MNN conversion produced
silence (MNNConvert ONNX QDQ folding issue) and is rejected; v1.1 was rebuilt
from the fp32 ONNX export with `mnnconvert --weightQuantBits 8 --weightQuantAsym`.

## Distribution position

- The repository does not contain model weights, model ZIPs, voice samples,
  generated audio, APKs, build folders, downloads or secrets.
- Users import models from their own storage; files go to app-private internal
  storage. The app declares no `INTERNET` permission.
- This report records license facts and warnings; it is not a legal opinion.
- Reproducible scripts:
  - `sh scripts/prepare-pockettts-model.sh`
  - `sh scripts/prepare-dhvaani-model.sh <verified-source-dir>`
  - `sh scripts/fetch-mnn-android.sh`
