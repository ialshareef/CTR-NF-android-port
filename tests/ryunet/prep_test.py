"""port/online/prepare_online.py against run.py's own lines, on your own copy of the game, which is only read. The lines
are taken from run.py as they are (from the playlist to the end of the archive patches) and run beside it.
    prep_test.py OCTR_CHECKOUT GAME_FOLDER EBOOT_ELF WORK_FOLDER [CASE...]
The case "picked" reads the game as on a phone, where only the app may (app0_files.py), through a stand-in for Broker.java."""
import array, ast, json, os, shutil, socket, subprocess, sys, textwrap, threading, time
from pathlib import Path
sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
CASES = {
    'plain': ({}, {}),
    'picked': ({}, {}),
    'season': ({'BB_THEME': 'christmas', 'BB_HIDDEN_OBJECTS': '2', 'BB_GOLDEN_ODDS': '0.5,0.25,0.125', 'BB_END_RACE_TIMEOUT': '45', 'BB_GP_END': '1799000000', 'BB_LANGUAGE': '2'}, {}),
    'rules': ({'BB_THEME': 'halloween', 'BB_ITEM_RULES_SERVER_ID': 'abc123'}, {'race': [{'Beaker': 1, 'Bomb': 99}] * 8, 'cooldowns': {'Warp Orb': 5}}),
}
# where run.py's own things are: the rules come to ours in the request, Discord is not on Android, and the app chooses the picture
NOT_OURS = {'BB_ITEM_RULES', 'BB_PRESENCE_FILE', 'BB_NEO', 'BB_PATCHES_DIR', 'BB_CONTENT_DIR'}


def original(octr, game, elf, out, title, given, items):
    """run.py's own lines."""
    for d in ('.', 'scripts', 'tools'):
        sys.path.insert(0, str(octr / d))
    os.chdir(octr)
    for n in [n for n in os.environ if n.startswith('BB_')]:
        del os.environ[n]
    os.environ.update(given)
    os.environ['BB_CONTENT_DIR'] = str(out / 'content')
    import run, mod_packages
    run.no_console = lambda: 0  # Windows only
    text = (octr / 'run.py').read_text(encoding='utf-8')
    a = text.index("        # Every race track in the online playlist, at the same weight")
    last = '        settings, layout_patches = apply_layout()\n'
    body = textwrap.dedent(text[a:text.index(last) + len(last)])
    ast.parse(body)
    env = os.environ
    if items:
        (out / 'rules.json').write_text(json.dumps(items)); env['BB_ITEM_RULES'] = str(out / 'rules.json')
    (out / 'boot').mkdir(); shutil.copy(elf, out / 'boot/eboot.elf')
    said = []
    inside = dict(vars(run), mod_packages=mod_packages, env=env, out=out, game=game, config=octr / 'bbport.ini', title_id=title, app_version='01.21',
                  boot=out / 'boot', data=out / 'data', say=lambda m: (said.append(m), print(m)))
    exec(compile(body, 'run.py', 'exec'), inside)
    env['BB_PATCHES_DIR'] = str(octr / 'patches')
    a = text.index("            run_python('scripts/patches.py', '--patches-dir'")
    exec(compile(textwrap.dedent(text[a:text.index('            # Ultrawide: videos and cutscenes at 16:9')]), 'run.py', 'exec'), dict(inside, source_game=game))
    (out.parent / 'env.json').write_text(json.dumps({'env': {k: v for k, v in env.items() if k.startswith('BB_') and given.get(k) != v}, 'said': said}))


def broker(game, place):
    """The app's side: the index of the folder, and the files opened for who asks."""
    lines, known = [], set()
    for folder, below, names in os.walk(game):
        for n in below + names:
            p = Path(folder, n); rel = p.relative_to(game).as_posix(); s = p.stat(); known.add(rel)
            lines.append(f'{"D" if p.is_dir() else "F"}\t{0 if p.is_dir() else s.st_size}\t{s.st_mtime_ns // 1_000_000}\t{rel}\n')
    (place / 'index').write_text(''.join(lines), encoding='utf-8')
    name = f'ctrnf.test.{os.getpid()}'; server = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM); server.bind('\0' + name); server.listen(); seen = []

    def serve(link):
        with link, link.makefile('rb') as asked:
            for line in asked:
                rel = line[2:-1].decode(); seen.append(rel)
                if line[:2] != b'O ' or rel not in known: link.sendall(b'\2'); continue
                with open(game / rel, 'rb') as f: link.sendmsg([b'\0'], [(socket.SOL_SOCKET, socket.SCM_RIGHTS, array.array('i', [f.fileno()]))])

    def accept():
        while True: threading.Thread(target=serve, args=(server.accept()[0],), daemon=True).start()
    threading.Thread(target=accept, daemon=True).start()
    return name, seen


