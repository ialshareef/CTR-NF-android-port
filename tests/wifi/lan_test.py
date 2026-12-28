"""Two synthetic players against the app's own room server (LanServer, started by LanHost), through the Android loader's own network
code (libbbnet.so). The game's messages are written here, with crypto of this file's own
(hashlib, libcrypto): not the server's.  Lobby only: no race message is ever sent.
usage: lobby_test.py <server ip> <libbbnet.so> <server public key.pem> <work dir>"""
import urllib.error, base64, ctypes as C, hashlib, hmac, json, os, socket, struct, subprocess, sys, tempfile, time, urllib.request
HOST, LIB, PUB, WORK = sys.argv[1:5]
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import overrides
crypto = C.CDLL('libcrypto.so.3')
results = []
def check(name, ok, note=''):
    results.append((name, bool(ok))); print(('PASS ' if ok else 'FAIL ') + name + (f'  [{note}]' if note else ''), flush=True)
    return ok
def aes(key, iv, data, enc):
    crypto.EVP_CIPHER_CTX_new.restype = crypto.EVP_aes_128_cbc.restype = C.c_void_p
    ctx = C.c_void_p(crypto.EVP_CIPHER_CTX_new()); out = C.create_string_buffer(len(data) + 32); n = C.c_int()
    crypto.EVP_CipherInit_ex(ctx, C.c_void_p(crypto.EVP_aes_128_cbc()), None, key, iv, enc)
    crypto.EVP_CIPHER_CTX_set_padding(ctx, 0)
    crypto.EVP_CipherUpdate(ctx, out, C.byref(n), data, len(data)); crypto.EVP_CIPHER_CTX_free(ctx)
    return out.raw[:n.value]
sha1 = lambda k, d: hmac.new(k, d, 'sha1').digest()
def expand(key, label, n):
    out = prev = b''; i = 1
    while len(out) < n: prev = sha1(key, prev + label + bytes([i])); out += prev; i += 1
    return out[:n]
u32 = lambda v: struct.pack('<I', v)
class Buf:                     # typed buffer: tag, then value
    T = None
    def __init__(s): s.b = b''
    def u8(s, v): s.b += b'\x03' + bytes([v]); return s
    def u32(s, v): s.b += b'\x08' + u32(v); return s
    def u64(s, v): s.b += b'\x0a' + struct.pack('<Q', v); return s
    def str(s, v): s.b += b'\x10' + v.encode() + b'\0'; return s
    def blob(s, v): s.b += b'\x13'; s.u32(len(v)); s.b += v; return s
def verify(body, sig, pub):
    with tempfile.TemporaryDirectory() as t:
        open(t + '/b', 'wb').write(hashlib.sha256(body).digest()); open(t + '/s', 'wb').write(base64.b64decode(sig))
        return subprocess.run(['openssl', 'pkeyutl', '-verify', '-pubin', '-inkey', pub, '-in', t + '/b', '-sigfile', t + '/s',
            '-pkeyopt', 'digest:sha256', '-pkeyopt', 'rsa_padding_mode:pss', '-pkeyopt', 'rsa_pss_saltlen:0'], capture_output=True).returncode == 0
AUTH = b'https://lavender-ps4-auth3.prod.demonware.net:443/auth/'
def web(method, target, key=None, nonce=None, more={}):
    h = dict(more); nonce = nonce or os.urandom(16).hex(); ts = str(int(time.time()))
    if key: h['X-RyuNET-Proof'] = '1.' + ts + '.' + nonce + '.' + hmac.new(key.encode(), '\n'.join([ts, nonce, method, target]).encode(), 'sha256').hexdigest()
    try:
        with urllib.request.urlopen(urllib.request.Request(f'http://{HOST}:8080{target}', method=method, headers=h, data=b'' if method == 'POST' else None), timeout=5) as r: return r.status, r.read().decode()
    except urllib.error.HTTPError as e: return e.code, e.read().decode()
