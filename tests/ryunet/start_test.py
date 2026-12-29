"""One whole online start on this computer, with and without item rules from the server: StartRun.java asks stand_in.py, then
OCTR's scripts make the files.   start_test.py CLASSES OCTR GAME_FOLDER TITLE WORK_FOLDER RULES.json"""
import concurrent.futures, hashlib, http.server, json, subprocess, sys, threading
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from stand_in import THEME, Server  # noqa: E402

classes, octr, game, title, work, rules = sys.argv[1], *map(str, sys.argv[2:4]), sys.argv[4], Path(sys.argv[5]), json.loads(Path(sys.argv[6]).read_text())
script = Path(__file__).resolve().parents[2] / 'port/online/prepare_online.py'
failed = 0
def check(what, ok, more=''):
    global failed
    failed += not ok
    print(('ok    ' if ok else 'FAIL  ') + title + ': ' + what + (f'  {more}' if not ok else ''))
def start(name, said):
    """A start of its own: server, key, folder."""
    web = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Server)
    web.theme = dict({k: v for k, v in THEME.items() if k != 'theme'}, **said)
    threading.Thread(target=web.serve_forever, daemon=True).start()
    key, out = work / name / 'key', work / name / 'out'
    key.mkdir(parents=True, exist_ok=True)
    r = subprocess.run(['java', '-Xmx300m', '-cp', classes, 'dev.ctrnf.testapp.StartRun', str(web.server_address[1]), str(key), name,
                        str(script), octr, game, str(out), title], capture_output=True, text=True, timeout=170)
    if r.returncode: print(r.stderr[-800:])
    return dict(l.split('=', 1) for l in r.stdout.splitlines() if '=' in l), out, key
def pieces(got, out):
    """What the start changes in the game's archives: each file's place in its folder, and its content."""
    return {f.replace(str(out), ''): hashlib.sha256(Path(f).read_bytes()).hexdigest() for f in got.get('BB_ARCHIVE_PATCHES', '').split('|') if f}
with concurrent.futures.ThreadPoolExecutor() as two:
    (plain, out, key), (ruled, out2, key2) = two.map(start, ('Kart_one', 'Kart_two'), (dict(items=None, items_id='none'), dict(items=rules, items_id='abc123')))
check('without rules: signed in, and the files are made', plain.get('BB_ONLINE_KEYHASH') == Server.names.get('kart_one', {}).get('key') is not None
      and plain.get('BB_ONLINE_CONTENT') == 'clean' and plain.get('BB_ITEM_RULES_ID') == 'none', plain)
a, b = pieces(plain, out), pieces(ruled, out2)
changed = sorted(k for k in set(a) | set(b) if a.get(k) != b.get(k))
check(f'with rules: they are in the files ({len(changed)} of {len(b)} differ), and the start says so',
      ruled.get('BB_ITEM_RULES_ID') == ruled.get('BB_ITEM_RULES_SERVER_ID') == 'abc123' and 0 < len(changed) < len(b), changed)
print('      ' + ' '.join(changed))
check('the name and the season are the server\'s', ruled.get('BB_ONLINE_NAME') == 'Kart_two' and ruled.get('BB_HIDDEN_OBJECTS') == '1', ruled)
told = []
for got, o, k in ((plain, out, key), (ruled, out2, key2)):
    secret = [got.get('BB_ONLINE_KEYHASH', '?'), got.get('BB_MACHINE_ID', '?'), (k / 'ryunet_online.key').read_text().strip()]
    told += [f.name for f in o.iterdir() if f.is_file() and any(s.encode() in f.read_bytes() for s in secret)]
check('what signs is in none of the files made', not told, told)
sys.exit(bool(failed))
