#!/usr/bin/env bash
# Iris: static checks only; this does not install or exercise the APK on a device.
set -euo pipefail
apk=${1:?Usage: verify-test-apk.sh path/to/app-debug.apk}
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
: "${sdk:?Set ANDROID_SDK_ROOT or ANDROID_HOME}"
build_tools="$sdk/build-tools/36.0.0"
"$build_tools/apksigner" verify --verbose "$apk"
"$build_tools/zipalign" -c -P 16 4 "$apk"
"$build_tools/aapt" dump badging "$apk" | sed -n '/^package:/p; /^sdkVersion:/p; /^targetSdkVersion:/p; /^native-code:/p'
python3 - "$apk" <<'PY'
import hashlib, pathlib, sys, zipfile
p = pathlib.Path(sys.argv[1])
with zipfile.ZipFile(p) as z:
    abis = {name.split('/')[1] for name in z.namelist() if name.startswith('lib/') and name.endswith('.so')}
    assert abis == {'arm64-v8a'}, abis
    assert 'lib/arm64-v8a/libsongrecfp.so' in z.namelist(), 'Missing music fingerprint JNI core'
    for notice in ['audile-songrecfp.txt', 'rust-dependencies.txt', 'rust-runtime.txt']:
        assert len(z.read('assets/iris_licenses/' + notice)) > 1000, 'Missing native license: ' + notice
    for bridge in ['iris-lumo.js', 'iris-lumo-native.js']:
        assert len(z.read('assets/' + bridge)) > 1000, 'Missing Lumo bridge: ' + bridge
    assert not any(name.endswith(('.gguf', '.task', '.litertlm')) for name in z.namelist()), 'Unexpected LLM model asset'
print(f'bytes={p.stat().st_size}')
h = hashlib.sha256()
with p.open('rb') as f:
    for chunk in iter(lambda: f.read(1024 * 1024), b''): h.update(chunk)
print(f'sha256={h.hexdigest()}')
print('Static checks passed; device runtime, STT/TTS and alarm delivery not verified here.')
PY
