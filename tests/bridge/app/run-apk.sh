#!/usr/bin/env bash
# Installs the T8 app on the connected phone, runs it and prints its output.
#   run-apk.sh APK [RESULT_FILE]    ADB: the adb program. Remove the app with: adb uninstall dev.ctrnf.bridgetest
set -euo pipefail
apk=${1:?usage: run-apk.sh APK [RESULT_FILE]}
result=${2:-/dev/null}
adb=${ADB:-adb}
file=/sdcard/Android/data/dev.ctrnf.bridgetest/files/result.txt
export MSYS_NO_PATHCONV=1
"$adb" install -r "$apk"
"$adb" shell am force-stop dev.ctrnf.bridgetest
"$adb" shell rm -f $file
"$adb" shell am start -W -n dev.ctrnf.bridgetest/.MainActivity
log() { "$adb" shell "cat $file 2>/dev/null" </dev/null | tr -d '\r'; }
for ((i = 0; i < 100; ++i)); do
    if log | grep -q '^#### T8 '; then log | tee "$result"; exec grep -q '^#### T8 PASSED' <(log); fi
    sleep 3
done
log
echo "No result after 5 minutes" >&2
exit 1
