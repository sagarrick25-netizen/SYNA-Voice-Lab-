#!/usr/bin/env sh
# Reproducible packaging of the pinned DhVaani-0.5 v1.1 MNN Android package.
#
# This script never downloads weights and never uses Python. It takes a local
# directory containing the six pinned files from Bbkblo/DhVaani-0.5-MNN at the
# pinned revision (plus optional model.json), verifies every SHA-256 and the
# exact total byte count, and writes a validated syna-model.json into a ZIP.
#
# Usage:
#   sh scripts/prepare-dhvaani-model.sh <source-dir> [output-dir]
#
# The upstream DhVaani-0.5 weights are CC-BY-NC-4.0 (non-commercial) and the
# generated ZIP/weights must never be committed to Git.
set -eu

SOURCE_REPO="Bbkblo/DhVaani-0.5-MNN"
SOURCE_REVISION="9ecccbbba2d6269dc083ab1975800de8b0dbe1c1"
UPSTREAM_REPO="ARTPARK-IISc/DhVaani-0.5"
UPSTREAM_REVISION="582a342b3eb310f973a8e0af06798b453234b6ab"
MODEL_VERSION="1.1-mnn-3.6.1"
MNN_VERSION="3.6.1"
REQUIRED_TOTAL_BYTES="145643949"
OUTPUT_NAME="syna-dhvaani-0.5-hi-bn-mnn-3.6.1-v1.1.zip"

# Pinned v1.1 file SHA-256 values (six required files).
TEXT_ENCODER_SHA="8c0fbd7879696a9d684e3cbe692ac2b0c270f3e1602bc28408bfef68a0444087"
FM_DECODER_SHA="82db32d59c9bb704f3960db3601660d5526ddc3c2aec7e5c61f923c56ce6144d"
VOCODER_BACKBONE_SHA="3334fd7a07b61b794fa540d1b1e8b738ac79b062128768c6229eaf9dffabfd8c"
MEL_FB_SHA="11ac0227ea00a0b7e8722cd73711b5beac95971362e26404e8d9b3ea62235ddd"
VOCOS_HEAD_SHA="dee985ae540e38f47f4cf6d5b4d6dc0916244e3b47ea72aabb6aa9cef31533d5"
TOKENS_SHA="5ab10f795d0231bcc800defc1213cec4d0bf59b840711daa67e51ab318b38cf8"
OPTIONAL_MODEL_JSON_SHA="6aa1712ffa270a6f01885bdb51b2f466cf758e9489f62146faeb4113fc27dfaf"

MODEL_FILES="text_encoder_int8.mnn fm_decoder_int8.mnn vocoder_backbone.mnn mel_fb.bin vocos_head.bin tokens.txt"

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
[ $# -ge 1 ] || {
    printf 'usage: %s <source-dir> [output-dir]\n' "$0" >&2
    printf '  <source-dir> must contain the six pinned DhVaani-0.5 v1.1 files.\n' >&2
    exit 2
}
SOURCE_DIR_RAW=$1
OUTPUT_DIR=${2:-"$ROOT/models"}
[ -d "$SOURCE_DIR_RAW" ] || {
    printf 'error: source directory does not exist: %s\n' "$SOURCE_DIR_RAW" >&2
    exit 1
}
SOURCE_DIR=$(CDPATH= cd -- "$SOURCE_DIR_RAW" && pwd)
mkdir -p "$OUTPUT_DIR"
OUTPUT_DIR=$(CDPATH= cd -- "$OUTPUT_DIR" && pwd)

WORK=$(mktemp -d "${TMPDIR:-$OUTPUT_DIR}/syna-dhvaani.XXXXXX")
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

for tool in zip unzip; do
    command -v "$tool" >/dev/null 2>&1 || die "$tool is required."
done

STAGE="$WORK/package"
mkdir "$STAGE"

TOTAL=0
for file in $MODEL_FILES; do
    [ -f "$SOURCE_DIR/$file" ] || die "missing required file: $file"
    [ -s "$SOURCE_DIR/$file" ] || die "required file is empty: $file"
    cp "$SOURCE_DIR/$file" "$STAGE/$file"
    size=$(wc -c < "$STAGE/$file" | tr -d ' ')
    TOTAL=$((TOTAL + size))
done

[ "$TOTAL" = "$REQUIRED_TOTAL_BYTES" ] || die \
    "required files total $TOTAL bytes; the pinned v1.1 package requires $REQUIRED_TOTAL_BYTES bytes."

check_sha() {
    file=$1
    expected=$2
    actual=$(sha256_file "$STAGE/$file")
    [ "$actual" = "$expected" ] || die "$file SHA-256 mismatch: expected $expected, got $actual"
}

check_sha text_encoder_int8.mnn "$TEXT_ENCODER_SHA"
check_sha fm_decoder_int8.mnn "$FM_DECODER_SHA"
check_sha vocoder_backbone.mnn "$VOCODER_BACKBONE_SHA"
check_sha mel_fb.bin "$MEL_FB_SHA"
check_sha vocos_head.bin "$VOCOS_HEAD_SHA"
check_sha tokens.txt "$TOKENS_SHA"

# Optional pinned conversion metadata. Validate it when present; never download it.
EXTRA_CHECKSUM_ENTRY=""
MODEL_JSON_ZIP_ARG=""
if [ -f "$SOURCE_DIR/model.json" ]; then
    [ -s "$SOURCE_DIR/model.json" ] || die "optional model.json is empty."
    cp "$SOURCE_DIR/model.json" "$STAGE/model.json"
    check_sha model.json "$OPTIONAL_MODEL_JSON_SHA"
    EXTRA_CHECKSUM_ENTRY="model.json"
    MODEL_JSON_ZIP_ARG="model.json"
