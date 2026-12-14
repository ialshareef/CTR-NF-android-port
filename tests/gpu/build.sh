#!/usr/bin/env bash
# Builds libbbgpu.so (BBA 1.2.0) for ARM64 Android after fetch-deps.sh, with BBA's options
# (tools/android/build_bionic.sh) except: no online module. Output: $BRIDGE_BUILD/gpu-out/libbbgpu.so.
set -euo pipefail
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
ndk=${BB_NDK:-$HOME/Android/Sdk/ndk/29.0.14206865}
gpu=${GPU_SOURCE:-$base/bba/gpu}
out=${GPU_OUT:-$base/gpu-out}
jobs=${JOBS:-6}
deps=$base/gpu-deps
src=$deps/src bld=$deps/build prefix=$deps/prefix host=$deps/host
tc=$ndk/toolchains/llvm/prebuilt/linux-x86_64
mkdir -p "$bld" "$prefix"
ndk_cmake=(-G Ninja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a
    -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_shared)
quiet() { # log command...: the log's end only on failure
    local log=$1; shift
    "$@" >"$log" 2>&1 || { tail -40 "$log" >&2; echo "Log: $log" >&2; exit 1; }
}
lib() { # name source-dir cmake-arguments...
    local name=$1 dir=$2; shift 2
    [[ -f $prefix/.done-$name ]] && return
    quiet "$bld/$name-configure.log" cmake -S "$dir" -B "$bld/$name" "${ndk_cmake[@]}" -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_INSTALL_PREFIX="$prefix" -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_PREFIX_PATH="$prefix" \
        -DCMAKE_FIND_ROOT_PATH="$prefix" -DBUILD_SHARED_LIBS=OFF "$@"
    quiet "$bld/$name.log" cmake --build "$bld/$name" -j "$jobs"
    quiet "$bld/$name-install.log" cmake --install "$bld/$name"
    touch "$prefix/.done-$name"
    echo "built $name"
}
lib vulkan-headers "$src/vulkan-headers"
lib spirv-headers "$src/spirv-headers"
lib fmt "$src/fmt" -DFMT_TEST=OFF -DFMT_DOC=OFF
lib zycore "$src/zycore"
[[ -f $src/zydis/dependencies/zycore/CMakeLists.txt ]] || cp -a "$src/zycore/." "$src/zydis/dependencies/zycore/"
lib zydis "$src/zydis" -DZYDIS_BUILD_EXAMPLES=OFF -DZYDIS_BUILD_TOOLS=OFF -DZYDIS_BUILD_DOXYGEN=OFF
lib xxhash "$src/xxhash/cmake_unofficial" -DXXHASH_BUILD_XXHSUM=OFF
lib miniz "$src/miniz" -DBUILD_EXAMPLES=OFF -DBUILD_TESTS=OFF -DINSTALL_PROJECT=ON
lib magic_enum "$src/magic_enum" -DMAGIC_ENUM_OPT_BUILD_EXAMPLES=OFF -DMAGIC_ENUM_OPT_BUILD_TESTS=OFF
if [[ ! -f $prefix/.done-ffmpeg ]]; then
    mkdir -p "$bld/ffmpeg"
    (cd "$bld/ffmpeg"
    quiet "$bld/ffmpeg-configure.log" "$src/ffmpeg/configure" --prefix="$prefix" --enable-cross-compile --target-os=android --arch=aarch64 \
        --cc="$tc/bin/aarch64-linux-android30-clang" --cxx="$tc/bin/aarch64-linux-android30-clang++" \
        --ar="$tc/bin/llvm-ar" --ranlib="$tc/bin/llvm-ranlib" --strip="$tc/bin/llvm-strip" --nm="$tc/bin/llvm-nm" \
        --enable-static --disable-shared --enable-pic --disable-programs --disable-doc --disable-debug \
        --disable-avdevice --disable-avfilter --disable-network --disable-autodetect --disable-mediacodec --disable-jni
    quiet "$bld/ffmpeg.log" make -j"$jobs"
    quiet "$bld/ffmpeg-install.log" make install)
    sed -i 's/ -landroid -lmediandk//' "$prefix/lib/pkgconfig/libavutil.pc"
    touch "$prefix/.done-ffmpeg"
    echo "built ffmpeg"
fi
# BBA's own changes to FSR-Vulkan, as its build applies them.
fsr=$gpu/third_party/fsr-vulkan
for patch in "$gpu"/patches/fsr-vulkan/*.patch; do
    git -C "$fsr" apply --reverse --check "$patch" 2>/dev/null || git -C "$fsr" apply "$patch"
done
headers=$host/usr
cmake_dir() { dirname "$(find "$headers" -iname "$1" | sort | head -1)"; }
export PKG_CONFIG_PATH=$prefix/lib/pkgconfig:$prefix/share/pkgconfig
export PKG_CONFIG_LIBDIR=$PKG_CONFIG_PATH
quiet "$bld/gpu-configure.log" cmake -S "$gpu" -B "$out" "${ndk_cmake[@]}" -DCMAKE_BUILD_TYPE=RelWithDebInfo -DBB_PGO=off -DBB_LTO=OFF \
    -DBB_NET=OFF "-DCMAKE_FIND_ROOT_PATH=$prefix;$headers" -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=BOTH \
    -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH "-DCMAKE_PREFIX_PATH=$prefix;$headers" \
    "-DGLSLANG_COMPILER=$headers/bin/glslangValidator" \
    "-Dtsl-robin-map_DIR=$(cmake_dir tsl-robin-mapConfig.cmake)" \
    "-DVulkanMemoryAllocator_DIR=$(cmake_dir VulkanMemoryAllocatorConfig.cmake)" \
    -DBoost_NO_BOOST_CMAKE=ON "-DBoost_INCLUDE_DIR=$src/boost"
echo "configured libbbgpu"
ninja -k 0 -C "$out" -j "$jobs" bbgpu >"$bld/gpu.log" 2>&1 || { grep -E 'error:|FAILED|ninja:' "$bld/gpu.log" | head -40 >&2; echo "Log: $bld/gpu.log" >&2; exit 1; }
ls -l "$out/libbbgpu.so"