class Player:
    """one process's network layer: a private copy of the library per player"""
    def __init__(s, name, port):
        s.name = name
        copy = f'{WORK}/{name}.so'; open(copy, 'wb').write(open(LIB, 'rb').read())
        s.n = C.CDLL(copy, mode=os.RTLD_LAZY | os.RTLD_LOCAL); s.n.runtime_np_calculate_account_id.restype = C.c_uint64
        s.key = hashlib.sha256(name.encode() + os.urandom(8)).hexdigest(); libc.setenv(b'BB_ONLINE_KEYHASH', s.key.encode(), 1)
        libc.setenv(b'BB_ONLINE_PORT', str(port).encode(), 1); libc.setenv(b'BB_ONLINE_NAME', name.encode(), 1)
        s.n.runtime_http_init(); s.n.runtime_net_init(); s.tx = 0
    def login(s, title='5760', name=None):
        n = s.n; t = n.runtime_http_create_template(1, b'SCE-PS4', 1, 1)
        c = n.runtime_http_create_connection(t, AUTH, 1)
        body = json.dumps({'auth_task': '78', 'iv_seed': '1234', 'title_id': title, 'identity': 'x',
            'extra_data': json.dumps({'version': '0', 'token': json.dumps({'scope': 'x', 'id_token': name or s.name}), 'extended_data': True})}).encode()
        r = n.runtime_http_create_request2(c, b'POST', AUTH, C.c_uint64(len(body)))
        n.runtime_http_add_request_header(r, b'Content-Type', b'application/json', 0)
        rc = n.runtime_http_send_request(r, body, C.c_size_t(len(body))); st = C.c_int32(); n.runtime_http_get_status_code(r, C.byref(st))
        buf = C.create_string_buffer(65536); got = n.runtime_http_read_data(r, buf, C.c_uint64(65536)); reply = buf.raw[:max(got, 0)]
        h, hl, v, vl = C.c_char_p(), C.c_uint64(), C.c_void_p(), C.c_uint64()
        n.runtime_http_get_all_response_headers(r, C.byref(h), C.byref(hl))
        n.runtime_http_parse_response_header(h, hl, b'X-Signature', C.byref(v), C.byref(vl))
        sig = C.string_at(v, vl.value) if v.value else b''
        n.runtime_http_delete_request(r); n.runtime_http_delete_connection(c); n.runtime_http_delete_template(t)
        return rc, st.value, reply, sig
    def resolve(s, host):
        a = C.create_string_buffer(4); rid = s.n.runtime_net_resolver_create(b'r', 0, 0)
        rc = s.n.runtime_net_resolver_start_ntoa(rid, host, a, 2000000, 1, 0); s.n.runtime_net_resolver_destroy(rid)
        return rc, socket.inet_ntoa(a.raw)
    def addr(s, ip, port): return C.create_string_buffer(bytes([16, 2]) + struct.pack('>H', port) + socket.inet_aton(ip) + bytes(8), 16)
    def recv(s, n):
        out = b''; end = time.time() + 5
        while len(out) < n and time.time() < end:
            b = C.create_string_buffer(n - len(out)); r = s.n.runtime_net_recv(s.fd, b, C.c_size_t(n - len(out)), 0)
            if r <= 0: break
            out += b.raw[:r]
        return out
    def send(s, d): return s.n.runtime_net_send(s.fd, d, C.c_size_t(len(d)), 0) == len(d)
    def lobby(s, ticket, ip, port, spoil=False):
        s.fd = s.n.runtime_net_socket(b'lobby', 2, 1, 0)
        if s.n.runtime_net_connect(s.fd, s.addr(ip, port), 16): return False
        nonce = os.urandom(8); s.send(u32(200) + u32(200) + u32(210) + u32(220) + u32(0x10000) + nonce)
        n, = struct.unpack('<I', s.recv(4)); f = s.recv(n); assert f[:2] == b'\xab\x81'
        packed = 0x107 | 8 << 9 | 5760 << 14 | 8 << 46 | 1234 << 51 | int.from_bytes(ticket, 'little') << 83 # as the game packs it
        m = b'\xab\x82' + packed.to_bytes(139, 'little'); m = u32(len(m) + 8) + m
        tr = u32(210) + u32(220) + u32(0x10000) + nonce + u32(len(f)) + f + m
        secret = sha1(hashlib.sha1(tr).digest(), bytes(24) [:23] + b'\1' if spoil else ticket[97:121])
        ch, k = expand(secret, b'CLIENTCHAL', 16), expand(secret, b'BDDATA', 72)
        s.send(m + ch[:8])
        if spoil:
            s.n.runtime_net_setsockopt(s.fd, 0xffff, 0x1200, C.byref(C.c_int(1)), 4); time.sleep(1.5); return s.recv(4) == b""
        n, = struct.unpack('<I', s.recv(4)); f = s.recv(n)
        s.cm, s.sm, s.ca, s.sa, s.seq = k[:20], k[20:40], k[40:56], k[56:72], 0
        return f == b'\xab\x83' + ch[8:]
    def task(s, service, task, args=b''):
        p = bytes([service]) + b'\x03' + bytes([task]) + args + b'\0'; pt = u32(len(p)) + b'\x86' + p; pt += bytes(-len(pt) % 16)
        s.seq += 1; iv = os.urandom(16); b = b'\xab\x85' + u32(s.seq) + iv + aes(s.ca, iv, pt, 1); m = u32(len(b) + 8) + b
        s.send(m + sha1(s.cm, m)[:8])
        while True:
            h = s.recv(4)
            if len(h) < 4: raise RuntimeError('no reply')
            n, = struct.unpack('<I', h)
            if not n: continue
            f = s.recv(n); assert sha1(s.sm, h + f[:-8])[:8] == f[-8:], 'bad server MAC'
            pt = aes(s.sa, f[6:22], f[22:-8], 0); ln, = struct.unpack('<I', pt[:4])
            if pt[4] != 1: s.pushed = getattr(s, 'pushed', []) + [pt[5:5 + ln]]; continue
            r = pt[5:5 + ln]; err, = struct.unpack('<I', r[10:14])
            return err, r[14:]
    def udp(s):
        s.u = s.n.runtime_net_socket(b'game', 2, 2, 0); s.n.runtime_net_bind(s.u, s.addr('0.0.0.0', 3074), 16)
        s.n.runtime_net_setsockopt(s.u, 0xffff, 0x1200, C.byref(C.c_int(1)), 4)
    def to(s, d, ip, port): return s.n.runtime_net_sendto(s.u, d, C.c_size_t(len(d)), 0, s.addr(ip, port), 16)
    def frm(s, want, wait=3):
        end = time.time() + wait
        while time.time() < end:
            b, a, l = C.create_string_buffer(2048), C.create_string_buffer(16), C.c_uint32(16)
            r = s.n.runtime_net_recvfrom(s.u, b, C.c_size_t(2048), 0, a, C.byref(l))
            if r > 0 and b.raw[0] == want: return b.raw[:r], socket.inet_ntoa(a.raw[4:8]), struct.unpack('>H', a.raw[2:4])[0]
            time.sleep(.01)
        return b'', '', 0
