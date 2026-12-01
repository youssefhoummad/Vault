#!/bin/bash
# Build Khazna (vault). Run inside the app folder.
# Required env: ANDROID_JAR (platform 34 android.jar), D8_JAR (d8.jar / r8.jar), KS (keystore), KSPASS (keystore password)
# Tools: defaults use ../tools (local); CI overrides AAPT/ZIPALIGN/APKSIGNER to SDK build-tools and sets JAVAC=1 to use javac instead of ecj.jar.
set -e
AAPT=${AAPT:-../tools/aapt}
ZIPALIGN=${ZIPALIGN:-../tools/zipalign}
APKSIGNER=${APKSIGNER:-../tools/apksigner}
ECJ_JAR=${ECJ_JAR:-../tools/ecj.jar}
OUT=${1:-Wathaeqi_new.apk}
rm -rf out build gen && mkdir out build gen
# aapt first: it packages resources AND generates R.java (string resources are referenced from code)
"$AAPT" package -f -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -J gen -F build/base.apk
if [ "$JAVAC" = "1" ]; then
  javac -encoding UTF-8 -source 8 -target 8 -nowarn -cp "$ANDROID_JAR" -d out src/com/temzit/vault/*.java $(find gen -name 'R.java')
else
  java -jar "$ECJ_JAR" -encoding UTF-8 -source 1.8 -target 1.8 -nowarn -cp "$ANDROID_JAR" -d out src/com/temzit/vault/*.java $(find gen -name 'R.java')
fi
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" --output build $(find out -name '*.class')
(cd build && zip -q base.apk classes.dex)
"$ZIPALIGN" -f -p 4 build/base.apk build/al.apk
rm -f "$OUT"
if [ "$KS_SKIP_SIGN" = "1" ]; then
  # unsigned output; caller signs (CI uses a throwaway debug key)
  cp build/al.apk "$OUT"
else
  "$APKSIGNER" sign --ks "$KS" --ks-pass "pass:$KSPASS" --out "$OUT" build/al.apk
fi
"$AAPT" dump badging "$OUT" | grep -E "^package"
sha256sum "$OUT"
