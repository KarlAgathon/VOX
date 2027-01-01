#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
mkdir -p build/llama
cd build
rev=a7a98e0fffed794396b3fbad4dcdbbc184963645
test -f llama.tar.gz || curl -fsSL --retry 3 "https://codeload.github.com/ggml-org/llama.cpp/tar.gz/$rev" -o llama.tar.gz
echo '4d78e6aa4a9124b58dff994416525294fbab2990fe905a640d4cbd26bf563a31  llama.tar.gz' | sha256sum -c -
tar xzf llama.tar.gz --strip-components=1 -C llama --wildcards '*/src/*' '*/include/*' '*/LICENSE'
cd llama
export bin=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin
mkdir -p obj
compile() {
    local compiler="$bin/aarch64-linux-android29-clang" std=c11 out="obj/${1//\//_}.o"
    out=${out//.._/}
    if [[ $1 == *.cpp ]]; then compiler+=++; std=c++17; fi
    if [[ $out -nt $1 ]]; then return; fi
    "$compiler" -std="$std" '-DGGML_VERSION="b6500"' '-DGGML_COMMIT="a7a98e0"' -D_GNU_SOURCE -DGGML_USE_CPU -DNDEBUG -O2 -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden -Iinclude -Isrc -Iggml/include -Iggml/src -Iggml/src/ggml-cpu -c "$1" -o "$out"
}
export -f compile
printf '%s\n' src/*.cpp ggml/src/*.{cpp,c} ggml/src/ggml-cpu/*.{cpp,c} ggml/src/ggml-cpu/arch/arm/{quants.c,repack.cpp} | xargs -P2 -n1 bash -ec 'compile "$1"' _
compile ../../app/src/main/cpp/editor.cpp
"$bin/aarch64-linux-android29-clang++" -shared -static-libstdc++ obj/*.o -Wl,-z,max-page-size=16384,-z,defs,--exclude-libs,ALL,--gc-sections -ldl -lm -llog -s -o "$root/app/src/main/jniLibs/arm64-v8a/libeditor.so"
