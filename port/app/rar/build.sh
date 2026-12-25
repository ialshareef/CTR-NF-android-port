#!/usr/bin/env bash
# Builds the RAR reader (rarread.c with libarchive's RAR readers and nothing else of it):
#   port/app/rar/build.sh OUT_DIR [host]  ->  OUT_DIR/librarread.so for ARM64 Android 11+, or OUT_DIR/rarread for this computer (tests)
# A program; its name is what lets Android unpack it next to the libraries, the only place an app may start a program from.
# Needs cmake and the NDK, and LIBARCHIVE_TAR=libarchive-3.8.12.tar.xz (else it is downloaded from the project's own releases).
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd); out=$(cd -- "$1" && pwd); kind=${2:-android}
version=3.8.12; sum=eee4c0cd98fd69ca77fa1d8aaca8fc5ecbb93551f3f577ab4fa81cee86faa950
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
tar=${LIBARCHIVE_TAR:-$work/la.tar.xz}
[ -f "$tar" ] || curl -fsSL -o "$tar" "https://github.com/libarchive/libarchive/releases/download/v$version/libarchive-$version.tar.xz"
echo "$sum  $tar" | sha256sum -c - >/dev/null
tar -C "$work" -xf "$tar"; src=$work/libarchive-$version
tr -d '\r' < "$here/libarchive.patch" | patch -s -p1 -d "$src" # why: said in the patch
off=(); for x in TEST TAR CPIO CAT UNZIP OPENSSL LIBB2 LZ4 LZO LZMA ZSTD ZLIB BZip2 LIBXML2 EXPAT PCREPOSIX PCRE2POSIX CNG ICONV ACL XATTR MBEDTLS NETTLE; do off+=("-DENABLE_$x=OFF"); done
flags=(-std=c11 -O2 -Wall -Wextra -Werror "-ffile-prefix-map=$work=.")
if [ "$kind" = host ]; then cc=${CC:-cc}; cross=(); name=rarread; link=()
else
    ndk=${BB_NDK:-${ANDROID_SDK:-$HOME/Android/Sdk}/ndk/29.0.14206865}
    cc=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang; name=librarread.so
    cross=("-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-30)
    link=(-Wl,-z,max-page-size=16384 -Wl,-z,relro,-z,now)
fi
{ cmake -S "$src" -B "$work/b" -DCMAKE_BUILD_TYPE=Release "-DCMAKE_C_FLAGS=-ffile-prefix-map=$work=. -ffunction-sections -fdata-sections -fstack-protector-strong" -DBUILD_SHARED_LIBS=OFF "${off[@]}" "${cross[@]}" &&
  make -C "$work/b" -j4 archive_static; } >"$work/log" 2>&1 || { tail -30 "$work/log" >&2; exit 1; }
"$cc" "${flags[@]}" -fPIE -pie -s -Wl,--gc-sections "${link[@]}" -I"$src/libarchive" "$here/rarread.c" "$work/b/libarchive/libarchive.a" -o "$out/$name"
