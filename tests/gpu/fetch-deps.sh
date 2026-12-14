#!/usr/bin/env bash
# Downloads what libbbgpu needs into $BRIDGE_BUILD/gpu-deps; nothing is installed in the system.
# Versions: BBA's tools/android/build_bionic_deps.sh. Left out: its online module (OpenSSL, protobuf, ...)
# and SDL3, which the Android libbbgpu does not use. The header-only libraries and the glslang compiler
# come from Ubuntu's own packages, unpacked here (BBA takes them from its PC build).
set -euo pipefail
base=${BRIDGE_BUILD:-$HOME/Projects/ctr-bridge-build}
deps=$base/gpu-deps
mkdir -p "$deps/src" "$deps/deb" "$deps/host"
cd "$deps"
fetch() { # name url
    [[ -d src/$1 ]] && return
    echo "fetch $2"
    curl -fsSL --retry 3 "$2" -o "src/$1.tar"
    rm -rf "src/$1.tmp"
    mkdir "src/$1.tmp"
    tar -xf "src/$1.tar" -C "src/$1.tmp" --strip-components=1
    mv "src/$1.tmp" "src/$1"
}
gh=https://github.com
fetch fmt $gh/fmtlib/fmt/archive/refs/tags/10.1.1.tar.gz
fetch zycore $gh/zyantific/zycore-c/archive/refs/tags/v1.5.2.tar.gz
fetch zydis $gh/zyantific/zydis/archive/refs/tags/v4.1.1.tar.gz
fetch xxhash $gh/Cyan4973/xxHash/archive/refs/tags/v0.8.3.tar.gz
fetch miniz $gh/richgel999/miniz/archive/refs/tags/3.1.2.tar.gz
fetch vulkan-headers $gh/KhronosGroup/Vulkan-Headers/archive/refs/tags/v1.4.363.tar.gz
fetch spirv-headers $gh/KhronosGroup/SPIRV-Headers/archive/refs/tags/vulkan-sdk-1.4.309.0.tar.gz
# Newer than Ubuntu's (0.9.5), whose headers are in another directory.
fetch magic_enum $gh/Neargye/magic_enum/archive/refs/tags/v0.9.7.tar.gz
# The version BBA builds with. Ubuntu's 1.83 does not compile as C++23 with the NDK's libc++.
fetch boost https://archives.boost.io/release/1.92.0/source/boost_1_92_0.tar.gz
fetch ffmpeg https://ffmpeg.org/releases/ffmpeg-7.1.5.tar.xz
# The two submodules, at the commits BBA pins.
git -C "$base/bba" submodule update --init --depth 1 gpu/third_party/imgui gpu/third_party/fsr-vulkan
for p in glslang-tools robin-map-dev libvulkan-memory-allocator-dev; do
    ls deb/"$p"_*.deb >/dev/null 2>&1 || (cd deb && apt-get download "$p" 2>/dev/null) || echo "NOT FOUND in Ubuntu: $p"
done
for d in deb/*.deb; do dpkg -x "$d" host; done
(cd src && sha256sum -- *.tar) > SHA256SUMS
cat SHA256SUMS
git -C "$base/bba" submodule status
du -sh "$deps"
