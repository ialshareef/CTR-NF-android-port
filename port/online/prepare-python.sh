#!/usr/bin/env bash
# The Python that runs OCTR's scripts on the phone, cut down to what they use.
#   prepare-python.sh PYTHON.tar.gz NDK INTO_FOLDER
# PYTHON.tar.gz: python.org's own "Android embeddable package (aarch64)" 3.14.3; its hash is checked, nothing is downloaded.
# Makes INTO/python (the starter), INTO/lib/libpython3.14.so, INTO/lib/python314.zip and INTO/lib/python3.14/lib-dynload.
# Run it with PYTHONHOME=INTO. No OpenSSL and no SQLite: hashes come from Python's own code, and no network is used.
set -euo pipefail
sum=90bc78465ac0fef8493e21da2906434e1e596f5a8d1fc188e3c3611b34850c35
here=$(cd "$(dirname "$0")" && pwd); archive=$1; tools=$2/toolchains/llvm/prebuilt/linux-x86_64/bin; into=$3
echo "$sum  $archive" | sha256sum -c --quiet
[ ! -e "$into" ] || { echo "$into is there already" >&2; exit 1; }
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
tar xzf "$archive" -C "$work" ./prefix
from=$work/prefix; lib=$from/lib/python3.14
mkdir -p "$into/lib/python3.14/lib-dynload"
"$tools/aarch64-linux-android30-clang" -O2 -fPIE -pie -Wl,-z,max-page-size=16384 -Wl,-rpath,'$ORIGIN' -Wl,-rpath,'$ORIGIN/lib' \
  -I"$from/include/python3.14" "$here/python_main.c" -o "$into/python" -L"$from/lib" -lpython3.14
cp "$from/lib/libpython3.14.so" "$into/lib/"
while read -r part; do
  case $part in
    '#'*|'') ;;
    +*) cp "$lib/lib-dynload/${part#+}".cpython-314-*.so "$into/lib/python3.14/lib-dynload/" ;;
    *) install -D -m 644 "$lib/$part" "$work/zip/$part" ;;
  esac
done < "$here/python-parts.txt"
find "$work/zip" -exec touch -d '2026-02-03 00:00:00 UTC' {} +
into=$(cd "$into" && pwd)
(cd "$work/zip" && find . -type f | LC_ALL=C sort | sed 's#^\./##' | TZ=UTC python3 -I -c '
import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w", zipfile.ZIP_DEFLATED) as z:
    for name in sys.stdin.read().split("\n"):
        if name: z.write(name)' "$into/lib/python314.zip")
"$tools/llvm-strip" --strip-unneeded "$into/python" "$into"/lib/*.so "$into"/lib/python3.14/lib-dynload/*.so
cp "$lib/LICENSE.txt" "$into/"
