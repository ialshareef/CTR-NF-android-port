#!/bin/bash
# Checks, byte for byte, that the app makes the same game files as OCTR's and this project's own computer tools.
# Needs your own game and the files those tools made of it; nothing of either is in this repository.
# Usage: tests/launcher/boot-compare.sh GAME_FOLDER REFERENCE_FOLDER
#   GAME_FOLDER       eboot.bin, sce_sys/param.sfo, sce_module/ (1.21, decrypted)
#   REFERENCE_FOLDER  boot-CUSA…/ of tools/prepare/prepare_android.py, and graphics*/ and mods*/ of tools/mods/make_packages.py
set -e
here=$(cd "$(dirname "$0")" && pwd); app="$here/../../port/app"
jar=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-* | sort -V | tail -1)/android.jar
android=${BBA_ANDROID:-$HOME/Projects/ctr-bridge-build/bba/tools/android}
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
mkdir "$out/classes" "$out/made"
javac -Xlint:-options --release 11 -cp "$jar" -d "$out/classes" "$app"/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" "$here/BootCompare.java" 2>&1 | grep -v '^Note:' || true
java -Xmx${HEAP:-96m} -cp "$out/classes:$jar" dev.ctrnf.testapp.BootCompare "$1" "$app" "$out/made"
[ ! -e "$out/made-work" ] && [ ! -e "$out/made/preparing" ] || { echo "scratch files were left behind"; exit 1; }
bad=0; n=0
while read -r f; do n=$((n+1)); if cmp -s "$out/made/$f" "$2/$f"; then echo "  same       $f"; else echo "  DIFFERENT  $f"; bad=$((bad+1)); fi
done < <(cd "$out/made" && find . -type f ! -name boot.json | sed 's|^\./||' | sort)
echo "$n files, $bad different"
exit $((bad > 0))
