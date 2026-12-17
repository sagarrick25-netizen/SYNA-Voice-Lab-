# Repeatable benchmark datasets

Each file is UTF-8 text with one sentence per line. Run the same sentence list
unchanged on every device/build so results are comparable. Do not mix languages
in one result row; keep English, Hindi, Bengali and Hinglish separate.

- `en.txt` — English regression (PocketTTS route)
- `hi.txt` — Hindi (DhVaani route)
- `bn.txt` — Bengali (DhVaani route)
- `hinglish_experimental.txt` — explicit opt-in experimental Hinglish (DhVaani route only)

Hinglish is not natively supported or trained; results are reported only as
experimental observations and never as proof of native Hinglish support. Never
claim laughter, emotion or expressive control from these tests.

Use the protocol in `docs/BENCHMARKING.md`.
