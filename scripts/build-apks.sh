#!/usr/bin/env bash
# Build both APKs: HomeOverride (TV box) + TV Remote (phone)
# Requires: JDK 17, Android SDK (build-tools 34 + platform android-34)
#   export ANDROID_HOME=$HOME/android-sdk   (or already set in CI)
# Output: dist/homeoverride.apk , dist/tv-remote.apk  (debug-signed)
set -e
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJ="$SDK/platforms/android-34/android.jar"
KS="${KEYSTORE:-$HOME/.android/debug.keystore}"
if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
  echo "Created a new debug keystore: $KS"
  echo "NOTE: a new keystore cannot update an old install; uninstall it first."
fi
mkdir -p dist
build() {  # $1=app dir  $2=output apk
  APP="$1"; OUT="$2"; B="$(mktemp -d)"
  mkdir -p "$B/classes" "$B/gen"
  "$BT/aapt2" compile --dir "$APP/res" -o "$B/res.zip"
  ASSETS=(); [ -d "$APP/assets" ] && ASSETS=(-A "$APP/assets")
  "$BT/aapt2" link -o "$B/unsigned.apk" -I "$AJ" --manifest "$APP/AndroidManifest.xml" \
    "${ASSETS[@]}" --java "$B/gen" "$B/res.zip"
  find "$APP/src" "$B/gen" -name '*.java' > "$B/sources.txt"
  javac -encoding UTF-8 -cp "$AJ" -d "$B/classes" @"$B/sources.txt"
  "$BT/d8" --lib "$AJ" --output "$B" $(find "$B/classes" -name '*.class')
  cp "$B/unsigned.apk" "$B/withdex.apk"
  (cd "$B" && zip -q withdex.apk classes.dex)
  "$BT/zipalign" -f 4 "$B/withdex.apk" "$B/aligned.apk"
  "$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --out "$OUT" "$B/aligned.apk"
  rm -rf "$B"
  echo "Built: $OUT"
}
build homeoverride dist/homeoverride.apk
build phone-app    dist/tv-remote.apk
ls -la dist/
