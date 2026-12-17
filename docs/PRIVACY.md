# Privacy and responsible voice use

- Import only voices you own or have explicit, lawful permission to use.
- Confirm consent before creating a speaker profile.
- Do not use generated speech for impersonation, fraud, harassment, deception or
  misleading attribution.
- No cloud TTS, login, analytics SDK or `INTERNET` permission is included.
- Model files, original samples, normalized samples and generated audio are
  stored in app-private storage (`files/models/`, `files/voice_samples/`,
  `files/generated_audio/`).
- Exports are user initiated through Android's document picker.
- Diagnostics must not contain raw voice samples, private scripts, transcripts
  or personal profile data.
- Deleting a profile deletes its original and normalized sample files; clearing
  generation history deletes stored output files; removing a model deletes its
  app-private directory.
- Model weights and voice data must never be committed to Git.
- Hinglish experimental opt-in changes only routing/normalization; it applies no
  automatic transliteration and makes no speaker identity claim. Reference
  conditioning is not training.
- Reference audio is sensitive: prefer short 3–10 s samples, avoid background
  speech, and delete test samples when finished.

Voice recordings and speaker profiles are sensitive biometric-adjacent data.
Keep retention minimal and provide clear deletion controls before production
release.
