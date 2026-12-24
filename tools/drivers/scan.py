#!/usr/bin/env python3
"""Makes port/app/drivers/catalog.txt: what every recent driver package of the registered repositories says about itself.

  tools/drivers/scan.py CACHE_DIR [--releases 8]

For each repository in port/app/drivers/sources.txt (and for the packages in recommended.txt, however old) it reads the newest releases through GitHub's API, downloads the packages into CACHE_DIR
(kept, by SHA-256: a second run downloads only new ones), compares size and SHA-256 with what GitHub states, and reads the driver library as
data. Nothing is executed. The same rules as DriverMatch.java: the GPUs are those Turnip's own table names, "needs" the libraries that are
neither public nor in the package. tests/launcher/DriverMatchTest.java compares both readers on the packages when it is given CACHE_DIR.
"""
import argparse, hashlib, io, json, pathlib, re, struct, sys, urllib.request, zipfile
from concurrent.futures import ThreadPoolExecutor

HERE = pathlib.Path(__file__).resolve().parents[2] / "port/app/drivers"
PUBLIC = set("libc.so libm.so libdl.so liblog.so libz.so libnativewindow.so libandroid.so libhardware.so libsync.so libcutils.so libc++_shared.so".split())
GPU = re.compile(rb"(?:FD|Adreno \(TM\) |Adreno ?)([678]\d\d)(?:v\d)?\0")
MESA = re.compile(rb"Mesa (\d+\.\d+(?:\.\d+)?(?:-(?:devel|rc\d+))?)")


def get(url, limit):
    if not url.startswith(("https://api.github.com/repos/", "https://github.com/")):
        raise ValueError(url)
    r = urllib.request.Request(url, headers={"User-Agent": "gpu-driver-catalog"})
    with urllib.request.urlopen(r, timeout=60) as f:
        data = f.read(limit + 1)
    if len(data) > limit:
        raise ValueError("too large: " + url)
    return data


def needed(f):
    shoff, = struct.unpack_from("<Q", f, 0x28)
    size, n = struct.unpack_from("<HH", f, 0x3A)
    s = [struct.unpack_from("<IIQQQQIIQQ", f, shoff + i * size) for i in range(n)]
    out = []
    for x in s:
        if x[1] != 6:
            continue
        for at in range(x[4], x[4] + x[5], 16):
            tag, v = struct.unpack_from("<qQ", f, at)
            if tag == 0:
                break
            if tag == 1:
                a = s[x[6]][4] + v
                out.append(f[a:f.index(b"\0", a)].decode("ascii"))
    return out


def facts(package):
    z = zipfile.ZipFile(io.BytesIO(package))
    names = [i for i in z.infolist() if not i.is_dir()]
    if len(names) > 64 or sum(i.file_size for i in names) > 160 << 20:
        raise ValueError("archive too large")
    meta = next((json.loads(z.read(i).decode("utf-8-sig")) for i in names if i.filename.split("/")[-1] == "meta.json"), {})
    libs = {i.filename.split("/")[-1]: i for i in names if i.filename.endswith(".so")}
    wanted = meta.get("libraryName") or (next(iter(libs)) if len(libs) == 1 else None)
    if wanted not in libs:
        raise ValueError("no driver library")
    f = z.read(libs[wanted])
    gpus = sorted({int(g) for g in GPU.findall(f)})
    m = MESA.search(f)
    needs = [n for n in needed(f) if n not in PUBLIC]
    kind = "turnip" if b"turnip" in f and gpus else "qualcomm" if not gpus and (b"Qualcomm" in f or b"libgsl" in f or b"notgsl" in f) else "other"
    return kind, m.group(1).decode() if m else "", int(meta.get("minApi") or 0), gpus, needs


def main():
    p = argparse.ArgumentParser()
    p.add_argument("cache", type=pathlib.Path)
    p.add_argument("--releases", type=int, default=8)
    a = p.parse_args()
    a.cache.mkdir(parents=True, exist_ok=True)
    jobs = []
    picks = {l.split("\t")[5]: l.split("\t") for l in (HERE / "recommended.txt").read_text("utf-8").splitlines() if l.strip() and not l.startswith("#")}
    for l in (HERE / "sources.txt").read_text("utf-8").splitlines():
        if not l.strip() or l.startswith("#"):
            continue
        source, repo, _, take, leave = l.split("\t")
        for r in json.loads(get(f"https://api.github.com/repos/{repo}/releases?per_page={a.releases}", 4 << 20)):
            for x in r["assets"]:
                if re.fullmatch(take, x["name"]) and not re.fullmatch(leave, x["name"]) and (x.get("digest") or "").startswith("sha256:"):
                    jobs.append((repo, r["tag_name"], x["name"], x["size"], x["digest"][7:], x["browser_download_url"]))
        for _, _, s, tag, name, sha, size, _ in picks.values():
            if s == source and sha not in [j[4] for j in jobs]:
                jobs.append((repo, tag, name, int(size), sha, f"https://github.com/{repo}/releases/download/{tag}/{name}"))

    def one(j):
        repo, tag, name, size, sha, url = j
        f = a.cache / (sha + ".zip")
        try:
            data = f.read_bytes() if f.exists() else get(url, 64 << 20)
            if len(data) != size or hashlib.sha256(data).hexdigest() != sha:
                raise ValueError("size or SHA-256 differs")
            f.write_bytes(data)
            kind, mesa, api, gpus, needs = facts(data)
            return "\t".join([sha, repo, tag, name, kind, mesa, str(api), ",".join(map(str, gpus)), ",".join(needs)])
        except Exception as e:
            print(f"left out: {repo} {tag} {name}: {e}", file=sys.stderr)

    with ThreadPoolExecutor(6) as pool:
        rows = [r for r in pool.map(one, jobs) if r]
    for sha in picks:
        if not any(r.startswith(sha) for r in rows):
            sys.exit("a recommended package could not be read: " + sha)
    head = ("# What driver packages say about themselves, read out of the files by tools/drivers/scan.py (do not edit). Tab-separated:\n"
            "# SHA-256 of the package, repository, release, file, kind, Mesa version, minimum Android API, Adreno GPUs in the driver's table,\n"
            "# libraries it needs that the game cannot load. Being in a table is not a test of this game.\n")
    (HERE / "catalog.txt").write_text(head + "\n".join(rows) + "\n", "utf-8", newline="\n")
    print(len(rows), "of", len(jobs), "packages")


if __name__ == "__main__":
    main()
