#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to platform android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android build tools}"
[ -f build/GL_Files_F034.apk ] || { echo 'Build the app first'; exit 1; }
mkdir -p build/tap-test/classes build/tap-test/dex
classpath="build/classes"
for dependency in libs/*.jar; do classpath="$classpath:$dependency"; done
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -cp "$classpath" -d build/tap-test/classes tests/android/com/gl/files/TapRegression.java
"$BUILD_TOOLS/aapt" package -f -M tests/android/AndroidManifest.xml -I "$ANDROID_JAR" -F build/tap-test/resources.apk
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/tap-test/dex $(find build/tap-test/classes -name '*.class')
python3 - <<'PY'
from pathlib import Path
import shutil, zipfile
root=Path('build/tap-test')
shutil.copyfile(root/'resources.apk', root/'unsigned.apk')
with zipfile.ZipFile(root/'unsigned.apk','a',zipfile.ZIP_DEFLATED) as z:
    for p in (root/'dex').glob('*.dex'): z.write(p,p.name)
PY
"$BUILD_TOOLS/zipalign" -f 4 build/tap-test/unsigned.apk build/tap-test/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks signing/development.jks --ks-pass env:GL_SIGN_STORE_PASSWORD --key-pass env:GL_SIGN_KEY_PASSWORD --out build/GL_Files_TapTest.apk build/tap-test/aligned.apk
"$BUILD_TOOLS/apksigner" verify build/GL_Files_TapTest.apk
# On a test device with F034 installed:
# adb install -r build/GL_Files_TapTest.apk
# adb shell am instrument -w com.gl.files.taptest/com.gl.files.TapRegression
