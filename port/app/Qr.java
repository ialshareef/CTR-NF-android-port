package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.List;

/** The QR code of a Wi-Fi room, drawn and read (ISO/IEC 18004): bytes, error correction M, versions 1 to 6. It reads only
 *  what it can draw. Written for this app; plain Java. */
final class Qr {
    private Qr() { }
    static final int MOST = 106; // bytes in version 6
    // per version: check bytes in a block, blocks, data bytes in a block (level M, versions 1 to 6 have blocks of one size)
    private static final int[][] SHAPE = {{10, 1, 16}, {16, 1, 28}, {26, 1, 44}, {18, 2, 32}, {24, 2, 43}, {16, 4, 27}};

    // ---- the field of 256 for the check bytes ----
    private static final int[] EXP = new int[512], LOG = new int[256];
    static {
        for (int i = 0, x = 1; i < 255; ++i) { EXP[i] = EXP[i + 255] = x; LOG[x] = i; x <<= 1; if (x > 255) x ^= 0x11d; }
    }
    private static int mul(int a, int b) { return a == 0 || b == 0 ? 0 : EXP[LOG[a] + LOG[b]]; }
    private static int over(int a, int b) { return a == 0 ? 0 : EXP[LOG[a] + 255 - LOG[b]]; }

    private static int[] check(int[] data, int n) {
        int[] g = {1};
        for (int i = 0; i < n; ++i) { // the highest power first
            int[] h = new int[g.length + 1];
            for (int k = 0; k < g.length; ++k) { h[k] ^= g[k]; h[k + 1] ^= mul(g[k], EXP[i]); }
            g = h;
        }
        int[] r = new int[n];
        for (int d : data) {
            int f = d ^ r[0];
            System.arraycopy(r, 1, r, 0, n - 1);
            r[n - 1] = 0;
            for (int k = 0; k < n; ++k) r[k] ^= mul(g[k + 1], f);
        }
        return r;
    }
    /** Repairs a block in place (Berlekamp-Massey, Chien, Forney); false when more is wrong than can be repaired. */
    static boolean repair(int[] b, int n) {
        int[] s = new int[n];
        boolean fine = true;
        for (int i = 0; i < n; ++i) { int v = 0; for (int x : b) v = mul(v, EXP[i]) ^ x; s[i] = v; fine &= v == 0; }
        if (fine) return true;
        int[] c = new int[n + 1], p = new int[n + 1]; // the lowest power first
        c[0] = p[0] = 1;
        int len = 0, m = 1, last = 1;
        for (int i = 0; i < n; ++i) {
            int d = s[i];
            for (int k = 1; k <= len; ++k) d ^= mul(c[k], s[i - k]);
            if (d == 0) { ++m; continue; }
            int[] t = c.clone();
            int f = over(d, last);
            for (int k = 0; k + m <= n; ++k) c[k + m] ^= mul(f, p[k]);
            if (2 * len <= i) { len = i + 1 - len; p = t; last = d; m = 1; } else ++m;
        }
        if (len > n / 2) return false;
        int[] w = new int[n];
        for (int i = 0; i < n; ++i) for (int k = 0; k <= Math.min(i, len); ++k) w[i] ^= mul(c[k], s[i - k]);
        int found = 0;
        for (int at = 0; at < b.length; ++at) {
            int up = b.length - 1 - at, inv = EXP[(255 - up % 255) % 255], v = 0, slope = 0, top = 0, x = 1;
            for (int k = 0; k <= len; ++k) { v ^= mul(c[k], x); if ((k & 1) == 1) slope ^= mul(c[k], over(x, inv)); x = mul(x, inv); }
            if (v != 0) continue;
            x = 1;
            for (int k = 0; k < n; ++k) { top ^= mul(w[k], x); x = mul(x, inv); }
            if (slope == 0) return false;
            b[at] ^= mul(over(top, slope), EXP[up % 255]);
            ++found;
        }
        if (found != len) return false;
        for (int i = 0; i < n; ++i) { int v = 0; for (int x : b) v = mul(v, EXP[i]) ^ x; if (v != 0) return false; }
        return true;
    }

