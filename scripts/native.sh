#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
src=build/tinyasr
target=aarch64-linux-android
bin=${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin
bash scripts/endpoint.sh --target "$target"
out=app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
"$bin/aarch64-linux-android29-clang" -shared -fPIC -O2 -Wall -Werror -I"$src/include" \
    app/src/main/cpp/vox.c "build/endpoint/target/$target/release/libvox_endpoint.a" \
    -Wl,-z,max-page-size=16384,-z,defs,--exclude-libs,ALL,--gc-sections -ldl -lm -llog -o "$out/libvox.so"
"$bin/llvm-strip" --strip-unneeded "$out/libvox.so"
"$bin/llvm-readelf" -lW "$out/libvox.so" | awk '/ LOAD / {print; n++; if ($NF!="0x4000") exit 1} END {if(!n) exit 1}'
bash scripts/editor.sh