libc = C.CDLL(None); os.makedirs(WORK, exist_ok=True)
json.dump(overrides.table(HOST), open(WORK + '/host_overrides.json', 'w'))
for k, v in {'BB_ONLINE': '1', 'BB_ONLINE_SERVER': HOST, 'BB_ONLINE_HTTP_PORT': '8080', 'BB_DATA_DIR': WORK, 'BB_ONLINE_RELAYS': '0', 'BB_ONLINE_EOS': '0',
             'BB_OCTR_VERSION': '0.9.7', 'BB_ONLINE_KEYHASH': '00' * 32}.items(): libc.setenv(k.encode(), v.encode(), 1)
def body(name, port):
    p = Player(name, port); libc.setenv(b'BB_ONLINE_KEYHASH', p.key.encode(), 1)
    rc, st, _, _ = p.login(); check(f'{name}: no login before the host agrees', st == 403, str(st))
    claim = '/ryunet/nick/claim?name=' + name; n = os.urandom(16).hex()
    st, r = web('POST', claim, p.key, n, {'X-RyuNET-Key-Hash': p.key}); check(f'{name}: asks to join as a computer', st == 200, r)
    st, r = web('POST', claim, p.key, n, {'X-RyuNET-Key-Hash': p.key}); check(f'{name}: the same request sent again is refused', st == 403, r)
    st, r = web('POST', claim, '11' * 32, None, {'X-RyuNET-Key-Hash': '11' * 32}); check(f'{name}: another key cannot take the name', st == 403, r)
    time.sleep(.3); rc, st, reply, sig = p.login(); d = json.loads(reply)
    check(f'{name}: login accepted (HTTP 200, code 700)', rc == 0 and st == 200 and d['code'] == '700' and d['auth_task'] == '79')
    check(f'{name}: signature checked with the test key', verify(reply, sig, PUB))
    check(f'{name}: changed reply is refused by the check', not verify(reply + b' ', sig, PUB))
    t = base64.b64decode(d['server_ticket']); p.id = struct.unpack('<Q', t[17:25])[0]
    check(f'{name}: player id is the one Android computes', p.id == p.n.runtime_np_calculate_account_id(name.encode()) and p.id)
    rc, ip = p.resolve(b'lavender-ps4-lobby.prod.demonware.net'); check(f'{name}: lobby name leads to the local server', rc == 0 and ip == HOST, ip)
    check(f'{name}: secure lobby session', p.lobby(t, ip, 3074)); err, r = p.task(12, 6)
    check(f'{name}: "still there?" is answered (else the game hangs up after two minutes)', p.send(bytes(4)) and p.recv(4) == bytes(4))
    check(f'{name}: server time over the encrypted session', err == 0 and abs(struct.unpack('<I', r[-4:])[0] - time.time()) < 5); p.ticket = t
    return p