    // ---- the square ----
    private static boolean fixed(int size, int x, int y) {
        if (x < 9 && y < 9 || x >= size - 8 && y < 9 || x < 9 && y >= size - 8 || x == 6 || y == 6) return true;
        return size > 21 && Math.abs(x - (size - 7)) <= 2 && Math.abs(y - (size - 7)) <= 2;
    }
    private static boolean mask(int k, int x, int y) {
        switch (k) {
            case 0: return (x + y) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (x + y) % 3 == 0;
            case 4: return (y / 2 + x / 3) % 2 == 0;
            case 5: return x * y % 2 + x * y % 3 == 0;
            case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
            default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }
    private static int format(int mask) { // level M is 00
        int d = mask, r = d << 10;
        for (int i = 14; i >= 10; --i) if ((r >> i & 1) != 0) r ^= 0x537 << (i - 10);
        return (d << 10 | r) ^ 0x5412;
    }
    /** Where bit i (0: the lowest) of the format stands, in its first and its second place. */
    private static int[] formatAt(int size, int i, boolean second) {
        if (second) return i < 8 ? new int[] {size - 1 - i, 8} : new int[] {8, size - 15 + i};
        if (i < 6) return new int[] {8, i};
        if (i < 8) return new int[] {8, i + 1};
        return i == 8 ? new int[] {7, 8} : new int[] {14 - i, 8};
    }
    private interface Step { void at(int x, int y); }
    /** The places of the data bits in their order. */
    private static void walk(int size, Step s) {
        boolean up = true;
        for (int right = size - 1; right > 0; right -= 2, up = !up) {
            if (right == 6) --right;
            for (int i = 0; i < size; ++i) for (int k = 0; k < 2; ++k) {
                int x = right - k, y = up ? size - 1 - i : i;
                if (!fixed(size, x, y)) s.at(x, y);
            }
        }
    }

    /** The modules, [y][x], true: dark. No quiet edge: whoever draws leaves four modules free round it. */
    static boolean[][] draw(byte[] text) {
        int v = 0;
        while (v < 6 && SHAPE[v][1] * SHAPE[v][2] < text.length + 2) ++v;
        if (v == 6) throw new IllegalArgumentException("too long for the code");
        int[] shape = SHAPE[v];
        int size = 21 + 4 * v, room = shape[1] * shape[2];
        int[] data = new int[room];
        int[] at = {0};
        java.util.function.BiConsumer<Integer, Integer> put = (value, n) -> { for (int i = n - 1; i >= 0; --i, ++at[0]) data[at[0] >> 3] |= (value >> i & 1) << (7 - (at[0] & 7)); };
        put.accept(4, 4);
        put.accept(text.length, 8);
        for (byte b : text) put.accept(b & 0xff, 8);
        for (int i = text.length + 2, k = 0; i < room; ++i, ++k) data[i] = k % 2 == 0 ? 0xec : 0x11;
        int[][] blocks = new int[shape[1]][], checks = new int[shape[1]][];
        for (int b = 0; b < shape[1]; ++b) { blocks[b] = java.util.Arrays.copyOfRange(data, b * shape[2], (b + 1) * shape[2]); checks[b] = check(blocks[b], shape[0]); }
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < shape[2]; ++i) for (int[] b : blocks) all.add(b[i]);
        for (int i = 0; i < shape[0]; ++i) for (int[] c : checks) all.add(c[i]);

        boolean[][] best = null;
        int least = Integer.MAX_VALUE;
        for (int m = 0; m < 8; ++m) {
            boolean[][] q = new boolean[size][size];
            for (int[] c : new int[][] {{3, 3}, {size - 4, 3}, {3, size - 4}})
                for (int y = -3; y <= 3; ++y) for (int x = -3; x <= 3; ++x) q[c[1] + y][c[0] + x] = Math.max(Math.abs(x), Math.abs(y)) != 2;
            for (int i = 8; i < size - 8; ++i) q[6][i] = q[i][6] = i % 2 == 0;
            if (v > 0) for (int y = -2; y <= 2; ++y) for (int x = -2; x <= 2; ++x) q[size - 7 + y][size - 7 + x] = Math.max(Math.abs(x), Math.abs(y)) != 1;
            q[size - 8][8] = true;
            int f = format(m);
            for (int i = 0; i < 15; ++i) for (int k = 0; k < 2; ++k) { int[] p = formatAt(size, i, k == 1); q[p[1]][p[0]] = (f >> i & 1) != 0; }
            int[] bit = {0};
            final int mk = m;
            walk(size, (x, y) -> {
                boolean on = bit[0] >> 3 < all.size() && (all.get(bit[0] >> 3) >> (7 - (bit[0] & 7)) & 1) != 0;
                ++bit[0];
                q[y][x] = on != mask(mk, x, y);
            });
            int bad = penalty(q);
            if (bad < least) { least = bad; best = q; }
        }
        return best;
    }
    private static int penalty(boolean[][] q) {
        int n = q.length, bad = 0, dark = 0;
        for (int way = 0; way < 2; ++way) for (int a = 0; a < n; ++a) {
            int run = 0, bits = 0;
            for (int b = 0; b < n; ++b) {
                boolean on = way == 0 ? q[a][b] : q[b][a];
                run = b > 0 && on == ((bits & 1) != 0) ? run + 1 : 1;
                if (run == 5) bad += 3; else if (run > 5) ++bad;
                bits = (bits << 1 | (on ? 1 : 0)) & 0x7ff;
                if (b >= 10 && (bits == 0x5d0 || bits == 0x05d)) bad += 40;
                if (way == 0 && on) ++dark;
            }
        }
        for (int y = 0; y + 1 < n; ++y) for (int x = 0; x + 1 < n; ++x) if (q[y][x] == q[y][x + 1] && q[y][x] == q[y + 1][x] && q[y][x] == q[y + 1][x + 1]) bad += 3;
        return bad + Math.abs(dark * 20 - n * n * 10) / (n * n) * 10;
    }

