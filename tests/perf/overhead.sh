#!/usr/bin/env bash
# overhead.sh: alternating baseline / monitored races (race.sh), 120 s each, three pairs. Run from the output folder.
here=$(cd "$(dirname "$0")" && pwd)
D=/storage/emulated/0/Android/data/dev.ctrnf.testapp/files/gpudump
for i in 1 2 3; do
  bash "$here/race.sh" base$i 120 BB_GPU_USER_DIR=$D BB_BREADCRUMBS=0 2>&1 | grep -v "^thermal status"
  bash "$here/race.sh" perf$i 120 BB_GPU_USER_DIR=$D BB_BREADCRUMBS=0 BB_PERF=1 BB_PERF_NAME=perf$i 2>&1 | grep -v "^thermal status"
done
