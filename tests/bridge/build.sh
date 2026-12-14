#!/usr/bin/env bash
# Builds the bridge tests (Linux or WSL2): an x86-64 version for this PC and an ARM64 one for Android,
# records the T6 reference on this PC's CPU and runs the whole suite here, where it must pass.
#   BRIDGE_BUILD: the directory with bba/ (BBA 1.2.0) and out/libbbcpu.so (default ~/Projects/ctr-bridge-build)
#   BB_NDK: the NDK (default r29 in ~/Android/Sdk)
#   OUT: output directory (default $BRIDGE_BUILD/tests)
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
llvm=${BB_NDK:-$HOME/Android/Sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64
out=${OUT:-$base/tests}
bba=$base/bba/src
[[ -f $base/out/libbbcpu.so && -f $bba/guest_cpu.h ]] || { echo "No bridge build in $base" >&2; exit 1; }
mkdir -p "$out/pc" "$out/android"
# The guest image: flat x86-64 code linked at 0, and the offsets of its symbols.
"$llvm/bin/clang" --target=x86_64-unknown-none-elf -c "$here/guest.s" -o "$out/guest.o"
"$llvm/bin/ld.lld" -e 0 -T "$here/guest.ld" "$out/guest.o" -o "$out/guest.elf"
"$llvm/bin/llvm-objcopy" -O binary "$out/guest.elf" "$out/guest.bin"
"$llvm/bin/llvm-nm" "$out/guest.elf" | awk 'NF == 3 { printf "#define SYM_%s 0x%sul\n", $3, $1 }' > "$out/guest_syms.h"
flags=(-std=gnu11 -O2 -g -Wall -Wextra -Werror -pthread -I"$out" -I"$bba" -Wa,-I"$out")
clang "${flags[@]}" "$here/bridge_test.c" "$here/blob.S" "$bba/runtime_cpu.c" -lm -o "$out/pc/bridge-test"
"$llvm/bin/aarch64-linux-android30-clang" "${flags[@]}" "$here/bridge_test.c" "$here/blob.S" \
    -L"$base/out" -lbbcpu -lm -Wl,-rpath,'$ORIGIN' -o "$out/android/bridge-test"
"$llvm/bin/llvm-strip" "$base/out/libbbcpu.so" -o "$out/android/libbbcpu.so"
cp -f "$llvm/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$out/android/"
"$out/pc/bridge-test" --write-golden "$out/android/t6-reference.bin"
"$out/pc/bridge-test" --golden "$out/android/t6-reference.bin" | tee "$out/pc/result.txt"
echo "Built $out/android"
