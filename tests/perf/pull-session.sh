#!/usr/bin/env bash
# Copies performance sessions from the phone to the PC (adb pull; nothing is changed on the phone).
#   tests/perf/pull-session.sh DEST_DIR [SESSION_NAME_PART]
# With no SESSION_NAME_PART: the newest session. Sessions are in the app's external files folder:
#   /sdcard/Android/data/dev.ctrnf.testapp/files/perf/<yyyyMMdd-HHmmss>-<BB_PERF_NAME>/
set -euo pipefail
export MSYS_NO_PATHCONV=1   # Git Bash on Windows: keep /sdcard paths as they are
ADB=${ADB:-adb}; APP=${APP:-dev.ctrnf.testapp}
dest=$1; part=${2:-}
base=/sdcard/Android/data/$APP/files/perf
list=$("$ADB" shell ls "$base" </dev/null | tr -d '\r' | sort)
if [ -n "$part" ]; then pick=$(grep -- "$part" <<<"$list" || true); else pick=$(tail -1 <<<"$list"); fi
[ -n "$pick" ] || { echo "no session matches '$part' in $base"; exit 1; }
mkdir -p "$dest"
for s in $pick; do
    MSYS_NO_PATHCONV=1 "$ADB" pull "$base/$s" "$dest/" </dev/null >/dev/null
    echo "pulled $dest/$s"
done
