#!/bin/bash
# An added mod made by the app's code (ModPackage, ModArchive, ModBuild) and by OCTR's own scripts, compared byte for byte,
# for every value of every option. Needs what the project does not have: a real package and your own game's folder.
# Usage: tests/launcher/mod-compare.sh PACKAGE.zip GAME_FOLDER TITLE_ID OCTR_FOLDER [android.jar]
#   GAME_FOLDER: eboot.bin and archives/ (at least the archives the mod changes)
set -e
here=$(cd "$(dirname "$0")" && pwd)
jar=${5:-$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-* 2>/dev/null | sort -V | tail -1)/android.jar}
android=${BBA_ANDROID:-$HOME/Projects/ctr-bridge-build/bba/tools/android}
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/app"
javac -Xlint:-options --release 11 -cp "$jar" -d "$out/app" "$here"/../../port/app/*.java "$android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java" "$here/ModCompare.java" 2>&1 | grep -v '^Note:' || true
cat > "$out/octr.py" <<'P'
import sys, itertools, zipfile, struct, hashlib
from pathlib import Path
octr, package, game, title, out, step = sys.argv[1:7]
sys.path.insert(0, octr + '/scripts')
import mod_format, mod_options, mod_overlays, patches, archive_patch
import xml.etree.ElementTree as ET
out = Path(out)
if step == 'make':
    m, name = mod_format.inspect_zip(package)
    (out / 'x').mkdir(); root = mod_format.unpack_v2(package, out / 'x', name)
    rules = m.get('configuration', {}); base = mod_options.effective(m)
    sets = [base] + [dict(base, **{k: v}) for k, r in rules.items() for v in mod_options.domain(r) if v != base[k]]
    text = lambda v: str(v).lower() if type(v) is bool else v
    (out / 'sets').write_text('\n'.join(' '.join(k + '=' + text(v) for k, v in s.items()) for s in sets) + '\n')
    raw = Path(game, 'eboot.bin').read_bytes()
    if raw[:4] == b'\x4f\x15\x3d\x1d':  # the wrapper: back to the plain ELF
        n, = struct.unpack_from('<H', raw, 24); b = 32 + n * 32
        off, = struct.unpack_from('<Q', raw, b + 32); k, = struct.unpack_from('<H', raw, b + 56)
        ph = [struct.unpack_from('<IIQQQQQQ', raw, b + off + i * 56) for i in range(k)]
        elf = bytearray(max(p[2] + p[5] for p in ph)); elf[:off + k * 56] = raw[b:b + off + k * 56]
        for i in range(n):
            f, o, s, _ = struct.unpack_from('<QQQQ', raw, 32 + i * 32)
            if f & 0x800: p = ph[(f >> 20) & 4095]; elf[p[2]:p[2] + s] = raw[o:o + s]
        raw = bytes(elf)
    for i, s in enumerate(sets):
        to = out / f'octr-{i}'; to.mkdir()
        _, flat = mod_format.resolve(m, {}, s)
        chosen = [(p, None, meta) for p in flat['patches'] for meta in ET.parse(root / p).getroot().iter('Metadata')]
        writes = patches.compile_external(chosen, patches.eboot_segments(raw), raw, strict=True, require_verification=True)
        if chosen: patches.write_blob(to, writes)
        mod_overlays.compose(Path(game), to, [(o, root) for o in flat['operations'] if o['kind'] != 'game_file'], {})
else:
    bad = 0; n = 0
    def image(p):  # the writes as address -> byte: the app cuts long ones
        b = p.read_bytes(); at = 24; d = {}
        assert b[:8] == b'BBPATCH2'
        for _ in range(struct.unpack_from('<Q', b, 16)[0]):
            o, l = struct.unpack_from('<QQ', b, at); at += 16
            assert l <= 4096
            for k in range(l): d[o + k] = b[at + k]
            at += l
        return struct.unpack_from('<Q', b, 8)[0], d
    for to in sorted(out.glob('octr-*')):
        mine = out / 'app-out' / ('made-' + to.name[5:])
        want = {p.name for p in to.iterdir()}; have = {p.name for p in mine.iterdir()} - {'made.properties', 'edits.txt', 'racer.txt', 'other.txt'}  # the app's own notes
        if want != have: bad += 1; print('FILES', to.name, want ^ have)
        for f in want & have:
            n += 1
            same = image(to / f) == image(mine / f) if f == 'patches.bin' else (to / f).read_bytes() == (mine / f).read_bytes()
            if not same: bad += 1; print('DIFFERENT', to.name, f)
    print(f'{n} files of {len(list(out.glob("octr-*")))} sets of options compared, {bad} different')
    sys.exit(bad > 0 or n == 0)
P
python3 -I "$out/octr.py" "$4" "$1" "$2" "$3" "$out" make > "$out/log" 2>&1 || { tail -20 "$out/log"; exit 1; }
mkdir "$out/app-out"
java -Xmx512m -cp "$out/app:$jar" dev.ctrnf.testapp.ModCompare "$1" "$2" "$3" "$out/app-out" "$out/sets"
python3 -I "$out/octr.py" "$4" "$1" "$2" "$3" "$out" compare
