#!/usr/bin/env sh
# Reproducible preparation of the English PocketTTS INT8 model package.
# Requires: curl, tar with bzip2 support, unzip, zip, and sha256sum (or shasum).
# No Python is used. Model weights and the generated ZIP must never be committed.
set -eu

MODEL_NAME="sherpa-onnx-pocket-tts-int8-2026-01-26"
ARCHIVE_NAME="${MODEL_NAME}.tar.bz2"
SOURCE_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${ARCHIVE_NAME}"
# Published by the official GitHub release asset digest on 2026-11-21.
EXPECTED_ARCHIVE_SHA256="f4da7c7bd465f7b91e89191487fe90504396a51d6f0bcf94d0787633e2657293"
OUTPUT_NAME="syna-pockettts-english.zip"

MODEL_FILES="lm_flow.int8.onnx lm_main.int8.onnx encoder.onnx decoder.int8.onnx text_conditioner.onnx vocab.json token_scores.json"

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
OUTPUT_DIR=${1:-"$ROOT/models"}
mkdir -p "$OUTPUT_DIR"
OUTPUT_DIR=$(CDPATH= cd -- "$OUTPUT_DIR" && pwd)

WORK=$(mktemp -d "${TMPDIR:-$OUTPUT_DIR}/syna-pockettts.XXXXXX")
trap 'rm -rf "$WORK"' EXIT INT TERM

die() {
    printf 'error: %s\n' "$*" >&2
    exit 1
}

sha256_file() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | awk '{print $1}'
    elif command -v shasum >/dev/null 2>&1; then
        shasum -a 256 "$1" | awk '{print $1}'
    else
        die "sha256sum or shasum is required."
    fi
}

for tool in curl tar unzip zip; do
    command -v "$tool" >/dev/null 2>&1 || die "$tool is required."
done

ARCHIVE="$WORK/$ARCHIVE_NAME"
if [ -n "${SYNA_POCKETTTS_ARCHIVE:-}" ]; then
    [ -f "$SYNA_POCKETTTS_ARCHIVE" ] || die "SYNA_POCKETTTS_ARCHIVE does not point to a file."
    cp "$SYNA_POCKETTTS_ARCHIVE" "$ARCHIVE"
else
    printf 'Downloading official PocketTTS archive...\n'
    curl --fail --location --retry 3 --connect-timeout 30 --output "$ARCHIVE" "$SOURCE_URL"
fi

ACTUAL_SHA256=$(sha256_file "$ARCHIVE")
[ "$ACTUAL_SHA256" = "$EXPECTED_ARCHIVE_SHA256" ] || die \
    "archive SHA-256 mismatch: expected $EXPECTED_ARCHIVE_SHA256, got $ACTUAL_SHA256"