    /** The text of a square of modules, or null. */
    static byte[] read(boolean[][] q) {
        int size = q.length, v = (size - 21) / 4;
        if (v < 0 || v > 5 || size != 21 + 4 * v) return null;
        int mask = -1, least = 4; // up to three wrong bits of the fifteen
        for (int k = 0; k < 2; ++k) {
            int f = 0;
            for (int i = 0; i < 15; ++i) { int[] p = formatAt(size, i, k == 1); if (q[p[1]][p[0]]) f |= 1 << i; }
            for (int m = 0; m < 8; ++m) { int d = Integer.bitCount(f ^ format(m)); if (d < least) { least = d; mask = m; } }
        }
        if (mask < 0) return null;
        int[] shape = SHAPE[v];
        int[] all = new int[shape[1] * (shape[0] + shape[2])], bit = {0};
        final int mk = mask;
        walk(size, (x, y) -> { if (bit[0] >> 3 < all.length && q[y][x] != mask(mk, x, y)) all[bit[0] >> 3] |= 1 << (7 - (bit[0] & 7)); ++bit[0]; });
        int[] data = new int[shape[1] * shape[2]];
        for (int b = 0; b < shape[1]; ++b) {
            int[] block = new int[shape[2] + shape[0]];
            for (int i = 0; i < block.length; ++i) block[i] = all[i * shape[1] + b];
            if (!repair(block, shape[0])) return null;
            System.arraycopy(block, 0, data, b * shape[2], shape[2]);
        }
        if (data[0] >> 4 != 4) return null;
        int n = (data[0] & 15) << 4 | data[1] >> 4;
        if (n + 2 > data.length) return null;
        byte[] out = new byte[n];
        for (int i = 0; i < n; ++i) out[i] = (byte) ((data[i + 1] & 15) << 4 | data[i + 2] >> 4);
        return out;
    }

