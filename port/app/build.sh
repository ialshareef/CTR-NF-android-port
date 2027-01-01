#!/usr/bin/env bash
# Builds the test app: the OCTR loader with graphics, our test program, and BBA's app side (BbPresent.java
# unmodified; bbpresent.c with present/bbpresent-pacing.patch, frame pacing, and present/probe.c, measurements). Nothing is downloaded and there is
# nothing of any game in it.
#   port/app/build.sh LOADER_DIR GUEST_DIR LIBRARY_DIR
# LOADER_DIR: bb-gfx-test (tests/core/build.sh with BBGPU_DIR); GUEST_DIR: gfx.bin (tests/core/build-guest.sh);
# LIBRARY_DIR: libbbgpu.so, libbbcpu.so, libc++_shared.so. BRIDGE_BUILD, ANDROID_SDK, BB_NDK: as in ../../tests/present/build.sh.
# EDITION=online: the second edition, an app of its own beside the first (dev.ctrnf.online, "CTR port RyuNET") with OCTR's online
# parts (needs ONLINE_LAYER and ONLINE_PARTS) and without our own rooms. Without EDITION: the app that is published, without those parts.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
loader=$(realpath "$1"); guest=$(realpath "$2"); libraries=$(realpath "$3")
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
sdk=${ANDROID_SDK:-$HOME/Android/Sdk}
bin=${BB_NDK:-$sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64/bin
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)/android.jar
android=$base/bba/tools/android
work=$base/testapp
edition=${EDITION:-}; manifest=$here/AndroidManifest.xml; rename=()
case $edition in
    "") ;;
    online) [ -n "${ONLINE_LAYER:-}" ] && [ -n "${ONLINE_PARTS:-}" ] || { echo "EDITION=online needs ONLINE_LAYER and ONLINE_PARTS" >&2; exit 1; } ;;
    *) echo "no such EDITION: $edition" >&2; exit 1 ;;
