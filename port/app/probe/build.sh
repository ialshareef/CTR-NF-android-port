#!/usr/bin/env bash
# Builds the GPU probe (gpuprobe.c) for ARM64 Android 11+: port/app/probe/build.sh OUT_DIR -> OUT_DIR/libgpuprobe.so (a program; the name
# is what lets Android unpack it next to the libraries, the only place an app may start a program from). Needs the NDK only.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
bin=${BB_NDK:-${ANDROID_SDK:-$HOME/Android/Sdk}/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64/bin
"$bin/aarch64-linux-android30-clang" -std=c11 -O2 -Wall -Wextra -Werror -fPIE -pie -Wl,-z,max-page-size=16384 -Wl,-z,relro,-z,now -s \
    "$here/gpuprobe.c" -ldl -o "$1/libgpuprobe.so"