A, B = body('mp_test_a', 3095), body('mp_test_b', 3105)
rc, _ = A.resolve(b'www.playstation.net'); check('a public name is blocked by the client', rc != 0)
rc, st, _, _ = A.login(name='Player'); check('a player who is not in the room is refused', st == 403, str(st))
X = Player('mp_test_x', 3115); check('a wrong session key gets no session', X.lobby(A.ticket, HOST, 3074, spoil=True)); X.n.runtime_net_socket_close(X.fd)
err, r = B.task(12, 10, Buf().u32(3).str('nobody_here').str('MP_TEST_A').str(B.name).b); check('names of friends become player numbers, unknown ones left out', err == 0 and Buf().u64(A.id).str('mp_test_a').u64(B.id).str(B.name).b in r and b'nobody' not in r, r.hex()[:80])
# --- NAT service (UDP) and the private room
maps = []
for p in (A, B):
    p.udp(); p.to(bytes([20, 2, 0]), HOST, 3074); d, _, _ = p.frm(21); p.map = (socket.inet_ntoa(d[3:7]), struct.unpack('<H', d[7:9])[0]) if d else None
    check(f'{p.name}: address answer from the NAT service', p.map, str(p.map))
CTX = 'Delta'
OWN = Buf().blob(b'own-id-8').str('own').u64(7).u32(200).b # the game's own fields: sent as one block, read back without it
common = lambda m: (socket.inet_aton(m[0]) + struct.pack('<H', m[1])).ljust(67, b'\0')
info = lambda m, n=8: Buf().blob(common(m)).u32(8).u32(n).blob(OWN).b
err, r = A.task(138, 19, Buf().str(CTX).b); sid = r[-8:]; check('host: room id reserved', err == 0 and len(sid) == 8)
err, r = A.task(138, 20, Buf().str(CTX).blob(sid).b + info(A.map)); check('host: private room opened', err == 0)
err, r = B.task(138, 14, Buf().str(CTX).u64(B.id).b); check('guest: own id shows no room', err == 0 and sid not in r)
err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('guest: finds the host\'s room and address', err == 0 and sid in r and common(A.map) in r)
six = lambda m: socket.inet_aton(m[0]) + struct.pack('<H', m[1])
ask = bytes([0x0A, 2, 0]) + os.urandom(14) + six(B.map) + six(A.map); B.to(ask, HOST, 3074); d, ip, _ = A.frm(0x0B)
check('host: introduced to the guest by the server', d == b'\x0b' + ask[1:] and ip == HOST)
A.to(b'\x0c' + d[1:], *B.map); d, ip, port = B.frm(0x0C); one = HOST.startswith('127.') # an internet room's test: both players on one phone, where the way between them is the phone's own
check('guest: direct answer from the host', d and (ip, port) == (('127.0.0.1', A.map[1]) if one else A.map), f'{ip}:{port}')
err, _ = A.task(138, 12, Buf().str(CTX).blob(sid).u32(2).b + info(A.map)); check('room renewed for 2 players', err == 0); err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('room shows 2 of 8 players', r.rstrip(b'\0').endswith((Buf().u32(8).u32(8).u32(2).b + OWN).rstrip(b'\0')), r[-21:].hex())
err, _ = B.task(138, 12, Buf().str(CTX).blob(sid).u32(5).b + info(B.map)); check('a guest cannot change the host\'s room', err != 0)
st, r = web('POST', '/ryunet/room-mode?name=mp_test_a&mode=speed&format=text', A.key); check('kind of room stored for its host', (st, r) == (200, 'status ok\n'), r)
st, r = web('POST', '/ryunet/room-mode?name=mp_test_a&mode=nsane&format=text', B.key); check('and not by another player', st == 403)
check('kind of room read', web('GET', '/ryunet/room-mode?host=mp_test_a&format=text') == (200, 'mode speed\n')); check('no kind chosen: normal', web('GET', '/ryunet/room-mode?host=mp_test_b&format=text') == (200, 'mode normal\n'))
err, r = B.task(138, 3, Buf().str(CTX).blob(sid).b); err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('a guest cannot close the host\'s room', sid in r)
A.task(138, 12, Buf().str(CTX).blob(sid).u32(1).b + info(A.map)); err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('guest left: 1 of 8', r.rstrip(b'\0').endswith((Buf().u32(1).b + OWN).rstrip(b'\0')))
A.task(138, 3, Buf().str(CTX).blob(sid).b); err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('room closed: guest no longer sees it', sid not in r)
# --- the way the real game opens its room: the id comes with the answer, asked again it stays one room
err, r = A.task(138, 1, Buf().str(CTX).b + info(A.map)); one = r[-8:]; check('host: the game opens a room in one step', err == 0 and len(one) == 8 and any(one))
err, r = A.task(138, 1, Buf().str(CTX).b + info(A.map)); sid = r[-8:]; err, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('asked twice: only the new room is listed', sid in r and one not in r)
err, r = A.task(138, 2, Buf().str(CTX).blob(sid).b + info(A.map, 6)); err2, r = B.task(138, 14, Buf().str(CTX).u64(A.id).b); check('room described anew: 6 places', err == 0 and Buf().u32(8).u32(6).u32(1).b in r)
err, _ = B.task(138, 2, Buf().str(CTX).blob(sid).b + info(B.map)); check('not by a guest', err != 0)
# --- web requests carried over the session (seen from the real game), tokens and friends
def carried(p, service, url):
    q = b'\x0a\3GET\x12' + bytes([len(url)]) + url; err, r = p.task(service, 1, b'\x17' + u32(len(q)).join([b'\x08', b'']) + q); return r
