"""Build the phone's mod packages and render-resolution files from the user's own game executable.

    python3 tools/mods/make_packages.py EBOOT.BIN OUT_DIR [--octr ~/Projects/octr-android]

EBOOT.BIN is the user's decrypted game/eboot.bin (USA 1.21, CUSA13795). OUT_DIR gets:
    mods/unlock-everything/{mod.json,patches.bin}   Camiloop's "Unlock Everything" (OCTR patches/CrashTeamRacingUnlockAll.xml)
    mods/fps60/mod.json                             the 60 FPS setting of OCTR's GPU library (no byte writes)
    graphics/{graphics.json,render-480.bin,render-720.bin,render-1440.bin,render-2160.bin}
Then push OUT_DIR/mods and OUT_DIR/graphics to the app's external files folder (tools/mods/README.md).
Every write is checked by OCTR's scripts/patches.py against this executable; a patch that does not match is left out
and the tool stops. Nothing from the game is stored in the packages besides the patch bytes themselves.
"""
import argparse
import hashlib
import json
import sys
from pathlib import Path


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('eboot', type=Path)
    ap.add_argument('out', type=Path)
    ap.add_argument('--octr', type=Path, default=Path.home() / 'Projects/octr-android')
    a = ap.parse_args()
    sys.path.insert(0, str(a.octr / 'scripts'))
    import prepare, patches  # OCTR's own tools

    # The packages are for the USA edition's addresses: stop on another edition (Europe, CUSA14876) when its
    # param.sfo is beside the executable. The strict check below would refuse its bytes anyway.
    sfo_path = a.eboot.parent / 'sce_sys/param.sfo'
    if sfo_path.is_file():
        title = prepare.sfo(sfo_path.read_bytes()).get('TITLE_ID')
        if title != 'CUSA13795':
            sys.exit(f'{title}: these packages are for the USA edition (CUSA13795) only')
    source = prepare.read_game_file(a.eboot)
    sha = hashlib.sha256(source).hexdigest()
    elf = prepare.parse_self(source)[0]
    segments = patches.eboot_segments(elf)
    game = {'title': 'CUSA13795', 'version': '01.21', 'eboot_sha256': sha}

    def compile_(selection, what):
        applied = []
        writes = patches.compile_external(selection, segments, elf, strict=True, applied=applied)
        if not writes or len(applied) != len(selection):
            sys.exit(f'{what}: the patch does not match this executable ({applied})')
        return writes

    def blob(path, writes):
        path.parent.mkdir(parents=True, exist_ok=True)
        patches.write_blob(path.parent, writes)
        (path.parent / 'patches.bin').rename(path) if path.name != 'patches.bin' else None

    found = patches.all_external_patches([a.octr / 'patches'], patches.APP_VERSION, patches.TITLE_ID)
    unlock = patches.external_selection(found, None, {'patch_unlock_all': '1'})
    mod = a.out / 'mods/unlock-everything'
    blob(mod / 'patches.bin', compile_(unlock, 'Unlock Everything'))
    (mod / 'mod.json').write_text(json.dumps({
        'format': 1, 'id': 'unlock-everything', 'name': 'Unlock Everything', 'version': '1.0', 'author': 'Camiloop',
        'description': 'يفتح كل الشخصيات والمحتوى: كل فحص لعلامة _unlockAll في اللعبة يرى أنها مفعّلة (علامة نسخ العرض). '
                       '24 تعديلًا في كود اللعبة أثناء التشغيل.',
        'game': game, 'patch': 'patches.bin', 'save': 'separate'}, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    fps = a.out / 'mods/fps60'
    fps.mkdir(parents=True, exist_ok=True)
    (fps / 'mod.json').write_text(json.dumps({
        'format': 1, 'id': 'fps60', 'name': '60 FPS', 'version': '1.0', 'author': 'illusion (OCTR GPU library)',
        'description': 'يرفع حد الإطارات من 30 إلى 60. على هذا الهاتف بدقة 1080p: القوائم 60، والسباق نحو 33–35 مع حرارة أعلى '
                       '(analysis/CTR_GAME_PATCHES_TEST.md). بدقة أقل لم يُقَس بعد. تجريبي.',
        'game': {'title': 'CUSA13795', 'version': '01.21'}, 'settings': {'patch_60fps': '1'},
        'env': {'BB_VBLANK_HZ': '480'}, 'save': 'none'}, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    graphics = a.out / 'graphics'
    for res in ('480', '720', '1440', '2160'):
        selection = patches.render_patches({'render_res': res})
        # 1440p is the PS4 Pro path's own scale: no write, only BB_NEO=1 (an empty file says the size is ready).
        blob(graphics / f'render-{res}.bin', compile_(selection, f'render {res}p') if selection else [])
    (graphics / 'graphics.json').write_text(json.dumps({'format': 1, 'eboot_sha256': sha,
                                                        'resolutions': ['480', '720', '1080', '1440', '2160']}, indent=2) + '\n')
    print(f'Built packages for eboot {sha[:16]}… in {a.out}')


if __name__ == '__main__':
    main()
