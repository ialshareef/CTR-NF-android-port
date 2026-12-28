#!/usr/bin/env bash
# Tests the second look at uploaded pictures on Linux: takes its header out of the patch, compiles, runs (also with sanitizers).
#   tests/image-recheck/run.sh XXHASH_INCLUDE_DIR
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd); xxhash=$(realpath "$1"); work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
git -C "$work" init -q
git -C "$work" apply --include='gpu/shim/bbport_image_recheck.h' "$here/../../port/patches/proposed/Graphics-uploaded-pictures-are-looked-at-again.patch"
for flags in "-O2 -Wall" "-O1 -g -fsanitize=address,undefined"; do
    g++ -std=c++20 $flags -DXXH_INLINE_ALL -I"$work/gpu/shim" -I"$xxhash" "$here/recheck_test.cpp" -o "$work/test"
    "$work/test"
done
