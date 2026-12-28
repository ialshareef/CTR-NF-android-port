#!/usr/bin/env bash
# A working copy of OCTR with the patches of this folder, outside the repository, then the loader test.
#   port/prepare-core.sh OCTR_CHECKOUT LIBATRAC9_DIR WORK_DIR      (Linux or WSL2: git, cc, python3)
# OCTR_CHECKOUT is only read. WORK_DIR must not exist.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
octr=$(realpath "$1"); atrac9=$(realpath "$2"); work=$3
[[ ! -e $work ]] || { echo "$work exists" >&2; exit 1; }
mkdir -p "$work/octr"; work=$(realpath "$work")
git -c safe.directory='*' -C "$octr" -c core.autocrlf=false archive ba02756e4e0a988027cc8536ae2764a028ece49e | tar -x -C "$work/octr"
# The decoder is a submodule; the sources include it as third_party/LibAtrac9.
mkdir -p "$work/deps/third_party"; cp -r "$atrac9" "$work/deps/third_party/LibAtrac9"
cd "$work/octr"; git init -q -b base; git add -A -f .; id=(-c user.name=work -c user.email=work@localhost)
git "${id[@]}" commit -qm "OCTR 0.9.14 (ba02756)"; git checkout -qb android
git "${id[@]}" am -q "$here"/patches/*.patch
# Also in the library of the app, in this order.
for name in diagnostics-pass-break-trace-and-driver-environment slow-frame-dump-reads-only-timeline-semaphores \
    GPU-time-per-frame-from-timestamps uploaded-pictures-are-looked-at-again; do
    git "${id[@]}" am -q "$here/patches/proposed/Graphics-$name.patch"
done
tests/core/check-calls.sh
ATRAC9_DIR=$work/deps/third_party/LibAtrac9 tests/core/build.sh "$work/out"
tests/core/build-guest.sh "$work/guest"
tests/core/run.sh "$work/out/bb-core-test" "$work/guest" "$work/result"
for mode in exit fault unresolved abort stress; do diff "$here/results/stage2/$mode.txt" "$work/result/$mode.txt"; done
echo "The results are those of port/results/stage2"
