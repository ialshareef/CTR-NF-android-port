"""app0_files.py against the real functions, on any Python (also the phone's): app0_test.py FOLDER_WITH_app0_files WORK_FOLDER"""
import glob, io, mmap, os, shutil, sys, zlib
from pathlib import Path

sys.path.insert(0, sys.argv[1]); sys.path.insert(0, str(Path(__file__).resolve().parent))
import app0_files
from prep_test import broker


def look(root):
    """What the scripts ask of a folder."""
    r = Path(root); said = {}
    def ask(name, what):
        try: said[name] = what()
        except OSError as e: said[name] = type(e).__name__, e.errno
    rel = lambda paths: sorted(str(p).replace(str(root), '') for p in paths)
    ask('iterdir', lambda: rel(r.iterdir())); ask('glob', lambda: rel(r.glob('archives/*.pak'))); ask('rglob', lambda: rel(r.rglob('*')))
    ask('glob.glob', lambda: rel(glob.glob(f'{root}/**/*.pak', recursive=True))); ask('walk', lambda: [(a.replace(str(root), ''), sorted(b), sorted(c)) for a, b, c in sorted(os.walk(root))])
    ask('listdir', lambda: sorted(os.listdir(r / 'archives'))); ask('none', lambda: rel((r / 'none').glob('*')))
    for name in ('archives/one.pak', 'archives', 'archives/none.pak', 'ünder/b.txt', '', '../out.txt'):
        p = r / name
        ask(name + ' is', lambda: (p.exists(), p.is_file(), p.is_dir(), os.path.exists(p), os.access(p, os.R_OK), str(p.resolve()).replace(str(r.resolve()), '')))
        ask(name + ' size', lambda: (p.stat().st_size if p.is_file() else 0, p.stat().st_mtime_ns // 10**9, os.path.isfile(p)))
        ask(name + ' bytes', lambda: zlib.crc32(p.read_bytes()))
    def mapped():
        with open(r / 'archives/one.pak', 'rb') as f, mmap.mmap(f.fileno(), 0, access=mmap.ACCESS_READ) as m:
            f.seek(70000); return str(f.name).replace(str(root), ''), len(m), zlib.crc32(m[65536:]), zlib.crc32(f.read(100))
    ask('mmap', mapped); ask('text', lambda: io.open(r / 'ünder/b.txt', encoding='utf-8').read())
    ask('copy', lambda: Path(shutil.copyfile(r / 'archives/one.pak', Path(sys.argv[2]) / 'copy')).stat().st_size)
    def raw():
        fd = os.open(r / 'archives/one.pak', os.O_RDONLY)
        try: return os.pread(fd, 9, 3)
        finally: os.close(fd)
    ask('os.open', raw)
    def together():
        p = r / 'archives/one.pak'
        a = open(p, 'rb'); a.seek(1000); b = open(p, 'rb', 0); c = open(p, 'rb'); said = [b.read(3), a.read(3), c.read(2)]
        b.close(); d = open(p, 'rb'); said += [d.read(4), a.read(1), c.read(1)]
        a.close(); c.seek(5); e = open(p, 'rb'); f = open(p, 'rb'); said += [e.read(2), f.read(3), c.read(1), d.read(1)]
        for x in (c, d, e): x.close()
        del f  # not closed by hand
        for x in range(5):
            with open(p, 'rb') as g: said.append(g.read(x + 1)); g.seek(7 * x)
        return said
    ask('together', together)
    def wrong():
        try: open(r / 'archives/one.pak', 'r', encoding='no-such')
        except LookupError as e: return str(e), len(open(r / 'archives/one.pak', 'rb').read())
    ask('wrong encoding', wrong)
    def threads():
        from threading import Thread  # the phone's Python has no concurrent.futures
        said = {}
        def one(n):
            with open(r / 'archives/one.pak', 'rb') as f: f.seek(n * 100); said[n] = zlib.crc32(f.read(5000)), f.tell()
        all = [Thread(target=lambda k=k: [one(n) for n in range(k, 400, 8)]) for k in range(8)]
        for t in all: t.start()
        for t in all: t.join()
        return sorted(said.items())
    ask('threads', threads)
    return said


work = Path(sys.argv[2]); shutil.rmtree(work, ignore_errors=True); (work / 'game/archives').mkdir(parents=True); (work / 'game/ünder').mkdir()
(work / 'game/archives/one.pak').write_bytes(bytes(range(256)) * 999); (work / 'game/archives/two.pak').write_bytes(b''); (work / 'game/ünder/b.txt').write_text('é\n', encoding='utf-8'); (work / 'out.txt').write_text('x')
want = look(work / 'game')
name, seen = broker(work / 'game', work)
tree = app0_files.install('/@app0', str(work / 'index'), name)
tree.ahead('archives', '.pak'); tree.ahead('none', '.pak')
got = look('/@app0')
want.pop(' size'); got.pop(' size')  # the index has no time for the folder itself
want.pop('../out.txt is'); got.pop('../out.txt is')  # nothing outside the folder is there
for k in ('../out.txt size', '../out.txt bytes'): want.pop(k); assert got.pop(k)[0] == 'FileNotFoundError'
bad = [k for k in want if want[k] != got[k]]
for k in bad: print('FAIL', k, want[k], got[k])
for mode in ('w', 'r+b', 'ab'):
    try: open('/@app0/archives/one.pak', mode); bad.append(mode); print('FAIL written with', mode)
    except OSError: pass
assert Path('/@app0/ARCHIVES/One.pak').is_file()
if not tree.again or tree.count > 30: bad.append('kept'); print('FAIL kept', tree.again, tree.count)
before = len(os.listdir('/proc/self/fd'))
for _ in range(300):
    with open('/@app0/archives/two.pak', 'rb'): pass
if len(os.listdir('/proc/self/fd')) != before: bad.append('left open'); print('FAIL descriptors left open')
app0_files.KEEP = 0; app0_files.install.__globals__['KEEP'] = 0; tree.kept.clear()
if len(open('/@app0/archives/one.pak', 'rb').read()) != 255744: bad.append('none kept')
print(f'{"FAIL" if bad else "ok  "} Python {sys.version.split()[0]}: {len(want)} questions, {len(seen)} files opened by the stand-in')
sys.exit(bool(bad))
