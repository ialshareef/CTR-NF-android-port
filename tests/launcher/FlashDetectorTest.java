package dev.ctrnf.testapp;

import java.util.Random;

/** The flash detector (FlashDetector) on made-up pictures: a race display over a moving scene. What it must find, what it must only
 *  suspect, and what is no flash: the display's own changes, menus, loading, cuts, slow frames.
 *  Recorded pictures of the game were tried apart from this (analysis/OVERLAY_DIAGNOSTICS.md); they are not in the repository. Run: tests/launcher/run.sh */
public class FlashDetectorTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final int W = 96, H = 54;

    /** Which of the display's parts are drawn (bits as FlashDetector.PARTS), what they show, and how far the scene has moved. */
    static byte[] draw(int parts, int look, int scene, int blob, long seed) {
        byte[] v = new byte[W * H * 4];
        Random r = new Random(seed);
        for (int y = 0; y < H; ++y) for (int x = 0; x < W; ++x) for (int c = 0; c < 3; ++c) {
            int p = (int) (110 + 45 * Math.sin((x + scene * 1.7) / 7.0 + c) + 30 * Math.cos((y + scene) / 5.0)) + r.nextInt(5) - 2;
            if (blob > 0 && Math.hypot(x - 48, (y - 40) * 1.3) < blob) p = 235;
            for (int k = 0; k < 4; ++k) {
                float[] a = FlashDetector.PARTS[k];
                if ((parts & 1 << k) != 0 && (x + .5f) / W >= a[0] - .01f && (x + .5f) / W < a[2] + .01f && (y + .5f) / H >= a[1] - .01f && (y + .5f) / H < a[3] + .01f)
                    p = 40 + (x * 37 + y * 91 + c * 53 + (look >> 4 * k & 15) * 77) % 190;
            }
            v[(y * W + x) * 4 + c] = (byte) Math.max(0, Math.min(255, p));
        }
        return v;
    }
    static FlashDetector d;
    static long frame, ns;
    static FlashDetector.Event show(int parts, int look, int scene, int blob) { ++frame; ns += 33333333; return d.add(new FlashDetector.Picture(ns, frame, draw(parts, look, scene, blob, frame))); }
    static FlashDetector.Event last;
    static void run(int n, int parts, int look) { for (int i = 0; i < n; ++i) { FlashDetector.Event e = show(parts, look, moving ? (int) frame * 2 : 0, 0); if (e != null) last = e; } }
    static boolean moving;
    static void fresh(boolean move) { d = new FlashDetector(W, H, false); frame = 100; ns = 0; last = null; moving = move; run(15, 15, 0); }
    static void none(String what) { check(d.confirmed == 0, what + ": no flash is counted (" + d.confirmed + ")"); }

    public static void main(String[] args) {
        for (boolean move : new boolean[] {false, true}) {
            String how = move ? ", driving" : ", standing";
            for (int len = 1; len <= 8; ++len) {
                fresh(move);
                run(len, 0, 0);
                check(d.confirmed == 0, "nothing is said before the display is back");
                run(12, 15, 0);
                if (len <= 6) {
                    check(d.confirmed == 1 && d.suspected == 0, "the display gone for " + len + " pictures is one flash" + how + ": " + d.confirmed + "/" + d.suspected);
                    check(last != null && last.confirmed && last.frames == len && last.frame == 116 && last.kind.equals("hud") && last.parts == 4 && last.hud < 40 && Math.abs(last.lastedNs - len * 33333333L) < 10, "its length, first picture and look" + how);
                    check(last != null && last.before.frame == 115 && last.after.frame == 116 + len && last.during.frame >= 116 && last.during.frame < 116 + len, "with the pictures around it");
                } else none("gone for " + len + " pictures: a menu or another view" + how);
            }
            fresh(move); run(1, 1, 0); run(5, 15, 0);
            check(d.confirmed == 1, "three of four parts gone is one" + how);
            fresh(move); run(1, 3, 0); run(5, 15, 0);
            check(d.confirmed == 0 && d.suspected == 1 && !last.confirmed, "two parts gone is only suspected" + how);
            fresh(move); run(1, 7, 0); run(5, 15, 0);
            check(d.confirmed == 0 && d.suspected == 0, "one part gone is nothing" + how);
            fresh(move); run(1, 15, 0x7777); run(5, 15, 0);
            check(d.confirmed == 1, "scrambled for one picture is one as well" + how);
            fresh(move); for (int i = 0; i < 5; ++i) { run(1, 0, 0); run(20, 15, 0); }
            check(d.confirmed == 5, "five of them are five" + how + ": " + d.confirmed);

            // the display's own life
            fresh(move); run(8, 15, 0x0001); run(8, 15, 0x0011); run(8, 15, 0x0111); run(8, 15, 0x1111);
            none("place, standings, fruit and lap change" + how);
            check(d.suspected == 0, "and nothing is suspected" + how);
            fresh(move); run(1, 15, 0x1111); run(10, 15, 0x2222);
            none("all change twice at once and none comes back" + how);
            fresh(move); run(60, 0, 0); run(20, 15, 0);
            none("a menu or a loading screen for two seconds" + how);
            fresh(move); run(3, 0, 0); d.reset(); run(20, 15, 0);
            none("a pause in between" + how);
            fresh(move); frame += 40; run(20, 15, 0);
            none("pictures that were not copied" + how);
            fresh(move); run(1, 0, 0); ns += 400000000L; frame += 8; run(20, 15, 0);
            none("too many missing pictures to say how long it was" + how);
        }
        // slow frames with whole pictures: the times are long, the pictures are right
        fresh(true);
        for (int i = 0; i < 40; ++i) { ns += i % 5 == 0 ? 400000000L : 0; run(1, 15, 0); }
        check(d.confirmed == 0 && d.suspected == 0, "slow frames alone are no flash and not suspected");
        // a cut to another place under the same display, a fade to black and back in half a second
        fresh(false); for (int i = 0; i < 20; ++i) show(15, 0, 500, 0);
        check(d.confirmed == 0 && d.suspected == 0, "a cut of the scene");
        // smoke gone and back: the display stays, so it is only suspected
        fresh(false); for (int i = 0; i < 6; ++i) show(15, 0, 0, 14);
        for (int i = 0; i < 1; ++i) show(15, 0, 0, 0);
        FlashDetector.Event e = show(15, 0, 0, 14);
        check(e != null && !e.confirmed && e.kind.equals("scene") && d.confirmed == 0, "smoke gone for one picture is suspected");
        // how much of the display is there
        fresh(true);
        check(d.hudScore() >= 90, "the whole display: " + d.hudScore() + "%");
        run(1, 0, 0);
        check(d.hudScore() < 40, "gone: " + d.hudScore() + "%");
        d.reset();
        check(d.hudScore() == -1, "not known after a pause");
        System.out.println("FlashDetectorTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