r = carried(A, 194, b'http://abtesting/v2/users/psn-1/enrollments/?c=1'); check('trials of new features: none, in the form the game reads', b'\x10\xc8\x01\x1a' in r and b'"enrollments":[]' in r, r[:12].hex())
r = carried(A, 193, b'https://objectstore/v1/x'); check('no such online file: 404', b'\x10\x94\x03\x1a' in r)
st, r = web('GET', '/ryunet/friends?name=mp_test_a', A.key); check('friends: the others in this Wi-Fi room', st == 200 and ' mp_test_b\n' in r and 'mp_test_a' not in r, r.strip().replace('\n', ' | '))
st, r = web('GET', '/ryunet/friends?name=mp_test_a'); check('friends: not without proof', st == 403)
st, r = web('GET', '/ryunet/ways?name=mp_test_a', A.key); time.sleep(.2); st, r = web('GET', '/ryunet/ways?name=mp_test_a', A.key); W = {w['name']: w for w in json.loads(r)['ways']} if st == 200 else {}
check('each player\'s own ping, by name', {'mp_test_a', 'mp_test_b'} <= set(W) and (HOST.startswith('127.77.') or 0 <= W['mp_test_a']['ping'] < 1000), r) # an internet room's phones measure among themselves
st, r = web('GET', '/ryunet/ways?name=mp_test_a'); check('not without proof', st == 403)
# --- the game's Matchmaking: whoever searches first opens a lobby, the next one is sent to it; what the server says by itself comes as kind 2
import re, os
WAITS = float(os.environ.get('LAN_HOLD', '0')) # seconds the server under test holds a search (-Dlan.hold)
def told(p, wait=.6):
    time.sleep(wait); p.pushed = []; p.task(12, 6); return [(struct.unpack('<I', x[x.index(b'\x08') + 1:][:4])[0], x) for x in p.pushed]
