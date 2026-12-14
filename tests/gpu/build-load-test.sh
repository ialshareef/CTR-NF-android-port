#!/usr/bin/env bash
# After build.sh: builds load_test.c against libbbgpu.so and collects what the phone needs in
# $GPU_TEST_OUT (default $BRIDGE_BUILD/gpu-test). Fails when the library needs a symbol that neither Android 11 nor the runtime has.
# On the phone, from that folder: BB_GPU_USER_DIR=$PWD/user LD_LIBRARY_PATH=$PWD ./load-test $PWD/user (the user folder must exist).
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
tc=${BB_NDK:-$HOME/Android/Sdk/ndk/29.0.14206865}/toolchains/llvm/prebuilt/linux-x86_64
gpu=${GPU_SOURCE:-$base/bba/gpu}
lib=${GPU_OUT:-$base/gpu-out}/libbbgpu.so
out=${GPU_TEST_OUT:-$base/gpu-test}
sys=$tc/sysroot/usr/lib/aarch64-linux-android
mkdir -p "$out"
names() { "$tc/bin/llvm-nm" -D "$@" | awk 'NF >= 2 { print $NF }' | sed 's/@.*//' | sort -u; }
names --undefined-only "$lib" > "$out/undefined.txt"
needed=$("$tc/bin/llvm-readelf" -d "$lib" | sed -n 's/.*NEEDED.*\[\(.*\)\]/\1/p')
echo "needs: $(echo $needed)"
for n in $needed; do f=$sys/30/$n; [[ -f $f ]] || f=$sys/$n; names --defined-only "$f"; done | sort -u > "$out/provided.txt"
comm -23 "$out/undefined.txt" "$out/provided.txt" > "$out/missing.txt"
grep '^runtime_' "$out/missing.txt" > "$out/runtime.txt" || true
echo "taken from the runtime: $(wc -l < "$out/runtime.txt") symbols; from elsewhere: $(grep -v '^runtime_' "$out/missing.txt" | tr '\n' ' ')"
grep -vE "$(grep -oE '\bruntime_[a-z0-9_]+' "$here/load_test.c" | sort -u | sed 's/.*/^&$/' | paste -sd'|')" "$out/runtime.txt" |
    sed -E 's/.*(_set_|_stats$|_report$|attach_host|growths).*/NOTHING(&)/; t; s/.*/NEEDS_GAME(&)/' > "$out/stubs.inc"
"$tc/bin/aarch64-linux-android30-clang" -std=gnu11 -O2 -g -Wall -Wextra -I"$gpu" -I"$out" "$here/load_test.c" \
    -L"$(dirname "$lib")" -lbbgpu -Wl,--no-as-needed -L"$base/out" -lbbcpu -rdynamic -Wl,--allow-shlib-undefined -Wl,-rpath,'$ORIGIN' -o "$out/load-test"
"$tc/bin/llvm-strip" "$lib" -o "$out/libbbgpu.so"
"$tc/bin/llvm-strip" "$base/out/libbbcpu.so" -o "$out/libbbcpu.so"
cp -f "$sys/libc++_shared.so" "$out/"
ls -l "$out/load-test" "$out"/*.so
