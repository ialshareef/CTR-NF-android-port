"""The real game twice on this computer, without a picture, each started as the app starts it for online play: OCTR's scripts' files, OCTR's
online layer, the panel's two files. The server is friends_server.py for the friends and the app's own room server (LanServer.java) for the
game's login and rooms. Each player has a network of its own (10.77.0.2, .3) joined to this one; nothing leads out of the computer.
    unshare -rn python3 game_session.py LOADER LAYER.so BOOT_FOLDER CLASSES OCTR GAME_FOLDER TITLE WORK_FOLDER SECONDS [PLAYERS]
CLASSES: the app's, StartRun, LanHost and android.jar. It plays nothing: write button names to WORK/NAME/pad.txt, orders to WORK/NAME/panel/do.txt
(see runtime_panel.c), read WORK/NAME/log and WORK/room.log. On your own copy of the game, which is only read."""
import atexit, http.server, json, os, re, shutil, struct, subprocess, sys, threading, time
from pathlib import Path
here = Path(__file__).resolve().parent
sys.path[:0] = [str(here), str(here.parent / 'wifi')]
from friends_server import Friends  # noqa: E402
from stand_in import THEME, Server  # noqa: E402
import overrides  # noqa: E402

loader, layer, boot, classes, octr, game, title, work, seconds = sys.argv[1:10]
names = ['Kart_one', 'Kart_two'][:int(sys.argv[10]) if len(sys.argv) > 10 else 2]
work = Path(work); work.mkdir(parents=True, exist_ok=True)
HOST, PORT, KEY_AT = '10.77.0.1', 18353, {'CUSA13795': 0x1becfa1, 'CUSA14876': 0x1becf61}[title]
sh = lambda *a: subprocess.run(a, check=True)
running = []
atexit.register(lambda: [p.kill() for p in running])
def start(command, log, **more):
    p = subprocess.Popen(command, stdout=open(log, 'w'), stderr=subprocess.STDOUT, **more); running.append(p); return p

sh('ip', 'link', 'set', 'lo', 'up'); sh('ip', 'link', 'add', 'br0', 'type', 'bridge'); sh('ip', 'addr', 'add', HOST + '/24', 'dev', 'br0'); sh('ip', 'link', 'set', 'br0', 'up')
Server.theme = dict({k: v for k, v in THEME.items() if k not in ('theme', 'gp_end')}, items_id='none')
web = http.server.ThreadingHTTPServer(('0.0.0.0', PORT), Friends)
threading.Thread(target=web.serve_forever, daemon=True).start()

def prepared(name):
    """What the game gets, by the app's own classes; kept for the next session."""
    home = work / name; kept = home / 'env.json'
    if not kept.exists():
        (home / 'key').mkdir(parents=True, exist_ok=True)
        r = subprocess.run(['java', '-Xmx300m', '-cp', classes, 'dev.ctrnf.testapp.StartRun', str(PORT), str(home / 'key'), name,
                            str(here.parents[1] / 'port/online/prepare_online.py'), octr, game, str(home / 'out'), title], capture_output=True, text=True)
        if r.returncode: raise SystemExit(r.stderr[-1500:])
        kept.write_text(json.dumps(dict(l.split('=', 1) for l in r.stdout.splitlines() if '=' in l and not l.startswith('NOTE='))))
    return json.loads(kept.read_text())
envs = {}
def one(n): envs[n] = prepared(n)
both = [threading.Thread(target=one, args=(n,)) for n in names]
[t.start() for t in both]; [t.join() for t in both]
for n in names: Friends.players[n] = envs[n]['BB_ONLINE_KEYHASH']
if len(names) > 1: Friends.friends.add(frozenset(names))

