#!/usr/bin/env bash
# Runs the installed picture test on the connected phone and takes screenshots while it draws.
#   run.sh square|triangle SECONDS OUTPUT_DIRECTORY [SECONDS_BETWEEN_SCREENSHOTS]
# Writes result.txt and shot-*.raw (check-picture.py checks these). ADB: the adb program.
# Install: adb install -r picture-test.apk. Remove: adb uninstall dev.ctrnf.picturetest
set -euo pipefail
mode=${1:?usage: run.sh square|triangle SECONDS OUTPUT_DIRECTORY [INTERVAL]}; seconds=${2:?seconds}; out=${3:?output directory}; every=${4:-5}
adb=${ADB:-adb}; app=dev.ctrnf.picturetest
file=/sdcard/Android/data/$app/files/result.txt
export MSYS_NO_PATHCONV=1
mkdir -p "$out"; rm -f "$out"/shot-*
"$adb" shell "am force-stop $app; rm -f $file; am start -W -n $app/.MainActivity --es mode '$mode $seconds'" >/dev/null </dev/null
log() { "$adb" shell "cat $file 2>/dev/null" </dev/null | tr -d '\r'; }
begin=$SECONDS; next=$((every < 4 ? 4 : every)); n=0
while ((SECONDS - begin < seconds + 60)); do
    now=$((SECONDS - begin))
    if ((now >= next && now < seconds)); then
        n=$((n + 1)); "$adb" exec-out screencap </dev/null > "$out/shot-$(printf %02d $n).raw"; next=$((next + every))
    fi
    if [[ $(log | tail -1) == '#### picture '* ]]; then
        log > "$out/result.txt"; tail -1 "$out/result.txt"; [[ $(tail -1 "$out/result.txt") == *PASSED ]]; exit
    fi
    sleep 1
done
log > "$out/result.txt"
echo "No result in time" >&2
exit 1
