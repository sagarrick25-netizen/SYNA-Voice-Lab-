# Model package setup

No model weights are bundled in this repository. Model import is user initiated and local.

## Package layout

A ZIP package must contain `syna-model.json` at its root and every file named in the manifest. The app rejects path traversal, missing files, unsupported manifest schema, and ZIPs exceeding its extraction safety limits.

### PocketTTS manifest example

This example describes an English-only package until the exact packaged archive is independently validated for additional languages. Use actual file names from the archive.

```json
{
  "schemaVersion": 1,
  "id": "pocket-tts-en-int8",
  "displayName": "PocketTTS English INT8",
  "engine": "pocket",
  "modelVersion": "2026-01-26",
  "license": "CC-BY-4.0",
  "attribution": "Kyutai",
  "sourceUrl": "https://k2-fsa.github.io/sherpa/onnx/tts/pocket.html",
  "supportedLanguages": ["en"],
  "requiresReferenceTranscript": false,
  "sampleRateHz": 24000,
  "numSteps": 2,
  "files": {
    "pocketLmFlow": "lm_flow.int8.onnx",
    "pocketLmMain": "lm_main.int8.onnx",
    "pocketEncoder": "encoder.onnx",
    "pocketDecoder": "decoder.int8.onnx",
    "pocketTextConditioner": "text_conditioner.onnx",
    "pocketVocabJson": "vocab.json",
    "pocketTokenScoresJson": "token_scores.json"
  },
  "notes": "Confirm archive file names and exact model license before distribution."
}
```

### ZipVoice manifest example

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

The manifest's `files` values are relative paths inside the ZIP. Model files are installed under app-private `files/models/<id>/`. The model package itself must not contain executable scripts.

## Import flow

1. Obtain model files from the official project release or an authorized source.
2. Review the license and attribution terms.
3. Build a ZIP with the manifest and required model files.
4. In Model Center, tap Import model package and select the ZIP.
5. Activate the model after validation.

The app does not silently download or update weights.