esac
rm -rf "$work"
mkdir -p "$work/lib/arm64-v8a" "$work/classes" "$work/assets"
cp "$libraries"/lib{bbgpu,bbcpu,c++_shared}.so "$work/lib/arm64-v8a/"
cp "$loader/bb-gfx-test" "$work/lib/arm64-v8a/liboctr.so"
# Optional, off unless set: BB_EXTRA_LIBS="/path/libx.so ..." packs more libraries (e.g. a Mesa Turnip
# libvulkan_freedreno.so to name with BB_VULKAN_DRIVER=<nativeLibraryDir>/libvulkan_freedreno.so).
# Default: the Turnip that scratch turnip.sh builds into ~/turnip/out, when it is there (set BB_EXTRA_LIBS= to leave it out).
turnip=$HOME/turnip/out/libvulkan_freedreno.so
[ -f "$turnip" ] && default_extra=$turnip || default_extra=
for extra in ${BB_EXTRA_LIBS-$default_extra}; do cp "$extra" "$work/lib/arm64-v8a/"; done
cp "$guest/gfx.bin" "$guest/gfx-names.txt" "$work/assets/"
# OCTR's online layer (tools/online_layer/build.sh of the patched OCTR), only when named: test builds
[ -z "${ONLINE_LAYER:-}" ] || cp "$ONLINE_LAYER" "$work/assets/online_layer.so"
# What OnlineStart.java runs, only when named (test builds): ONLINE_PARTS holds what port/online/prepare-python.sh made ("python")
# and what port/online/bundle.py made ("scripts"). Android installs only lib*.so, so the program and its extensions get such names.
if [ -n "${ONLINE_PARTS:-}" ]; then
    mkdir -p "$work/assets/online" "$work/assets/licenses/third-party"
    cp "$ONLINE_PARTS/python/python" "$work/lib/arm64-v8a/libpystart.so"
    cp "$ONLINE_PARTS/python/lib/libpython3.14.so" "$work/lib/arm64-v8a/"
    for f in "$ONLINE_PARTS"/python/lib/python3.14/lib-dynload/*.so; do cp "$f" "$work/lib/arm64-v8a/libpy_$(basename "$f")"; done
    cp "$ONLINE_PARTS/python/lib/python314.zip" "$work/assets/online/"
    cp "$ONLINE_PARTS/python/LICENSE.txt" "$work/assets/licenses/third-party/Python-LICENSE.txt"
    cp "$here"/../online/licenses/*.txt "$work/assets/licenses/third-party/"
    rm -rf "$work/online"; cp -r "$ONLINE_PARTS/scripts" "$work/online"; cp "$here"/../online/{prepare_online,app0_files}.py "$work/online/"
    mv "$work/online/fetch.txt" "$work/assets/online/"
    (cd "$work/online" && find . -type f -exec touch -d '2026-02-03 00:00:00 UTC' {} + && find . -type f | LC_ALL=C sort | TZ=UTC zip -q -X -@ "$work/assets/online/scripts.zip")
fi
# The interface translations beyond Arabic and English (L.java), and the launcher icon (res/, drawn by icon/tools/MakeIcon.java, which is kept outside the repository)
mkdir -p "$work/assets/i18n"
cp "$here/i18n/strings.txt" "$work/assets/i18n/"
# The licences of everything in the APK (shown in Tools -> Licences): GPL-2.0, the third-party notices and texts
# What "Prepare game files" needs besides the player's own game (GamePrep.java): function names and the mod's patch files
mkdir -p "$work/assets/boot"
cp "$here"/boot/* "$work/assets/boot/"
# The GPU driver manager's lists: where to look, what the packages say about themselves, what was tested (drivers/, tools/drivers/scan.py)
mkdir -p "$work/assets/drivers"
cp "$here"/drivers/*.txt "$work/assets/drivers/"
mkdir -p "$work/assets/fonts"
cp "$here"/fonts/*.ttf "$work/assets/fonts/"
mkdir -p "$work/assets/licenses"
cp -r "$here/licenses/." "$work/assets/licenses/"
cp "$here/../../THIRD_PARTY_NOTICES.md" "$here/../../SOURCE.md" "$work/assets/licenses/"
# BBA's presenter with our frame pacing (a patch on a copy: BBA's tree stays as it is) and the measurement panel's probe
mkdir -p "$work/present"
cp "$android/frontend/jni/bbpresent/bbpresent.c" "$work/present/"
patch -s -d "$work/present" -p1 < "$here/present/bbpresent-pacing.patch"
"$bin/aarch64-linux-android30-clang" -std=c11 -O2 -Wall -Wextra -Werror -fPIC -shared -Wl,-soname,libbbpresent.so -Wl,-z,max-page-size=16384 \
    -I"$android/present" -I"$here/present" "$work/present/bbpresent.c" "$here/present/probe.c" -landroid -llog -lnativewindow -lEGL -lGLESv2 -lsync -o "$work/lib/arm64-v8a/libbbpresent.so"
# The program that asks a GPU driver what it drives (GpuProbe.java)
BB_NDK=${BB_NDK:-$sdk/ndk/29.0.14206865} bash "$here/probe/build.sh" "$work/lib/arm64-v8a"
# The program that reads RAR files (ModRar.java)
BB_NDK=${BB_NDK:-$sdk/ndk/29.0.14206865} bash "$here/rar/build.sh" "$work/lib/arm64-v8a"
"$bin/llvm-strip" "$work"/lib/arm64-v8a/*.so
# The builder's home folder appears in source paths the libraries keep for their messages (__FILE__): its user name
# is replaced by as many 'b's, byte for byte (same length: nothing else in the file moves), in these copies only.
me=$(basename "$HOME")
perl -0777 -pi -e "s|/home/\Q$me\E/|'/home/' . ('b' x length('$me')) . '/'|ge" "$work"/lib/arm64-v8a/*.so
if grep -l -a "/home/$me/" "$work"/lib/arm64-v8a/*.so; then echo "the user name is still in the libraries above" >&2; exit 1; fi
cd "$work"
"$tools/aapt2" compile --dir "$here/res" -o res.zip
if [ "$edition" = online ]; then
    manifest=$work/AndroidManifest.xml; rename=(--rename-manifest-package dev.ctrnf.online --rename-resources-package dev.ctrnf.online)
    sed -e 's/android:label="CTR port"/android:label="CTR port RyuNET"/' -e 's|\(android:name="ctrnf.relay" android:value="\)[^"]*"|\1"|' -e 's|^\( *\)<application |\1<queries><package android:name="dev.ctrnf.testapp" /></queries>\n&|' "$here/AndroidManifest.xml" > "$manifest" # it opens the first edition
    [ "$(grep -c 'label="CTR port RyuNET"' "$manifest")" = 2 ] && grep -q 'ctrnf.relay" android:value=""' "$manifest" && grep -q '<queries>' "$manifest" || { echo "the manifest is not as expected" >&2; exit 1; }
fi
"$tools/aapt2" link --manifest "$manifest" ${rename[@]+"${rename[@]}"} -A assets --auto-add-overlay -R res.zip -I "$jar" -o base.apk
javac -Xlint:-options --release 11 -cp "$jar" -d classes "$here"/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java"
"$tools/d8" --release --min-api 30 --lib "$jar" --output . $(find classes -name '*.class')
zip -q base.apk classes.dex lib/arm64-v8a/*
"$tools/zipalign" -f 4 base.apk aligned.apk
key=$base/tests/debug.keystore # made by tests/bridge/app/build-apk.sh
if [ -n "${CTRNF_RELEASE_DIR:-}" ]; then
    # Public builds: the release key, kept outside the repository (release.p12, password.txt and the rotation lineage
    # debug -> release; see docs/en/SIGNING.md). APK Signature Scheme v3 key rotation: v1/v2 stay signed by the first
    # key (the debug key of 0.5/0.6) and v3 names the release key with its proof, so installed test builds update
    # in place without losing their files. Never commit anything from that folder.
    r=$CTRNF_RELEASE_DIR
    "$tools/apksigner" sign --ks "$r/debug.keystore" --ks-pass pass:android \
        --next-signer --ks "$r/release.p12" --ks-pass file:"$r/password.txt" \
        --lineage "$r/lineage-debug-to-release.bin" --rotation-min-sdk-version 28 --out ctr-test.apk aligned.apk
    "$tools/apksigner" verify --print-certs ctr-test.apk | grep -E "Signer|SHA-256" | sed 's/^/  /'
else
    "$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out ctr-test.apk aligned.apk
fi
echo "Built $work/ctr-test.apk"