    // ---- finding it in a camera's picture ----
    private static final class Corner { double x, y, module; int seen = 1; }

    /** The text of the code in a grey picture (a row begins every `stride` bytes), or null. */
    static byte[] find(byte[] grey, int w, int h, int stride) {
        boolean[] dark = dark(grey, w, h, stride);
        List<Corner> c = corners(dark, w, h);
        c.sort((a, b) -> b.seen - a.seen);
        int n = Math.min(c.size(), 8);
        List<Object[]> tries = new ArrayList<>();
        for (int i = 0; i < n; ++i) for (int j = i + 1; j < n; ++j) for (int k = j + 1; k < n; ++k) {
            Corner[] t = {c.get(i), c.get(j), c.get(k)};
            double most = Math.max(t[0].module, Math.max(t[1].module, t[2].module)), min = Math.min(t[0].module, Math.min(t[1].module, t[2].module));
            if (most > 1.7 * min) continue;
            for (int r = 0; r < 3; ++r) { // which one is the corner between the other two
                Corner o = t[r], a = t[(r + 1) % 3], b = t[(r + 2) % 3];
                double ax = a.x - o.x, ay = a.y - o.y, bx = b.x - o.x, by = b.y - o.y, la = Math.hypot(ax, ay), lb = Math.hypot(bx, by);
                double wrong = Math.abs(ax * bx + ay * by) / (la * lb) + Math.abs(la - lb) / Math.max(la, lb);
                if (wrong > .75) continue;
                boolean turn = ax * by - ay * bx > 0; // to the right of the corner, then below it
                tries.add(new Object[] {wrong, o, turn ? a : b, turn ? b : a});
            }
        }
        tries.sort((a, b) -> Double.compare((Double) a[0], (Double) b[0]));
        for (int i = 0; i < Math.min(tries.size(), 6); ++i) {
            byte[] r = square(dark, w, h, (Corner) tries.get(i)[1], (Corner) tries.get(i)[2], (Corner) tries.get(i)[3]);
            if (r != null) return r;
        }
        return null;
    }
    /** Dark where a point is darker than its surroundings: a shadow over half of the code does not matter. */
    private static boolean[] dark(byte[] g, int w, int h, int stride) {
        long[] sum = new long[(w + 1) * (h + 1)];
        for (int y = 0; y < h; ++y) { long row = 0; for (int x = 0; x < w; ++x) { row += g[y * stride + x] & 0xff; sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row; } }
        int r = Math.max(8, Math.min(w, h) / 10);
        boolean[] out = new boolean[w * h];
        for (int y = 0; y < h; ++y) for (int x = 0; x < w; ++x) {
            int l = Math.max(0, x - r), t = Math.max(0, y - r), e = Math.min(w, x + r + 1), b = Math.min(h, y + r + 1);
            long s = sum[b * (w + 1) + e] - sum[t * (w + 1) + e] - sum[b * (w + 1) + l] + sum[t * (w + 1) + l];
            out[y * w + x] = (long) (g[y * stride + x] & 0xff) * (e - l) * (b - t) < s * 93 / 100;
        }
        return out;
    }
    /** Five runs like 1:1:3:1:1? Their sum, else 0. */
    private static int ratio(int[] run) {
        int sum = 0;
        for (int r : run) { if (r == 0) return 0; sum += r; }
        if (sum < 7) return 0;
        double m = sum / 7.0, off = m * .6;
        return Math.abs(run[0] - m) < off && Math.abs(run[1] - m) < off && Math.abs(run[2] - 3 * m) < 3 * off && Math.abs(run[3] - m) < off && Math.abs(run[4] - m) < off ? sum : 0;
    }
    /** The middle of the pattern through (x, y) along one direction, and its length; null without one. */
    private static double[] across(boolean[] d, int w, int h, int x, int y, int dx, int dy, int most) {
        int[] run = new int[5];
        int up = 0, down = 0;
        for (int way = -1; way <= 1; way += 2) {
            int px = way < 0 ? x : x + dx, py = way < 0 ? y : y + dy, k = 2;
            boolean want = true;
            while (px >= 0 && py >= 0 && px < w && py < h && k >= 0 && k <= 4 && run[k] <= most) {
                if (d[py * w + px] != want) { k += way; want = !want; continue; }
                ++run[k];
                if (k == 2) { if (way < 0) ++up; else ++down; }
                px += way * dx; py += way * dy;
            }
        }
        int sum = ratio(run);
        return sum == 0 ? null : new double[] {(down - up + 1) / 2.0, sum};
    }
    private static List<Corner> corners(boolean[] d, int w, int h) {
        List<Corner> out = new ArrayList<>();
        int step = Math.max(1, Math.min(w, h) / 360);
        for (int y = 0; y < h; y += step) {
            int[] run = new int[5];
            boolean on = false;
            for (int x = 0; x <= w; ++x) {
                boolean now = x < w && d[y * w + x];
                if (x < w && now == on) { ++run[4]; continue; }
                if (on) { // a dark run ended
                    int sum = ratio(run);
                    if (sum > 0) corner(d, w, h, (int) (x - run[4] - run[3] - run[2] / 2.0), y, sum, out);
                }
                System.arraycopy(run, 1, run, 0, 4);
                run[4] = 1;
                on = now;
            }
        }
        return out;
    }
    private static void corner(boolean[] d, int w, int h, int x, int y, int sum, List<Corner> out) {
        double[] v = across(d, w, h, x, y, 0, 1, sum);
        if (v == null || v[1] > 2 * sum || 2 * v[1] < sum) return;
        double cy = y + v[0];
        int iy = (int) Math.max(0, Math.min(h - 1, Math.round(cy)));
        double[] a = across(d, w, h, x, iy, 1, 0, sum);
        if (a == null || across(d, w, h, (int) Math.max(0, Math.min(w - 1, Math.round(x + a[0]))), iy, 1, 1, sum) == null) return;
        double cx = x + a[0], module = (a[1] + v[1]) / 14;
        for (Corner c : out) if (Math.abs(c.x - cx) < 3 * module && Math.abs(c.y - cy) < 3 * module) {
            c.x = (c.x * c.seen + cx) / (c.seen + 1); c.y = (c.y * c.seen + cy) / (c.seen + 1); c.module = (c.module * c.seen + module) / (c.seen + 1);
            ++c.seen;
            return;
        }
        Corner c = new Corner();
        c.x = cx; c.y = cy; c.module = module;
        out.add(c);
    }
    private static boolean at(boolean[] d, int w, int h, double x, double y) {
        int ix = (int) Math.floor(x + .5), iy = (int) Math.floor(y + .5);
        return ix >= 0 && iy >= 0 && ix < w && iy < h && d[iy * w + ix];
    }
    private static byte[] square(boolean[] d, int w, int h, Corner o, Corner right, Corner below) {
        double module = (o.module + right.module + below.module) / 3;
        double far = (Math.hypot(right.x - o.x, right.y - o.y) + Math.hypot(below.x - o.x, below.y - o.y)) / 2;
        int guess = (int) Math.round((far / module + 7 - 21) / 4);
        for (int k : new int[] {0, 1, -1, 2, -2}) {
            int v = guess + k, size = 21 + 4 * v;
            if (v < 0 || v > 5) continue;
            double n = size - 7, ux = (right.x - o.x) / n, uy = (right.y - o.y) / n, vx = (below.x - o.x) / n, vy = (below.y - o.y) / n;
            List<double[]> fourth = new ArrayList<>();
            if (v > 0) fourth.addAll(small(d, w, h, o.x + (n - 3) * (ux + vx), o.y + (n - 3) * (uy + vy), ux, uy, vx, vy));
            fourth.add(null);
            for (double[] f : fourth) {
                double[] from = f == null ? new double[] {3.5, 3.5, size - 3.5, 3.5, 3.5, size - 3.5, size - 3.5, size - 3.5} : new double[] {3.5, 3.5, size - 3.5, 3.5, 3.5, size - 3.5, size - 6.5, size - 6.5};
                double[] to = {o.x, o.y, right.x, right.y, below.x, below.y, f == null ? right.x + below.x - o.x : f[0], f == null ? right.y + below.y - o.y : f[1]};
                double[] p = plane(from, to);
                if (p == null) continue;
                boolean[][] q = new boolean[size][size];
                for (int y = 0; y < size; ++y) for (int x = 0; x < size; ++x) {
                    double mx = x + .5, my = y + .5, z = p[6] * mx + p[7] * my + 1;
                    q[y][x] = at(d, w, h, (p[0] * mx + p[1] * my + p[2]) / z, (p[3] * mx + p[4] * my + p[5]) / z);
                }
                byte[] r = read(q);
                if (r != null) return r;
            }
        }
        return null;
    }
    /** The places near (x, y) that look most like the small square in the fourth corner, the best first. */
    private static List<double[]> small(boolean[] d, int w, int h, double x, double y, double ux, double uy, double vx, double vy) {
        List<double[]> hits = new ArrayList<>();
        for (double a = -5; a <= 5; a += .25) for (double b = -5; b <= 5; b += .25) {
            double cx = x + a * ux + b * vx, cy = y + a * uy + b * vy;
            int fit = 0;
            for (int i = -2; i <= 2; ++i) for (int j = -2; j <= 2; ++j)
                if (at(d, w, h, cx + i * ux + j * vx, cy + i * uy + j * vy) == (Math.max(Math.abs(i), Math.abs(j)) != 1)) ++fit;
            if (fit >= 21) hits.add(new double[] {cx, cy, fit});
        }
        hits.sort((p, q) -> Double.compare(q[2], p[2]));
        List<double[]> out = new ArrayList<>();
        double near = Math.hypot(ux, uy);
        for (double[] p : hits) { // the middle of each group of equal places
            boolean known = false;
            for (double[] g : out) if (Math.hypot(g[0] - p[0], g[1] - p[1]) < 1.5 * near) {
                if (p[2] == g[2]) { g[4] += p[0]; g[5] += p[1]; ++g[3]; }
                known = true;
                break;
            }
            if (!known && out.size() < 3) out.add(new double[] {p[0], p[1], p[2], 1, p[0], p[1]});
        }
        for (double[] g : out) { g[0] = g[4] / g[3]; g[1] = g[5] / g[3]; }
        return out;
    }
    /** The projection that takes four places of the square to four places of the picture. */
    private static double[] plane(double[] from, double[] to) {
        double[][] m = new double[8][9];
        for (int i = 0; i < 4; ++i) {
            double x = from[2 * i], y = from[2 * i + 1], a = to[2 * i], b = to[2 * i + 1];
            m[2 * i] = new double[] {x, y, 1, 0, 0, 0, -x * a, -y * a, a};
            m[2 * i + 1] = new double[] {0, 0, 0, x, y, 1, -x * b, -y * b, b};
        }
        for (int c = 0; c < 8; ++c) {
            int p = c;
            for (int r = c; r < 8; ++r) if (Math.abs(m[r][c]) > Math.abs(m[p][c])) p = r;
            if (Math.abs(m[p][c]) < 1e-9) return null;
            double[] t = m[c]; m[c] = m[p]; m[p] = t;
            for (int r = 0; r < 8; ++r) if (r != c) { double f = m[r][c] / m[c][c]; for (int k = c; k < 9; ++k) m[r][k] -= f * m[c][k]; }
        }
        double[] out = new double[8];
        for (int i = 0; i < 8; ++i) out[i] = m[i][8] / m[i][i];
        return out;
    }
}
