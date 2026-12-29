"""The game's files for an online start, made by OCTR's own scripts, unchanged.

RyuNET's owner asks that the online layer stays as OCTR has it. On a computer, run.py calls these scripts
before the game; this file makes the same calls in the same order, for a start without mods and in 16:9
(what an online start of this app is). tests/ryunet/prep_test.py runs run.py's own lines beside it and
compares every file and value.

    prepare_online.py REQUEST.json

REQUEST: octr (OCTR's folder), game, out, title (CUSA13795 or CUSA14876), env (what RyuNet.java made, and
BB_LANGUAGE), items (the server's item rules, or {}), and app0 when only the app may read the game's folder
(app0_files.py). The answer is RESULT.json in OUT, written last: env, the
values that the loader reads, and notes, what was left out. No network is used.
"""
import contextlib
import io
import json
import os
import runpy
import subprocess
import sys
import time
from pathlib import Path

# About how long each step takes on a phone the first time, for the progress that the app shows ("@progress 40").
STEPS = {'playlist': 2, 'buttons': 17, 'title theme': 8, 'name in the menus': 1, 'golden Wumpa': 1, 'CTR TV logo': 3, 'tracks': 1, 'item rules': 1,
         'time trial ghosts': 1, 'online menus': 45, 'Itemless': 11, 'code': 2, 'files': 5}
SUPPORTED = ('CUSA13795', 'CUSA14876')


def run(octr, game, out, title, given, items, say, ghosts_command):
    game, out = Path(game), Path(out)
    out.mkdir(parents=True, exist_ok=True)
    env = os.environ
    for name in [n for n in env if n.startswith('BB_')]:
        del env[name]
    env.update(given)
    env['BB_CONTENT_DIR'] = given.get('BB_CONTENT_DIR') or str(out / 'content')  # the new tracks, once they may be here

    import archive_patch
    import button_prompts
    import ctr_tv_logo
    import golden_odds
    import item_rules
    import online_content
    import online_mode
    import online_playlist
    import patches
    import season_art
    import signed_in_name
    import speed_mode
    import tacho_pack
    import track_content
    import tt_reference

    config = Path(octr) / 'bbport.ini'  # not there: OCTR's defaults
    errors = (OSError, ValueError, KeyError, IndexError, TypeError)
    result = {'BB_RANKED_ONLY_TRACKS': ''}
    try:
        result['BB_NEWER_TRACKS'] = ','.join(track_content.newer_zones())
    except errors:
        result['BB_NEWER_TRACKS'] = ''

    def script(module, *args):
        """A script that run.py starts as a program of its own."""
        before = sys.argv
        sys.argv = [module.__file__, *map(str, args)]
        try:
            runpy.run_path(module.__file__, run_name='__main__')
            return True
        except SystemExit as stop:
            return stop.code in (None, 0)
        finally:
            sys.argv = before

    def step(name, call, fallback):
        started = time.monotonic()
        try:
            return call()
        except errors as error:
            say(f'{name}: {error!r}')
            return fallback
        finally:
            print(f'{name}: {time.monotonic() - started:.2f} s', flush=True)
            passed(name)

    done = []

    def passed(name):
        done.append(name)
        print(f'@progress {100 * sum(STEPS[n] for n in done) // sum(STEPS.values())}', flush=True)

    # The ghosts depend on nothing else here: made beside the rest, by a process of its own as run.py does.
    ghosts = subprocess.Popen(ghosts_command, stdin=subprocess.DEVNULL)

    step('playlist', lambda: script(online_playlist, game, '--out', out), False)
    base = {}
    playlist = out / 'online_playlist.bbpatch'
    if playlist.is_file():
        base[archive_patch.read(playlist)[1]] = playlist
    else:
        say('playlist: not made')
    for name, module in (('buttons', button_prompts), ('title theme', season_art), ('name in the menus', signed_in_name),
                         ('golden Wumpa', golden_odds), ('CTR TV logo', ctr_tv_logo), ('tracks', track_content)):
        base.update(step(name, lambda: module.prepare(game, out, config, env, base), {}))
    # Pack Tacho has no off switch, as every player has the same rules: a changed pack stops the start.
    try:
        swaps, more = tacho_pack.prepare(game, out, config, env, base)
        base.update(swaps)
        env.update(more)
        result.update(more)
    except tacho_pack.Modified:
        raise
    except errors as error:
        say(f'Pack Tacho: {error!r}')

    archives = '|'.join(str(p) for p in base.values())
    server_id = env.get('BB_ITEM_RULES_SERVER_ID', '')
    before = archives
    archives = step('item rules', lambda: item_rules.with_rules(game, out, items or None, archives, log=print), archives)
    if server_id == 'none' or (server_id and items and archives != before):
        result['BB_ITEM_RULES_ID'] = server_id

    if step('time trial ghosts', ghosts.wait, 1) == 0 \
            and (out / 'tt-reference/reference.bin').is_file():
        result['BB_TT_REFERENCE'] = str((out / 'tt-reference/reference.bin').resolve())
    if title not in SUPPORTED:
        raise ValueError(f'{title} has no online mode')
    # Without the online menus there is no online start: not caught here.
    base, result['BB_ONLINE_MODE_HOOK'] = online_mode.prepare(game, out / 'online-mode', out / 'eboot.elf',
                                                             [Path(p) for p in archives.split('|') if p])
    env['BB_MOD_FILE_MAP'] = result['BB_MOD_FILE_MAP'] = str((out / 'online-mode/cup-files.map').resolve())
    env['BB_MOD_SOURCE_GAME'] = result['BB_MOD_SOURCE_GAME'] = str(game)
    result['BB_KNOWN_HEROES'] = online_mode.known_heroes(game)
    passed('online menus')
    views = step('Itemless', lambda: speed_mode.prepare(game, out / 'speed-mode', base), None)
    if views:
        normal, itemless, _tracks = views
        archives = '|'.join(map(str, normal))
        result['BB_PRIVATE_ARCHIVE_PATCHES'] = '|'.join(map(str, itemless))
        result['BB_NSANE_ARCHIVE_PATCHES'] = '|'.join(map(str, speed_mode.nsane_view(out / 'speed-mode')))
    else:
        archives = '|'.join(map(str, base))
    result['BB_ARCHIVE_PATCHES'] = archives
    for name in ('BB_VOICE_GLYPH', 'BB_CLAN_BRACKETS'):
        if env.get(name):
            result[name] = env[name]

    # The changes to the game's code that every online player has (patches.bin): the server's key, Pack Tacho's rules,
    # the season and the race's end. The app adds its own for the picture (Mods.java).
    shipped = Path(octr) / 'patches'
    game_is = ['--app-version', '01.21', '--title-id', title]
    if not step('code', lambda: script(patches, '--patches-dir', shipped, '--patches-config', out / 'patches.json', *game_is,
                  '--out', out, '--boot-dir', out, '--settings', config), False):
        raise ValueError('the changes to the code were not made')
    if not any('Demonware key' in name for name in json.loads((out / patches.APPLIED_FILE).read_text(encoding='utf-8'))):
        raise ValueError("the server's key does not fit this game")
    # What public rooms ask about: the game's own files or not.
    said = io.StringIO()
    with contextlib.redirect_stdout(said):
        looked = script(online_content, '--game', game, '--view', game, '--out', out, '--file-map', env['BB_MOD_FILE_MAP'],
                        '--patches-dir', shipped, *game_is)
    lines = [line for line in said.getvalue().splitlines() if line.strip()]
    passed('files')
    known = looked and lines and lines[0].startswith('class=')
    result['BB_ONLINE_CONTENT'] = lines[0].partition('=')[2] if known else 'unknown'
    for reason in lines[1:6] if known else []:
        say('files: ' + reason)
    return result


