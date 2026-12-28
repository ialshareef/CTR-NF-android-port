"""The app's side of a RyuNET start (port/app/RyuNet.java) against OCTR's own (run.py's setup_online), with a small server on
this computer that knows only what the client's public source shows: names, keys and signatures. It is not RyuNET, contains
nothing of it, and is never part of the app.   ryunet_test.py OCTR_CHECKOUT CLASSES"""
import hashlib, hmac, http.server, json, os, subprocess, sys, tempfile, threading, time, urllib.parse
from pathlib import Path

octr, classes = Path(sys.argv[1]).resolve(), sys.argv[2]
sys.path[:0] = [str(octr), str(octr / 'scripts')]
home = Path(tempfile.mkdtemp())
os.environ.update(HOME=str(home), XDG_DATA_HOME=str(home / 'share'))
import machine_id, run  # noqa: E402

THEME = dict(theme='halloween', hidden_objects=1, golden_odds=[0.25, 0.5, 0], end_race_timeout=30, gp_end=1790000000,
             itemless_matchmaking=1, items_id='abc123', items=None)


class Server(http.server.BaseHTTPRequestHandler):
    names, nonces, asked, theme, off, lost = {}, set(), [], dict(THEME), 0, False
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def answer(self, code, body):
        raw = json.dumps(body).encode()
        self.send_response_only(code)
        for k, v in (('Content-Type', 'application/json'), ('Content-Length', str(len(raw))),
                     ('X-RyuNET-Time', f'{int(time.time()) + Server.off} {self.headers.get("X-RyuNET-Clock")}')): self.send_header(k, v)
        self.end_headers(); self.wfile.write(raw)
    def signed(self, key):
        try: one, stamp, nonce, mac = self.headers.get('X-RyuNET-Proof', '').split('.')
        except ValueError: return False
        want = hmac.new(key.encode(), f'{stamp}\n{nonce}\n{self.command}\n{self.path}'.encode(), hashlib.sha256).hexdigest()
        ok = one == '1' and len(nonce) == 32 and nonce not in Server.nonces and abs(int(stamp) - time.time() - Server.off) < 60 and hmac.compare_digest(mac, want)
        Server.nonces.add(nonce)
        return ok
    def do_GET(self):
        url = urllib.parse.urlsplit(self.path); q = dict(urllib.parse.parse_qsl(url.query)); s = Server
        s.asked.append((self.command, url.path, self.headers.get('X-RyuNET-Machine')))
        if url.path == '/ryunet/theme': return self.answer(200, {k: v for k, v in s.theme.items() if v is not None})
        name = q.get('name', '').lower(); has = s.names.get(name)
        if url.path == '/ryunet/nick':
            if has is None: return self.answer(200, dict(status='free'))
            if not self.signed(has['key']): return self.answer(200, dict(status='taken'))
            return self.answer(200, {k: v for k, v in dict(status='yours', shared_key=has.get('shared'), renamed=has.get('renamed')).items() if v})
        if url.path == '/ryunet/nick/claim' and self.command == 'POST':
            key = self.headers.get('X-RyuNET-Key-Hash', '')
            if has or not self.signed(key): return self.answer(403, dict(status='refused'))
            s.names[name] = dict(key=key); return self.answer(200, dict(status='claimed'))
        if url.path == '/ryunet/nick/rekey' and self.command == 'POST':
            new = self.headers.get('X-RyuNET-New-Key', '')
            if not has or not self.signed(has['key']) or q.get('bind') != hashlib.sha256(new.encode()).hexdigest(): return self.answer(403, dict(status='refused'))
            s.names[name] = dict(key=new)
            return self.connection.close() if s.lost else self.answer(200, dict(status='changed'))
        self.answer(404, dict(error='unknown'))
    do_POST = do_GET


web = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Server); port = web.server_address[1]
threading.Thread(target=web.serve_forever, daemon=True).start()
done = failed = 0
def check(what, ok, more=''):
    global done, failed
    done += 1; failed += not ok
    print(('ok    ' if ok else 'FAIL  ') + what + (f'  {more}' if not ok else ''))
def java(*a): return subprocess.run(['java', '-cp', classes, 'dev.ctrnf.testapp.RyuNetRun', *map(str, a)], capture_output=True, text=True, timeout=60)
def app(files, name, android='a1b2c3d4e5f60718'):
    files.mkdir(exist_ok=True); r = java(port, files, name, android)
    if r.returncode: print(r.stderr)
    return dict(l.split('=', 1) for l in r.stdout.splitlines())
def pc(data, name):
    (data / 'out').mkdir(parents=True, exist_ok=True); (data / 'bbport.ini').write_text(f'online=1\nonline_name={name}\nonline_server=127.0.0.1:{port}\n')
    env = {}; run.SERVER_CLOCK_OFFSET = 0; run.setup_online(env, data / 'bbport.ini', data); return env
def key(d): return (d / 'ryunet_online.key').read_text().strip()

