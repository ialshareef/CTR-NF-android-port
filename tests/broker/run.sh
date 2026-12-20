#!/bin/bash
# The loader's file layer reading a game folder through the app's broker (patch 0020), on a Linux computer:
# a fake app server, synthetic files only (64 MB of random bytes, a fake param.sfo). Not a test of the real game.
#   tests/broker/run.sh OCTR_ANDROID_TREE [ATRAC9_DIR]
# OCTR_ANDROID_TREE: a work copy of the loader with patches up to 0020 applied (src/, tests/core/, gpu/bbgpu.h).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
tree="$(cd "$1" && pwd)"
out="$(mktemp -d /tmp/ctrnf-broker-XXXXXX)"
cd "$tree"
ATRAC9_DIR="${2:-${ATRAC9_DIR:-}}" bash tests/core/build.sh "$out" > "$out/build.log" 2>&1 || { tail -20 "$out/build.log"; exit 1; }
objs=$(ls "$out"/obj/*.o | grep -v '/probe.o$')
cc -std=c11 -O2 -g -Wall -Wextra -Werror -pthread -DOCTR_CORE_ONLY=1 -DBB_NO_SDL=1 -I. -Isrc -c "$here/broker_test.c" -o "$out/broker_test.o"
cc "$out/broker_test.o" $objs "$out/libatrac9.a" -pthread -no-pie -rdynamic -lm -ldl -o "$out/broker_test"
echo "Built; running (about 30 s)"
F="$out/folder"; mkdir -p "$F/sce_sys" "$F/archives/sub"
python3 - "$F" <<'PY'
import os, sys, random
F = sys.argv[1]; r = random.Random(1)
open(F + '/sce_sys/param.sfo', 'wb').write(b'\0PSF' + bytes(r.getrandbits(8) for _ in range(1020)))
with open(F + '/archives/big.pak', 'wb') as f:
    for _ in range(64): f.write(os.urandom(1 << 20))
for i in range(10): open(F + '/archives/sub/small%d.bin' % i, 'wb').write(os.urandom(1000 + i))
open(F + '/archives/Readme.txt', 'w').write('synthetic\n')
open(F + '/archives/My File (1).bin', 'wb').write(os.urandom(5000))      # spaces and brackets
os.makedirs(F + '/donn\u00e9es', exist_ok=True)
open(F + '/donn\u00e9es/\u00c9t\u00e9 \u00e9.bin', 'wb').write(os.urandom(3000))  # UTF-8 and a space
open(F + '/archives/empty.bin', 'wb').close()                                     # zero bytes
for n in ('gone.bin', 'denied.bin', 'drop-me.bin'): open(F + '/' + n, 'wb').write(b'x' * 10)
with open(F + '.index', 'w') as idx:  # the format GameFolder.index writes
    for d, dirs, files in os.walk(F):
        for n in sorted(dirs) + sorted(files):
            p = os.path.join(d, n); s = os.stat(p); isdir = os.path.isdir(p)
            idx.write('%s\t%d\t%d\t%s\n' % ('D' if isdir else 'F', 0 if isdir else s.st_size, int(s.st_mtime * 1000), os.path.relpath(p, F)))
os.remove(F + '/gone.bin')                                # listed, then gone
open(F + '/hidden.bin', 'wb').write(b'not listed')        # on disk, not in the index: never served
PY
"$out/broker_test" "$F" "$F.index" | grep -v '^Broker: [0-9]* opens'
rm -rf "$out"
