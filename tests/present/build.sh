#!/usr/bin/env bash
# Builds the frame path test app: our square.c and MainActivity with BBA's own app side (BbPresent.java,
# bbpresent.c), compiled from the BBA clone unmodified. Nothing is downloaded.
#   BRIDGE_BUILD: the directory with bba/ (default ~/Projects/ctr-bridge-build). ANDROID_SDK, BB_NDK.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
sdk=${ANDROID_SDK:-$HOME/Android/Sdk}
cc=${BB_NDK:-$sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)/android.jar
android=$base/bba/tools/android
work=$base/present
rm -rf "$work/apk"
mkdir -p "$work/apk/lib/arm64-v8a" "$work/apk/classes"
"$cc" -std=gnu11 -O2 -Wall -Wextra -Werror -Wno-missing-field-initializers -I"$android/present" "$here/square.c" -lvulkan -lnativewindow -o "$work/apk/lib/arm64-v8a/libsquare.so"
"$cc" -std=c11 -O2 -Wall -Wextra -Werror -fPIC -shared -Wl,-soname,libbbpresent.so -Wl,-z,max-page-size=16384 -I"$android/present" \
    "$android/frontend/jni/bbpresent/bbpresent.c" -landroid -llog -lnativewindow -o "$work/apk/lib/arm64-v8a/libbbpresent.so"
cd "$work/apk"
"$tools/aapt2" link --manifest "$here/AndroidManifest.xml" -I "$jar" -o base.apk
javac -Xlint:-options --release 11 -cp "$jar" -d classes "$here/MainActivity.java" "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java"
"$tools/d8" --release --min-api 30 --lib "$jar" --output . $(find classes -name '*.class')
zip -q base.apk classes.dex lib/arm64-v8a/*
"$tools/zipalign" -f 4 base.apk aligned.apk
key=$base/tests/debug.keystore # made by tests/bridge/app/build-apk.sh
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$work/present-test.apk" aligned.apk
echo "Built $work/present-test.apk"