# Validate entry names before extraction. The official archive has one top-level directory.
tar -tjf "$ARCHIVE" > "$WORK/entries.txt"
[ -s "$WORK/entries.txt" ] || die "archive listing is empty."
while IFS= read -r entry; do
    [ -n "$entry" ] || die "archive contains an empty path."
    case "$entry" in
        /*) die "archive contains an absolute path: $entry" ;;
        *\\*) die "archive contains a backslash path: $entry" ;;
    esac
    case "/$entry/" in
        */../*) die "archive contains a parent traversal path: $entry" ;;
    esac
done < "$WORK/entries.txt"
TOP_LEVEL=$(sed 's#/.*##' "$WORK/entries.txt" | sort -u)
[ "$TOP_LEVEL" = "$MODEL_NAME" ] || die "unexpected archive top level: $TOP_LEVEL"

mkdir "$WORK/extracted"
# The entry names were validated above. Extraction runs as the invoking user,
# so archive ownership and setuid metadata are not applied to app package files.
tar -xjf "$ARCHIVE" -C "$WORK/extracted"
SOURCE_DIR="$WORK/extracted/$MODEL_NAME"
[ -d "$SOURCE_DIR" ] || die "extracted model directory is missing."

for file in $MODEL_FILES; do
    [ -s "$SOURCE_DIR/$file" ] || die "required model file is missing or empty: $file"
done
[ -s "$SOURCE_DIR/LICENSE" ] || die "LICENSE is missing or empty."
[ -s "$SOURCE_DIR/README.md" ] || die "README.md is missing or empty."

STAGE="$WORK/package"
mkdir "$STAGE"
for file in $MODEL_FILES LICENSE README.md; do
    cp "$SOURCE_DIR/$file" "$STAGE/$file"
done

LM_FLOW_SHA=$(sha256_file "$STAGE/lm_flow.int8.onnx")
LM_MAIN_SHA=$(sha256_file "$STAGE/lm_main.int8.onnx")
ENCODER_SHA=$(sha256_file "$STAGE/encoder.onnx")
DECODER_SHA=$(sha256_file "$STAGE/decoder.int8.onnx")
TEXT_CONDITIONER_SHA=$(sha256_file "$STAGE/text_conditioner.onnx")
VOCAB_SHA=$(sha256_file "$STAGE/vocab.json")
TOKEN_SCORES_SHA=$(sha256_file "$STAGE/token_scores.json")
LICENSE_SHA=$(sha256_file "$STAGE/LICENSE")
README_SHA=$(sha256_file "$STAGE/README.md")

cat > "$STAGE/syna-model.json" <<EOF
{
  "schemaVersion": 1,
  "id": "pockettts-english-int8-2026-01-26",
  "displayName": "PocketTTS English INT8",
  "engine": "pocket",
  "modelVersion": "int8-2026-01-26",
  "license": "CC-BY-4.0 (model weights); Apache-2.0 (export code)",
  "attribution": "Kyutai PocketTTS; ONNX export by KevinAHM; sherpa-onnx archive by k2-fsa",
  "sourceUrl": "$SOURCE_URL",
  "sourceArchiveSha256": "$EXPECTED_ARCHIVE_SHA256",
  "supportedLanguages": ["en"],
  "requiresReferenceTranscript": false,
  "sampleRateHz": 24000,
  "numSteps": 5,
  "minimumRamMb": 3072,
  "files": {
    "pocketLmFlow": "lm_flow.int8.onnx",
    "pocketLmMain": "lm_main.int8.onnx",
    "pocketEncoder": "encoder.onnx",
    "pocketDecoder": "decoder.int8.onnx",
    "pocketTextConditioner": "text_conditioner.onnx",
    "pocketVocabJson": "vocab.json",
    "pocketTokenScoresJson": "token_scores.json"
  },
  "checksums": {
    "lm_flow.int8.onnx": "$LM_FLOW_SHA",
    "lm_main.int8.onnx": "$LM_MAIN_SHA",
    "encoder.onnx": "$ENCODER_SHA",
    "decoder.int8.onnx": "$DECODER_SHA",
    "text_conditioner.onnx": "$TEXT_CONDITIONER_SHA",
    "vocab.json": "$VOCAB_SHA",
    "token_scores.json": "$TOKEN_SCORES_SHA",
    "LICENSE": "$LICENSE_SHA",
    "README.md": "$README_SHA"
  },
  "notes": "English only. Use a reference clip you own or are authorized to use. First run: try one short sentence on the 4 GB target phone before longer scripts. Source archive SHA-256 and per-file SHA-256 values are recorded; LICENSE and README are preserved. The archive README says CC-BY-4.0 for weights and Apache-2.0 for code; commercial redistribution still requires license clarification."
}
EOF

ZIP="$WORK/$OUTPUT_NAME"
( cd "$STAGE" && zip -X -q -9 "$ZIP" syna-model.json LICENSE README.md $MODEL_FILES )
unzip -tq "$ZIP" >/dev/null
mv "$ZIP" "$OUTPUT_DIR/$OUTPUT_NAME"

printf 'Created: %s\n' "$OUTPUT_DIR/$OUTPUT_NAME"
printf 'ZIP SHA-256: %s\n' "$(sha256_file "$OUTPUT_DIR/$OUTPUT_NAME")"
printf 'Source archive SHA-256: %s\n' "$EXPECTED_ARCHIVE_SHA256"
