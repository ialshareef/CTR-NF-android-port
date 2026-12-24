#!/bin/bash
# Launcher tests on a computer: game discovery, boot-file pairing, import bookkeeping, param.sfo reading, edition
# folders, the touch controls' Sticky Hold, the player's name, the interface languages, the GPU driver manager (every *Test.java here), and
# touch/: real touch events through the pad view and the game screen into the pad file, with stand-ins for Android's classes.
# The GPU driver manager's DriverMatchTest also reads real packages when DRIVER_PACKAGES names the folder of tools/drivers/scan.py.
# Synthetic folders only (made in a temporary folder and removed); no game data. Needs a JDK 11+, an Android SDK
# platform (android.jar) and, as port/app/build.sh, BBA's BbPresent.java (BBA_ANDROID: BBA's tools/android).
# Usage: tests/launcher/run.sh [path/to/android.jar]
set -e
here=$(cd "$(dirname "$0")" && pwd)
app="$here/../../port/app"
jar=${1:-$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-* 2>/dev/null | sort -V | tail -1)/android.jar}
android=${BBA_ANDROID:-$HOME/Projects/ctr-bridge-build/bba/tools/android}
[ -f "$jar" ] || { echo "android.jar not found: pass its path" >&2; exit 2; }
[ -f "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" ] || { echo "BbPresent.java not found: set BBA_ANDROID" >&2; exit 2; }
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/app" "$out/touch"
cp -r "$here/touch" "$out/src" # a path without spaces
javac -Xlint:-options --release 11 -cp "$jar" -d "$out/app" "$app"/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" "$here"/*Test.java 2>&1 | grep -v '^Note:' || true
javac -Xlint:-options --release 11 -d "$out/touch" $(cd "$here/touch" && find android -name '*.java' | sed "s|^|$out/src/|") 2>&1 | grep -v '^Note:' || true
javac -Xlint:-options -cp "$out/touch:$out/app:$jar" -d "$out/touch" "$here/touch/TouchPathTest.java" 2>&1 | grep -v '^Note:' || true
status=0
for t in "$here"/*Test.java; do
    name=$(basename "$t" .java)
    java -cp "$out/app:$jar" -Dctrnf.app="$app" dev.ctrnf.testapp."$name" || status=1
done
java -cp "$out/touch:$out/app:$jar" dev.ctrnf.testapp.TouchPathTest || status=1 # the stand-ins come before android.jar
exit $status
