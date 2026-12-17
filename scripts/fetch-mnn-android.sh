#!/usr/bin/env sh
# Reproducible fetch of the pinned MNN 3.6.1 Android ARM64 CPU runtime libraries.
# Downloads the official release archive, verifies its SHA-256, extracts only the
# three required arm64-v8a shared libraries into app/src/main/jniLibs/arm64-v8a,
# and verifies each file. No Python is used. Downloaded binaries are not committed.
set -eu

MNN_VERSION="3.6.1"
ARCHIVE_NAME="mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan.zip"
SOURCE_URL="https://github.com/alibaba/MNN/releases/download/${MNN_VERSION}/${ARCHIVE_NAME}"
EXPECTED_ARCHIVE_SHA256="46dc7e86d45b8d4e957db81d2603e0b7f6c9ce9b84092ffdcee1b843cbfc9d71"
ARCHIVE_ROOT="mnn_3.6.1_android_armv7_armv8_cpu_opencl_vulkan/arm64-v8a"

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
DEST_DIR=${1:-"$ROOT/app/src/main/jniLibs/arm64-v8a"}
mkdir -p "$DEST_DIR"
DEST_DIR=$(CDPATH= cd -- "$DEST_DIR" && pwd)

WORK=$(mktemp -d "${TMPDIR:-$DEST_DIR}/syna-mnn.XXXXXX")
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

for tool in curl unzip; do
    command -v "$tool" >/dev/null 2>&1 || die "$tool is required."
done

# Name: SHA-256 pairs for the arm64-v8a libraries packaged by the app.
verify_lib() {
    name=$1
    expected=$2
    [ -f "$DEST_DIR/$name" ] || die "missing $name after extraction."
    actual=$(sha256_file "$DEST_DIR/$name")
    [ "$actual" = "$expected" ] || die "$name SHA-256 mismatch: expected $expected, got $actual"
}

LIB_MNN_SHA="c91fb9e65ef45477406583cf374978c61713318893f6af473aecdafed4c17f60"
LIB_EXPRESS_SHA="9ca5408083d241b4aa63f69194d845615b3fc5ed83bd47fce90c820b22093b69"
LIB_STL_SHA="f9992c4ba6b7c5a716e3a202fceb1ce029d6a2b0605838ac6b3219f489dd7970"

if [ -n "${SYNA_MNN_ARCHIVE:-}" ]; then
    [ -f "$SYNA_MNN_ARCHIVE" ] || die "SYNA_MNN_ARCHIVE does not point to a file."
    ARCHIVE="$SYNA_MNN_ARCHIVE"
else
    ARCHIVE="$WORK/$ARCHIVE_NAME"
    printf 'Downloading official MNN %s Android archive...\n' "$MNN_VERSION"
    curl --fail --location --retry 3 --connect-timeout 30 --output "$ARCHIVE" "$SOURCE_URL"
fi

ACTUAL_SHA256=$(sha256_file "$ARCHIVE")
[ "$ACTUAL_SHA256" = "$EXPECTED_ARCHIVE_SHA256" ] || die \
    "archive SHA-256 mismatch: expected $EXPECTED_ARCHIVE_SHA256, got $ACTUAL_SHA256"

for lib in libMNN.so libMNN_Express.so libc++_shared.so; do
    entry="$ARCHIVE_ROOT/$lib"
    unzip -Z1 "$ARCHIVE" | grep -qx "$entry" || die "archive is missing $entry"
    unzip -p "$ARCHIVE" "$entry" > "$WORK/$lib"
done

# Verify staged files before replacing destination copies.
MOVED=0
for lib in libMNN.so libMNN_Express.so libc++_shared.so; do
    cp "$WORK/$lib" "$DEST_DIR/$lib"
    MOVED=1
done
[ "$MOVED" = "1" ] || die "nothing extracted."
verify_lib libMNN.so "$LIB_MNN_SHA"
verify_lib libMNN_Express.so "$LIB_EXPRESS_SHA"
verify_lib libc++_shared.so "$LIB_STL_SHA"

printf 'Installed MNN %s ARM64 libraries in: %s\n' "$MNN_VERSION" "$DEST_DIR"
printf 'MNN headers and Apache-2.0 LICENSE are pinned in app/src/main/cpp/mnn.\n'
