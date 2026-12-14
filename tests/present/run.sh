#!/usr/bin/env bash
# Installs and runs the frame path test on the connected phone; saves a screenshot while the last frame shows.
#   run.sh APK OUTPUT_DIRECTORY    ADB: the adb program. Remove the app with: adb uninstall dev.ctrnf.presenttest
set -euo pipefail
apk=${1:?usage: run.sh APK OUTPUT_DIRECTORY}
out=${2:?usage: run.sh APK OUTPUT_DIRECTORY}
adb=${ADB:-adb}
app=dev.ctrnf.presenttest
file=/sdcard/Android/data/$app/files/result.txt
export MSYS_NO_PATHCONV=1
"$adb" install -r "$apk"
"$adb" shell am force-stop $app
"$adb" shell rm -f $file
"$adb" shell am start -W -n $app/.MainActivity >/dev/null
log() { "$adb" shell "cat $file 2>/dev/null" </dev/null | tr -d '\r'; }
shot=
for ((i = 0; i < 60; ++i)); do
    text=$(log)
    if [[ -z $shot && $text == *HOLD* ]]; then "$adb" exec-out screencap -p </dev/null > "$out/screenshot.png"; shot=1; fi
    if [[ $text == *'#### present '* ]]; then echo "$text" | tee "$out/result.txt"; [[ $text == *'#### present PASSED'* ]]; exit; fi
    sleep 1
done
echo "$text"
echo "No result after a minute" >&2
exit 1