room = work / 'room'; shutil.rmtree(room, ignore_errors=True); room.mkdir()
(room / 'kept.players').write_text(''.join(f"{n} {envs[n]['BB_ONLINE_KEYHASH']} 10.77.0.{i + 2}\n" for i, n in enumerate(names)))
start(['java', '-Xmx200m', '-cp', classes, 'dev.ctrnf.testapp.LanHost', HOST, '24', str(room), 'usa' if title == 'CUSA13795' else 'eu', 'room_host', 'trace'], work / 'room.log', stdin=subprocess.DEVNULL)
while not (room / 'key.pem').exists(): time.sleep(.1)
der = subprocess.run(['openssl', 'rsa', '-pubin', '-in', str(room / 'key.pem'), '-noout', '-modulus'], capture_output=True, text=True, check=True).stdout
modulus = bytes.fromhex(der.strip().split('=')[1])

def patches(name):
    """The start's own code changes, with the room server's key in place of the one that OCTR's patch has."""
    b = bytearray((work / name / 'out/patches.bin').read_bytes()); i, done = 24, 0
    while i < len(b):
        at, size = struct.unpack_from('<QQ', b, i)
        if at == KEY_AT and size == 256: b[i + 16:i + 272] = modulus; done += 1
        i += 16 + size
    if done != 1: raise SystemExit('no server key in the patches')
    (work / name / 'patches.bin').write_bytes(b)

for i, n in enumerate(names):
    home = work / n; ip = f'10.77.0.{i + 2}'
    for d in ('panel', 'data', 'user', 'saves'): (home / d).mkdir(parents=True, exist_ok=True)
    for f in ('panel/view.txt', 'panel/do.txt'): (home / f).unlink(missing_ok=True)
    (home / 'pad.txt').write_text(''); patches(n)
    (home / 'data/host_overrides.json').write_text(json.dumps(overrides.table(HOST)))
    net = subprocess.Popen(['unshare', '-n', 'sleep', 'infinity']); running.append(net); time.sleep(.3)
    sh('ip', 'link', 'add', f'p{i}', 'type', 'veth', 'peer', 'name', 'eth0', 'netns', str(net.pid)); sh('ip', 'link', 'set', f'p{i}', 'master', 'br0', 'up')
    inside = ['nsenter', '-t', str(net.pid), '-n']
    for c in (['link', 'set', 'lo', 'up'], ['addr', 'add', ip + '/24', 'dev', 'eth0'], ['link', 'set', 'eth0', 'up']): sh(*inside, 'ip', *c)
    e = dict(PATH=os.environ['PATH'], HOME=str(home), BB_GAME_PROFILE='ctr', BB_USER_NAME=n, BB_LANGUAGE='1', BB_NEO='0', BB_VBLANK_HZ='60')
    e.update(envs[n], BB_ONLINE='1', BB_ONLINE_SERVER=HOST, BB_ONLINE_HTTP_PORT=str(PORT), BB_DATA_DIR=str(home / 'data'), BB_PROGRESS_DIR=str(home / 'saves'), BB_ONLINE_RELAYS='0', BB_ONLINE_EOS='0',
             BB_ONLINE_LAYER=layer, BB_ONLINE_PANEL=str(home / 'panel'), BB_PAD_FILE=str(home / 'pad.txt'), BB_NET_TRACE='1', BB_MEMORY_EXTRA_MB='0')
    e.pop('BB_ONLINE_LAN', None)
    for more in os.environ.get('GAME_ENV', '').split():  # e.g. BB_ONLINE_LAYER= to leave the layer out
        k, v = more.split('=', 1); e[k] = v
        if not v: del e[k]
    start([*inside, 'setarch', '-R', loader, boot + '/boot-linked.bin', '--cpu-only', '--import-names', boot + '/import_names.txt', '--content-profile', boot + '/content.bin',
           '--app0', game, '--user', str(home / 'user'), '--timeout', '0', '--patches', str(home / 'patches.bin')], home / 'log', env=e, cwd=home)
print('started', flush=True)
end = time.time() + float(seconds)
try:
    while time.time() < end and not (work / 'stop').exists(): time.sleep(.5)
finally:
    (work / 'stop').unlink(missing_ok=True)
    for p in running: print(p.args[0] if p.args[0] != 'nsenter' else 'game', p.poll())
