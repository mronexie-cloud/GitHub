#!/bin/bash
# Builds the page viewer with the plain Android command-line tools: build.sh <keystore> <out.apk> [extra asset files]
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
keystore=$1; out=$2; shift 2
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
platform=$(ls -d "$ANDROID_HOME"/platforms/android-* | grep -E 'android-[0-9]+$' | sort -V | tail -1)/android.jar
work=$(mktemp -d)
cp -r "$here/assets" "$work/assets"
[ $# -eq 0 ] || cp "$@" "$work/assets/"
mkdir -p "$work/classes"
javac -source 11 -target 11 -classpath "$platform" -d "$work/classes" "$here"/src/com/zlc/pages/*.java
"$tools/d8" --lib "$platform" --min-api 26 --output "$work" $(find "$work/classes" -name '*.class')
"$tools/aapt2" link -o "$work/unsigned.apk" -I "$platform" --manifest "$here/AndroidManifest.xml" -A "$work/assets"
(cd "$work" && zip -q unsigned.apk classes.dex)
"$tools/zipalign" -f 4 "$work/unsigned.apk" "$work/aligned.apk"
"$tools/apksigner" sign --ks "$keystore" --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out "$out" "$work/aligned.apk"
