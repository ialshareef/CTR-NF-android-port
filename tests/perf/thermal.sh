#!/usr/bin/env bash
# thermal.sh: tests B (5 min), C (10 min), D (20 min), monitored; each starts with skin under 40 C and stops at
# system thermal status >= 2 or skin >= 55 C (race.sh gates).
# Run from the output folder.
here=$(cd "$(dirname "$0")" && pwd)
D=/storage/emulated/0/Android/data/dev.ctrnf.testapp/files/gpudump
for t in B-5min:300 C-10min:600 D-20min:1200; do
  COOL_SKIN=40 bash "$here/race.sh" ${t%%:*} ${t##*:} BB_GPU_USER_DIR=$D BB_BREADCRUMBS=0 BB_PERF=1 BB_PERF_NAME=${t%%:*} 2>&1 | grep -v "cooling$\|^thermal status"
done
