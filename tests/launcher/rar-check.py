"""Tries the RAR reader (port/app/rar) on archives of your own. Usage:
  rar-check.py READER same ARCHIVE FOLDER      the archive holds exactly the files under FOLDER
  rar-check.py READER damage ARCHIVE COUNT     COUNT copies with bytes changed or cut off: none may be read as whole with other content
  rar-check.py READER samples LIBARCHIVE_TEST  libarchive's own samples (*.rar.uu): each is read whole or refused, none ends the reader by a signal"""
import binascii, collections, concurrent.futures, hashlib, os, pathlib, random, struct, subprocess, sys, tempfile

def read(program, archive, limit=90):
    p = subprocess.run([program, archive], capture_output=True, timeout=limit)
    files, b, at, whole = {}, p.stdout, 0, False
    while at < len(b):
        kind = b[at:at + 1]; at += 1
        if kind == b"E": whole = at == len(b); break
        if kind != b"F" or at + 4 > len(b): break
        n, = struct.unpack_from("<I", b, at); name = b[at + 4:at + 4 + n]; at += 4 + n
        h, size, closed = hashlib.sha256(), 0, False
        while at + 4 <= len(b):
            n, = struct.unpack_from("<I", b, at); at += 4
            if n == 0: closed = True; break
            h.update(b[at:at + n]); size += len(b[at:at + n]); at += n
        if not closed: break
        files[name.decode("utf-8", "replace").replace("\\", "/")] = (size, h.hexdigest())
    return p.returncode, whole and p.returncode == 0, files, p.stderr.decode("utf-8", "replace").strip()

def damage(program, archive, count):
    good = read(program, archive)
    assert good[1], good[3]
    b, r, told = pathlib.Path(archive).read_bytes(), random.Random(3), collections.Counter()
    def one(seed):
        r = random.Random(seed); c = bytearray(b)
        if seed % 5 == 0: del c[r.randrange(8, len(c)):]
        elif seed % 5 == 1:
            for _ in range(3): c[r.randrange(8, min(len(c), 200))] = r.randrange(256)
        else:
            for _ in range(r.randrange(1, 6)): c[r.randrange(8, len(c))] ^= 1 << r.randrange(8)
        with tempfile.NamedTemporaryFile(suffix=".rar") as f:
            f.write(c); f.flush()
            code, whole, files, _ = read(program, f.name)
        if whole: return "whole, the same" if files == good[2] else "whole, files missing or renamed" if set(files.values()) <= set(good[2].values()) else "WRONG CONTENT"
        return "refused" if code > 0 else f"ended by signal {-code}" if code < 0 else "no end mark"
    with concurrent.futures.ThreadPoolExecutor(6) as e: told.update(e.map(one, range(count)))
    print(pathlib.Path(archive).name, dict(told)); return told["WRONG CONTENT"] == 0

def samples(program, folder):
    told, bad = collections.Counter(), []
    for f in sorted(pathlib.Path(folder).glob("*rar*.uu")):
        lines, out = f.read_bytes().splitlines(), b""
        for x in lines[next(i for i, l in enumerate(lines) if l.startswith(b"begin ")) + 1:]:
            if x == b"end": break
            n = (x[0] - 32) & 63 if x else 0
            if n: out += binascii.a2b_uu(x[:1 + (n + 2) // 3 * 4])
        with tempfile.NamedTemporaryFile(suffix=".rar") as t:
            t.write(out); t.flush()
            code, whole, files, why = read(program, t.name)
        kind = "read" if whole else "password" if code == 3 else "refused" if code > 0 else "SIGNAL"
        told[kind] += 1
        if kind == "refused": bad.append(f"  {f.name}: {why}")
        if kind == "SIGNAL": bad.append(f"  {f.name}: SIGNAL {-code}")
    print("libarchive's samples", dict(told)); print("\n".join(bad)); return told["SIGNAL"] == 0

program, what, *rest = sys.argv[1:]
if what == "same":
    root = pathlib.Path(rest[1]); want = {}
    for f in root.rglob("*"):
        if f.is_file(): b = f.read_bytes(); want[f.relative_to(root).as_posix()] = (len(b), hashlib.sha256(b).hexdigest())
    code, whole, files, why = read(program, rest[0]); ok = whole and files == want
    print(pathlib.Path(rest[0]).name, f"the same, {len(files)} files" if ok else f"DIFFERENT code {code} {why} {sorted(set(files.items()) ^ set(want.items()))[:3]}")
elif what == "damage": ok = damage(program, rest[0], int(rest[1]))
else: ok = samples(program, rest[0])
sys.exit(0 if ok else 1)
