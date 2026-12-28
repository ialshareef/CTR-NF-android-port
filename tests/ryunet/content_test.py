"""The app's item rules and its look at the mods (port/app/ItemRules.java, OnlineContent.java) against OCTR's own scripts on
your own copy of the game, which is only read.   content_test.py OCTR_CHECKOUT CLASSES GAME_FOLDER [PATCH_FOLDER...]
PATCH_FOLDER: files that the app made of that game (unlock-everything/patches.bin, graphics/render-*.bin)."""
import copy, json, random, struct, subprocess, sys, tempfile
from pathlib import Path
octr, classes, game = Path(sys.argv[1]).resolve(), sys.argv[2], Path(sys.argv[3])
sys.path[:0] = [str(octr / 'scripts')]; sys.dont_write_bytecode = True
import archive_patch, item_rules, online_content as oc, racer_registry as registry  # noqa: E402
from archive_reader import Archive  # noqa: E402
from igz_file import Igz  # noqa: E402
from mod_overlays import file_map  # noqa: E402

work = Path(tempfile.mkdtemp()); done = failed = 0
java = subprocess.Popen(['java', '-Xmx900m', '-cp', classes, 'dev.ctrnf.testapp.ContentRun'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, encoding='utf-8')
def app(*w):
    java.stdin.write('\t'.join(map(str, w)) + '\n'); java.stdin.flush()
    while True:
        l = java.stdout.readline()
        if l.startswith('= '): return l[2:].rstrip('\n')
        if not l: raise SystemExit('the app\'s side ended')
def check(what, ok, more=''):
    global done, failed
    done += 1; failed += not ok
    if not ok or not what.startswith('.'): print(('ok    ' if ok else 'FAIL  ') + what + (f'  {more}' if not ok else ''), flush=True)

TEMPLATE = registry.Archive(game / 'archives/update2.pak'); pak = Archive(game / 'archives/update2.pak'); entry = item_rules.entry_of(pak); blob = bytes(pak.extract(entry)); (work / 'system').write_bytes(blob)
original = item_rules.read_rules(blob); original.pop('sha256'); names = list(item_rules.Tables(blob).keys)

# ---- the rules ----
def both(rules):
    text = json.dumps(rules, sort_keys=True); (work / 'rules').write_text(text, encoding='utf-8')
    try: want = item_rules.apply(blob, json.loads(text))
    except (ValueError, KeyError, TypeError, AttributeError, OverflowError): want = None
    said = app('apply', work / 'system', work / 'rules', work / 'made')
    if want is None: return said.startswith('REFUSED'), ('not refused', said)
    return not said.startswith('REFUSED') and (work / 'made').read_bytes() == want[0] and said == '|'.join(want[1]), (said, want[1])
rnd = random.Random(914); wrong = []
def table(some): return {n: rnd.choice([0, 1, 7.5, 0.1, 311, 1e6, rnd.random() * 100]) for n in rnd.sample(names, some)}
for i in range(60):
    r = {'race': [table(rnd.randrange(len(names))) for _ in range(rnd.randrange(9))], 'battle': table(5), 'bacon': table(rnd.randrange(8)), 'cooldowns': table(3)}
    if i % 3 == 0: r['race'] = r['race'][:7] + [{'Nothing': 3, 'Bomb': 2}]
    ok, more = both(r); wrong += [] if ok else [more]
check('60 random sets of rules: the same bytes as OCTR', not wrong, wrong[:2])
check('the game\'s own odds change nothing', both(original)[0] and app('apply', work / 'system', work / 'rules', work / 'made') == '' and (work / 'made').read_bytes() == blob)
sha = oc.sha(blob); at = next(iter(item_rules.Tables(blob).cooldowns().values()))
good = [{}, {'writes': [{'sha256': sha, 'offset': at, 'f32': 77}, {'sha256': '0' * 64, 'offset': at, 'f32': 1}]}, {'writes': [{'sha256': sha, 'offset': at, 'u32': 4294967295}]}, {'race': [None, {}]}]
bad = [{'cooldowns': {'Warp Orb': -1}}, {'race': [{'Bomb': 'x'}]}, {'race': [{}] * 9}, {'race': [{'Bomb': 1e7}]}, {'writes': [{'sha256': sha, 'offset': 3, 'f32': 1}]}, {'writes': [{'sha256': sha, 'offset': 1 << 40, 'f32': 1}]}, {'writes': [{'sha256': sha, 'offset': at}]}]
r = [both(x) for x in good + bad]; check('single values, and rules that are refused', all(x[0] for x in r), [x[1] for x in r if not x[0]])

# ---- made for the loader ----
def archive(name, files):
    t = work / name; registry.write(t, files, TEMPLATE); return t
rules = {'race': [{'Beaker': 1, 'Bomb': 99}] * 8, 'cooldowns': {'Warp Orb': 5}}; (work / 'rules').write_text(json.dumps(rules, sort_keys=True))
guest = '/app0/archives/update2.pak'
def made(files, patches): return dict(x.split('=', 1) for x in app('prepare', game, '|'.join(f'{k}={v}' for k, v in files.items()), '|'.join(map(str, patches)), work / 'rules', work / 'into').split('|'))
one = made({}, []); archive_patch.write_entries_patch(work / 'want', game / 'archives/update2.pak', guest, {entry['index']: item_rules.apply(blob, rules)[0]})
check('the loader\'s patch: the same file as OCTR\'s', list(one) == [guest] and Path(one[guest]).read_bytes() == (work / 'want').read_bytes())
other = next(f for f in pak.files if f['path'].lower().startswith('textures/') and f['size'] < 1 << 20)
odd = item_rules.apply(blob, {'cooldowns': {"N'Tropy Clock": 9}})[0]
archive_patch.write_entries_patch(work / 'base', game / 'archives/update2.pak', guest, {entry['index']: odd, other['index']: b'other' * 100})
both_ = made({}, [work / 'base'])[guest]; get = lambda i: archive_patch.replaced_entry(game / 'archives/update2.pak', len(pak.files), i, both_)
check('over a mod\'s change of the same archive: both stay, the rules win', get(other['index']) == b'other' * 100 and get(entry['index']) == item_rules.apply(odd, rules)[0])
mod = archive('update3.pak', {'looseData/systemData.igz': odd, 'textures/x.igz': b'x' * 5000}); two = made({'archives/update3.pak': mod}, [])
m = Archive(mod); i = item_rules.entry_of(m)['index']
check('and in the copy that a mod brings', set(two) == {guest, '/app0/archives/update3.pak'} and archive_patch.replaced_entry(mod, 2, i, two['/app0/archives/update3.pak']) == item_rules.apply(odd, rules)[0])

# ---- what is played with ----
def judge(what, want, patches=(), files={}):
    records = []
    for k, (target, items) in enumerate(patches):
        a = Archive(game / 'archives' / target); archive_patch.write_entries_patch(work / f'p{k}', game / 'archives' / target, '/app0/archives/' + target, items)
        for n, d in items.items():
            (work / f'd{k}-{n}').write_bytes(d); records.append({'folder': str(work), 'operation': {'kind': 'archive_asset', 'archive': target, 'index': n, 'asset': a.files[n]['path'], 'payload': f'd{k}-{n}', 'output_sha256': oc.sha(d), 'output_size': len(d), 'encoding': 'raw'}})
    fm = plan = None
    if files: fm = work / 'map'; fm.write_bytes(b'BBFILE01' + struct.pack('<I', len(files)) + b''.join(struct.pack('<II', len(a.encode()), len(str(b).encode())) + a.encode() + str(b).encode() for a, b in files.items()))
    old = oc.GameIndex; oc.GameIndex = lambda _: INDEX
    import mod_components; keep = mod_components.payload_bytes; mod_components.payload_bytes = lambda op, folder, _: (Path(folder) / op['payload']).read_bytes()
    if records: plan = work / 'plan'; plan.write_text(json.dumps(records))
    try: reasons, looked = oc.mod_reasons(game, None, fm, plan, None)
    finally: oc.GameIndex = old; mod_components.payload_bytes = keep
    theirs = oc.MODIFIED if reasons else oc.CHARACTERS if looked else oc.CLEAN
    ours, ms, *why = filter(None, app('content', game, '', '|'.join(str(work / f'p{k}') for k in range(len(patches))), '|'.join(f'{a}={b}' for a, b in files.items())).split('|'))
    strip = lambda l: sorted(x.split(' (')[0] if 'cannot be read' in x else x for x in l)
    check(f'{what}: {want} ({ms} ms)', ours == theirs == want and strip(why) == strip(reasons), (ours, theirs, why, reasons))
INDEX = oc.GameIndex(game)
def flip(kind, k=0):  # one number of an object of this type
    z = Igz(blob); o = [o for o, t in z.objects() if t == kind][k]; sites = set(sum(z.sites.values(), [])); size = z.sizes[z.types.index(kind)]
    p = next(p for p in range(o + 16, o + size - 3, 4) if p not in sites and p - 4 not in sites and z.u32(p)); z.set_u32(p, z.u32(p) ^ 1); return z.build()
def grow(kind):  # a second object like the first, another number in it
    z = Igz(blob); o = [o for o, t in z.objects() if t == kind][0]; size = z.sizes[z.types.index(kind)]; new = z.append(bytes(z.data[o:o + size]), 16)
    for tag, at in list(z.sites.items()):
        for p in [p for p in at if o <= p < o + size]: z.add_site(tag, new + p - o)
    return z.build()
types = {t for _, t in Igz(blob).objects()}; sysmod = lambda d: {'archives/update3.pak': archive('update3.pak', {'looseData/systemData.igz': d})}
find = lambda a, ok: next(f for f in INDEX.archives[a].files if ok(f['path'].lower(), f['size']))
judge('nothing', 'clean')
judge('the game\'s own systemData', 'characters', files=sysmod(blob))
# OCTR looks two references deep, and the odds lie deeper: it does not see them. The server's own rules go over them.
judge('other odds', 'characters', files=sysmod(odd))
racer = 'CDriverSkinData' if 'CDriverSkinData' in types else 'CRacerDriverData'
judge(f'one more {racer}', 'characters', files=sysmod(grow(racer)))
physics = sorted(t for t in types if t not in oc.ADDED_TYPES | oc.CONTAINERS and any(w in t for w in ('Kart', 'Boost', 'Difficulty', 'PowerUp')))
for t in physics[:4]:
    try: d = flip(t)
    except StopIteration: continue
    judge(f'a number of {t}', 'modified', files=sysmod(d))
judge(f'one more {physics[0]}', 'modified', files=sysmod(grow(physics[0])))
script = find('update2.pak', lambda p, s: p.startswith('vsc/') and s < 1 << 18 and p not in oc.VISUAL_SCRIPTS)
judge('a texture replaced', 'characters', [('update2.pak', {other['index']: b'new' * 50})])
judge('a script replaced', 'modified', [('update2.pak', {script['index']: b'new' * 50})])
judge('a script as the game has it', 'characters', [('update2.pak', {script['index']: bytes(pak.extract(script))})])
judge('new files: a picture', 'characters', files={'archives/driverx.pak': archive('driverx.pak', {'textures/new.igz': b'1' * 100, 'vfx/a.igz': b'2'})})
judge('new files: a level', 'modified', files={'archives/t900.pak': archive('t900.pak', {'levels/t900/a.igz': b'1', 'textures/a.igz': b'2'})})
judge('a loose file', 'modified', files={'archives/film.bk2': work / 'system'})
(work / 'cut.pak').write_bytes((work / 'update3.pak').read_bytes()[:700]); judge('a damaged archive', 'modified', files={'archives/cut.pak': work / 'cut.pak'})
up = Archive(game / 'archives/update.pak'); child = next((f for f in up.files if f['path'].lower().endswith('.pak') and f['size'] < 40 << 20), None)
if child:
    inner = oc.bytes_archive(up.extract(child)); inside = {f['path']: bytes(inner.extract(f)) for f in inner.files}
    k = next((p for p in inside if p.lower().startswith(oc.VISUAL)), None)
    if k:
        judge('a picture in a racer\'s archive', 'characters', [('update.pak', {child['index']: archive('inner', {**inside, k: b'z' * 9}).read_bytes()})])
        judge('a level in a racer\'s archive', 'modified', [('update.pak', {child['index']: archive('inner', {**inside, 'levels/a.igz': b'z' * 9}).read_bytes()})])
# ---- patches of the code ----
own = [f for d in sys.argv[4:] for f in sorted(Path(d).glob('**/*.bin'))]
if own:
    got = {f.name: app('content', game, f'p={f}', '', '').split('|')[0] for f in own}; check(f'the app\'s own {len(own)} patches', set(got.values()) == {'clean'}, got)
    b = bytearray(own[0].read_bytes()); b[-1] ^= 1; (work / 'x.bin').write_bytes(b); check('one of them changed', app('content', game, f'p={work / "x.bin"}', '', '').startswith('modified'))
java.stdin.close(); print(f'{done - failed} of {done}'); sys.exit(bool(failed))
