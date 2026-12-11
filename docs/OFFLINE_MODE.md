# Offline mode

After a compatible model package and voice sample have been imported, generation is designed to run locally. The Android manifest intentionally contains no `INTERNET` permission. Model import uses the Storage Access Framework and copies model files into app-private storage.

Offline acceptance test:

1. Install the app and import a model package.
2. Import a reference sample you own or are authorized to use; confirm consent.
3. Activate the model and generate a short script.
4. Enable airplane mode.
5. Generate again, play the output and export a WAV to a user-selected location.
6. Confirm that no network request is needed and no audio or text is transmitted.

A model download/catalog feature is not implemented in this foundation. If added later, it must be opt-in, show size/license/checksum, require explicit confirmation, verify integrity, and resume safely.
