# Model package setup

No model weights are bundled in this repository. Model import is user initiated
and local; the app has no `INTERNET` permission. Two package contracts exist:
English PocketTTS INT8 and experimental DhVaani-0.5 MNN v1.1.

## Common package rules

A model ZIP must contain `syna-model.json` at its root (never only inside a
nested directory) and every file named in that package manifest. `syna-model.json`
is the mandatory package manifest that the importer decodes and validates;
`model.json` is a different, optional pinned DhVaani conversion-metadata file,
not a package manifest. The installer rejects path traversal, duplicate paths, missing or
empty files, checksum mismatches, unsupported schemas, oversized archives,
unknown/invalid v1.0 DhVaani conversions and ZIPs with insufficient free space.
Installation is previewed first and requires at least **512 MB free internal
storage** (plus working space) before extraction. Files are staged and then
moved into app-private `files/models/<id>/`. The SD card is only an import
source. The package must not contain executable scripts.

Model Center shows source/estimated/available storage in the preview dialog and
records validation results, pinned checksums and license warnings. The UI never
shows `MODEL READY` for unsupported or un-opted-in routes.

## PocketTTS English INT8

```bash
sh scripts/prepare-pockettts-model.sh
```

The script (shell-only, no Python):

1. Downloads the official archive from
   `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2`.
2. Requires SHA-256
   `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`.
3. Rejects absolute paths, backslash paths and `..` traversal.
4. Verifies seven required files plus `LICENSE` and `README.md`.
5. Copies `LICENSE` and `README.md`, writes real per-file SHA-256 values into
   `syna-model.json`, and produces `models/syna-pockettts-english.zip`.

Reuse a verified archive with:

```bash
SYNA_POCKETTTS_ARCHIVE=/path/to/sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2 \
  sh scripts/prepare-pockettts-model.sh /path/to/output-directory
```

The seven model files total `198,313,229` bytes. The manifest uses:
`engine: "pocket"`, `supportedLanguages: ["en"]`,
`requiresReferenceTranscript: false`, `sampleRateHz: 24000`, `numSteps: 5`,
`minimumRamMb: 3072`. Generation pins `temperature=0.7`, `chunk_size=15` and
`max_reference_audio_len=10`; the app passes `numSteps=5` and 2 threads by
default. Reference transcript is not required.

## DhVaani-0.5 MNN v1.1 (experimental, non-commercial)

Pinned conversion: `Bbkblo/DhVaani-0.5-MNN` revision
`9ecccbbba2d6269dc083ab1975800de8b0dbe1c1`, model version `1.1-mnn-3.6.1`,
runtime MNN `3.6.1` (ARM64 CPU). Upstream `ARTPARK-IISc/DhVaani-0.5` metadata
pins revision `582a342b3eb310f973a8e0af06798b453234b6ab`; revision alignment
with the conversion is unverified. The v1.0 conversion is rejected because the
MNNConvert ONNX QDQ path produced silence; v1.1 was rebuilt from the fp32 ONNX
export with `mnnconvert --weightQuantBits 8 --weightQuantAsym`.

Required six files (total `145,643,949` bytes):

| File | Approx size | Pinned SHA-256 |
| --- | ---: | --- |
| `text_encoder_int8.mnn` | ~5.8 MB | `8c0fbd7879696a9d684e3cbe692ac2b0c270f3e1602bc28408bfef68a0444087` |
| `fm_decoder_int8.mnn` | ~119 MB | `82db32d59c9bb704f3960db3601660d5526ddc3c2aec7e5c61f923c56ce6144d` |
| `vocoder_backbone.mnn` | ~13 MB | `3334fd7a07b61b794fa540d1b1e8b738ac79b062128768c6229eaf9dffabfd8c` |
| `mel_fb.bin` | ~205 KB | `11ac0227ea00a0b7e8722cd73711b5beac95971362e26404e8d9b3ea62235ddd` |
| `vocos_head.bin` | ~2.1 MB | `dee985ae540e38f47f4cf6d5b4d6dc0916244e3b47ea72aabb6aa9cef31533d5` |
| `tokens.txt` | ~8 KB | `5ab10f795d0231bcc800defc1213cec4d0bf59b840711daa67e51ab318b38cf8` |
| optional `model.json` | 697 B | `6aa1712ffa270a6f01885bdb51b2f466cf758e9489f62146faeb4113fc27dfaf` |

Prepare from a local directory containing those files (no download by the
script or app):

```bash
sh scripts/prepare-dhvaani-model.sh /path/to/verified-dhvaani-v1.1-files
```

