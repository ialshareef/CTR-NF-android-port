package dev.ctrnf.testapp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Looks for brief visual flashes in the pictures the game really showed: the race display, smoke or particles gone or
 *  scrambled for one to six pictures and then back as they were (analysis/OVERLAY_DIAGNOSTICS.md). It gets small copies of the pictures and
 *  nothing else. Frame times and waits for the GPU are written beside an event, but never make one.
 *  CONFIRMED: at least three of the four parts of the race display that hold still left and came back the same, seen in the pictures
 *  before, during and after. SUSPECTED: only two did, or a part of the scene jumped away and back while the race display stayed; moving
 *  things in the game can look like that. A menu, a loading screen or a new scene does not come back within six pictures, and outside a race
 *  nothing is looked at (reset). No Android classes, so that it is tested on a computer with recorded pictures. */
final class FlashDetector {
    static final int LONGEST = 6;
    /** The parts of the race display that hold still and are not see-through: place, standings, Wumpa Fruit, lap. */
    static final float[][] PARTS = {{.050f, .806f, .112f, .944f}, {.050f, .500f, .100f, .778f}, {.650f, .056f, .737f, .139f}, {.850f, .056f, .925f, .139f}};
    private static final int BX = 8, BY = 5; // blocks of the scene

    static final class Picture {
        final long ns, frame; final byte[] v;
        /** ns: when it reached the presenter; frame: its number there (a gap: pictures that were not copied). */
        Picture(long ns, long frame, byte[] v) { this.ns = ns; this.frame = frame; this.v = v; }
    }
    static final class Event {
        boolean confirmed;
        /** hud: the race display; scene: smoke, particles or another part of the picture. */
        String kind;
        /** How many pictures it lasted, by their numbers, and the time from the first of them to the good one after them. */
        int frames; long ns, frame, lastedNs;
        /** The parts that left and came back: of the four of the race display, or blocks of the scene. */
        int parts;
        /** How much of the race display was still as before during the worst picture, in percent. */
        int hud;
        Picture before, during, after;
    }

    final int w, h;
    private final int[][] parts, blocks;
    private final ArrayDeque<Picture> ring = new ArrayDeque<>();
    private Picture still; // the last look of the race display that held for a while
    private int held;
    private int hud = -1;
    int confirmed, suspected, pictures;

    /** Pictures of w x h: planes of bytes one after the other (planar), or 4 bytes a point of which the first three count. */
    FlashDetector(int w, int h, boolean planar) {
        this.w = w; this.h = h;
        List<int[]> p = new ArrayList<>(), b = new ArrayList<>();
        for (float[] a : PARTS) p.add(cells(a, planar, false));
        for (int y = 0; y < BY; ++y) for (int x = 0; x < BX; ++x) b.add(cells(new float[] {(float) x / BX, (float) y / BY, (x + 1f) / BX, (y + 1f) / BY}, planar, true));
        parts = p.toArray(new int[0][]);
        blocks = b.toArray(new int[0][]);
    }
    private int[] cells(float[] a, boolean planar, boolean sceneOnly) {
        List<Integer> out = new ArrayList<>();
        for (int y = 0; y < h; ++y) for (int x = 0; x < w; ++x) {
            float cx = (x + .5f) / w, cy = (y + .5f) / h;
            if (cx < a[0] || cx >= a[2] || cy < a[1] || cy >= a[3]) continue;
            boolean display = false;
            if (sceneOnly) for (float[] d : Hud.AREAS) display |= cx > d[0] - .01f && cx < d[2] + .01f && cy > d[1] - .02f && cy < d[3] + .02f;
            if (!display) for (int c = 0; c < 3; ++c) out.add(planar ? c * w * h + y * w + x : (y * w + x) * 4 + c);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; ++i) r[i] = out.get(i);
        return r;
    }
    private static float differ(Picture a, Picture b, int[] cells) {
        int s = 0;
        for (int c : cells) s += Math.abs((a.v[c] & 255) - (b.v[c] & 255));
        return cells.length == 0 ? 0 : (float) s / cells.length;
    }

    /** Pictures that follow do not belong to the earlier ones: no race, a pause, the detector was off. */
    void reset() { ring.clear(); still = null; held = 0; hud = -1; }
    /** How much of the race display looks as it did when it last held still, in percent; -1: not known (yet). */
    int hudScore() { return hud; }

    /** The next picture. An event is told with the first good picture after it. */
    Event add(Picture p) {
        ++pictures;
        Picture last = ring.peekLast();
        if (last != null && (p.frame <= last.frame || p.frame - last.frame > LONGEST)) { reset(); last = null; }
        ring.addLast(p);
        while (ring.size() > LONGEST + 3) ring.removeFirst();
        score(p, last);
        Picture[] r = ring.toArray(new Picture[0]);
        int n = r.length - 1;
        Event maybe = null;
        for (int from = n - 2; from >= 1; --from) { // the picture before it: one picture out, then two, ...
            if (p.frame - r[from].frame - 1 > LONGEST) break;
            int gone = came(r, from, n, parts, 4, .45f);
            if (gone >= 3) { confirmed++; return event(true, "hud", r, from, n, gone); }
            if (gone == 2 && maybe == null) maybe = event(false, "hud", r, from, n, 2);
            if (maybe == null && n - from <= 3) {
                int scene = came(r, from, n, blocks, 10, .30f);
                if (scene >= 3) maybe = event(false, "scene", r, from, n, scene);
            }
        }
        if (maybe != null) suspected++;
        return maybe;
    }
    /** Parts that held still, left after r[from], and in r[to] are as they were in r[from]. */
    private static int came(Picture[] r, int from, int to, int[][] of, float least, float back) {
        int n = 0;
        for (int[] c : of) {
            if (c.length < 9) continue;
            float left = Math.min(differ(r[from], r[from + 1], c), differ(r[to - 1], r[to], c));
            if (left > least && differ(r[from], r[to], c) < back * left && differ(r[from - 1], r[from], c) < back * left) ++n;
        }
        return n;
    }
    private Event event(boolean sure, String kind, Picture[] r, int from, int to, int parts) {
        Event e = new Event();
        e.confirmed = sure; e.kind = kind; e.parts = parts;
        e.before = r[from]; e.after = r[to]; e.during = r[from + 1];
        e.hud = 100;
        for (int i = from + 1; i < to; ++i) { int s = same(r[from], r[i]); if (s < e.hud) { e.hud = s; e.during = r[i]; } }
        e.frame = r[from + 1].frame; e.ns = r[from + 1].ns;
        e.frames = (int) (r[to].frame - r[from + 1].frame);
        e.lastedNs = r[to].ns - r[from + 1].ns;
        ring.clear(); // told once; what follows is compared with the good picture
        ring.addLast(r[to]);
        return e;
    }
    private int same(Picture a, Picture b) {
        int same = 0, all = 0;
        for (int[] c : parts) for (int k = 0; k < c.length; k += 3) { // a point: its three values
            ++all;
            int d = 0;
            for (int i = 0; i < 3; ++i) d = Math.max(d, Math.abs((a.v[c[k + i]] & 255) - (b.v[c[k + i]] & 255)));
            if (d <= 14) ++same;
        }
        return all == 0 ? 100 : Math.round(100f * same / all);
    }
    private void score(Picture p, Picture last) {
        if (last != null && same(last, p) >= 85) { if (++held >= 10) still = p; } else held = 0;
        hud = still == null ? -1 : same(still, p);
    }
}
