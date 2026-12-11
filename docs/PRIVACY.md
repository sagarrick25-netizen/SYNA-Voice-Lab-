# Privacy and responsible voice use

- Import only voices you own or have explicit, lawful permission to use.
- Confirm consent before creating a speaker profile.
- Do not use generated speech for impersonation, fraud, harassment, deception or misleading attribution.
- No cloud TTS, login, analytics SDK or internet permission is included in this foundation.
- Model files, original samples, normalized samples and generated audio are stored in app-private storage.
- Exports are user initiated through Android's document picker.
- Diagnostics must not contain raw voice samples, private scripts, transcripts or personal profile data.
- Deleting a profile must delete its original and normalized sample files. Clearing generation history must delete its stored output files.
- Model weights and voice data must never be committed to Git.

Voice recordings and speaker profiles are sensitive biometric-adjacent data. Keep retention minimal and provide clear deletion controls before production release.
