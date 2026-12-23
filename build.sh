#!/bin/bash
# Manual build (no Gradle): aapt2 + javac + d8 + zipalign + apksigner.
# Same approach as r6-ils-controller. Toolchain in ~/workspace/tools.
set -euo pipefail
cd "$(dirname "$0")"
TOOLS="$HOME/workspace/tools"
export JAVA_HOME="$TOOLS/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TOOLS/android-sdk/build-tools/34.0.0"
ANDROID_JAR="$TOOLS/android-sdk/platforms/android-34/android.jar"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes" "$OUT/res"

"$BT/aapt2" compile --dir res -o "$OUT/res/res.zip"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 29 --target-sdk-version 34 \
  -o "$OUT/base.apk" "$OUT/res/res.zip"

"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" \
  -d "$OUT/classes" $(find src -name '*.java')

"$BT/d8" --lib "$ANDROID_JAR" --min-api 29 --output "$OUT" \
  $(find "$OUT/classes" -name '*.class')

cp "$OUT/base.apk" "$OUT/with-dex.apk"
cd "$OUT" && zip -q with-dex.apk classes.dex && cd ..

"$BT/zipalign" -f 4 "$OUT/with-dex.apk" "$OUT/aligned.apk"

if [ ! -f debug.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore debug.keystore \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android \
  --key-pass pass:android --out app-debug.apk "$OUT/aligned.apk"

"$BT/apksigner" verify --verbose app-debug.apk
"$BT/aapt2" dump badging app-debug.apk | head -8
ls -lh app-debug.apk
sha256sum app-debug.apk