The script verifies each file, exact required total bytes and optional
`model.json`, adds `NOTICE.txt`, writes the mandatory `syna-model.json`
package manifest at the ZIP root with `engine: "dhvaani"`,
`modelVersion: "1.1-mnn-3.6.1"`, `supportedLanguages: ["hi", "bn"]`,
`requiresReferenceTranscript: true`, `sampleRateHz: 24000`, `numSteps: 8`,
`minimumRamMb: 3072`, pinned checksums, `license` containing `CC-BY-NC`,
attribution and non-commercial notes, verifies the root manifest layout, and
emits `models/syna-dhvaani-0.5-hi-bn-mnn-3.6.1-v1.1.zip`. A ZIP containing
only the six weight files (or a nested manifest) is rejected as missing
`syna-model.json` at its root.

**License warning:** upstream DhVaani-0.5 weights are CC-BY-NC-4.0,
experimental and non-commercial only. Community repository metadata marked
Apache-2.0 does not override the weights license. Never bundle DhVaani weights
in a commercial release; see `MODEL_LICENSES.md` and `THIRD_PARTY_NOTICES.md`.

### MNN runtime fetch

`app/build.gradle.kts` downloads the pinned MNN 3.6.1 ARM64 archive
during build (`downloadMnnLibs`), verifies archive SHA-256
`46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71` and each
extracted library, and stores them in ignored `app/src/main/jniLibs/`.
Reproduce manually with:

```bash
sh scripts/fetch-mnn-android.sh
# or: SYNA_MNN_ARCHIVE=/path/to/archive.zip sh scripts/fetch-mnn-android.sh
```

## Reference audio behavior

- **PocketTTS (English):** the voice-profile importer keeps the existing 3–30 s
  rule (clips >10 s are flagged and generation is disabled with a clear message;
  they are not silently trimmed). Runtime `max_reference_audio_len = 10` is
  pinned so runtime/UI limits match. Reference transcript is not required.
- **DhVaani (Hindi/Bengali/Hinglish):** clean single-speaker audio **3–10 s**,
  normalized mono PCM16 at 24 kHz; exact non-empty transcript required. Import
  rejects <3 s, >10 s, silent samples and blank transcripts. `DhVaani` treats
  reference conditioning as guidance, not training, and makes no cross-engine
  speaker identity claim.
- Profiles are language/engine-specific (`ttsEngine`, `modelVersion`,
  `validationState`) and stored per unique UUID sample directory; existing
  samples and assets (for example `Best Voice 1.wav`) are never overwritten.

## Import flow

1. Prepare or obtain the ZIP on internal storage or an SD card.
2. In Model Center, tap **Import model package (.zip)** and select the ZIP.
3. Review source size, estimated internal storage needed and available internal
   storage; at least 512 MB free is required. Confirm.
4. The app extracts into staging, checks manifest/files/checksums, and installs
   into `files/models/<id>/`.
5. In Voice Studio select the language/route and import a consented reference
   sample (with exact transcript for DhVaani/Hinglish).
6. In Voice Lab select language, voice, keep defaults (2 threads, low-memory
   mode ON, 8 DhVaani steps), and generate one short sentence first.

## Device guidance for a 4 GB phone

- Keep 2 CPU threads and low-memory mode ON. Never load PocketTTS and DhVaani
  together; the orchestrator unloads the previous engine.
- Published upstream DhVaani Linux x86 planning estimates for a 4 s utterance:
  ~1433 MB default / ~1154 MB low-memory peak RSS (~20% less RAM, ~24% slower).
  These are not Android measurements; the 4 GB target remains at risk until
  physically measured.
- Close memory-heavy apps; use Unload engine in Model Center; memory pressure
  triggers unload instead of keeping native weights resident.
- Use short scripts first; generation is chunked and serialized, and
  cancellation stops via progress callbacks without corrupting cache state.
- No `android:largeHeap`; no background model preload; cache/history can be
  cleared from Settings.

## Device evaluation checklist

- Verify package provenance, checksum, license and attribution.
- Verify every manifest path/checksum and reference rules.
- Test English/Hindi/Bengali separately; test Hinglish only under explicit
  opt-in and label results experimental.
- Measure load time, wall time/RTF, peak native/RSS memory, Java heap, free RAM,
  thermal throttling, battery drain and listening quality using
  `docs/BENCHMARKING.md` and `benchmarks/`.
- Do not infer accelerator (NNAPI/QNN/GPU) benefit without physical testing;
  current builds use CPU only.
- Test airplane mode after installation.
