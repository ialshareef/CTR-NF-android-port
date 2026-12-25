package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The graph's two lines (FrameGraph.plot) and the frame log's lines found for the presenter's pictures (FrameMatch):
 *  one time axis for both, drops shown in full, pauses and missing readings left open, a stall as an empty right edge.
 *  Run: tests/launcher/run.sh */
public class FrameGraphLinesTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static boolean near(float a, float b) { return Math.abs(a - b) < .05f; }
    static final float T = 1000 / 30f, L = 26, R = 826, TOP = 0, B = 300; // 0.1 a millisecond

    public static void main(String[] args) {
        // FPS is each frame's own time turned over: a drop is never averaged away
        check(near(FrameGraph.fps(T), 30) && near(FrameGraph.fps(100), 10) && near(FrameGraph.fps(1000), 1), "frames per second of one frame");
        for (float bad : new float[] {Float.NaN, 0, -3, Float.POSITIVE_INFINITY}) check(Float.isNaN(FrameGraph.fps(bad)), "no FPS for a missing reading: " + bad);

        float[] f = new float[100];
        Arrays.fill(f, T);
        f[60] = 100;
        FrameGraph.Plot p = FrameGraph.plot(f, T, 0, L, TOP, R, B);
        check(near(p.x1[99], R), "the newest frame ends at the right edge");
        for (int i = 1; i < 100; ++i) check(near(p.x0[i], p.x1[i - 1]), "the frames follow one another without a hole: " + i);
        check(near(p.x1[59] - p.x0[59], 10 * T / 100) && near(p.x1[60] - p.x0[60], 10), "each frame is as wide as it was long");
        check(near(p.ms[0], B - 100) && near(p.fps[0], B - 240), "at the target the time lies at one third, the FPS at four fifths");
        check(p.level[60] == FrameGraph.DROP && near(p.ms[60], TOP) && near(p.fps[60], B - 80), "one long frame: the time at the top, the FPS down to 10");
        check(near(p.fps[59], p.fps[61]), "and only for that frame");
        // a stop of more than a second in the middle: still there, and wide
        f[60] = 1300;
        p = FrameGraph.plot(f, T, 0, L, TOP, R, B);
        check(near(p.x1[60] - p.x0[60], 130) && p.fps[60] > B - 7 && p.fps[60] < B, "a stop of 1.3 s takes 1.3 s of the axis at under 1 FPS");
        // faster than the limit for a moment: at the top, not beyond
        f[60] = 5;
        check(FrameGraph.plot(f, T, 0, L, TOP, R, B).fps[60] == TOP, "a very short frame stays inside the graph");

        // breaks: a pause of the app, a reading that is missing
        for (float gap : new float[] {FrameGraph.PAUSE, 0, -1}) {
            f[60] = gap;
            p = FrameGraph.plot(f, T, 0, L, TOP, R, B);
            check(p.level[60] == FrameGraph.UNKNOWN && Float.isNaN(p.ms[60]) && Float.isNaN(p.fps[60]) && near(p.x1[60] - p.x0[60], 16), "a break in both lines: " + gap);
            FrameGraph c = new FrameGraph(f, T);
            check(c.frames == 99 && c.slow == 0 && c.drops == 0, "and neither a frame nor a drop");
        }
        // no new frames for two seconds: the lines have moved on, the right edge is empty
        f[60] = T;
        p = FrameGraph.plot(f, T, 2000, L, TOP, R, B);
        check(near(p.x1[99], R - 200), "a stall leaves its own time empty");
        p = FrameGraph.plot(f, T, 60000, L, TOP, R, B);
        check(p.x1[99] == L && p.x0[0] == L, "a long one empties the graph");
        check(FrameGraph.plot(new float[0], T, 0, L, TOP, R, B).x0.length == 0, "no frames yet: nothing is drawn");

        // the window: the last 8 s, at any frame rate
        for (int fps : new int[] {30, 45, 60, 120}) {
            List<Float> all = new ArrayList<>();
            for (int i = 0; i < 5000; ++i) all.add(1000f / fps);
            int n = FrameGraph.window(all).length;
            check(Math.abs(n - 8 * fps) <= 1, "8 s at " + fps + " FPS are " + n + " frames");
            FrameGraph.Plot q = FrameGraph.plot(FrameGraph.window(all), 1000f / fps, 0, L, TOP, R, B);
            check(q.x0[0] >= L && q.x0[0] < L + 5, "and fill the graph");
            check(near(q.fps[0], B - 240), fps + " FPS lie at their own limit's line");
        }
        List<Float> few = new ArrayList<>(Arrays.asList(33f, FrameGraph.PAUSE, 34f));
        check(FrameGraph.window(few).length == 3 && FrameGraph.window(new ArrayList<>()).length == 0, "fewer frames than the window");

        // the frame log's line of a picture
        java.util.Random r = new java.util.Random(3);
        float[] log = new float[600];
        for (int i = 0; i < 600; ++i) log[i] = T + (float) r.nextGaussian() * .8f;
        log[333] = 71; log[401] = 58; log[350] = 48;
        float[] gaps = new float[160];
        for (int i = 0; i < 160; ++i) gaps[i] = log[280 + i] + (float) r.nextGaussian() * .8f;
        check(FrameMatch.find(gaps, log) == 280, "found by its long frames: " + FrameMatch.find(gaps, log));
        float[] even = new float[600], evenGaps = new float[160];
        Arrays.fill(even, T); Arrays.fill(evenGaps, T);
        check(FrameMatch.find(evenGaps, even) == -1, "all frames alike: no line is named");
        float[] other = new float[160];
        for (int i = 0; i < 160; ++i) other[i] = 16.7f + (float) r.nextGaussian();
        check(FrameMatch.find(other, log) == -1, "frames of another kind: none");
        check(FrameMatch.find(new float[10], log) == -1 && FrameMatch.find(gaps, new float[50]) == -1, "too few frames: none");
        // the renderer's GPU timestamps
        List<double[]> gpu = Monitor.gpuTimes("GPU time| 812:12.31 813:140.02 x:1 814 815:");
        check(gpu.size() == 2 && gpu.get(0)[0] == 812 && gpu.get(0)[1] == 12.31 && gpu.get(1)[1] == 140.02, "GPU times by frame; nothing made of broken ones");
        check(Monitor.gpuTimes("GPU time|").isEmpty(), "an empty line: no value");
        System.out.println("FrameGraphLinesTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
