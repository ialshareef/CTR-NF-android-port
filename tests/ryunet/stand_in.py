"""A small server on this computer that knows only what OCTR's public client shows: names, keys and signatures. It is not
RyuNET, contains nothing of it, and is never part of the app. ryunet_test.py uses it, and so does a phone on a cable:

    adb reverse tcp:18353 tcp:18353
    stand_in.py 18353 [ITEM_RULES.json]        prints what is asked, without names and signatures
"""
import hashlib, hmac, http.server, json, sys, time, urllib.parse

THEME = dict(theme='halloween', hidden_objects=1, golden_odds=[0.25, 0.5, 0], end_race_timeout=30, gp_end=1790000000,
             itemless_matchmaking=1, items_id='abc123', items=None)


class Server(http.server.BaseHTTPRequestHandler):
    names, nonces, asked, theme, off, lost, told = {}, set(), [], dict(THEME), 0, False, False
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def answer(self, code, body):
        raw = json.dumps(body).encode()
        if Server.told: print(self.command, urllib.parse.urlsplit(self.path).path, code, body.get('status', ''), flush=True)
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
        if url.path == '/ryunet/theme': return self.answer(200, {k: v for k, v in getattr(self.server, 'theme', s.theme).items() if v is not None})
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


if __name__ == '__main__':
    if len(sys.argv) > 2:
        with open(sys.argv[2], encoding='utf-8') as f: THEME['items'] = json.load(f)
    Server.theme = dict({k: v for k, v in THEME.items() if k not in ('theme', 'gp_end')}, items_id='abc123' if THEME['items'] else 'none')
    Server.told = True
    http.server.ThreadingHTTPServer(('127.0.0.1', int(sys.argv[1])), Server).serve_forever()
