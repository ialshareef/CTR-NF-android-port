#!/usr/bin/env bash
# Builds the picture test app and the test app (port/app) from the working copy, after prepare-core.sh and prepare-gpu.sh. Nothing is downloaded.
#   port/prepare-picture.sh WORK_DIR       BRIDGE_BUILD, ANDROID_SDK, BB_NDK: as in ../tests/picture/build.sh
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
work=$(realpath "$1")
export BB_NDK=${BB_NDK:-${ANDROID_SDK:-$HOME/Android/Sdk}/ndk/29.0.14206865}
BBGPU_DIR=$work/gpu-test BBCPU_DIR=$work/gpu-test ATRAC9_DIR=$work/deps/third_party/LibAtrac9 "$work/octr/tests/core/build.sh" "$work/picture-loader"
"$here/../tests/picture/build.sh" "$work/picture-loader" "$work/guest" "$work/gpu-test"
"$here/app/build.sh" "$work/picture-loader" "$work/guest" "$work/gpu-test"   # the test app of stage 5
