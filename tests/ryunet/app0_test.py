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
    return said


work = Path(sys.argv[2]); shutil.rmtree(work, ignore_errors=True); (work / 'game/archives').mkdir(parents=True); (work / 'game/ünder').mkdir()
(work / 'game/archives/one.pak').write_bytes(bytes(range(256)) * 999); (work / 'game/archives/two.pak').write_bytes(b''); (work / 'game/ünder/b.txt').write_text('é\n', encoding='utf-8'); (work / 'out.txt').write_text('x')
want = look(work / 'game')
name, seen = broker(work / 'game', work)
app0_files.install('/@app0', str(work / 'index'), name)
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
print(f'{"FAIL" if bad else "ok  "} Python {sys.version.split()[0]}: {len(want)} questions, {len(seen)} files opened by the stand-in')
sys.exit(bool(bad))
