# Offline mode

Generation runs locally once a compatible model package and voice sample have
been imported. The Android manifest intentionally contains no `INTERNET`
permission. Model import uses the Storage Access Framework and copies validated
files into app-private storage. Build-time downloads (Gradle dependencies,
sherpa-onnx AAR, MNN libraries) are development/CI steps, not runtime downloads;
the app never downloads or updates model weights.

Offline acceptance test (physical device, after CI build):

1. Install the debug APK and import the model package(s) and consented reference
   sample(s) while online or via local files.
2. Select the language and activate the matching model. Confirm only the
   selected engine loads at generation time.
3. Generate a short English script. Then unload and generate a short Hindi or
   Bengali script with exact transcript (Hinglish only if explicit opt-in).
4. Enable airplane mode.
5. Generate again for each route, play the output and export a WAV to a
   user-selected location.
6. Confirm no network request is needed, no audio or text is transmitted, and
   model/generation state remains local.
7. Confirm Unload engine and memory-pressure unload leave the app responsive.

A model download/catalog feature is not implemented. If added later, it must be
opt-in, show size/license/checksum/non-commercial warnings, require explicit
confirmation, and verify immutable pinned integrity.
