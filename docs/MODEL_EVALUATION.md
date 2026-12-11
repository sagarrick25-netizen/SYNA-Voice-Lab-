# Model evaluation and language truth table

## Verified candidate contracts

| Candidate | Reference input | Language evidence | Important limitation |
|---|---|---|---|
| sherpa-onnx PocketTTS | Reference audio; no reference transcript | Upstream PocketTTS model card lists English, French, German, Portuguese, Italian and Spanish. | The exact sherpa-onnx ONNX archive must be checked before enabling any language beyond the language(s) proven by that archive. Community conversions may add other languages, but are separate artifacts. |
| sherpa-onnx ZipVoice Distill (`zh-en-emilia`) | Reference audio plus its matching transcript | Chinese and English | The upstream `k2-fsa/ZipVoice` pretrained model is identified as CC-BY-NC in its model card. Treat as non-commercial unless the exact selected artifact's license is independently confirmed otherwise. |
| LiteRT PocketTTS community export | Reference audio through its own LiteRT model contract | Model card advertises seven language packs and Android support | Separate runtime and package format; not wired into the current sherpa-onnx adapter. Evaluate on target Android devices before choosing it over sherpa-onnx. |

Official references:

- PocketTTS model card (six upstream languages, CC-BY-4.0, community Hindi model listing): https://huggingface.co/kyutai/pocket-tts
- sherpa-onnx PocketTTS Android/runtime documentation: https://k2-fsa.github.io/sherpa/onnx/tts/pocket.html
- sherpa-onnx ZipVoice documentation: https://k2-fsa.github.io/sherpa/onnx/tts/zipvoice.html
- ZipVoice model card and license: https://huggingface.co/k2-fsa/ZipVoice
- LiteRT PocketTTS Android export (community conversion): https://huggingface.co/litert-community/pocket-tts
- sherpa-onnx Android Kotlin API: https://github.com/k2-fsa/sherpa-onnx/blob/master/sherpa-onnx/kotlin-api/Tts.kt

## Current app capability gate

The app does not hardcode a claim that Hindi, Hinglish, Bengali or Tamil is supported. The model manifest declares language codes, and the engine checks the requested code before inference. A manifest is not proof by itself: before a model package is published, validate the model card, tokenizer/phonemizer, test utterances, pronunciation, intelligibility, speaker similarity, and license. A language should only be enabled after those checks. PocketTTS upstream documents six languages, and its model card lists a community Hindi fine-tune; neither fact proves that a Hindi model has been exported to the exact sherpa-onnx Android package format used here. Hindi remains disabled until that artifact is converted, licensed, and tested end-to-end. Bengali and Tamil are likewise not enabled by the current TTS candidates.

The provided sherpa-onnx `OfflineTts` adapter is wired for PocketTTS and ZipVoice. A successful Kotlin compile or native model load is not evidence of correct voice cloning. Acceptance requires a reference-conditioned generation run with a known reference sample and a listenable output.

## Fine-tuning boundary

This app is an inference and voice-profile workstation. It does not train or fine-tune model weights on Android. A separately prepared, licensed, compatible model may be imported only when it has been exported to the exact ONNX layout and runtime contract described by the manifest. No Python runtime, Python backend, Python training script or Python dependency is included in this project.

## Device evaluation checklist

- Verify model archive provenance, checksum, license and attribution.
- Verify every manifest file path and ONNX input/output contract.
- Verify reference sample rate, duration and transcript requirements.
- Test English/Chinese and each declared language separately.
- Measure load time, generation latency, real-time factor, memory, storage, thermal throttling and battery drain.
- Compare CPU baseline against supported NNAPI/QNN paths only on actual devices; do not assume accelerators are faster.
- Test airplane mode after model installation.