a, p = home / 'app', home / 'pc'
one = app(a, 'Kart_one')
check('a free name is claimed', Server.names.get('kart_one', {}).get('key') == one.get('BB_ONLINE_KEYHASH') and 'claimed' in one.get('NOTE', ''), one)
check('the key: 64 hex digits, derived as OCTR derives it', run.valid_key(key(a)) and run.key_hash(run.server_key(key(a), '127.0.0.1')) == one['BB_ONLINE_KEYHASH'])
# the same key and name on the PC: every value that both give is the same
p.mkdir(); (p / 'ryunet_online.key').write_text(key(a) + '\n'); two = pc(p, 'Kart_one'); again = app(a, 'Kart_one')
own = {'BB_OCTR_VERSION', 'BB_MACHINE_ID', 'BB_ONLINE_CONTENT', 'NOTE'}  # set by run.py in another place, or ours
diff = {k: (two.get(k), again.get(k)) for k in set(two) | set(again) if k not in own and two.get(k) != again.get(k)}
check(f'the same start as run.py: {len(two)} values', not diff and len(two) > 12, diff)
check('host_overrides.json is the same', json.loads((a / 'host_overrides.json').read_text()) == json.loads((p / 'host_overrides.json').read_text()))
check('the key stays', key(a) == key(p) and again['BB_ONLINE_KEYHASH'] == one['BB_ONLINE_KEYHASH'])
b = home / 'other'; other = app(b, 'Kart_one', 'ffff0000ffff0000')
check('another installation has another key and cannot take the name', key(b) != key(a) and 'another player' in other.get('STOPPED', '') and 'BB_ONLINE' not in other, other)
check('its device is another one to the server', len({m for m in (x[2] for x in Server.asked if len(x) == 3) if m and m.endswith('.-')}) >= 2)
check('the device digest is OCTR\'s', again['BB_MACHINE_ID'] == machine_id.digest('system', 'a1b2c3d4e5f60718') + '.-')
Server.off = 4000; late = app(a, 'Kart_one'); pcl = pc(p, 'Kart_one')
check('a clock that is off: signed with the server\'s time', abs(int(late.get('BB_ONLINE_CLOCK_OFFSET', 0)) - 4000) <= 1 and abs(int(pcl['BB_ONLINE_CLOCK_OFFSET']) - 4000) <= 1, late); Server.off = 0
Server.names['kart_one']['shared'] = True; old = key(a); app(a, 'Kart_one')
check('a new key when the server asks for one', key(a) != old and Server.names['kart_one']['key'] == run.key_hash(run.server_key(key(a), '127.0.0.1')))
Server.names['kart_one']['shared'] = Server.lost = True; app(a, 'Kart_one'); Server.lost = False; back = app(a, 'Kart_one')
check('the new key is found again when the answer about it was lost', back.get('BB_ONLINE') == '1' and back['BB_ONLINE_KEYHASH'] == Server.names['kart_one']['key'], back)
k = Server.names['kart_one']['key']; Server.names['kart_one']['renamed'] = 'Kart_two'; Server.names['kart_two'] = dict(key=k)
moved = app(a, 'Kart_one'); check('a name changed on the site is followed', moved.get('BB_ONLINE_NAME') == moved.get('BB_USER_NAME') == 'Kart_two', moved)
Server.theme = dict(THEME, items=dict(name='x', a=1)); check('item rules are reported, not passed over', app(a, 'Kart_two').get('BB_ITEM_RULES_SERVER_ID') == 'abc123')
for theme in (dict(theme='evil\nBB_X=1', hidden_objects=9, golden_odds=[2, 0, 0], end_race_timeout=5, gp_end=-1, items_id='a b'), {}):
    Server.theme = theme; x = app(a, 'Kart_two'); y = pc(p, 'Kart_three') if not theme else None
    check('values outside their range are left out', not {'BB_THEME', 'BB_HIDDEN_OBJECTS', 'BB_GOLDEN_ODDS', 'BB_END_RACE_TIMEOUT', 'BB_GP_END', 'BB_X'} & set(x) and x['BB_ITEM_RULES_SERVER_ID'] == '', x)
bad = [n for n in ('ab', 'a' * 17, 'Player', 'ryunet', 'a b c', 'اسم', 'guest') if 'STOPPED' not in app(a, n) or run.nick_ok(n)]
check('names that OCTR refuses are refused', not bad, bad)
(a / 'ryunet_online.key').write_text('damaged'); check('a damaged key is said, not replaced', 'damaged' in app(a, 'Kart_two').get('STOPPED', '') and key(a) == 'damaged')
hosts = ['octr.example', '192.168.1.10', 'localhost', '127.0.0.2', '127.0.0.1.example', '8.8.8.8', '']
said = java('refuses', *hosts).stdout; check('no server but one on this device is taken', said.count('refused') == len(hosts) and 'TAKEN' not in said, said)
web.shutdown(); web.server_close(); r = app(b, 'Kart_new'); check('no server: no online start', 'did not answer' in r.get('STOPPED', '') and 'BB_ONLINE' not in r, r)
print(f'{done - failed} of {done}'); sys.exit(bool(failed))
