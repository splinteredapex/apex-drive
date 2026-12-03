#!/usr/bin/env bash
# Builds a signed Apex Drive APK with the plain Android SDK tools (no Gradle needed).
# Usage: ./build.sh [versionCode] [versionName]
# Signing: set KEYSTORE (path to .jks) and KEYSTORE_PASSWORD; without them the APK is left unsigned.
# Needs: ANDROID_JAR (platform android.jar), AAPT2, D8 (or DX), ZIPALIGN, APKSIGNER on PATH or as env vars.
set -euo pipefail
cd "$(dirname "$0")"
VERSION_CODE="${1:-1}"
VERSION_NAME="${2:-1.0.$VERSION_CODE}"
SRC=app/src/main
OUT=build
AAPT2="${AAPT2:-aapt2}"
ZIPALIGN="${ZIPALIGN:-zipalign}"
APKSIGNER="${APKSIGNER:-apksigner}"
: "${ANDROID_JAR:?set ANDROID_JAR to the platform android.jar}"
JAVAC_CP="${JAVAC_CP:-$ANDROID_JAR}"

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
"$AAPT2" compile --dir "$SRC/res" -o "$OUT/res.zip"
"$AAPT2" link -I "$ANDROID_JAR" --manifest "$SRC/AndroidManifest.xml" \
  --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/res.zip" $( [ -d "$SRC/assets" ] && echo -A "$SRC/assets" ) \
  --min-sdk-version 31 --target-sdk-version 35 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" --replace-version
javac -nowarn -Xlint:-options --release 8 -encoding UTF-8 -classpath "$JAVAC_CP" \
  -d "$OUT/classes" $(find "$SRC/java" "$OUT/gen" -name '*.java')
if [ -n "${D8:-}" ]; then
  "$D8" --release --min-api 31 --lib "$ANDROID_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
else
  "${DX:-dalvik-exchange}" --dex --min-sdk-version=26 --output="$OUT/dex/classes.dex" "$OUT/classes"
fi
cp "$OUT/base.apk" "$OUT/unaligned.apk"
(cd "$OUT/dex" && zip -q -j ../unaligned.apk classes.dex)
"$ZIPALIGN" -f -p 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"
if [ -z "${KEYSTORE:-}" ]; then
  echo "No KEYSTORE set: built $OUT/aligned.apk unsigned (compile check only)."
  exit 0
fi
: "${KEYSTORE_PASSWORD:?set KEYSTORE_PASSWORD}"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEYSTORE_PASSWORD \
  --out "$OUT/apex-drive.apk" "$OUT/aligned.apk"
echo "Built $OUT/apex-drive.apk (version $VERSION_NAME, code $VERSION_CODE)"
