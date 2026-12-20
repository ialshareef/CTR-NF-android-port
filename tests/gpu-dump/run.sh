#!/usr/bin/env bash
# Regression test of the slow-frame dump (DumpRecentSubmits) on the PC, without Vulkan or a phone.
#   tests/gpu-dump/run.sh PATCHED_vk_scheduler.cpp [ORIGINAL_vk_scheduler.cpp]
# The patched file must pass every check and survive a real call through the null get_value of
# the driver model. The original, if given, is the control: it must fail the binary-wait checks
# and its child must die of SIGSEGV, showing the test detects the bug. Needs g++ (C++23) and the
# Vulkan-Hpp headers of the build (VULKAN_INCLUDE, default: the build's gpu-deps prefix).
set -uo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
inc=${VULKAN_INCLUDE:-$HOME/Projects/ctr-bridge-build/gpu-deps/prefix/include}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
fail=0

extract() { # vk_scheduler.cpp -> extracted.inc: from "namespace {" before SubmitNote to the end of DumpRecentSubmits
    awk '
        /^namespace \{$/ { buf = $0 "\n"; armed = 1; next }
        armed && !on { buf = buf $0 "\n"; if ($0 ~ /^struct SubmitNote/) { on = 1; printf "%s", buf } ; next }
        on { print; if ($0 ~ /^void DumpRecentSubmits\(\)/) dump = 1; if (dump && $0 ~ /^}$/) exit }
    ' "$1" > "$2"
    grep -q '^void DumpRecentSubmits()' "$2" && grep -q '^struct SubmitNote' "$2"
}

build() { # name file defines...
    local name=$1 file=$2; shift 2
    mkdir -p "$work/$name"
    extract "$file" "$work/$name/extracted.inc" || { echo "$name: could not extract the dump from $file"; return 1; }
    g++ -std=c++23 -O1 -g -DNDEBUG -Wall -Wno-unused-variable -Wno-unused-function -Wno-missing-field-initializers \
        -I"$work/$name" -I"$inc" "$@" "$here/harness.cpp" -o "$work/$name/test" 2> "$work/$name/cc.txt" ||
        { echo "$name: compile failed"; cat "$work/$name/cc.txt"; return 1; }
}

echo "== patched: $1 (sha256 $(sha256sum < "$1" | cut -c1-16))"
if build patched "$1" -DPATCHED; then
    "$work/patched/test"; rc=$?
    [[ $rc == 0 ]] || { echo "patched: checks FAILED"; fail=1; }
    out=$("$work/patched/test" real); rc=$?
    echo "patched, real null call in the driver model: $out"
    [[ $rc == 0 ]] || { echo "patched: the dump crashed"; fail=1; }
else
    fail=1
fi

if [[ $# -ge 2 ]]; then
    echo "== original (control): $2 (sha256 $(sha256sum < "$2" | cut -c1-16))"
    if build original "$2"; then
        "$work/original/test" > "$work/original/out.txt" 2> "$work/original/checks.txt"; rc=$?; grep -E "FAIL|checks," "$work/original/checks.txt"
        [[ $rc != 0 ]] && echo "original: fails the checks, as expected" || { echo "original: unexpectedly passes"; fail=1; }
        out=$("$work/original/test" real); rc=$?
        echo "original, real null call in the driver model: $out"
        [[ $rc == 2 ]] && echo "original: crashes as on the phone, as expected" || { echo "original: did not crash"; fail=1; }
    else
        fail=1
    fi
fi
[[ $fail == 0 ]] && echo "RESULT: PASS" || echo "RESULT: FAIL"
exit $fail
