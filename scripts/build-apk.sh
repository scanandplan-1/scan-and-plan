#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Path to Android 35 android.jar}" "${BUILD_TOOLS:?Path to Android build-tools 35}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" dist
javac --release 8 -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$tmp/classes" mobile/src/dev/scanplan/*.java
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$BUILD_TOOLS/d8" --min-api 29 --lib "$ANDROID_JAR" --output "$tmp/dex" "$tmp/classes.jar"
"$BUILD_TOOLS/aapt" package -f -A mobile/assets -M mobile/AndroidManifest.xml -I "$ANDROID_JAR" -F "$tmp/raw.apk"
(cd "$tmp/dex" && zip -q "$tmp/raw.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$tmp/raw.apk" "$tmp/aligned.apk"
mkdir -p .local
key=.local/debug.jks
if [[ ! -f $key ]]; then keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias debug -dname CN=ScanPlanDebug -keyalg RSA -validity 3650; fi
"$BUILD_TOOLS/apksigner" sign --ks "$key" --ks-pass pass:android --out dist/Scan-and-Plan.apk "$tmp/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose dist/Scan-and-Plan.apk
