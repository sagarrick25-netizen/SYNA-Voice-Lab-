# Model package setup

No model weights are bundled in this repository. Model import is user initiated and local. This phase supports the English PocketTTS INT8 package only.

## Package layout

A ZIP package must contain `syna-model.json` at its root and every file named in the manifest. The app rejects path traversal, duplicate paths, missing files, empty files, checksum mismatches, unsupported manifest schemas, and ZIPs exceeding its extraction safety limits.

Model files are installed under app-private `files/models/<id>/`. The package must not contain executable scripts.

## Preparing the official English PocketTTS package

Use the reproducible shell script. It does not use Python.

```bash
sh scripts/prepare-pockettts-model.sh
```

The script:

1. Downloads the official archive from
   `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`.
2. Requires SHA-256
   `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`
   and refuses to continue on a mismatch.
3. Lists the archive before extraction and rejects absolute paths, backslash paths, and `..` traversal.
4. Verifies the seven required model files plus `LICENSE` and `README.md`.
5. Copies `LICENSE` and `README.md` into the package.
6. Writes a real `syna-model.json` with the source archive digest and a SHA-256 for every packaged file.
7. Produces `models/syna-pockettts-english.zip`.

To reuse an already downloaded and verified archive without downloading again:

```bash
SYNA_POCKETTTS_ARCHIVE=/path/to/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2 \
  sh scripts/prepare-pockettts-model.sh /path/to/output-directory
```

The generated ZIP is about 199 MB of model files (the source archive is about 98 MB). The ZIP and all model weights are excluded from Git. Do not commit them.

### English-only manifest used by the script

```json
{
  "schemaVersion": 1,
  "id": "pockettts-english-int8-2026-01-26",
  "displayName": "PocketTTS English INT8",
  "engine": "pocket",
  "modelVersion": "int8-2026-01-26",
  "license": "CC-BY-4.0 (model weights); Apache-2.0 (export code)",
  "attribution": "Kyutai PocketTTS; ONNX export by KevinAHM; sherpa-onnx archive by k2-fsa",
  "sourceUrl": "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2",
  "sourceArchiveSha256": "f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293",
  "supportedLanguages": ["en"],
  "requiresReferenceTranscript": false,
  "sampleRateHz": 24000,
  "numSteps": 5,
  "minimumRamMb": 3072,
  "files": {
    "pocketLmFlow": "lm_flow.int8.onnx",
    "pocketLmMain": "lm_main.int8.onnx",
    "pocketEncoder": "encoder.onnx",
    "pocketDecoder": "decoder.int8.onnx",
    "pocketTextConditioner": "text_conditioner.onnx",
    "pocketVocabJson": "vocab.json",
    "pocketTokenScoresJson": "token_scores.json"
  },
  "checksums": {
    "lm_flow.int8.onnx": "<sha256>",
    "lm_main.int8.onnx": "<sha256>",
    "encoder.onnx": "<sha256>",
    "decoder.int8.onnx": "<sha256>",
    "text_conditioner.onnx": "<sha256>",
    "vocab.json": "<sha256>",
    "token_scores.json": "<sha256>",
    "LICENSE": "<sha256>",
    "README.md": "<sha256>"
  }
}
```

PocketTTS uses reference audio only; `requiresReferenceTranscript` must be `false`. The engine applies the official example generation values: `numSteps = 5`, `temperature = 0.7`, and `chunk_size = 15`.

### License note

The official archive README says the model weights are CC-BY-4.0 (inherited from Kyutai PocketTTS) and the export code is Apache-2.0. The archive `LICENSE` is the CC-BY-4.0 text. Preserve both files. Commercial redistribution has not been independently cleared here; review the preserved license files and obtain legal guidance before distributing weights in a commercial product. See `docs/MODEL_LICENSE_REPORT.md`.

## Reference audio behavior

The sherpa-onnx PocketTTS implementation accepts `GenerationConfig.referenceAudio` plus `referenceSampleRate` and resamples the reference to the model's own rate. The app stores imported speech as normalized mono PCM16 at 24 kHz and passes that exact rate to the runtime, so the declared and actual rates match.

PocketTTS defaults to a 10-second maximum reference length and keeps only the first 10 seconds. To avoid silent truncation, the app:

- rejects PocketTTS reference clips longer than 10 seconds with a clear error,
- disables generation and warns in Voice Lab when a PocketTTS profile is longer than 10 seconds,
- pins `max_reference_audio_len = 10` in the generation config so the runtime limit matches the app validation.

The general voice-profile importer still accepts 3–30 second samples for future engines; PocketTTS users must import a shorter English sample. The official Kotlin example uses `numSteps = 5` with `temperature = 0.7` and `chunk_size = 15`, which the app also applies.

## Import flow

1. Prepare or obtain `syna-pockettts-english.zip`.
2. Place it on internal storage or an SD card. The SD card is only an import source; runtime files are copied into app-private internal storage.
3. In Model Center, tap **Import model package (.zip)** and select the ZIP.
4. Review the estimated internal storage requirement and available internal storage, then confirm.
5. The app inspects the archive, extracts into a staging directory, checks the manifest, required files, and declared SHA-256 values, then activates the model if no model is active.
6. In Voice Lab, import a consented reference sample you own or are authorized to use.
7. Run one short sentence first. Then try a longer script and watch device memory and temperature.

The app never silently downloads or updates weights. No model is loaded in the background; model files are validated and loaded only when generation starts.

## Device guidance for a 4 GB phone

- Start with two CPU threads. The thread count is configurable in Settings.
- Use a clear English reference clip of 10 seconds or less. The app rejects longer clips instead of letting the runtime silently discard audio after the first 10 seconds. The general voice-profile importer still accepts 3–30 second clips for other engines, so import a shorter sample when using PocketTTS.
- Keep the first test script short (one sentence).
- Close memory-heavy apps before importing or generating.
- Generation runs off the UI thread and is serialized; a second request cannot overlap the native engine.
- Cache and history can be cleared from Settings; installed models and voice profiles remain until explicitly removed.

## ZipVoice manifest example

The upstream `k2-fsa/ZipVoice` pretrained weights are marked CC-BY-NC. Do not ship this package in a commercial product without resolving the exact model license with the rights holder.

```json
{
  "schemaVersion": 1,
  "id": "zipvoice-distill-zh-en",
  "displayName": "ZipVoice Distill Chinese + English",
  "engine": "zipvoice",
  "modelVersion": "distill-int8-zh-en-emilia",
  "license": "CC-BY-NC",
  "attribution": "k2-fsa / ZipVoice",
  "sourceUrl": "https://huggingface.co/k2-fsa/ZipVoice",
  "supportedLanguages": ["zh", "en"],
  "requiresReferenceTranscript": true,
  "sampleRateHz": 24000,
  "numSteps": 4,
  "files": {
    "zipvoiceTokens": "tokens.txt",
    "zipvoiceEncoder": "encoder.int8.onnx",
    "zipvoiceDecoder": "decoder.int8.onnx",
    "zipvoiceVocoder": "vocos_24khz.onnx",
    "zipvoiceLexicon": "lexicon.txt"
  },
  "notes": "The transcript must match the reference audio exactly."
}
```