fi

cat > "$STAGE/NOTICE.txt" <<EOF
DhVaani-0.5 MNN package (pinned conversion ${MODEL_VERSION})
Converted model source: https://github.com/${SOURCE_REPO} at revision ${SOURCE_REVISION}
Upstream DhVaani-0.5 weights: https://github.com/${UPSTREAM_REPO} (pinned revision ${UPSTREAM_REVISION} in project metadata)
Runtime: Alibaba MNN ${MNN_VERSION} (Apache-2.0)

LICENSE WARNING: The upstream DhVaani-0.5 model weights are licensed under
Creative Commons Attribution-NonCommercial 4.0 International (CC-BY-NC-4.0).
This package is for non-commercial experimental use only. Community repository
metadata that declares Apache-2.0 does not override the upstream weights license.
Do not bundle these weights in a commercial release. Review THIRD_PARTY_NOTICES.md
and MODEL_LICENSES.md in the SYNA Voice Lab repository before any distribution.
EOF
NOTICE_SHA=$(sha256_file "$STAGE/NOTICE.txt")

# Build the manifest checksum block (all entries must be valid 64-hex SHA-256).
if [ -n "$EXTRA_CHECKSUM_ENTRY" ]; then
    MODEL_JSON_CHECKSUM_LINE="    \"model.json\": \"$OPTIONAL_MODEL_JSON_SHA\","
else
    MODEL_JSON_CHECKSUM_LINE=""
fi

cat > "$STAGE/syna-model.json" <<EOF
{
  "schemaVersion": 1,
  "id": "dhvaani-0.5-hi-bn-mnn-3.6.1-v1.1",
  "displayName": "DhVaani-0.5 Hindi / Bengali MNN (Experimental)",
  "engine": "dhvaani",
  "modelVersion": "${MODEL_VERSION}",
  "license": "CC-BY-NC-4.0 (upstream DhVaani-0.5 weights, non-commercial); Apache-2.0 (MNN runtime and conversion metadata)",
  "attribution": "DhVaani-0.5 by ARTPARK-IISc; MNN v1.1 conversion by ${SOURCE_REPO}; MNN runtime by Alibaba MNN",
  "sourceUrl": "https://github.com/${SOURCE_REPO}/tree/${SOURCE_REVISION}",
  "supportedLanguages": ["hi", "bn"],
  "requiresReferenceTranscript": true,
  "sampleRateHz": 24000,
  "numSteps": 8,
  "minimumRamMb": 3072,
  "files": {
    "dhvaaniTextEncoder": "text_encoder_int8.mnn",
    "dhvaaniFmDecoder": "fm_decoder_int8.mnn",
    "dhvaaniVocoderBackbone": "vocoder_backbone.mnn",
    "dhvaaniMelFb": "mel_fb.bin",
    "dhvaaniVocosHead": "vocos_head.bin",
    "dhvaaniTokens": "tokens.txt"
  },
  "checksums": {
    "text_encoder_int8.mnn": "$TEXT_ENCODER_SHA",
    "fm_decoder_int8.mnn": "$FM_DECODER_SHA",
    "vocoder_backbone.mnn": "$VOCODER_BACKBONE_SHA",
    "mel_fb.bin": "$MEL_FB_SHA",
    "vocos_head.bin": "$VOCOS_HEAD_SHA",
    "tokens.txt": "$TOKENS_SHA",
${MODEL_JSON_CHECKSUM_LINE}
    "NOTICE.txt": "$NOTICE_SHA"
  },
  "notes": "EXPERIMENTAL / NON-COMMERCIAL ONLY. Upstream DhVaani-0.5 weights are CC-BY-NC-4.0; community Apache-2.0 metadata does not override the weights license. Requires 3-10 s clean single-speaker reference audio and its exact non-empty transcript; reference conditioning is not training. Default low-memory mode on 4 GB phones; published upstream Linux x86 planning estimates are ~1433 MB default / ~1154 MB lowMemory peak RSS, not Android measurements. Never bundle weights in a commercial release. v1.0 conversions are rejected."
}
EOF

ZIP="$WORK/$OUTPUT_NAME"
# MODEL_JSON_ZIP_ARG is empty unless the pinned optional model.json is present.
if [ -n "$MODEL_JSON_ZIP_ARG" ]; then
    ( cd "$STAGE" && zip -X -q -9 "$ZIP" syna-model.json NOTICE.txt $MODEL_FILES model.json )
else
    ( cd "$STAGE" && zip -X -q -9 "$ZIP" syna-model.json NOTICE.txt $MODEL_FILES )
fi
unzip -tq "$ZIP" >/dev/null
unzip -Z1 "$ZIP" > "$WORK/zip-entries.txt"
grep -qx "syna-model.json" "$WORK/zip-entries.txt" || die \
    "generated ZIP is missing syna-model.json at its root."
if grep -E '(^|/)syna-model\.json$' "$WORK/zip-entries.txt" | grep -vqx "syna-model\.json"; then
    die "generated ZIP contains syna-model.json outside its root."
fi
if grep -q '/' "$WORK/zip-entries.txt"; then
    die "generated ZIP contains nested paths; package files must be at the ZIP root."
fi
mv "$ZIP" "$OUTPUT_DIR/$OUTPUT_NAME"

printf 'Created: %s\n' "$OUTPUT_DIR/$OUTPUT_NAME"
printf 'ZIP SHA-256: %s\n' "$(sha256_file "$OUTPUT_DIR/$OUTPUT_NAME")"
printf 'Required model files total: %s bytes\n' "$TOTAL"
printf 'WARNING: DhVaani-0.5 weights are CC-BY-NC-4.0 non-commercial; do not commit or commercially redistribute this ZIP.\n'
