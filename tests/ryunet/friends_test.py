"""Two players on this computer, each a loader with OCTR's online layer and the app's two files (runtime_panel.c), and a stand-in
server that knows only the lines that OCTR's public client reads. Friends, invitations, joining, closed rooms, notices.
    friends_test.py LOADER LAYER.so BOOT_FOLDER HOLD.so WORK_FOLDER [CLASSES]       in a namespace without a network; half a minute
The game's own code does not run: friends_hold.c takes the place of its few calls. With CLASSES, the app's Friends.java reads and writes the files."""
import hashlib, http.server, os, shutil, subprocess, sys, threading, time
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from friends_server import Friends  # noqa: E402

loader, layer, boot, hold, work = map(Path, sys.argv[1:6]); classes = sys.argv[6] if len(sys.argv) > 6 else None
failed = 0
def check(what, ok, more=''):
    global failed
    failed += not ok
    print(('ok    ' if ok else 'FAIL  ') + what + (f'  {more}' if not ok else ''), flush=True)

web = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Friends)
threading.Thread(target=web.serve_forever, daemon=True).start()

class Player:
    def __init__(self, name, **env):
        self.name, self.home = name, work / name
        shutil.rmtree(self.home, ignore_errors=True); (self.home / 'panel').mkdir(parents=True); (self.home / 'user').mkdir()
        (self.home / 'panel/do.txt').write_text('remove Nobody\n')  # said to an earlier game: must not be done
        Friends.players[name] = key = hashlib.sha256(name.encode()).hexdigest()
        e = dict(PATH=os.environ['PATH'], BB_START_ONLY='1', BB_ONLINE_LAYER=str(layer), LD_PRELOAD=str(hold), HOLD_SECONDS='75', BB_ONLINE='1',
                 BB_ONLINE_SERVER='127.0.0.1', BB_ONLINE_HTTP_PORT=str(web.server_address[1]), BB_ONLINE_NAME=name, BB_USER_NAME=name,
                 BB_ONLINE_KEYHASH=key, BB_ONLINE_PANEL=str(self.home / 'panel'), **env)
        self.log = open(self.home / 'log', 'w+')
        self.run = subprocess.Popen(['setarch', '-R', str(loader), str(boot / 'boot-linked.bin'), '--cpu-only', '--import-names', str(boot / 'import_names.txt'),
                                     '--user', str(self.home / 'user'), '--timeout', '0'], env=e, cwd=self.home, stdout=self.log, stderr=subprocess.STDOUT)
        self.app = subprocess.Popen(['java', '-Xmx100m', '-cp', classes, 'dev.ctrnf.testapp.FriendsRun', str(self.home / 'panel')], text=True,
                                    stdin=subprocess.PIPE, stdout=subprocess.PIPE) if classes else None
    def do(self, *lines):
        if self.app:
            for l in lines: self.app.stdin.write(l + '\n')
            self.app.stdin.write('send\n'); self.app.stdin.flush(); return self.app.stdout.readline()
        while (self.home / 'panel/do.txt').exists(): time.sleep(.05)
        (self.home / 'panel/do.part').write_text(''.join(l + '\n' for l in lines)); (self.home / 'panel/do.part').rename(self.home / 'panel/do.txt')
    def view(self):
        if self.app: self.app.stdin.write('show\n'); self.app.stdin.flush(); return self.app.stdout.readline().rstrip('\n').split('|')
        try: return (self.home / 'panel/view.txt').read_text().splitlines()
        except FileNotFoundError: return []
    def until(self, what, line, seconds=14, gone=False):
        end = time.time() + seconds
        while time.time() < end:
            v = self.view()
            if any(line(l) if callable(line) else l == line for l in v) != gone: return check(f'{self.name}: {what}', True)
            if self.run.poll() is not None: raise SystemExit(f'{self.name} ended: {self.home}/log')
            time.sleep(.2)
        check(f'{self.name}: {what}', False, v)
    def said(self, word, seconds=8):
        end = time.time() + seconds
        while time.time() < end:
            if word in (self.home / 'log').read_text(errors='replace'): return True
            time.sleep(.2)
        return False

one, two = Player('Kart_one'), Player('Kart-two')
try:
    for p in (one, two): p.until('the list is there', 'state 2', 20)
    if failed: raise SystemExit('the players did not start: ' + str(work))
    one.do('search kart'); one.until('search finds the other player', 'player 1 none Kart-two')
    one.do('request Kart-two'); one.until('the request is on its way', 'outgoing Kart-two'); two.until('the request arrives', 'incoming Kart_one')
    two.until('and is told', lambda l: l.startswith('note ') and l.endswith(' 2 Kart_one'))
    two.do('accept Kart_one')
    two.until('accepted: a friend, online', 'friend 1 1 8 0 Kart_one'); one.until('a friend, online', 'friend 1 1 8 0 Kart-two')
    one.until('told that the request was accepted', lambda l: l.endswith(' 4 Kart-two'))
    Friends.closed.add('Kart_one'); two.until('the friend\'s room is closed', 'friend 1 1 8 1 Kart_one')
    two.do('join Kart_one'); two.until('a closed room refuses', lambda l: l.endswith(' 8 Kart_one'))
    check('and the game hears of no invitation', not two.said('GAME invited', 1))
    one.do('invite Kart-two'); two.until('the invitation arrives', 'invited Kart_one'); two.until('and is told', lambda l: l.endswith(' 3 Kart_one'))
    two.do('join Kart_one'); check('invited, the game is asked to join that room', two.said('GAME invited to cusa13795-session-Kart_one'))
    Friends.message = 'Maintenance | in 5 minutes'; one.do('hidden 1'); two.until('a friend who appears offline', 'friend 0 0 8 1 Kart_one')
    one.until('the administrators\' message', lambda l: 'Maintenance' in l and l.startswith('note'))
    asked = len(Friends.seen)
    one.do('request ../../x', 'delete Kart-two', 'hidden 2', 'invite A&b=1', 'kick', 'closed 1'); time.sleep(1.5)
    check('what is no name or no order asks the server nothing', not [s for s in Friends.seen[asked:] if s[0] == 'unsigned' or s[1] not in ('/ryunet/friends', '/ryunet/dm', '/ryunet/badges')], Friends.seen[asked:])
    two.do('remove Kart_one'); two.until('removed', lambda l: l.startswith('friend '), gone=True)
    check('every request was signed', not [s for s in Friends.seen if s[0] == 'unsigned'], [s for s in Friends.seen if s[0] == 'unsigned'][:3])
    check('words of an earlier game are not done', not [s for s in Friends.seen if s[-1] == 'Nobody'])
    check('both are still running', one.run.poll() is None and two.run.poll() is None)
finally:
    for p in (one, two):
        p.run.kill()
        if p.app: p.app.kill()
sys.exit(bool(failed))
