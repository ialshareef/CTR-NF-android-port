#!/usr/bin/env python3
"""Makes the three boot files the Android app needs from your own copy of the game, with OCTR Nitro-Fueled's own
tools, on a computer (Linux, macOS, or WSL on Windows), and records which executable they were made from.

    python3 tools/prepare/prepare_boot.py GAME_FOLDER --octr OCTR_CHECKOUT --out OUT [--aerolib FILE] [--dlc-dir DIR] [--push]

GAME_FOLDER is the folder with eboot.bin and sce_sys/ (update 1.21 merged). The result is OUT/boot-TITLE/:
boot-linked.bin, import_names.txt, content.bin and boot.json (the title, version and SHA-256 of the executable they
were made from, and of each file). The app uses a boot folder only with the executable boot.json names.

Copy OUT/boot-TITLE to the phone and import it in the app (Play > Game setup > Import boot files), or with --push
put it at Android/data/dev.ctrnf.testapp/files/boot-TITLE/ by adb (refused if that folder exists).

The game folder is only read. Nothing is downloaded. Your game files are never written to OUT."""
import argparse
import hashlib
import json
import os
import shutil
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

EDITIONS = {'CUSA13795': 'USA', 'CUSA14876': 'Europe (experimental)'}
PHONE = '/sdcard/Android/data/dev.ctrnf.testapp/files'


