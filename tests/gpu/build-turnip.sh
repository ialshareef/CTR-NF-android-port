#!/bin/bash
# Build Mesa Turnip (freedreno Vulkan, KGSL) for Android arm64 from the official Mesa source.
# Everything goes under ~/turnip; no sudo, no system changes. Downloads land in ~/turnip/dl.
set -euo pipefail
T=$HOME/turnip; TOOLS=$T/tools; DL=$T/dl; SRC=$T/src
NDK=$HOME/Android/Sdk/ndk/29.0.14206865
MESA_TAG=mesa-26.3.2
mkdir -p "$TOOLS" "$DL" "$SRC"
# glslangValidator 15.1.0: Ubuntu's glslang-tools deb, extracted earlier into gpu-deps/host
export PATH=$TOOLS/bin:$HOME/Projects/ctr-bridge-build/gpu-deps/host/usr/bin:$PATH
J=$(nproc)

fetch() { [ -s "$DL/$2" ] || curl -fL --retry 3 -o "$DL/$2" "$1"; }

# --- GNU m4, bison, flex (host tools, built into ~/turnip/tools) ---
if ! [ -x "$TOOLS/bin/m4" ]; then
  fetch https://ftp.gnu.org/gnu/m4/m4-1.4.19.tar.xz m4-1.4.19.tar.xz
  rm -rf "$SRC/m4-1.4.19"; tar -C "$SRC" -xf "$DL/m4-1.4.19.tar.xz"
  (cd "$SRC/m4-1.4.19" && ./configure --prefix="$TOOLS" -q && make -s -j$J && make -s install)
fi
if ! [ -x "$TOOLS/bin/bison" ]; then
  fetch https://ftp.gnu.org/gnu/bison/bison-3.8.2.tar.xz bison-3.8.2.tar.xz
  rm -rf "$SRC/bison-3.8.2"; tar -C "$SRC" -xf "$DL/bison-3.8.2.tar.xz"
  (cd "$SRC/bison-3.8.2" && ./configure --prefix="$TOOLS" -q && make -s -j$J && make -s install)
fi
if ! [ -x "$TOOLS/bin/flex" ]; then
  fetch https://github.com/westes/flex/releases/download/v2.6.4/flex-2.6.4.tar.gz flex-2.6.4.tar.gz
  rm -rf "$SRC/flex-2.6.4"; tar -C "$SRC" -xf "$DL/flex-2.6.4.tar.gz"
  (cd "$SRC/flex-2.6.4" && ./configure --prefix="$TOOLS" -q && make -s -j$J && make -s install)
fi
m4 --version | head -1; bison --version | head -1; flex --version

# --- Python venv with meson, mako, pyyaml, packaging ---
if ! [ -x "$T/venv/bin/meson" ]; then
  python3 -m venv "$T/venv"
  "$T/venv/bin/pip" install -q meson mako pyyaml packaging
fi
export PATH=$T/venv/bin:$PATH
meson --version

# --- Mesa source (official freedesktop GitLab) ---
if ! [ -d "$SRC/mesa/.git" ]; then
  rm -rf "$SRC/mesa"
  git clone --depth 1 --branch "$MESA_TAG" https://gitlab.freedesktop.org/mesa/mesa.git "$SRC/mesa"
fi
git -C "$SRC/mesa" log -1 --format='%H %d %s'

# --- NDK cross file ---
TC=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
cat > "$T/android-aarch64.ini" <<EOF
[binaries]
ar = '$TC/llvm-ar'
c = ['$TC/aarch64-linux-android31-clang']
cpp = ['$TC/aarch64-linux-android31-clang++', '-fno-exceptions', '-fno-unwind-tables', '-fno-asynchronous-unwind-tables', '-static-libstdc++']
c_ld = 'lld'
cpp_ld = 'lld'
strip = '$TC/llvm-strip'
pkg-config = ['env', 'PKG_CONFIG_LIBDIR=$T/nopc', '/usr/bin/pkg-config']

[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'armv8'
endian = 'little'
EOF
mkdir -p "$T/nopc"
cat "$T/android-aarch64.ini"

# --- configure and build ---
cd "$SRC/mesa"
B=build-android
if ! [ -f "$B/build.ninja" ]; then
  meson setup "$B" --cross-file "$T/android-aarch64.ini" \
    -Dbuildtype=release -Dplatforms=android -Dplatform-sdk-version=34 -Dandroid-stub=true \
    -Dgallium-drivers= -Dvulkan-drivers=freedreno -Dfreedreno-kmds=kgsl \
    -Dvulkan-beta=true -Degl=disabled -Dgles1=disabled -Dgles2=disabled -Dopengl=false \
    -Dllvm=disabled -Dshared-glapi=disabled -Dzstd=disabled -Dstrip=true -Db_lto=false \
    -Dcpp_rtti=false -Dcpp_args=-Wno-c++11-narrowing
fi
ninja -C "$B" -j$J
ls -l "$B"/src/freedreno/vulkan/*.so
file "$B"/src/freedreno/vulkan/libvulkan_freedreno.so
sha256sum "$B"/src/freedreno/vulkan/libvulkan_freedreno.so
# port/app/build.sh packs ~/turnip/out/libvulkan_freedreno.so into the test app when it is there (BB_EXTRA_LIBS).
mkdir -p "$T/out" && cp "$B/src/freedreno/vulkan/libvulkan_freedreno.so" "$T/out/"
echo TURNIP_BUILD_DONE
