"""Build the phone's mod packages and render-resolution files from the user's own game executable.

    python3 tools/mods/make_packages.py EBOOT.BIN OUT_DIR [--octr ~/Projects/octr-android]

EBOOT.BIN is the user's decrypted game/eboot.bin, 1.21. For the USA edition (CUSA13795) OUT_DIR gets:
    mods/unlock-everything/{mod.json,patches.bin}   Camiloop's "Unlock Everything" (OCTR patches/CrashTeamRacingUnlockAll.xml)
    mods/fps60/mod.json                             the 60 FPS setting of OCTR's GPU library (no byte writes)
    graphics/{graphics.json,render-480.bin,render-720.bin,render-1440.bin,render-2160.bin}
For the European edition (CUSA14876, its param.sfo beside the executable) its own folders, from its own executable:
    mods-CUSA14876/unlock-everything/{mod.json,patches.bin}   (OCTR patches/CrashTeamRacingUnlockAllEU.xml)
    graphics-CUSA14876/{graphics.json,render-480.bin,render-720.bin,render-1440.bin,render-2160.bin}
(every patch site is found by OCTR's code signatures for that edition: analysis/EU_PARITY.md). No fps60 mod for it: the
mod's 480 Hz vblank made the GPU hang (analysis/CTR_60FPS_DEVICE_RESULTS.md).
Then push OUT_DIR/mods and OUT_DIR/graphics* to the app's external files folder (tools/mods/README.md).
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

    # The edition from its param.sfo beside the executable (none: the USA edition, as before). OCTR has a patch file
    # for each edition, and finds each site by code signature: each must match exactly once, or the strict check below
    # stops the tool. One edition's files are never made from the other's executable.
    sfo_path = a.eboot.parent / 'sce_sys/param.sfo'
    title = prepare.sfo(sfo_path.read_bytes()).get('TITLE_ID') if sfo_path.is_file() else 'CUSA13795'
    if title not in ('CUSA13795', 'CUSA14876'):
        sys.exit(f'{title}: these packages are for the USA (CUSA13795) and European (CUSA14876) editions only')
    europe = title == 'CUSA14876'
    source = prepare.read_game_file(a.eboot)
    sha = hashlib.sha256(source).hexdigest()
    elf = prepare.parse_self(source)[0]
    segments = patches.eboot_segments(elf)
    game = {'title': title, 'version': '01.21', 'eboot_sha256': sha}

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

    found = patches.all_external_patches([a.octr / 'patches'], patches.APP_VERSION, title)
    unlock = patches.external_selection(found, None, {'patch_unlock_all': '1'})
    mod = a.out / ('mods-CUSA14876' if europe else 'mods') / 'unlock-everything'
    blob(mod / 'patches.bin', compile_(unlock, 'Unlock Everything'))
    (mod / 'mod.json').write_text(json.dumps({
        'format': 1, 'id': 'unlock-everything', 'name': 'Unlock Everything', 'version': '1.0', 'author': 'Camiloop',
        # description: English (every interface language but Arabic); description_ar: Arabic (port/app/Mods.java).
        'description': "Unlocks every character and all content: every check of the game's _unlockAll flag (a demo-build "
                       'flag) sees it as on. 24 changes to the game\'s code while it runs.',
        'description_ar': 'يفتح كل الشخصيات والمحتوى: كل فحص لعلامة \u2066_unlockAll\u2069 في اللعبة يرى أنها مفعّلة '
                          '(علامة نسخ العرض). 24 تعديلًا في كود اللعبة أثناء التشغيل.',
        'game': game, 'patch': 'patches.bin', 'save': 'separate'}, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    if europe:
        graphics_files(a.out / 'graphics-CUSA14876', title, sha, compile_, blob, patches)
        print(f'Built the European packages for eboot {sha[:16]}… in {a.out}')
        return

    fps = a.out / 'mods/fps60'
    fps.mkdir(parents=True, exist_ok=True)
    (fps / 'mod.json').write_text(json.dumps({
        'format': 1, 'id': 'fps60', 'name': '60 FPS', 'version': '1.0', 'author': 'illusion (OCTR GPU library)',
        'description': 'Raises the frame limit from 30 to 60. On the test phone at 1080p: menus at 60 FPS, races about 33–35 '
                       'FPS, with more heat. Not measured at lower resolutions yet. Experimental.',
        'description_ar': 'يرفع حد الإطارات من 30 إلى 60. على هاتف الاختبار بدقة 1080p: القوائم 60 إطارًا، والسباق نحو 33–35 '
                          'إطارًا مع حرارة أعلى. لم يُقَس بدقة أقل بعد. تجريبي.',
        'game': {'title': 'CUSA13795', 'version': '01.21'}, 'settings': {'patch_60fps': '1'},
        'env': {'BB_VBLANK_HZ': '480'}, 'save': 'none'}, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    graphics_files(a.out / 'graphics', title, sha, compile_, blob, patches)
    print(f'Built packages for eboot {sha[:16]}… in {a.out}')


def graphics_files(graphics, title, sha, compile_, blob, patches):
    """The render-resolution files and graphics.json (the app takes them only for this edition and this exact
    executable: port/app/Mods.java graphicsFilesProblem)."""
    for res in ('480', '720', '1440', '2160'):
        selection = patches.render_patches({'render_res': res})
        # 1440p is the PS4 Pro path's own scale: no write, only BB_NEO=1 (an empty file says the size is ready).
        blob(graphics / f'render-{res}.bin', compile_(selection, f'render {res}p') if selection else [])
    (graphics / 'graphics.json').write_text(json.dumps({'format': 1, 'title': title, 'eboot_sha256': sha,
                                                        'resolutions': ['480', '720', '1080', '1440', '2160']}, indent=2) + '\n')


if __name__ == '__main__':
    main()