def files(folder):
    skip = ('cache.json', 'stamp.json', 'result.json', 'rules.json', 'eboot.elf')
    return {str(p.relative_to(folder)): p.read_bytes() for p in folder.rglob('*') if p.is_file() and p.name not in skip and 'presence' not in p.parts}


def main():
    octr, game, elf, work = (Path(p).resolve() for p in sys.argv[1:5])
    title = 'CUSA14876' if 'CUSA14876' in str(game) else 'CUSA13795'
    failed = 0
    for name in sys.argv[5:] or CASES:
        given, items = CASES[name]
        given = {'BB_ONLINE': '1', 'BB_ONLINE_NAME': 'Kart_one', 'BB_USER_NAME': 'Kart_one', 'BB_LANGUAGE': '1', **given}
        place = work / name  # both sides in the same place, one after the other: paths are part of the files
        shutil.rmtree(place, ignore_errors=True); (place / 'out').mkdir(parents=True)
        subprocess.run([sys.executable, '-I', __file__, '--original', octr, game, elf, place / 'out', title, json.dumps(given), json.dumps(items)], check=True, stdout=open(place / 'original.log', 'w'), stderr=subprocess.STDOUT)
        want, wanted = files(place / 'out'), json.loads((place / 'env.json').read_text())
        shutil.rmtree(place / 'out'); (place / 'out').mkdir(); shutil.copy(elf, place / 'out/eboot.elf')
        there, more = str(game), {}
        if name == 'picked':
            link, seen = broker(game, place); there = '/not-there/app0'; more = {'app0': {'index': str(place / 'index'), 'broker': link}}
        (place / 'request.json').write_text(json.dumps({**more, 'octr': str(octr), 'game': there, 'out': str(place / 'out'), 'title': title, 'env': given, 'items': items}))
        started = time.monotonic()
        for again in (0, 1):
            subprocess.run([sys.executable, '-I', HERE.parent.parent / 'port/online/prepare_online.py', place / 'request.json'], check=True, stdout=open(place / f'ours{again}.log', 'w'), stderr=subprocess.STDOUT)
            if not again: first, started = time.monotonic() - started, time.monotonic()
        second = time.monotonic() - started
        got, made = files(place / 'out'), json.loads((place / 'out/result.json').read_text())
        different = sorted(k for k in want.keys() | got.keys() if want.get(k) != got.get(k))
        if name == 'picked':  # another path and only milliseconds: what the scripts remember of a source differs, what they made may not
            assert sorted(want) == sorted(got)
            unstamped = lambda data: {k: v for k, v in json.loads(data).items() if k != 'stamp'}
            different = [k for k in different if not k.endswith('.cache-key') and not (k in ('online-content.json', 'online_playlist.json') and unstamped(want[k]) == unstamped(got[k]))]
            made['env'] = {k: v.replace(there, str(game)) for k, v in made['env'].items()}
            print(f'      {len(seen)} files opened by the app, {len(set(seen))} different')
        env = {k: v for k, v in wanted['env'].items() if k not in NOT_OURS}
        values = {k: (env.get(k), made['env'].get(k)) for k in env.keys() | made['env'].keys() if (env.get(k) or '') != (made['env'].get(k) or '')}
        ok = not different and not values
        failed += not ok
        print(f'{"ok  " if ok else "FAIL"} {title} {name}: {len(want)} files, {len(env)} values; first {first:.1f} s, again {second:.1f} s; notes {made["notes"]}', flush=True)
        if different: print('   files:', different[:8], len(different))
        for k, v in list(values.items())[:12]: print('  ', k, str(v)[:300])
    return failed


if __name__ == '__main__':
    if sys.argv[1] == '--original':
        a = sys.argv[2:]
        original(Path(a[0]), Path(a[1]), Path(a[2]), Path(a[3]), a[4], json.loads(a[5]), json.loads(a[6]))
    else:
        sys.exit(1 if main() else 0)
