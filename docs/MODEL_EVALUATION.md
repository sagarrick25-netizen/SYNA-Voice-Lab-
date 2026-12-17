# Model evaluation and language truth table

## Route truth table

| Route label | Language selection | Engine | Runtime contract | Reference input | Status |
| --- | --- | --- | --- | --- | --- |
| `PocketTTS — English` | `en`, `en-US` | sherpa-onnx PocketTTS INT8 (`OfflineTts`) | 7 ONNX/JSON files; CPU; 24 kHz | 3–10 s reference at generation (import allows 3–30 s; >10 s blocked); transcript not required | Existing English path; JVM tests; CI/device re-verification pending |
| `DhVaani — Hindi / Bengali (Experimental)` | `hi`, `hi-IN`, `bn`, `bn-IN` | Custom JNI + MNN 3.6.1 `Module` API | 6 pinned v1.1 MNN/BIN/TXT files, exact 145,643,949 bytes; CPU ARM64 | Clean 3–10 s mono PCM16 24 kHz + exact non-empty transcript | Added, not yet native-compiled/device-verified; non-commercial |
| `Hinglish — Experimental` | `hinglish` explicit opt-in | DhVaani only | Same as DhVaani | Same as DhVaani | Experimental opt-in; not natively trained/supported; no automatic transliteration |

Unsupported languages (e.g. Tamil) return “Unsupported language” and are never
silently routed. A selected engine is never swapped for another. Hinglish
requires the explicit checkbox and is displayed as `HINGLISH OPT-IN REQUIRED`
instead of `MODEL READY` before opt-in.

## Verified candidate contracts

| Candidate | Reference input | Language evidence | Important limitation |
| --- | --- | --- | --- |
| sherpa-onnx PocketTTS | Reference audio; no reference transcript | Official English INT8 archive documented/tested path | Only English enabled in this app; other upstream languages are not bundled or enabled |
| DhVaani-0.5 MNN v1.1 | Reference audio + exact transcript | Upstream project targets Hindi and Bengali | Experimental, CC-BY-NC-4.0 non-commercial; published measurements are Linux x86 only; conversion/upstream revision alignment unverified |
| ZipVoice Distill (`zh-en-emilia`) | Reference audio + matching transcript | Chinese/English upstream | Legacy manifest adapter only; upstream CC-BY-NC; no route assigned in the hybrid UI |
| LiteRT PocketTTS community export | Own LiteRT contract | Community model card | Not wired into this app; evaluate separately |

Official / project references:

- PocketTTS: https://huggingface.co/kyutai/pocket-tts and https://github.com/kyutai-labs/pocket-tts
- sherpa-onnx PocketTTS docs: https://k2-fsa.github.io/sherpa/onnx/tts/pocket.html
- ZipVoice docs: https://k2-fsa.github.io/sherpa/onnx/tts/zipvoice.html
- ZipVoice model card: https://huggingface.co/k2-fsa/ZipVoice
- DhVaani-0.5 upstream: https://github.com/ARTPARK-IISc/DhVaani-0.5
- DhVaani MNN conversion: https://github.com/Bbkblo/DhVaani-0.5-MNN
- MNN runtime: https://github.com/alibaba/MNN
- sherpa-onnx Kotlin API: https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/kotlin-api/Tts.kt

## Capability gate

The app never hardcodes support from a manifest alone: `ModelPackageContract`
validates pinned DhVaani model version/checksums/files and `LanguageRouting` /
`LanguageSupport` enforce engine-language pairings. A manifest is not proof of
quality: before claiming support, test pronunciation, intelligibility, speaker
similarity, listening quality, stability and license compliance on a physical
device. Reference conditioning is not training; speaker identity is not
guaranteed across engines or profiles.

Text normalization is NFC + whitespace only; pronunciation rules are explicit
language-scoped substitutions. No phonemizer or transliteration is implied, and
Hinglish normalization performs no automatic transliteration.

## Fine-tuning boundary

This app is an inference and voice-profile workstation. It does not train or
fine-tune weights on Android. No Python runtime/backend or training scripts are
included. Native code is C++17 for the MNN JNI backend only.

## Device evaluation checklist

- Verify package provenance, checksums, total bytes and license attribution.
- Verify every manifest file path/checksum and reference duration/transcript
  rule; verify v1.0 DhVaani packages are rejected.
- Test English, Hindi, Bengali and (opt-in only) Hinglish separately.
- Measure initialization/load time, wall time/RTF, peak native/RSS memory, Java
  heap, free RAM, thermal throttling, battery drain and listening quality.
- Compare CPU baseline against any future accelerator path only on actual
  devices; current build uses CPU.
- Test airplane mode after model installation and confirm no network permission.
- Never claim laughter, emotion or expressive control capabilities.
