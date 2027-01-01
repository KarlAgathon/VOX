#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
apk=${1:-app/build/outputs/apk/debug/app-debug.apk}
tools="$ANDROID_HOME/build-tools/35.0.0"
"$tools/apksigner" verify --verbose "$apk"
"$tools/zipalign" -c -P 16 4 "$apk"
"$tools/aapt" dump badging "$apk" > build/badging.txt
grep -E '^(package:|native-code|uses-permission|sdkVersion|targetSdk)' build/badging.txt
if grep -q 'android.permission.INTERNET' build/badging.txt; then exit 1; fi
if [[ "$apk" == *release*.apk ]]; then
    if grep -q application-debuggable build/badging.txt; then exit 1; fi
    grep -q "versionName='0.1.5'" build/badging.txt
fi
python3 - "$apk" <<'PY'
import hashlib, sys, zipfile, subprocess
with zipfile.ZipFile(sys.argv[1]) as apk:
    for line in apk.read('assets/models.lock').decode().splitlines()[1:]:
        digest, size, name = line.split()
        data = apk.read("assets/packs/"+name+".pack")
        assert len(data)==int(size) and hashlib.sha256(data).hexdigest()==digest, name
        print("Verified",name)
    libs = [f for f in apk.namelist() if f.endswith(".so")]
    assert "lib/arm64-v8a/libvox.so" in libs
    assert "lib/arm64-v8a/libeditor.so" not in libs
    for lib in libs:
        assert lib.startswith("lib/arm64-v8a/")
        file = apk.extract(lib,"build/verify")
        headers = subprocess.check_output(["readelf","-lW",file],text=True)
        loads = [int(l.split()[-1],16) for l in headers.splitlines() if l.strip().startswith("LOAD ")]
        assert loads and min(loads)>=16384
        print(lib,loads)
PY
sha256sum "$apk"
