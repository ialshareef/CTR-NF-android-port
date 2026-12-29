"""stand_in.py with friends: the text lines of the friends' requests, as OCTR's public client (src/runtime_friends.c) reads them. It is
not RyuNET, contains nothing of it, and is never part of the app. friends_test.py uses it, and so does a phone on a cable:
    adb reverse tcp:18353 tcp:18353
    friends_server.py 18353        with a made-up player, Kart_bot, who accepts a request after 6 s and sends an invitation 15 s later
"""
import http.server, json, sys, threading, time, urllib.parse
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from stand_in import THEME, Server  # noqa: E402


class Friends(Server):
    """Only what the client's lines need: who is whose friend, who asked, who invited, who is in a room that takes nobody."""
    players, friends, asked_for, invites, closed, hidden, seen, lock = {}, set(), set(), {}, set(), {}, [], threading.Lock()
    message = bot = None
    @classmethod
    def answers(s, who):
        """The made-up player accepts, and invites 15 s later."""
        with s.lock: s.asked_for.discard((who, s.bot)); s.friends.add(frozenset((who, s.bot)))
        time.sleep(15)
        with s.lock: s.invites[s.bot, who] = time.time()
    rooms, kinds = {}, {}
    @classmethod
    def session(s, how, path, me, q):
        """The game's room as OCTR's client keeps it (src/runtime_party_server.c): (code, answer)."""
        if not path:
            sid = 'cusa13795-session-' + me
            s.rooms[sid] = dict(owner=me, members=[me], generation=1, kicked=set()); return 200, json.dumps(dict(sessionId=sid))
        sid, what = path[0], path[1] if len(path) > 1 else ''; host = sid.rsplit('-', 1)[1]; r = s.rooms.get(sid)
        no = 'kicked' if r and me in r['kicked'] else 'closed' if host != me and host in s.closed and (host, me) not in s.invites else ''
        if what == 'admit': return (403, json.dumps(dict(error=no))) if no else (200, '{}')
        if r is None: return 404, '{"error":"no session"}'
        if what == 'members' and how == 'POST':
            if no: return 403, json.dumps(dict(error=no))
            if me not in r['members']: r['members'].append(me)
        elif what == 'members' and how == 'DELETE':
            if me in r['members']: r['members'].remove(me)
            if not r['members']: del s.rooms[sid]
            elif r['owner'] == me: r['owner'] = r['members'][0]; r['generation'] += 1
        elif what in ('privacy', 'kick') and r['owner'] != me: return 403, '{"error":"not the owner"}'
        elif what == 'privacy': (s.closed.add if q['closed'] == '1' else s.closed.discard)(me)
        elif what == 'kick': r['kicked'].add(q['who']); r['members'] = [m for m in r['members'] if m != q['who']]
        return 200, json.dumps(dict(sessionId=sid, owner=r['owner'].lower(), generation=r['generation'], members=[m.lower() for m in r['members']],
                                    closed=r['owner'] in s.closed, kicked=[m.lower() for m in r['kicked']]), separators=(',', ':'))
    def text(self, code, body, kind='text/plain'):
        raw = body.encode(); self.rfile.read(int(self.headers.get('Content-Length') or 0))
        self.send_response_only(code)
        for k, v in (('Content-Type', kind), ('Content-Length', str(len(raw))), ('Connection', 'close')): self.send_header(k, v)
        self.end_headers(); self.wfile.write(raw); self.close_connection = True
    def do_GET(self):
        url = urllib.parse.urlsplit(self.path); q = dict(urllib.parse.parse_qsl(url.query)); s = Friends; me = q.get('name', '')
        if url.path == '/ryunet/theme' or url.path.startswith('/ryunet/nick'): return Server.do_GET(self)
        if url.path == '/ryunet/room-mode' and self.command == 'GET': return self.text(200, f"mode {s.kinds.get(q.get('host', '').lower(), 'normal')}\n")
        if not url.path.startswith(('/ryunet/friends', '/ryunet/room-mode', '/v1/sessions', '/ryunet/dm', '/ryunet/badges')): return self.text(404, 'unknown')
        with s.lock:
            if me not in s.players and me.lower() in Server.names: s.players[me] = Server.names[me.lower()]['key']  # signed in to stand_in.py before
            if me not in s.players or not self.signed(s.players[me]): s.seen.append(('unsigned', self.path)); return self.text(403, 'signed request needed')
            s.seen.append((self.command, url.path, me, q.get('to') or q.get('from') or q.get('who') or q.get('hidden') or q.get('q')))
            pair = lambda a, b: frozenset((a, b))
            if url.path == '/ryunet/friends':
                out = [f'message 7 {s.message}'] if s.message else []
                mine = sorted(p for p in s.players if pair(me, p) in s.friends and p != me)
                out += [f'friend {int(p not in s.hidden)} {1 if p not in s.hidden else 0} 8 {p}' for p in mine] + [f'closed {p}' for p in mine if p in s.closed]
                out += [f'incoming {a}' for a, b in s.asked_for if b == me] + [f'outgoing {b}' for a, b in s.asked_for if a == me]
                out += [f'invite {int(time.time() - t)} {a}' for (a, b), t in s.invites.items() if b == me]
                return self.text(200, '\n'.join(out) + '\n')
            if url.path == '/ryunet/friends/search':
                word = lambda p: 'friend' if pair(me, p) in s.friends else 'sent' if (me, p) in s.asked_for else 'none'
                return self.text(200, ''.join(f'player 1 {word(p)} {p}\n' for p in s.players if q['q'].lower() in p.lower() and p != me))
            if url.path == '/ryunet/friends/privacy': (s.hidden.__setitem__(me, 1) if q['hidden'] == '1' else s.hidden.pop(me, None)); return self.text(200, 'ok')
            if url.path.startswith('/v1/sessions'): return self.text(*s.session(self.command, url.path.split('/')[3:], me, q), 'application/json')
            if url.path == '/ryunet/room-mode':  # the kind of room a host makes: without it the client never starts its race
                s.kinds[me.lower()] = q['mode']; return self.text(200, 'status ok\n')
            if url.path == '/ryunet/dm': return self.text(200, 'dm1\n')
            if url.path == '/ryunet/badges': return self.text(200, '{}')
            what = url.path.rsplit('/', 1)[1]; who = q.get('to') or q.get('from') or q.get('who') or ''
            if who not in s.players: return self.text(200, 'status unknown')
            if what == 'request':
                s.asked_for.add((me, who))
                if who == s.bot: threading.Timer(6, s.answers, (me,)).start()
                return self.text(200, 'status sent')
            if what == 'accept' and (who, me) in s.asked_for: s.asked_for.discard((who, me)); s.friends.add(pair(me, who)); return self.text(200, 'status friends')
            if what == 'decline': s.asked_for.discard((who, me)); return self.text(200, 'status declined')
            if what == 'remove': s.friends.discard(pair(me, who)); return self.text(200, 'status removed')
            if what == 'invite' and pair(me, who) in s.friends:
                s.invites[me, who] = time.time(); s.rooms.get('cusa13795-session-' + me, dict(kicked=set()))['kicked'].discard(who); return self.text(200, 'status invited')
        self.text(200, 'status error')
    do_POST = do_DELETE = do_GET


if __name__ == '__main__':
    Server.theme = dict({k: v for k, v in THEME.items() if k not in ('theme', 'gp_end')}, items_id='none')
    Server.told = True
    Friends.bot = 'Kart_bot'; Friends.players[Friends.bot] = '-'
    http.server.ThreadingHTTPServer(('127.0.0.1', int(sys.argv[1])), Friends).serve_forever()
