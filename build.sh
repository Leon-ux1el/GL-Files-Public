#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to Android SDK platform 35 android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to SDK build-tools 35.0.0 directory}"
mkdir -p build/classes build/dex build/gen
rm -f build/dex/*.dex
"$BUILD_TOOLS/aapt" package -f -m -M app/src/main/AndroidManifest.xml -S app/src/main/res -A app/src/main/assets -I "$ANDROID_JAR" -J build/gen -F build/resources.apk
gl_classpath=""
for gl_jar in libs/*.jar; do gl_classpath="${gl_classpath:+$gl_classpath:}$gl_jar"; done
java com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" -cp "$gl_classpath" -d build/classes $(find app/src/main/java build/gen -name '*.java')
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex libs/*.jar $(find build/classes -name '*.class')
cp build/resources.apk build/unsigned.apk
python3 - <<'PY'
from zipfile import ZipFile,ZIP_DEFLATED
from pathlib import Path
with ZipFile('build/unsigned.apk','a',ZIP_DEFLATED) as z:
 for p in Path('build/dex').glob('*.dex'):z.write(p,p.name)
 names=set(z.namelist())
 for jar in Path('libs').glob('*.jar'):
  with ZipFile(jar) as dependency:
   for name in dependency.namelist():
    if name.endswith('/') or name.endswith('.class') or (name.startswith('META-INF/') and not name.startswith('META-INF/services/')) or name in names:continue
    z.writestr(name,dependency.read(name));names.add(name)
PY
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks signing/development.jks --ks-pass env:GL_SIGN_STORE_PASSWORD --key-pass env:GL_SIGN_KEY_PASSWORD --out build/GL_Files_F034.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose build/GL_Files_F034.apk
mkdir -p build/tests
java com.sun.tools.javac.Main -encoding UTF-8 -d build/tests app/src/main/java/com/gl/files/FileOps.java tests/FileOpsTest.java
java -cp build/tests com.gl.files.FileOpsTest