def search(p):
    listen = json.dumps({'listen_server': {'local_address': 'QUJD', 'security_id': 'aWQ=', 'security_key': 'a2V5', 'nat': 1}})
    e1, _ = p.task(145, 2, Buf().str(listen).b); e2, r = p.task(145, 3); q = json.dumps({'members': [p.id], 'tokens': [p.id], 'ruleset_payload': {'filter': {'matchmaking_version': 200, 'playlist_id': 0}}})
    e3, s = p.task(145, 18, Buf().str(q).b); return e1 == e2 == e3 == 0 and struct.pack('<Q', p.id) in r, s[-8:]
def front(opened): return json.dumps({'update_id': 1, 'lobby_open': opened, 'player_state': {str(A.id): 2}, 'listen_server': {'host_address': 'QUJD', 'host_player_id': A.id}})
lobby_of = lambda x: struct.unpack('<Q', x[x.index(b'\x0a', x.index(b'\x0a') + 9) + 1:][:8])[0]
good, mine = search(A); t = told(A); check('matchmaking: the first one opens a lobby', good and [e for e, _ in t] == [2005] and mine in t[0][1] and str(A.id).encode() in t[0][1], [e for e, _ in t])
L = lobby_of(t[0][1]); good, his = search(B); check('the next one waits until the lobby stands', good and told(B) == [])
A.task(145, 15, Buf().u64(L).u64(1).str(front(True)).b); t = told(B); check('then joins it, with the host\'s address and keys', [e for e, _ in t] == [2001] and lobby_of(t[0][1]) == L and b'QUJD' in t[0][1] and b'a2V5' in t[0][1] and str(B.id).encode() in t[0][1], [e for e, _ in t])
t = told(A, .1); check('the host hears of it', t and t[-1][0] == 2006 and str(B.id).encode() in t[-1][1], [e for e, _ in t])
B.task(145, 15, Buf().u64(L).u64(1).str(front(False)).b); B.task(145, 10, Buf().u64(L).b); search(B); t = told(B); check('only the host may close its lobby', [e for e, _ in t][-1:] == [2001], [e for e, _ in t])
B.task(145, 10, Buf().u64(L).b); A.task(145, 15, Buf().u64(L).u64(2).str(front(False)).b); time.sleep(.3); told(B, .1); search(B); check('who comes during a race waits', told(B) == [])
A.task(145, 15, Buf().u64(L).u64(3).str(front(True)).b); t = told(B); check('and joins after it', [e for e, _ in t] == [2001] and lobby_of(t[0][1]) == L, [e for e, _ in t])
A.task(145, 10, Buf().u64(L).b); t = told(B); check('the host gone: its lobby is over', [e for e, _ in t][-1:] == [2007], [e for e, _ in t])
search(B); t = told(B); check('and the other opens one', [e for e, _ in t][-1:] == [2005], [e for e, _ in t])
# two lobbies, as after a long wait during a race: when both are open and both games agree they become one
def both(opened, host): return json.dumps({'update_id': 1, 'lobby_open': opened, 'player_state': {}, 'listen_server': {'host_address': 'QUJD', 'host_player_id': host.id}, 'ruleset_payload': {'is_merge_src': True, 'is_merge_dst': True}})
LB = lobby_of(t[-1][1]); B.task(145, 15, Buf().u64(LB).u64(1).str(both(False, B)).b); told(A, .1)
if WAITS:
    search(A); check('one alone waits while the other races', told(A) == []); t = told(A, WAITS + 1); check('but not for ever: then it opens a lobby', [e for e, _ in t] == [2005], [e for e, _ in t]); LA = lobby_of(t[-1][1])
    A.task(145, 15, Buf().u64(LA).u64(1).str(both(True, A)).b); check('nothing happens during the race', told(A) == [] and told(B, .1) == [])
    B.task(145, 15, Buf().u64(LB).u64(2).str(both(True, B)).b); t = told(A); check('after it the younger lobby goes over to the older', [e for e, _ in t] == [2008] and struct.pack('<Q', LA) in t[0][1] and struct.pack('<Q', LB) in t[0][1], [e for e, _ in t])
    t = told(B, .1); check('whose player hears of it', t and t[-1][0] == 2006 and str(A.id).encode() in t[-1][1], [e for e, _ in t])
