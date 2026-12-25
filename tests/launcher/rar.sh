#!/bin/bash
# The RAR reader (port/app/rar) built for this computer: libarchive's own samples, copies of one damaged at random, and, when given,
# mods in RAR files through the app's own steps. Needs cmake, a C compiler, python3, a JDK 11+; LIBARCHIVE_TAR as port/app/rar/build.sh.
# Usage: tests/launcher/rar.sh [MOD.rar...]      (see rar-check.py to compare an archive with the folder it was made from)
set -e
here=$(cd "$(dirname "$0")" && pwd); app="$here/../../port/app"; out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
export LIBARCHIVE_TAR=${LIBARCHIVE_TAR:-$out/la.tar.xz}
[ -f "$LIBARCHIVE_TAR" ] || curl -fsSL -o "$LIBARCHIVE_TAR" https://github.com/libarchive/libarchive/releases/download/v3.8.12/libarchive-3.8.12.tar.xz
bash "$app/rar/build.sh" "$out" host
tar -C "$out" -xf "$LIBARCHIVE_TAR" --wildcards '*/libarchive/test/*rar*.uu'
python3 -I "$here/rar-check.py" "$out/rarread" samples "$out"/libarchive-*/libarchive/test
[ $# -gt 0 ] || exit 0
python3 -I "$here/rar-check.py" "$out/rarread" damage "$1" 100
jar=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-* | sort -V | tail -1)/android.jar
android=${BBA_ANDROID:-$HOME/Projects/ctr-bridge-build/bba/tools/android}
javac -Xlint:-options --release 11 -cp "$jar" -d "$out/c" "$app"/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" "$here/RarTry.java" 2>&1 | grep -v '^Note:' || true
java -Xmx512m -cp "$out/c:$jar" dev.ctrnf.testapp.RarTry "$out/rarread" "$@"
