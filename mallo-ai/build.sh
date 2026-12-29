#!/usr/bin/env bash
# Builds and signs MalloAI.apk without Android Studio.
# Needs: JDK 17+, and Ubuntu's  apt install aapt apksigner zipalign  (aapt brings aapt2).
# The signing key and its password are not in git. Run:  MALLO_KEY_PASS=<password> ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
export MALLO_KEY_PASS="${MALLO_KEY_PASS:?set it to the password of the signing key}"

TOOLS="${TOOLS:-$PWD/.tools}"
OUT="${OUT:-$PWD/.build}"
SRC=app/src/main
ANDROID_VERSION=14-robolectric-10818077
R8_VERSION=8.7.18
ANDROID_JAR="$TOOLS/android-all-14.jar"
R8_JAR="$TOOLS/r8.jar"

mkdir -p "$TOOLS"
[ -s "$ANDROID_JAR" ] || curl -fsSL -o "$ANDROID_JAR" \
  "https://repo1.maven.org/maven2/org/robolectric/android-all/$ANDROID_VERSION/android-all-$ANDROID_VERSION.jar"
[ -s "$R8_JAR" ] || curl -fsSL -o "$R8_JAR" "https://storage.googleapis.com/r8-releases/raw/$R8_VERSION/r8lib.jar"

rm -rf "$OUT"
mkdir -p "$OUT"/{gen,classes,dex}

aapt2 compile --dir "$SRC/res" -o "$OUT/res.zip"
aapt2 link -I "$ANDROID_JAR" --manifest "$SRC/AndroidManifest.xml" --java "$OUT/gen" \
  --auto-add-overlay -o "$OUT/base.apk" "$OUT/res.zip"

find "$SRC/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 --release 17 -proc:none -Xlint:all,-deprecation,-options,-serial,-classfile \
  -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

(cd "$OUT/classes" && find . -name '*.class') | sed "s|^\.|$OUT/classes|" > "$OUT/classes.txt"
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$OUT/dex" @"$OUT/classes.txt"

cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# The same key must sign every later version, or phones refuse the update.
KEY="${MALLO_KEYSTORE:-signing/mallo.keystore}"
if [ ! -f "$KEY" ]; then
  mkdir -p "$(dirname "$KEY")"
  keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass:env MALLO_KEY_PASS -alias mallo \
    -keyalg RSA -keysize 3072 -validity 18250 -dname "CN=Mallo AI" >/dev/null 2>&1
fi
apksigner sign --ks "$KEY" --ks-pass env:MALLO_KEY_PASS --ks-key-alias mallo \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --out MalloAI.apk "$OUT/aligned.apk"
rm -f MalloAI.apk.idsig
apksigner verify --min-sdk-version 26 MalloAI.apk
echo "built $(du -h MalloAI.apk | cut -f1) MalloAI.apk"