def main():
    asked = sys.argv[-1]
    request = json.loads(Path(asked).read_text(encoding='utf-8'))
    octr = Path(request['octr'])
    sys.dont_write_bytecode = True
    sys.path[:0] = [str(octr / 'scripts'), str(octr / 'tools')]
    out = Path(request['out'])
    if request.get('app0'):
        sys.path.append(str(Path(__file__).resolve().parent))
        import app0_files
        tree = app0_files.install(request['game'], request['app0']['index'], request['app0']['broker'])
        if sys.argv[1] != '--ghosts' and not (out / 'result.json').exists():
            tree.ahead('archives', '.pak')  # the first time, the scripts read all of these
    if sys.argv[1] == '--ghosts':
        ghosts = octr / 'scripts/tt_reference.py'
        sys.argv = [str(ghosts), request['game'], '--out', str(out / 'tt-reference')]
        runpy.run_path(str(ghosts), run_name='__main__')
        return
    python = [sys.executable or os.readlink('/proc/self/exe'), '-B', '-s', '-X', 'utf8']
    answer = out / 'result.json'
    answer.unlink(missing_ok=True)
    notes = []
    result = run(octr, request['game'], out, request['title'], request['env'], request.get('items') or {}, notes.append,
                 [*python, os.path.abspath(__file__), '--ghosts', asked])
    part = answer.with_suffix('.part')
    part.write_text(json.dumps({'env': result, 'notes': notes}, ensure_ascii=False), encoding='utf-8')
    part.replace(answer)


if __name__ == '__main__':
    main()
