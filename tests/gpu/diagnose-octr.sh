#!/usr/bin/env bash
# Diagnosis only: compiles OCTR's unchanged sources for ARM64 Android and records every error; fixes nothing.
# Runs on a separate copy ($BRIDGE_BUILD/octr-diag/src, made from git archive) with build.sh's dependencies.
# SDL3, Opus and liblzma are not there: their pkg-config entries are empty stand-ins, so files that include
# their headers stop at "file not found" and are reported as such.
set -uo pipefail
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
ndk=${BB_NDK:-$HOME/Android/Sdk/ndk/29.0.14206865}
d=$base/octr-diag src=$d/src log=$d/log deps=$base/gpu-deps
prefix=$deps/prefix headers=$deps/host/usr
cc=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang
mkdir -p "$log" "$d/pc" "$d/obj"
cmake_dir() { dirname "$(find "$headers" -iname "$1" | sort | head -1)"; }
configure() { # log pkg-config-directories
    PKG_CONFIG_PATH=$2 PKG_CONFIG_LIBDIR=$2 cmake -S "$src/gpu" -B "$d/gpu" -G Ninja \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
        -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=RelWithDebInfo -DBB_PGO=off -DBB_LTO=OFF \
        "-DCMAKE_FIND_ROOT_PATH=$prefix;$headers" -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=BOTH -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH \
        "-DCMAKE_PREFIX_PATH=$prefix;$headers" "-DGLSLANG_COMPILER=$headers/bin/glslangValidator" \
        "-Dtsl-robin-map_DIR=$(cmake_dir tsl-robin-mapConfig.cmake)" \
        "-DVulkanMemoryAllocator_DIR=$(cmake_dir VulkanMemoryAllocatorConfig.cmake)" \
        -DBoost_NO_BOOST_CMAKE=ON "-DBoost_INCLUDE_DIR=$deps/src/boost" \
        "-DCMAKE_CXX_FLAGS=-ferror-limit=0" "-DCMAKE_C_FLAGS=-ferror-limit=0" >"$log/$1" 2>&1
    echo "$1: exit $?"
}
pc=$prefix/lib/pkgconfig:$prefix/share/pkgconfig
rm -rf "$d/gpu"
configure configure-as-is.log "$pc"
for name in sdl3 x11 opus; do printf 'Name: %s\nDescription: stand-in without headers\nVersion: 0\n' "$name" > "$d/pc/$name.pc"; done
rm -rf "$d/gpu"
configure configure-stand-ins.log "$pc:$d/pc"
ninja -k 0 -C "$d/gpu" -j "${JOBS:-6}" bbgpu > "$log/gpu.log" 2>&1
echo "gpu.log: exit $?, $(grep -c '^FAILED' "$log/gpu.log") failed"

# The loader (src/), with build.sh's own flags except -Werror: warnings are counted, not fatal.
(cd "$src" && python3 tools/gen_octr_texts.py) > "$log/texts.log" 2>&1 || echo "gen_octr_texts.py failed"
rm -f "$log"/loader.*
cd "$src"
for f in src/probe.c src/runtime*.c src/cpu_check.c src/vulkan_smoke.c src/isa_rewrite.c src/isa_emulate.c; do
    extra=(); [[ $f == src/isa_emulate.c ]] && extra=(-mgeneral-regs-only)
    if "$cc" -std=c11 -O2 -g -Wall -Wextra -Wno-format-truncation -Wno-unknown-warning-option -ferror-limit=0 -pthread \
        "${extra[@]}" -DSACREDFIRE_RELEASE='"diag"' -I. -Isrc -I"$prefix/include" -c "$f" -o "$d/obj/$(basename "$f" .c).o" \
        >> "$log/loader.log" 2>&1; then echo "$f" >> "$log/loader.ok"; else echo "$f" >> "$log/loader.failed"; fi
done
echo "loader: $(wc -l < "$log/loader.ok") compiled, $(cat "$log/loader.failed" 2>/dev/null | wc -l) failed"
