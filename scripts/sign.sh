#!/usr/bin/env bash
# Keep the release keystore outside the checkout and never pass a password on the command line.
set -euo pipefail
cd "$(dirname "$0")/.."
tools="$ANDROID_HOME/build-tools/35.0.0"
keydir=${VOX_KEY_DIR:?Set VOX_KEY_DIR to the private signing directory}
input=${1:-app/build/outputs/apk/release/app-release-unsigned.apk}
output=build/VOX-0.1.4-arm64-release.apk
mkdir -p build
"$tools/zipalign" -c -P 16 4 "$input"
"$tools/apksigner" sign --ks "$keydir/vox.p12" --ks-key-alias vox \
    --ks-pass "file:$keydir/password" --alignment-preserved true --v1-signing-enabled false --v4-signing-enabled false --out "$output" "$input"
"$tools/apksigner" verify --verbose --print-certs "$output"
scripts/verify.sh "$output"
(cd build && sha256sum VOX-0.1.4-arm64-release.apk > VOX-0.1.4-arm64-release.apk.sha256)
