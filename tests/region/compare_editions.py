#!/usr/bin/env python3
"""What really differs between the USA (CUSA13795) and European (CUSA14876) executables, 1.21, and whether every place this
port uses is the same code in both.

    python3 -I tests/region/compare_editions.py USA/boot-linked.bin EU/boot-linked.bin

The two files are the boot files the app (or tools/prepare/prepare_android.py) made from your own two copies. Nothing of
them is written anywhere or stored in this repository; the output is addresses and counts. Exit 0: as expected.
Background: analysis/EU_PARITY.md.
"""
import re
import struct
import sys

CODE_END, DATA = 0x233c078, 0x2400000
# Where Europe's code is lower, by how much: (first USA address, shift). One function in between was compiled differently.
ODD = (0xe71d60, 0xe72ec0)
SHIFTS = ((ODD[1], 0x10), (0x16978b8, 0x20), (0x1beb880, 0x40))  # the last: constants after the code
SDK_AT = (0x2a00010, 0x2d10010, 0x2d84010, 0x2f64010)  # the SDK version in each module's process parameters
# Code this port changes, reads by or depends on: name, USA address, length, displacements that may differ ((offset, 4) ...)
PLACES = [
    ('480p-900p scale', 0x13aa662, 12, ()), ('480p-900p size', 0x13aa648, 19, ()), ('2160p heap', 0x1bbb938, 8, ()),
    ('60 FPS unlock', 0x13a9d90 - 5, 12, ()),
    ('contact correction (30 per second)', 0xe47d18, 26, (8,)), ('sideways grip, base', 0xe46b2a, 15, ()),
    ('sideways grip, surface', 0xe47237, 15, ()), ('rotation step', 0x8790eb, 25, ()),
]
# Game data read by the race state (port/patches/0021): the same addresses in both, so each must be used by as much code.
RACE_DATA = {'game': 0x2acde48, 'frame': 0x2ab4100, 'karts': 0x2ac57c0, 'racers': 0x2ad4b70, 'world ready': 0x2a92868,
             'world id': 0x2a92888, 'no world id': 0x2a922d0, 'entities': 0x2a92880}
CLOCK_CLASS, CLOCK_FIRST = 0x2592f98, 0xf2e930
failed = 0


def check(ok, what):
    global failed
    failed += not ok
    print(('ok    ' if ok else 'FAIL  ') + what)


def load(path):
    d = open(path, 'rb').read()
    if d[:8] != b'BBPROBE5':
        sys.exit(f'{path}: not a boot-linked.bin')
    size, _, segments, relocs, names = struct.unpack_from('<5Q', d, 8)
    o = 96
    for item in (56, 24):
        o += 8 + item * struct.unpack_from('<Q', d, o)[0]
    segs = [struct.unpack_from('<3Q', d, o + 24 * i) for i in range(segments)]
    o += 24 * segments
    imports = {d[o + 128 * i:o + 128 * i + 128].split(b'\0')[0] for i in range(names)}
    o += 128 * names + 32 * relocs
    return d[o:o + size], segs, imports


def shift(a):
    return max((s for start, s in SHIFTS if a >= start), default=0)


def uses(image, target):
    """How many places in the code hold a 32-bit distance that leads to `target` (rip-relative, 0-4 bytes after it)."""
    n = 0
    for m in re.finditer(rb'[\x05\x0d\x15\x1d\x25\x2d\x35\x3d]', image[:CODE_END]):
        at = m.start() + 1
        n += at + 4 + struct.unpack_from('<i', image, at)[0] == target
    return n


def main():
    (us, us_segments, us_names), (eu, eu_segments, eu_names) = load(sys.argv[1]), load(sys.argv[2])
    check(len(us) == len(eu) and len(us_segments) == len(eu_segments), f'same layout ({len(us):#x} bytes, {len(us_segments)} segments)')
    check(us_names == eu_names, f'the same {len(us_names)} system functions are used')

    odd = []
    for a in range(0, CODE_END - 64, 64):
        x, b = us[a:a + 64], a - shift(a)
        if x != eu[b:b + 64] and sum(p != q for p, q in zip(x, eu[b:b + 64])) > 32:
            odd.append(a)
    inside = [a for a in odd if ODD[0] <= a < ODD[1]]
    rest = [a for a in odd if a not in set(inside)]
    tables = [a for a in rest if a >= SHIFTS[-1][0] - 64]  # constants after the code: tables of distances between moved things
    print(f'      code: {CODE_END // 64} blocks of 64 bytes; {len(odd)} are not the same once moved: {len(inside)} in one function '
          f'({ODD[0]:#x}), {len(tables)} in tables of distances, {len(rest) - len(tables)} elsewhere')
    check(len(rest) == len(tables), 'one function was compiled differently, nothing else')

    other = []
    for a in range(DATA, len(us) - 7, 8):
        p, q = us[a:a + 8], eu[a:a + 8]
        if p != q and struct.unpack('<Q', p)[0] - struct.unpack('<Q', q)[0] not in (0x10, 0x20, 0x40):
            other.append(a)
    check(set(other) == set(SDK_AT), 'data: only pointers to the moved code, and the SDK version '
          f'({us[SDK_AT[0] + 3]:x}.{us[SDK_AT[0] + 2]:02x} / {eu[SDK_AT[0] + 3]:x}.{eu[SDK_AT[0] + 2]:02x})')

    for name, a, n, moving in PLACES:
        b = a - shift(a)
        x, y = bytearray(us[a:a + n]), bytearray(eu[b:b + n])
        for m in moving:
            to = [at + m + 4 + struct.unpack_from('<i', i, at + m)[0] for i, at in ((us, a), (eu, b))]
            if us[to[0]:to[0] + 4] == eu[to[1]:to[1] + 4]:  # another distance to the same value
                x[m:m + 4] = y[m:m + 4] = bytes(4)
        check(x == y, f'{name}: the same code, USA {a:#x}, Europe {b:#x}')
    for name, a in RACE_DATA.items():
        n = uses(us, a), uses(eu, a)
        check(n[0] == n[1] > 0, f'race state, {name}: {a:#x} is used by {n[0]} / {n[1]} places')
    first = [struct.unpack_from('<Q', i, CLOCK_CLASS)[0] for i in (us, eu)]
    print(f'      race clock class: first function {first[0]:#x} / {first[1]:#x}')
    print('FAILED' if failed else 'both editions as expected')
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
