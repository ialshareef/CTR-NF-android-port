package dev.ctrnf.testapp;

/** The speed counted from frames right after a pause or a start (FrameRate). Run: tests/launcher/run.sh */
public class FrameRateTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final long MS = 1000000L;
    /** Frame times of real sessions on the phone, from the first frame after a pause on (it carries the pause). */
    static final float[][] RESUMED = {
        {10093.29f,51.45f,44.30f,35.59f,31.44f,22.88f,20.61f,27.14f,33.33f,33.30f,33.37f,33.33f,33.37f,33.32f,33.35f,33.36f,33.30f,33.32f,33.38f,33.22f,33.37f,33.33f,33.36f,34.52f,32.11f,33.35f,33.33f,33.37f,33.33f,33.40f,33.27f,33.33f,33.35f,33.30f,33.35f,33.34f,33.40f,33.30f,33.29f,33.39f,33.91f,32.71f,33.35f,33.33f,33.33f},
        {1975.46f,33.76f,32.99f,35.50f,31.25f,33.33f,33.33f,33.27f,33.37f,33.55f,33.14f,33.38f,33.34f,33.23f,33.53f,33.20f,33.36f,33.42f,33.15f,34.81f,32.01f,34.48f,32.79f,33.81f,32.79f,34.07f,34.00f,31.46f,34.02f,33.85f,32.39f,33.15f,33.34f,33.16f,33.32f,33.23f,33.45f,33.38f,33.47f,33.03f,33.88f,36.35f,29.79f,33.29f,33.35f},
        {10840.06f,33.40f,33.34f,33.32f,33.33f,33.34f,33.33f,33.43f,33.32f,33.34f,33.33f,33.40f,33.24f,33.39f,33.25f,33.33f,33.37f,33.33f,33.29f,33.37f,33.30f,33.32f,33.35f,33.33f,33.35f,33.37f,33.75f,32.88f,33.61f,34.28f,32.08f,33.32f,33.34f,33.38f,33.33f,33.48f,33.21f,33.31f,33.34f,33.32f,34.24f,32.39f,33.33f,33.36f,33.30f}};

    /** Looks every 8 ms, as the app does, at frames that arrive after these times; returns {first number, when (ms), lowest, highest}. */
    static float[] play(FrameRate r, float[] frames, int lead, int forMs) {
        r.reset();
        double at = lead;
        int n = 0;
        float first = -1, when = -1, low = 1e9f, high = -1;
        for (int t = 0; t <= forMs; t += 8) {
            while (n < frames.length && at <= t) { ++n; if (n < frames.length) at += frames[n]; }
            r.at(5000 + n, 77 * MS + t * MS);
            float f = r.fps(77 * MS + t * MS);
            if (f < 0) continue;
            if (first < 0) { first = f; when = t; }
            low = Math.min(low, f);
            high = Math.max(high, f);
        }
        return new float[] {first, when, low, high};
    }
    static float[] steady(float ms, int n) { float[] f = new float[n]; java.util.Arrays.fill(f, ms); return f; }

    public static void main(String[] args) throws Exception {
        FrameRate r = new FrameRate();
        for (float[] real : RESUMED) {
            float[] x = play(r, real, 40, 1350);
            check(x[1] >= 1000 && x[1] <= 1300 && x[2] >= 28.5f && x[3] <= 31.5f, "a real resume: a true number within 1.3 s, no false drop: " + java.util.Arrays.toString(x));
        }
        float[] x = play(r, steady(1000f / 30, 200), 40, 5000);
        check(Math.round(x[2]) == 30 && Math.round(x[3]) == 30 && x[1] < 1200, "30 FPS: " + java.util.Arrays.toString(x));
        x = play(r, steady(1000f / 60, 400), 40, 5000);
        check(Math.round(x[2]) == 60 && Math.round(x[3]) == 60, "60 FPS: " + java.util.Arrays.toString(x));
        x = play(r, steady(50, 200), 40, 5000);
        check(Math.round(x[0]) == 20, "a really slow game shows as slow: " + x[0]);
        x = play(r, steady(1000f / 30, 200), 3000, 4500);
        check(x[1] >= 4000 && Math.round(x[2]) == 30, "frames that come late: the wait is not counted: " + java.util.Arrays.toString(x));
        x = play(r, new float[0], 0, 5000);
        check(x[0] < 0, "no frames: no number");
        x = play(r, new float[] {0}, 40, 5000);
        check(x[0] < 0, "one frame that was on its way: no number");
        x = play(r, steady(1000f / 30, 32), 40, 5000);
        check(x[2] < 15, "the game then stands still: the number falls: " + java.util.Arrays.toString(x));
        play(r, steady(1000f / 30, 25), 40, 800);
        r.reset();
        check(r.fps(77 * MS + 900 * MS) < 0 && !r.moving(), "a pause within the first second: started over");
        r.at(5025, 20000 * MS);
        r.at(5026, 20030 * MS);
        r.at(5027, 20063 * MS);
        check(r.fps(20070 * MS) < 0, "and the time paused is in no number");
        play(r, steady(1000f / 30, 100), 40, 2000);
        r.at(3, 90000 * MS);
        check(r.fps(90000 * MS) < 0, "a count that starts again: started over");
        String src = java.nio.file.Files.readString(new java.io.File(System.getProperty("ctrnf.app"), "Indicators.java").toPath());
        String paused = src.substring(src.indexOf("void paused()"), src.indexOf("private void sample()"));
        check(paused.contains("rate.reset()") && paused.contains("gm.drawing)) { rate.reset()"), "a pause and a resume both start the count over");
        System.out.println("FrameRateTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
