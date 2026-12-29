#!/bin/bash
# The loader's side of Sticky Hold (patch 0021), on a Linux computer: whether the player is racing, read from the game's
# data in each of its screens (made-up data), and held buttons that count only then. Not a test of the real game.
#   tests/race-state/run.sh OCTR_ANDROID_TREE [ATRAC9_DIR] [boot-linked.bin ...]
# OCTR_ANDROID_TREE: a work copy of the loader with patches up to 0021 applied (src/, tests/core/, gpu/bbgpu.h).
# boot-linked.bin: your own prepared executables, only read, to check that they are recognised.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tree="$(cd "$1" && pwd)"
out="$(mktemp -d /tmp/ctrnf-race-XXXXXX)"
trap 'rm -rf "$out"' EXIT
cd "$tree"
ATRAC9_DIR="${2:-${ATRAC9_DIR:-}}" bash tests/core/build.sh "$out" > "$out/build.log" 2>&1 || { tail -20 "$out/build.log"; exit 1; }
objs=$(ls "$out"/obj/*.o | grep -v '/probe.o$')
cc -std=c11 -O2 -g -Wall -Wextra -Wno-unused-result -pthread -DOCTR_CORE_ONLY=1 -DBB_NO_SDL=1 -I. -Isrc -c "$here/race_state_test.c" -o "$out/test.o"
cc "$out/test.o" $objs "$out/libatrac9.a" -pthread -no-pie -rdynamic -lm -ldl -o "$out/test"
"$out/test" "${@:3}" | grep -v '^Race state:\|^Screen: \|^Runtime: '
