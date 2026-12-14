#!/usr/bin/env bash
# Builds the picture test app: the OCTR loader with graphics, our test program, and BBA's app side (BbPresent.java,
# bbpresent.c) unmodified. Nothing is downloaded and there is nothing of any game in it.
#   build.sh LOADER_DIR GUEST_DIR LIBRARY_DIR
# LOADER_DIR: bb-gfx-test (tests/core/build.sh with BBGPU_DIR); GUEST_DIR: gfx.bin (tests/core/build-guest.sh);
# LIBRARY_DIR: libbbgpu.so, libbbcpu.so, libc++_shared.so. BRIDGE_BUILD, ANDROID_SDK, BB_NDK: as in ../present/build.sh.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
loader=$(realpath "$1"); guest=$(realpath "$2"); libraries=$(realpath "$3")
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
sdk=${ANDROID_SDK:-$HOME/Android/Sdk}
bin=${BB_NDK:-$sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64/bin
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)/android.jar
android=$base/bba/tools/android
work=$base/picture
rm -rf "$work"
mkdir -p "$work/lib/arm64-v8a" "$work/classes" "$work/assets"
cp "$libraries"/lib{bbgpu,bbcpu,c++_shared}.so "$work/lib/arm64-v8a/"
cp "$loader/bb-gfx-test" "$work/lib/arm64-v8a/liboctr.so"
cp "$guest/gfx.bin" "$guest/gfx-names.txt" "$work/assets/"
"$bin/aarch64-linux-android30-clang" -std=c11 -O2 -Wall -Wextra -Werror -fPIC -shared -Wl,-soname,libbbpresent.so -Wl,-z,max-page-size=16384 \
    -I"$android/present" "$android/frontend/jni/bbpresent/bbpresent.c" -landroid -llog -lnativewindow -o "$work/lib/arm64-v8a/libbbpresent.so"
"$bin/llvm-strip" "$work"/lib/arm64-v8a/*.so
cd "$work"
"$tools/aapt2" link --manifest "$here/AndroidManifest.xml" -A assets -I "$jar" -o base.apk
javac -Xlint:-options --release 11 -cp "$jar" -d classes "$here/MainActivity.java" "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java"
"$tools/d8" --release --min-api 30 --lib "$jar" --output . $(find classes -name '*.class')
zip -q base.apk classes.dex lib/arm64-v8a/*
"$tools/zipalign" -f 4 base.apk aligned.apk
key=$base/tests/debug.keystore # made by tests/bridge/app/build-apk.sh
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out picture-test.apk aligned.apk
echo "Built $work/picture-test.apk"