def read_sfo(path):
    b = path.read_bytes()
    if len(b) < 20 or b[:4] != b'\0PSF':
        raise SystemExit(f'{path}: not a param.sfo')
    keys, data, n = struct.unpack_from('<III', b, 8)
    out = {}
    for i in range(min(n, 256)):
        ko, fmt, ln, _mx, off = struct.unpack_from('<HHIII', b, 20 + i * 16)
        k = b[keys + ko:b.index(b'\0', keys + ko)].decode('ascii')
        v = b[data + off:data + off + ln]
        out[k] = struct.unpack('<I', v[:4])[0] if fmt == 0x0404 else v.rstrip(b'\0').decode('utf-8', 'replace')
    return out


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def run(cmd, **kw):
    print('  $', ' '.join(str(c) for c in cmd), flush=True)
    r = subprocess.run(cmd, **kw)
    if r.returncode != 0:
        raise SystemExit(f'failed ({r.returncode}): {cmd[1] if len(cmd) > 1 else cmd[0]}')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('game', type=Path)
    p.add_argument('--octr', type=Path, required=True, help='OCTR Nitro-Fueled checkout (scripts/boot_cache.py, tools/gen_import_names.py)')
    p.add_argument('--out', type=Path, required=True)
    p.add_argument('--aerolib', type=Path, help="OCTR's aerolib.inl, if gen_import_names.py does not find it in the checkout")
    p.add_argument('--dlc-dir', type=Path, help='your DLC packages, recorded in content.bin (default: none)')
    p.add_argument('--push', action='store_true', help='also copy the result to the phone with adb (files/boot-TITLE/)')
    a = p.parse_args()

    game, octr = a.game.resolve(), a.octr.resolve()
    eboot, sfo = game / 'eboot.bin', game / 'sce_sys' / 'param.sfo'
    if not eboot.is_file() or not sfo.is_file():
        raise SystemExit(f'{game}: needs eboot.bin and sce_sys/param.sfo (the folder of the game itself)')
    info = read_sfo(sfo)
    title, version = str(info.get('TITLE_ID', '')), str(info.get('APP_VER', ''))
    if title not in EDITIONS:
        raise SystemExit(f'{title or "?"}: not a supported edition ({", ".join(EDITIONS)})')
    if version != '01.21':
        raise SystemExit(f'version {version}: 01.21 is needed (merge update 1.21 into the game folder first)')
    for need in ('scripts/boot_cache.py', 'tools/gen_import_names.py', 'scripts/content_profile.py'):
        if not (octr / need).is_file():
            raise SystemExit(f'{octr}: no {need} (is it an OCTR Nitro-Fueled checkout?)')
    print(f'{title} {EDITIONS[title]} {version}')
    exe = sha256(eboot)
    print(f'eboot.bin sha256 {exe}')

    dest = a.out.resolve() / f'boot-{title}'
    if dest.exists():
        raise SystemExit(f'{dest} exists: move it away first (nothing is overwritten)')
    with tempfile.TemporaryDirectory(prefix='ctrnf-boot-') as t:
        work = Path(t)
        py = sys.executable
        env = dict(os.environ, PYTHONPATH=str(octr / 'scripts'))
        print('1/3 boot cache (OCTR scripts/boot_cache.py)')
        run([py, '-c', 'import sys, boot_cache; print("BOOT", boot_cache.ensure(sys.argv[1], sys.argv[2]))', str(game), str(work)], cwd=octr, env=env)
        boots = sorted((work / 'boot-cache' / title).glob('*/boot-linked.bin'))
        if len(boots) != 1:
            raise SystemExit(f'expected one boot-linked.bin under boot-cache/{title}, found {len(boots)}')
        bdir = boots[0].parent
        print('2/3 import names (OCTR tools/gen_import_names.py)')
        if a.aerolib:
            shutil.copy(a.aerolib, work / 'aerolib.inl')
        cmd = [py, 'tools/gen_import_names.py', '--out', str(work), '--boot-dir', str(bdir)]
        if a.aerolib:
            cmd += ['--aerolib', str(a.aerolib)]
        run(cmd, cwd=octr, env=env)
        print('3/3 content profile (OCTR scripts/content_profile.py)')
        dlc = a.dlc_dir.resolve() if a.dlc_dir else work / 'no-dlc'
        dlc.mkdir(exist_ok=True)
        run([py, 'scripts/content_profile.py', str(game), '--out', str(work), '--sku', 'full', '--dlc-dir', str(dlc)], cwd=octr, env=env)

        manifest = json.loads((bdir / 'manifest.json').read_text()) if (bdir / 'manifest.json').is_file() else {}
        made = manifest.get('inputs', {}).get('inputs', {}).get('eboot.bin')
        if made and made != exe:
            raise SystemExit(f'OCTR made the boot cache from another executable ({made[:16]}...)')
        staging = dest.with_name(dest.name + '.part')
        shutil.rmtree(staging, ignore_errors=True)
        staging.mkdir(parents=True)
        files = {'boot-linked.bin': bdir / 'boot-linked.bin', 'import_names.txt': work / 'import_names.txt', 'content.bin': work / 'content.bin'}
        for name, src in files.items():
            if not src.is_file():
                raise SystemExit(f'OCTR did not make {name}')
            shutil.copy(src, staging / name)
        if (staging / 'boot-linked.bin').read_bytes()[:7] != b'BBPROBE':
            raise SystemExit('boot-linked.bin does not start with BBPROBE: not what the app loads')
        record = {'title': title, 'version': version, 'eboot_sha256': exe,
                  'files': {n: sha256(staging / n) for n in files},
                  'made_by': 'tools/prepare/prepare_boot.py with OCTR scripts/boot_cache.py, tools/gen_import_names.py, scripts/content_profile.py',
                  'dlc': bool(a.dlc_dir)}
        (staging / 'boot.json').write_text(json.dumps(record, indent=1) + '\n')
        staging.rename(dest)
    print(f'done: {dest}')
    for n, h in record['files'].items():
        print(f'  {n:18} {h}')
    if a.push:
        adb = shutil.which('adb')
        if not adb:
            raise SystemExit('adb not found: copy the folder to the phone and import it in the app instead')
        there = subprocess.run([adb, 'shell', f'ls -d {PHONE}/boot-{title} 2>/dev/null'], capture_output=True, text=True).stdout.strip()
        if there:
            raise SystemExit(f'{PHONE}/boot-{title} exists on the phone: nothing was copied (move it away in the app or by adb first)')
        run([adb, 'push', str(dest), f'{PHONE}/boot-{title}'])
        print('pushed; open the app: Play > Game setup shows the boot files as made from this executable')


if __name__ == '__main__':
    main()
