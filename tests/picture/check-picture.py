#!/usr/bin/env python3
"""Checks the screenshots of run.sh against what guest_gfx.c draws: check-picture.py square|triangle DIRECTORY [--png]
Finds the 16:9 picture on the screen, then compares colours and places; successive screenshots must differ.
--png also writes the first and last screenshot as PNG files. Needs nothing but Python 3."""
import glob, math, os, struct, sys, zlib

W, H, TOLERANCE = 1920, 1080, 10
BACKGROUND = (0x20, 0x40, 0x80)

class Shot:
    def __init__(self, path):
        raw = open(path, 'rb').read()
        self.width, self.height, kind = struct.unpack_from('<3I', raw)
        assert kind == 1, f'screenshot format {kind}'
        self.pixels = raw[len(raw) - self.width * self.height * 4:]
        # The picture's edges: the first and last background pixels on the lines through its lower part.
        row = int(self.height * 0.95)
        xs = [x for x in range(self.width) if near(self.screen(x, row), BACKGROUND)]
        assert xs, 'no background colour on the screen'
        column = xs[0] + 8
        ys = [y for y in range(self.height) if near(self.screen(column, y), BACKGROUND)]
        self.left, self.top, self.w, self.h = xs[0], ys[0], xs[-1] - xs[0] + 1, ys[-1] - ys[0] + 1
    def screen(self, x, y):
        return tuple(self.pixels[(y * self.width + x) * 4:][:3])
    def at(self, x, y):
        """The screen's colour at a point of the 1920x1080 picture."""
        return self.screen(min(self.width - 1, int(self.left + (x + .5) * self.w / W)), min(self.height - 1, int(self.top + (y + .5) * self.h / H)))
    def png(self, path):
        rows = b''.join(b'\0' + bytes(v for i in range(0, self.width * 4, 4) for v in line[i:i + 3])
                        for line in (self.pixels[y * self.width * 4:][:self.width * 4] for y in range(self.height)))
        part = lambda name, data: struct.pack('>I', len(data)) + name + data + struct.pack('>I', zlib.crc32(name + data))
        open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + part(b'IHDR', struct.pack('>2I5B', self.width, self.height, 8, 2, 0, 0, 0)) +
                               part(b'IDAT', zlib.compress(rows, 9)) + part(b'IEND', b''))

def near(a, b, tolerance=TOLERANCE):
    return all(abs(p - q) <= tolerance for p, q in zip(a, b))

def square(shot):
    expected = {(300 + 400 * i, 200): c for i, c in enumerate([(255, 0, 0), (0, 255, 0), (0, 0, 255), (255, 255, 255)])}
    expected.update({(100, 200): BACKGROUND, (500, 200): BACKGROUND, (960, 450): BACKGROUND, (960, 1000): BACKGROUND})
    wrong = [f'{p}: {shot.at(*p)} instead of {c}' for p, c in expected.items() if not near(shot.at(*p), c)]
    orange = [x for x in range(W) if near(shot.at(x, 700), (255, 128, 0))]
    if not orange or not 190 <= orange[-1] - orange[0] + 1 <= 210 or len(orange) < orange[-1] - orange[0] - 3:
        wrong.append(f'the moving square: {len(orange)} orange points')
    others = sum(not near(shot.at(x, 700), BACKGROUND) and not near(shot.at(x, 700), (255, 128, 0)) for x in range(W))
    if others > 8: wrong.append(f'{others} points beside the moving square have another colour (torn or old picture)')
    return wrong, orange[0] if orange else None

def srgb(v):
    return round(255 * (12.92 * v if v <= 0.0031308 else 1.055 * v ** (1 / 2.4) - 0.055))

def triangle(shot):
    """The colour inside is a mix of the corners' red, green and blue by place (linear light), so one angle explains all."""
    grid = [(x, y) for y in range(H // 2 - 430, H // 2 + 431, 20) for x in range(W // 2 - 430, W // 2 + 431, 20)]
    seen = {p: shot.at(*p) for p in grid}
    def weights(p, angle):  # how much of each corner, all positive inside; corners 432 from the centre
        x, y = p[0] + .5 - W / 2, H / 2 - p[1] - .5
        return [1 / 3 + (x * math.cos(a) + y * math.sin(a)) * 2 / (3 * 432) for a in (angle + math.radians(d) for d in (90, 210, 330))]
    def errors(angle):
        result = []
        for p in grid:
            w = weights(p, angle)
            if min(abs(v) for v in w) < 0.012: continue  # on an edge (about 8 points)
            want = tuple(srgb(v) for v in w) if min(w) > 0 else BACKGROUND
            result.append((max(abs(a - b) for a, b in zip(seen[p], want)), p, seen[p], want))
        return result
    average = lambda angle: sum(e[0] for e in errors(angle)) / len(grid)
    best = min((math.radians(d) for d in range(0, 360, 4)), key=average)
    for step in (1, .25): best = min((best + math.radians(step * k) for k in range(-4, 5)), key=average)
    bad = [e for e in errors(best) if e[0] > TOLERANCE]
    wrong = [f'{len(bad)} of {len(grid)} points have another colour, the worst {max(bad)}'] if bad else []
    return wrong, round(math.degrees(best) % 360, 2)

def main():
    kind, directory = sys.argv[1:3]
    places, failed = [], False
    files = sorted(glob.glob(os.path.join(directory, 'shot-*.raw')))
    for path in files:
        shot = Shot(path)
        wrong, place = (square if kind == 'square' else triangle)(shot)
        places.append(place); failed |= bool(wrong)
        print(f'{os.path.basename(path)}: picture {shot.w}x{shot.h} at {shot.left},{shot.top}; {"x" if kind == "square" else "angle"} {place}: '
              + ('; '.join(wrong) or 'ok'))
        if '--png' in sys.argv and path in (files[0], files[-1]): shot.png(path[:-3] + 'png')
    if len(set(places)) < 2: failed = True; print('the picture does not move')
    print('#### colours', 'FAILED' if failed else 'PASSED', f'({len(files)} screenshots)')
    sys.exit(failed)

main()
