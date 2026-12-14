#!/usr/bin/env bash
# Builds OCTR's graphics library (libbbgpu.so) for ARM64 Android in the working copy of prepare-core.sh, and the
# load test of tests/gpu. After tests/gpu/fetch-deps.sh, and with libbbcpu.so in $BRIDGE_BUILD/out.
#   port/prepare-gpu.sh OCTR_CHECKOUT WORK_DIR
# OCTR_CHECKOUT, with its submodules, is only read.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
octr=$(realpath "$1"); work=$(realpath "$2")
third=$work/octr/gpu/third_party
# The submodules of OCTR 309417b that its graphics library builds from source.
while read -r name commit; do
    [[ -n $(ls -A "$third/$name" 2>/dev/null) ]] && continue
    mkdir -p "$third/$name"
    git -c safe.directory='*' -C "$octr/gpu/third_party/$name" -c core.autocrlf=false archive "$commit" | tar -x -C "$third/$name"
    echo "/gpu/third_party/$name/" >> "$work/octr/.git/info/exclude"
done <<'LIST'
fsr-vulkan c64f093404125e960813f95f1996c14780f0dd69
imgui f1cc2ae15e53a861a874c3034aae6798fde194ab
magic_enum e046b69a3736d314fad813e159b1c192eaef92cd
miniz 2948eebafc5b9f1c69bebed80333e403a09bd62d
LIST
export GPU_SOURCE=$work/octr/gpu GPU_OUT=$work/gpu-out GPU_TEST_OUT=$work/gpu-test
"$here/../tests/gpu/build.sh"          # applies gpu/patches/fsr-vulkan first
"$here/../tests/gpu/build-load-test.sh"
other=$(grep -vE '^(runtime|guest_cpu)_' "$GPU_TEST_OUT/missing.txt" || true)
[[ -z $other ]] || { echo "Missing symbols: $other" >&2; exit 1; }
echo "Only runtime_* and guest_cpu_* are left to the loader and libbbcpu.so"
