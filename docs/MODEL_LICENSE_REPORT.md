# Model and license report: PocketTTS English INT8

## Source

- Archive: `sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`
- URL: `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`
- Archive SHA-256: `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`
- Archive size: `98,337,865` bytes
- Upstream model project: `https://github.com/kyutai-labs/pocket-tts`
- ONNX export: `https://github.com/KevinAHM/pocket-tts-onnx-export`
- Runtime: sherpa-onnx Android AAR `2.0.4`, pinned and SHA-256 verified at build time

The archive was downloaded from the official k2-fsa/sherpa-onnx release and its SHA-256 matched the published GitHub release asset digest.

## Files preserved in the app package

The preparation script copies these files from the official archive:

| File | Approximate size |
| --- | ---: |
| `lm_flow.int8.onnx` | 9.96 MB |
| `lm_main.int8.onnx` | 76.3 MB |
| `encoder.onnx` | 72.7 MB |
| `decoder.int8.onnx` | 22.7 MB |
| `text_conditioner.onnx` | 16.4 MB |
| `vocab.json` | 69 KB |
| `token_scores.json` | 124 KB |
| `LICENSE` | 18.7 KB |
| `README.md` | 499 bytes |

The seven model files total `198,313,229` bytes (about 189 MiB / 199 MB decimal).

## License statements found in the official archive

`README.md` states:

> The model weights are licensed under CC-BY-4.0 (inherited from https://huggingface.co/kyutai/pocket-tts) and the code under Apache-2.0.

`LICENSE` is the Creative Commons Attribution 4.0 International text (CC-BY-4.0).

## Attribution

Include attribution to Kyutai PocketTTS, the ONNX export project by KevinAHM, and the k2-fsa/sherpa-onnx packaging when redistributing the model. Preserve `LICENSE` and `README.md` alongside the weights.

## Distribution position

- The app repository does **not** contain model weights, the generated model ZIP, voice samples, generated audio, APKs, or secrets.
- Model files are imported by the user from their own storage and copied into app-private internal storage at runtime.
- This report records the license text found in the official archive; it is not a legal opinion.
- Commercial redistribution of the model weights has not been independently cleared in this project. Obtain legal review before shipping weights in a commercial product or service.
- The test WAV files in the upstream archive are not copied into the app package by the preparation script.

## Reproducing the package

```bash
sh scripts/prepare-pockettts-model.sh
```

The script verifies the archive SHA-256 before extraction, rejects unsafe archive paths, verifies all required files, writes per-file SHA-256 values into `syna-model.json`, and produces `models/syna-pockettts-english.zip`.