PHONE = bool(os.environ.get('LAN_PHONE')) and WAITS # the server under test takes mp_test_c for a phone
if PHONE: # the lobby's host draws the tracks, and a computer may draw one that no phone has: a phone opens the lobby where it can
    B.task(145, 10, Buf().u64(LB).b); A.task(145, 10, Buf().u64(LB).b); told(A, .3); told(B, .1)
    D = body('mp_test_c', 3125); search(B); check('a computer alone waits while a phone is in the room', told(B) == [])
    search(D); t = told(D); check('the phone, though it came later, opens the lobby', [e for e, _ in t] == [2005], [e for e, _ in t]); LD = lobby_of(t[-1][1])
    check('the computer waits until it stands', told(B, .3) == []); D.task(145, 15, Buf().u64(LD).u64(1).str(front(True)).b)
    t = told(B); check('and is sent over', [e for e, _ in t] == [2001] and lobby_of(t[0][1]) == LD, [e for e, _ in t])
    B.task(145, 10, Buf().u64(LD).b); D.task(145, 10, Buf().u64(LD).b); told(B, .3); told(D, .1)
    search(B); told(B, .3); t = told(B, WAITS + 1); check('it does not wait for ever', [e for e, _ in t] == [2005], [e for e, _ in t]); LB = lobby_of(t[-1][1]); B.task(145, 15, Buf().u64(LB).u64(1).str(front(True)).b); told(B, .3)
    search(D); t = told(D); check('a phone that comes after that joins the computer', [e for e, _ in t][:1] == [2001] and lobby_of(t[0][1]) == LB, [e for e, _ in t])
    D.task(145, 10, Buf().u64(LB).b); B.task(145, 10, Buf().u64(LB).b); told(D, .3); told(B, .1)
    search(A); search(B); a, b = told(A), told(B, .1); check('two computers need not wait for the phone', sorted([e for e, _ in a] + [e for e, _ in b]) == [2005], [[e for e, _ in x] for x in (a, b)])
    for p in (A, B): p.task(145, 8, Buf().u64(1).b)
    search(A); check('a computer waits again', told(A, .4) == []); D.n.runtime_net_socket_close(D.fd); t = told(A, 1.5); check('but not once the phone is gone', [e for e, _ in t] == [2005], [e for e, _ in t])
B.task(145, 8, Buf().u64(1).b)
for p in (A, B): p.n.runtime_net_socket_close(p.fd); p.n.runtime_net_socket_close(p.u)
bad = [n for n, ok in results if not ok]; print(f'{len(results) - len(bad)} of {len(results)} checks passed'); sys.exit(bool(bad))
