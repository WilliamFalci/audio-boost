#!/usr/bin/env bash
# Compila e firma l'APK senza Gradle. La chiave sta in ~/.audioboost-android (serve per gli aggiornamenti).
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
[ -d "$SDK" ] || SDK=$HOME/.bubblewrap/android_sdk
BT=$SDK/build-tools/${BUILD_TOOLS:-36.1.0}; JAR=$SDK/platforms/android-36/android.jar
[ -f "$JAR" ] && [ -x "$BT/aapt2" ] || { echo "Android SDK (platform 36, build-tools 36.1.0) not found: set ANDROID_HOME" >&2; exit 1; }
if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/.bubblewrap/jdk" ]; then
  JAVA_HOME=$(dirname "$(dirname "$(find "$HOME/.bubblewrap/jdk" -path '*/bin/javac' | head -1)")")
fi
if [ -n "${JAVA_HOME:-}" ]; then export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"; fi
command -v javac >/dev/null || { echo "JDK 17+ not found: set JAVA_HOME" >&2; exit 1; }
K=$HOME/.audioboost-android
if [ ! -f "$K/key.jks" ]; then
  mkdir -p "$K"; chmod 700 "$K"
  (umask 077; head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > "$K/pass")
  keytool -genkeypair -keystore "$K/key.jks" -storepass:file "$K/pass" -alias app -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Audio Boost" 2>/dev/null
fi
rm -rf build; mkdir -p build/gen build/classes build/dex dist
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen build/res.zip
javac -Xlint:-options --release 11 -encoding UTF-8 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && jar uf ../base.apk classes.dex)
"$BT/zipalign" -f -p 4 build/base.apk build/aligned.apk
"$BT/apksigner" sign --ks "$K/key.jks" --ks-pass "file:$K/pass" --out dist/AudioBoost.apk build/aligned.apk
"$BT/apksigner" verify --verbose dist/AudioBoost.apk | head -5
"$BT/aapt2" dump badging dist/AudioBoost.apk | head -12
