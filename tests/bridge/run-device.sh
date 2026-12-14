#!/usr/bin/env bash
# Runs the bridge tests on the connected phone (adb, USB debugging), with TSO emulation on and then off.
#   run-device.sh DIR    DIR: the android/ directory made by build.sh
# No app is installed and no root is needed: the files go to /data/local/tmp/ctr-bridge, the adb shell's
# scratch directory. ADB: the adb program (default: adb). Output also goes to DIR/device-result.txt.
set -euo pipefail
dir=${1:?usage: run-device.sh ANDROID_OUTPUT_DIRECTORY}
adb=${ADB:-adb}
remote=/data/local/tmp/ctr-bridge
export MSYS_NO_PATHCONV=1 # Git Bash: leave /data/... alone
"$adb" get-state >/dev/null
"$adb" shell "mkdir -p $remote/home"
cd "$dir"
for f in bridge-test libbbcpu.so libc++_shared.so t6-reference.bin; do "$adb" push "$f" "$remote/$f" >/dev/null; done
"$adb" shell "chmod 755 $remote/bridge-test"
run() { # TSO value; the exit status is the suite's
    echo "#### FEX_TSOENABLED=$1"
    "$adb" shell "cd $remote && HOME=$remote/home FEX_APP_CONFIG_LOCATION=$remote/home/ FEX_APP_DATA_LOCATION=$remote/home/ \
FEX_APP_CACHE_LOCATION=$remote/home/ FEX_TSOENABLED=$1 LD_LIBRARY_PATH=$remote ./bridge-test --golden t6-reference.bin" </dev/null
}
status=0
{ run 1 || status=1; run 0 || status=1; echo "#### exit status $status"; } 2>&1 | tr -d '\r' | tee device-result.txt
grep -q '^#### exit status 0$' device-result.txt
