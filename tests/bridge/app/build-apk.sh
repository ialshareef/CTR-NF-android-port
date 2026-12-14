#!/usr/bin/env bash
# Builds the T8 app from build.sh's output, with the SDK's own tools (no Gradle, nothing downloaded).
#   ANDROID_SDK: default ~/Android/Sdk. BRIDGE_BUILD, OUT: as in build.sh
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
out=${OUT:-${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}/tests}
sdk=${ANDROID_SDK:-$HOME/Android/Sdk}
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)/android.jar
work=$out/apk
rm -rf "$work"
mkdir -p "$work/lib/arm64-v8a" "$work/assets" "$work/classes"
cp "$out/android/bridge-test" "$work/lib/arm64-v8a/libbridge_test.so" # only lib*.so files are extracted
cp "$out/android/libbbcpu.so" "$out/android/libc++_shared.so" "$work/lib/arm64-v8a/"
cp "$out/android/t6-reference.bin" "$work/assets/"
"$tools/aapt2" link --manifest "$here/AndroidManifest.xml" -I "$jar" -A "$work/assets" -o "$work/base.apk"
javac -Xlint:-options --release 11 -cp "$jar" -d "$work/classes" "$here/MainActivity.java"
"$tools/d8" --release --min-api 30 --lib "$jar" --output "$work" $(find "$work/classes" -name '*.class' -printf '%p ')
(cd "$work" && zip -q base.apk classes.dex lib/arm64-v8a/*)
"$tools/zipalign" -f 4 "$work/base.apk" "$work/aligned.apk"
# A throwaway key with Android's public debug password: kept, so that a rebuilt app installs over the old one.
key=$out/debug.keystore
[[ -f $key ]] || keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias debug -keyalg RSA \
    -validity 10000 -dname "CN=Android Debug" 2>/dev/null
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$out/bridge-test.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$out/bridge-test.apk"
echo "Built $out/bridge-test.apk"
