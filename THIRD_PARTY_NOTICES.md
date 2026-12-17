# Third-party notices

SYNA Voice Lab is an offline Android workstation. **No model weights are bundled
in this repository or in the APK.** The notices below cover the runtime code
and the model packages users may import separately.

## Runtime dependencies

### sherpa-onnx Android AAR 2.0.4

- Project: https://github.com/k2-fsa/sherpa-onnx
- License: Apache License 2.0 (see the upstream repository for the complete
  license and bundled third-party notices).
- Distribution: the Gradle build downloads the official
  `sherpa-onnx-2.0.4.aar` from the GitHub release and verifies SHA-256
  `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc`.
  The AAR is not committed to Git.

### Alibaba MNN 3.6.1

- Project: https://github.com/alibaba/MNN
- License: Apache License 2.0. The license text is preserved at
  `app/src/main/cpp/mnn/LICENSE.txt`.
- Pinned headers: `app/src/main/cpp/mnn/include/` (MNN 3.6.1).
- Pinned Android runtime archive:
  `mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan.zip`, SHA-256
  `46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71`.
  Only the `arm64-v8a` CPU shared libraries (`libMNN.so`, `libMNN_Express.so`,
  `libc++_shared.so`) are packaged; the downloaded binaries are ignored by Git.

## Model packages (user-imported, never committed)

### PocketTTS English INT8 package

- Source: `sherpa-onnx-pocket-tts-int8-2026-01-26.tar.bz2` from the official
  k2-fsa/sherpa-onnx release, SHA-256
  `f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293`.
- Upstream model: Kyutai PocketTTS, https://github.com/kyutai-labs/pocket-tts.
- ONNX export by KevinAHM, https://github.com/KevinAHM/pocket-tts-onnx-export.
- License found in the official archive: model weights CC-BY-4.0; export code
  Apache-2.0. Preserve the archive `LICENSE` and `README.md` alongside the
  weights. Commercial redistribution has not been independently cleared.
- Attribution: Kyutai PocketTTS; ONNX export by KevinAHM; sherpa-onnx archive
  packaging by k2-fsa.

### DhVaani-0.5 MNN conversion (experimental, non-commercial)

- Upstream weights: ARTPARK-IISc/DhVaani-0.5,
  https://github.com/ARTPARK-IISc/DhVaani-0.5.
- **Upstream weights license: Creative Commons
  Attribution-NonCommercial 4.0 International (CC-BY-NC-4.0).**
- MNN conversion: Bbkblo/DhVaani-0.5-MNN, pinned v1.1 revision
  `9ecccbbba2d6269dc083ab1975800de8b0dbe1c1`.
- Conversion/runtime metadata in that community repository is marked
  Apache-2.0, but that metadata **does not override** the upstream weights
  license. SYNA Voice Lab treats the converted weights as
  **CC-BY-NC-4.0, experimental and non-commercial only**.
- Attribution: DhVaani-0.5 by ARTPARK-IISc; MNN conversion by
  Bbkblo/DhVaani-0.5-MNN; MNN runtime by Alibaba MNN.

## Application code

Application code in this repository is provided without a separate license file
in the snapshot; upstream dependencies keep their own licenses. Review
`MODEL_LICENSES.md` before distributing model packages, and do not bundle
DhVaani weights in a commercial release.
