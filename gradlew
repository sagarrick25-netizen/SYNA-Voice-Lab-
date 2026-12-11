#!/usr/bin/env sh
# Lightweight, checksum-pinned Gradle bootstrap launcher for environments where
# the standard Gradle wrapper JAR is not available in the source snapshot.
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.13
GRADLE_SHA256=20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78
USER_GRADLE_HOME=${GRADLE_USER_HOME:-"${HOME:-$APP_HOME}/.gradle"}
INSTALL_ROOT="$USER_GRADLE_HOME/syna-bootstrap"
GRADLE_HOME="$INSTALL_ROOT/gradle-$GRADLE_VERSION"

if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  command -v curl >/dev/null 2>&1 || { echo "curl is required to bootstrap Gradle $GRADLE_VERSION." >&2; exit 1; }
  command -v unzip >/dev/null 2>&1 || { echo "unzip is required to bootstrap Gradle $GRADLE_VERSION." >&2; exit 1; }
  if command -v sha256sum >/dev/null 2>&1; then
    CHECKSUM_TOOL="sha256sum"
  elif command -v shasum >/dev/null 2>&1; then
    CHECKSUM_TOOL="shasum"
  else
    echo "sha256sum or shasum is required to verify the Gradle distribution." >&2
    exit 1
  fi
  mkdir -p "$INSTALL_ROOT"
  ZIP="$INSTALL_ROOT/gradle-$GRADLE_VERSION-bin.zip"
  TMP="$INSTALL_ROOT/.gradle-$GRADLE_VERSION.tmp"
  echo "Downloading Gradle $GRADLE_VERSION (first run only)…" >&2
  curl --fail --location --retry 3 --output "$ZIP" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  if [ "$CHECKSUM_TOOL" = "sha256sum" ]; then
    ACTUAL_SHA256=$(sha256sum "$ZIP" | awk '{print $1}')
  else
    ACTUAL_SHA256=$(shasum -a 256 "$ZIP" | awk '{print $1}')
  fi
  [ "$ACTUAL_SHA256" = "$GRADLE_SHA256" ] || {
    rm -f "$ZIP"
    echo "Gradle distribution checksum verification failed." >&2
    exit 1
  }
  rm -rf "$TMP"
  mkdir -p "$TMP"
  unzip -q "$ZIP" -d "$TMP"
  rm -rf "$GRADLE_HOME"
  mv "$TMP/gradle-$GRADLE_VERSION" "$GRADLE_HOME"
  rm -rf "$TMP" "$ZIP"
fi
exec "$GRADLE_HOME/bin/gradle" -p "$APP_HOME" "$@"
