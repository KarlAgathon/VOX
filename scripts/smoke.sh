#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
cargo build --manifest-path build/tinyasr/Cargo.toml --release --features c-api
mkdir -p build/smoke
gcc -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -Ibuild/tinyasr/include \
  app/src/main/cpp/vox.c build/tinyasr/target/release/libtinyasr.a -lm -ldl -lpthread -o build/smoke/libvox.so
javac -d build/smoke app/src/main/java/dev/vox/Native.java app/src/main/java/dev/vox/PackImport.java scripts/Smoke.java
cd build/smoke
sample() {
  espeak -v "$2" -s 150 -w "$1.wav" "$3"
  ffmpeg -loglevel error -y -i "$1.wav" -ar 16000 -ac 1 -f f32le "$1.raw"
}
if [[ "${1:-}" == "--human" ]]; then
  python3 ../../scripts/speech.py
else
sample en en-us 'Good morning, today we are going to the city to visit our friends.'
sample bs bs 'Dobar dan, danas je lijep dan i idemo u grad da posjetimo naše prijatelje.'
sample de de 'Guten Morgen, heute gehen wir in die Stadt und besuchen unsere Freunde.'
fi
java -Djava.library.path=. dev.vox.Smoke "${VOX_APK:-../../app/build/outputs/apk/debug/app-debug.apk}"
